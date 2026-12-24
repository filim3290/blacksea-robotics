package com.example

import com.example.model.DefaultAchievements
import com.example.model.LeaderboardWindow
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.TeamMembership
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.UserDigitalProfile
import com.example.model.UserGrowthStats
import com.example.model.XpRuleConfig
import com.example.model.XpSourceType
import com.example.model.XpTransaction
import com.example.model.buildLeaderboardEntries
import com.example.model.buildUserProjectPortfolio
import com.example.model.buildXpReversalId
import com.example.model.buildXpTransactionId
import com.example.model.computeLevelInfo
import com.example.model.evaluateEarnedAchievementIds
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class GamificationAndProjectsTest {

    @Test
    fun projectStatusAndProgressCalculateExactRatioAndExcludeCancelled() {
        assertEquals("İncelemede", RobotProjectStatus.displayName(RobotProjectStatus.IN_REVIEW))
        assertEquals("İptal Edildi", RobotProjectStatus.displayName(RobotProjectStatus.CANCELLED))
        assertEquals("Devam Ediyor", RobotProjectStatus.displayName(RobotProjectStatus.IN_PROGRESS))
        assertEquals("Test Aşamasında", RobotProjectStatus.displayName(RobotProjectStatus.TESTING))

        val project = RobotProject(
            id = "p1",
            teamId = "team_a",
            name = "Otonom Rover",
            priority = TeamTaskPriority.HIGH,
            leadUserId = "u_lead",
            memberIds = listOf("u_m1", "u_m2")
        )
        assertEquals(listOf("u_m1", "u_m2", "u_lead"), project.effectiveMemberIds())

        val tasks = (1..6).map {
            TeamTask(id = "t$it", projectId = "p1", status = TeamTaskStatus.DONE)
        } + (7..10).map {
            TeamTask(id = "t$it", projectId = "p1", status = TeamTaskStatus.TODO)
        } + listOf(
            TeamTask(id = "t_cancel", projectId = "p1", status = TeamTaskStatus.CANCELLED)
        )

        val (done, total) = project.computeTaskCounts(tasks)
        assertEquals(6, done)
        assertEquals(10, total)
        assertEquals(60, project.computeProgressPercent(tasks))
    }

    @Test
    fun xpTransactionIdsPreventDuplicatesAndSupportDeterministicReversal() {
        val idA = buildXpTransactionId(XpSourceType.TASK_COMPLETED, "team_1", "task_42", "u_1")
        val idB = buildXpTransactionId("TASK_COMPLETED", "team_1", "task_42", "u_1")
        val idOtherUser = buildXpTransactionId(XpSourceType.TASK_COMPLETED, "team_1", "task_42", "u_2")
        assertEquals(idA, idB)
        assertNotEquals(idA, idOtherUser)
        assertEquals("rev_$idA", buildXpReversalId(idA))
    }

    @Test
    fun levelSystemComputesTiersRemainingXpAndMaxLevel() {
        val config = XpRuleConfig()
        val lv1 = computeLevelInfo(0, config)
        assertEquals(1, lv1.level)
        assertEquals("Yeni Üye", lv1.title)
        assertEquals(100, lv1.xpToNextLevel)

        val lv2 = computeLevelInfo(150, config)
        assertEquals(2, lv2.level)
        assertEquals("Takım Üyesi", lv2.title)
        assertEquals(100, lv2.xpToNextLevel)

        val lv3 = computeLevelInfo(250, config)
        assertEquals(3, lv3.level)
        assertEquals("Gelişen Mühendis", lv3.title)

        val lv6 = computeLevelInfo(2200, config)
        assertEquals(6, lv6.level)
        assertEquals("Takımın Yıldızı", lv6.title)
        assertNull(lv6.nextTierMinXp)
        assertEquals(1f, lv6.progressFraction, 0.001f)
    }

    @Test
    fun achievementsUnlockDeterministicallyFromRealStats() {
        val emptyEarned = evaluateEarnedAchievementIds(UserGrowthStats())
        assertTrue(emptyEarned.isEmpty())

        val richStats = UserGrowthStats(
            totalXp = 320,
            teamXp = 220,
            completedTasks = 5,
            joinedProjects = 2,
            completedTrainings = 1,
            eventsParticipated = 1,
            competitionsParticipated = 1
        )
        val earned = evaluateEarnedAchievementIds(richStats)
        assertTrue(DefaultAchievements.FIRST_TASK in earned)
        assertTrue(DefaultAchievements.PROJECT_ARCHITECT in earned)
        assertTrue(DefaultAchievements.TEAM_PLAYER in earned)
        assertTrue(DefaultAchievements.LIFELONG_LEARNER in earned)
        assertTrue(DefaultAchievements.PRODUCTIVE_ENGINEER in earned)
        assertTrue(DefaultAchievements.COMPETITOR in earned)
    }

    @Test
    fun leaderboardIsolatesTeamsAndFiltersWeeklyMonthlyAllTime() {
        val nowMs = 1_760_000_000_000L
        val daysAgo = { d: Long -> Timestamp(Date(nowMs - d * 86_400_000L)) }

        val txs = listOf(
            XpTransaction(id = "1", userId = "u1", teamId = "team_a", amount = 20, createdAt = daysAgo(2)),
            XpTransaction(id = "2", userId = "u2", teamId = "team_a", amount = 50, createdAt = daysAgo(15)),
            XpTransaction(id = "3", userId = "u1", teamId = "team_a", amount = 100, createdAt = daysAgo(45)),
            XpTransaction(id = "4", userId = "u2", teamId = "team_b", amount = 200, createdAt = daysAgo(1))
        )
        val profiles = mapOf(
            "u1" to UserDigitalProfile(userId = "u1", displayName = "Ayşe"),
            "u2" to UserDigitalProfile(userId = "u2", displayName = "Mehmet")
        )
        val memberships = mapOf(
            "u1" to TeamMembership(userId = "u1", teamId = "team_a", status = "active", userName = "Ayşe"),
            "u2" to TeamMembership(userId = "u2", teamId = "team_a", status = "active", userName = "Mehmet")
        )

        val weeklyTeamA = buildLeaderboardEntries(txs, LeaderboardWindow.WEEKLY, "team_a", profiles, memberships, nowMs = nowMs)
        assertEquals("u1", weeklyTeamA.first().userId)
        assertEquals(20, weeklyTeamA.first().xp)
        assertEquals(0, weeklyTeamA.last().xp)

        val monthlyTeamA = buildLeaderboardEntries(txs, LeaderboardWindow.MONTHLY, "team_a", profiles, memberships, nowMs = nowMs)
        assertEquals("u2", monthlyTeamA.first().userId)
        assertEquals(50, monthlyTeamA.first().xp)

        val allGlobal = buildLeaderboardEntries(txs, LeaderboardWindow.ALL_TIME, null, profiles, memberships, nowMs = nowMs)
        assertEquals("u2", allGlobal.first().userId)
        assertEquals(250, allGlobal.first().xp)
    }

    @Test
    fun digitalProfilePrivacyRedactsHiddenFieldsAndPortfolioMapsRoles() {
        val raw = UserDigitalProfile(
            userId = "u1",
            displayName = "Zeynep",
            bio = "Robotik tutkunu",
            expertiseTags = listOf("Python", "ESP32"),
            completedTrainingsCount = 4,
            showBio = false,
            showExpertise = false,
            showStats = false
        )
        val redacted = raw.redactedForViewer(isOwner = false)
        assertEquals("", redacted.bio)
        assertTrue(redacted.expertiseTags.isEmpty())
        assertEquals(0, redacted.completedTrainingsCount)
        assertFalse(raw.redactedForViewer(isOwner = true).bio.isBlank())

        val projects = listOf(
            RobotProject(id = "p_lead", teamId = "t1", name = "SİHA", leadUserId = "u1", status = RobotProjectStatus.IN_PROGRESS),
            RobotProject(id = "p_mem", teamId = "t1", name = "ROVER", leadUserId = "u9", memberIds = listOf("u1"), status = RobotProjectStatus.COMPLETED),
            RobotProject(id = "p_other", teamId = "t1", name = "DİĞER", leadUserId = "u9")
        )
        val tasks = listOf(
            TeamTask(id = "t1", projectId = "p_lead", assigneeIds = listOf("u1"), status = TeamTaskStatus.DONE),
            TeamTask(id = "t2", projectId = "p_lead", assigneeIds = listOf("u1"), status = TeamTaskStatus.TODO)
        )
        val portfolio = buildUserProjectPortfolio("u1", projects, tasks)
        assertEquals(2, portfolio.size)
        assertEquals("Proje Lideri", portfolio.first { it.projectId == "p_lead" }.roleInProject)
        assertEquals(1, portfolio.first { it.projectId == "p_lead" }.tasksCompleted)
        assertEquals("Proje Üyesi", portfolio.first { it.projectId == "p_mem" }.roleInProject)
    }
}
