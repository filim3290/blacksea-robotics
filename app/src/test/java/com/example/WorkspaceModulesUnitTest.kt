package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.buildTeamContextSummary
import com.example.ai.parseAiDraftJson
import com.example.data.computeTeamStatistics
import com.example.model.CalendarEventType
import com.example.model.CompetitionParticipationStatus
import com.example.model.CompetitionPrepStage
import com.example.model.IdeaItem
import com.example.model.InventoryItem
import com.example.model.PredefinedRoles
import com.example.model.RobotMilestone
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.SharedProjectFile
import com.example.model.TeamAnnouncement
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamStatus
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.model.UserStatus
import com.example.notifications.NotificationCategoryKey
import com.example.notifications.NotificationCategorySettings
import com.example.notifications.NotificationPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkspaceModulesUnitTest {

    @Test
    fun `TeamTaskStatus normalization, terminal flags, overdue, and assignees work correctly`() {
        assertEquals(TeamTaskStatus.TODO, TeamTaskStatus.normalize("unknown"))
        assertEquals(TeamTaskStatus.IN_REVIEW, TeamTaskStatus.normalize(" IN_REVIEW "))
        assertEquals("İncelemede", TeamTaskStatus.displayName("in_review"))
        assertTrue(TeamTaskStatus.isTerminal(TeamTaskStatus.DONE))
        assertTrue(TeamTaskStatus.isTerminal(TeamTaskStatus.CANCELLED))
        assertFalse(TeamTaskStatus.isTerminal(TeamTaskStatus.IN_PROGRESS))

        val now = 1_750_000_000_000L
        val overdueTask = TeamTask(
            id = "t1",
            title = "PID Ayarı",
            assignedToId = "u1",
            assigneeIds = listOf("u1", "u2"),
            assignedToName = "Ali",
            assigneeNames = listOf("Ali", "Veli"),
            dueDateMs = now - 60_000L,
            status = TeamTaskStatus.IN_PROGRESS
        )
        assertTrue(overdueTask.isOverdue(now))
        assertEquals(listOf("u1", "u2"), overdueTask.effectiveAssigneeIds())
        assertEquals(listOf("Ali", "Veli"), overdueTask.effectiveAssigneeNames())

        val doneTask = overdueTask.copy(status = TeamTaskStatus.DONE)
        assertFalse(doneTask.isOverdue(now))

        val noDueDateTask = overdueTask.copy(dueDateMs = 0L)
        assertFalse(noDueDateTask.isOverdue(now))
    }

    @Test
    fun `RobotProject computeProgressPercent combines milestones and linked tasks accurately`() {
        val project = RobotProject(
            id = "p1",
            name = "Karadeniz-V4",
            status = RobotProjectStatus.IN_PROGRESS,
            milestones = listOf(
                RobotMilestone(id = "m1", title = "Şasi", isDone = true),
                RobotMilestone(id = "m2", title = "Elektronik", isDone = false)
            )
        )
        val linkedTasks = listOf(
            TeamTask(id = "t1", projectId = "p1", status = TeamTaskStatus.DONE),
            TeamTask(id = "t2", projectId = "p1", status = TeamTaskStatus.TODO),
            TeamTask(id = "t3", projectId = "p1", status = TeamTaskStatus.CANCELLED) // excluded
        )
        // Done units = 1 milestone + 1 task = 2; Total active units = 2 milestones + 2 non-cancelled tasks = 4 => 50%
        assertEquals(50, project.computeProgressPercent(linkedTasks))

        val emptyUnitsTesting = RobotProject(id = "p2", status = RobotProjectStatus.TESTING)
        assertEquals(75, emptyUnitsTesting.computeProgressPercent(emptyList()))
        assertEquals(100, emptyUnitsTesting.copy(status = RobotProjectStatus.COMPLETED).computeProgressPercent())
    }

    @Test
    fun `InventoryItem lowStock and availableQuantity respect loaned quantities`() {
        val criticalItem = InventoryItem(
            id = "i1",
            name = "NEO Brushless Motor",
            quantity = 3,
            minStockThreshold = 3,
            loanedQuantity = 1
        )
        assertTrue(criticalItem.isLowStock())
        assertEquals(2L, criticalItem.availableQuantity())

        val overLoanedClamp = criticalItem.copy(quantity = 1, loanedQuantity = 5, minStockThreshold = 0)
        assertFalse(overLoanedClamp.isLowStock())
        assertEquals(0L, overLoanedClamp.availableQuantity())
    }

    @Test
    fun `computeTeamStatistics computes factual team metrics with zero fabrication`() {
        val now = 1_750_000_000_000L
        val members = listOf(
            TeamMembership(teamId = "tA", userId = "u1", userName = "Ayşe", subTeam = TeamType.SOFTWARE.displayName, status = UserStatus.ACTIVE.value),
            TeamMembership(teamId = "tA", userId = "u2", userName = "Mehmet", subTeam = TeamType.MECHANIC.displayName, status = UserStatus.PENDING.value)
        )
        val projects = listOf(
            RobotProject(id = "p1", teamId = "tA", status = RobotProjectStatus.IN_PROGRESS),
            RobotProject(id = "p2", teamId = "tA", status = RobotProjectStatus.COMPLETED)
        )
        val tasks = listOf(
            TeamTask(id = "tk1", teamId = "tA", subTeam = TeamType.SOFTWARE.displayName, assigneeIds = listOf("u1"), status = TeamTaskStatus.DONE),
            TeamTask(id = "tk2", teamId = "tA", subTeam = TeamType.SOFTWARE.displayName, assigneeIds = listOf("u1"), status = TeamTaskStatus.IN_PROGRESS, dueDateMs = now - 5_000L),
            TeamTask(id = "tk3", teamId = "tA", subTeam = TeamType.MECHANIC.displayName, status = TeamTaskStatus.CANCELLED)
        )
        val competitions = listOf(
            TeamCompetition(id = "c1", teamId = "tA", competitionDateMs = now + 86_400_000L, participationStatus = CompetitionParticipationStatus.ACCEPTED),
            TeamCompetition(id = "c2", teamId = "tA", competitionDateMs = now + 86_400_000L, participationStatus = CompetitionParticipationStatus.CANCELLED)
        )
        val events = listOf(
            TeamCalendarEvent(id = "e1", teamId = "tA", dateTimeMs = now + 3_600_000L),
            TeamCalendarEvent(id = "e2", teamId = "tA", dateTimeMs = now - 10_000_000L)
        )
        val inventory = listOf(
            InventoryItem(id = "inv1", teamId = "tA", quantity = 10, minStockThreshold = 2, loanedQuantity = 3),
            InventoryItem(id = "inv2", teamId = "tA", quantity = 1, minStockThreshold = 2, loanedQuantity = 0)
        )
        val files = listOf(SharedProjectFile(id = "f1", teamId = "tA", uploadedById = "u1"))
        val ideas = listOf(IdeaItem(id = "id1", teamId = "tA"), IdeaItem(id = "id2", teamId = "tA"))

        val summary = computeTeamStatistics(members, projects, tasks, competitions, events, inventory, files, ideas, now)
        assertEquals(1, summary.totalMembers)
        assertEquals(1, summary.pendingMembers)
        assertEquals(1, summary.activeProjects)
        assertEquals(1, summary.completedProjects)
        assertEquals(2, summary.totalTasks) // cancelled tk3 excluded
        assertEquals(1, summary.completedTasks)
        assertEquals(1, summary.inProgressTasks)
        assertEquals(1, summary.overdueTasks)
        assertEquals(1, summary.upcomingCompetitions)
        assertEquals(1, summary.upcomingEvents)
        assertEquals(2, summary.totalInventoryItems)
        assertEquals(11L, summary.totalInventoryUnits)
        assertEquals(1, summary.lowStockItems)
        assertEquals(3L, summary.loanedUnits)
        assertEquals(1, summary.sharedFilesCount)
        assertEquals(2, summary.ideasCount)
        assertEquals(7, summary.weeklyTaskTrend.size)

        val swStat = summary.subTeamProgress.first { it.subTeam == TeamType.SOFTWARE.displayName }
        assertEquals(2, swStat.totalTasks)
        assertEquals(1, swStat.doneTasks)
        assertEquals(0.5f, swStat.progressRatio, 0.001f)

        val emptySummary = computeTeamStatistics(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), now)
        assertEquals(0, emptySummary.totalTasks)
        assertEquals(0L, emptySummary.totalInventoryUnits)
        assertEquals(7, emptySummary.weeklyTaskTrend.size)
        assertTrue(emptySummary.weeklyTaskTrend.all { it.second == 0 })
    }

    @Test
    fun `parseAiDraftJson parses valid task, calendar_event, robot_project and falls back to none`() {
        val taskJson = """
            {
              "kind": "task",
              "title": "Otonom kamera kalibrasyonu",
              "description": "AprilTag tespiti için pozlama ayarı",
              "subTeam": "Yazılım Ekibi",
              "priority": "Yüksek",
              "dueDateText": "Cuma 17:00"
            }
        """.trimIndent()
        val parsedTask = parseAiDraftJson(taskJson)
        assertEquals("task", parsedTask.kind)
        assertEquals("Otonom kamera kalibrasyonu", parsedTask.title)
        assertEquals(TeamType.SOFTWARE.displayName, parsedTask.subTeam)
        assertEquals(TeamTaskPriority.HIGH, parsedTask.priority)
        assertTrue(parsedTask.hasActionableDraft())

        val eventJson = """
            {
              "kind": "calendar_event",
              "title": "Atölye Sürüş Testi",
              "eventType": "robot_test",
              "location": "Spor Salonu"
            }
        """.trimIndent()
        val parsedEvent = parseAiDraftJson(eventJson)
        assertEquals("calendar_event", parsedEvent.kind)
        assertEquals(CalendarEventType.ROBOT_TEST, parsedEvent.eventType)
        assertEquals("Spor Salonu", parsedEvent.location)

        val invalidJson = """{"kind": "delete_database", "title": "Hack"}"""
        val fallback = parseAiDraftJson(invalidJson)
        assertEquals("none", fallback.kind)
        assertFalse(fallback.hasActionableDraft())
    }

    @Test
    fun `buildTeamContextSummary includes strictly active team context without other team leaks`() {
        val activeTeam = TeamInfo(
            id = "team_alpha",
            name = "Alpha Robotics",
            shortCode = "ALP",
            schoolName = "Ünye Fen Lisesi",
            city = "Ordu",
            competition = "TEKNOFEST",
            status = TeamStatus.APPROVED
        )
        val projects = listOf(RobotProject(id = "p_alpha", teamId = "team_alpha", name = "AlphaBot-2026"))
        val tasks = listOf(TeamTask(id = "t_alpha", teamId = "team_alpha", title = "Swerve Modülü Montajı"))
        val events = listOf(TeamCalendarEvent(id = "e_alpha", teamId = "team_alpha", title = "Haftalık Senkron", dateTimeMs = Long.MAX_VALUE / 2))
        val comps = listOf(TeamCompetition(id = "c_alpha", teamId = "team_alpha", name = "TEKNOFEST İHA", prepStage = CompetitionPrepStage.READY))
        val inv = listOf(InventoryItem(id = "i_alpha", teamId = "team_alpha", name = "LiPo 4S", quantity = 1, minStockThreshold = 3))
        val ann = listOf(TeamAnnouncement(id = "a_alpha", teamId = "team_alpha", title = "Atölye Saati", content = "Cumartesi 10:00"))

        val summary = buildTeamContextSummary(activeTeam, projects, tasks, events, comps, inv, ann)
        assertTrue(summary.contains("Alpha Robotics"))
        assertTrue(summary.contains("AlphaBot-2026"))
        assertTrue(summary.contains("Swerve Modülü Montajı"))
        assertTrue(summary.contains("LiPo 4S"))
        assertFalse(summary.contains("Beta Robotics"))
    }

    @Test
    fun `PredefinedRoles and TeamMembership recognize Okul Yöneticisi and Bölüm Sorumlusu`() {
        assertTrue(PredefinedRoles.ASSIGNABLE_MANAGEMENT_ROLES.contains("Okul Yöneticisi"))
        assertTrue(PredefinedRoles.ASSIGNABLE_MANAGEMENT_ROLES.contains("Bölüm Sorumlusu"))
        assertTrue(PredefinedRoles.DEPARTMENT_LEAD_ROLES.contains("Bölüm Sorumlusu"))

        val schoolPrincipal = TeamMembership(
            teamId = "team_x",
            userId = "u_mgr",
            role = "Okul Yöneticisi",
            roles = listOf("Okul Yöneticisi"),
            status = UserStatus.ACTIVE.value
        )
        assertTrue(schoolPrincipal.isManagerInTeam())

        val deptLead = TeamMembership(
            teamId = "team_x",
            userId = "u_dept",
            role = "Bölüm Sorumlusu",
            roles = listOf("Bölüm Sorumlusu"),
            status = UserStatus.ACTIVE.value,
            isTeamAdmin = true
        )
        assertTrue(deptLead.isManagerInTeam())

        val suspendedLead = schoolPrincipal.copy(status = UserStatus.REVOKED.value)
        assertFalse(suspendedLead.isManagerInTeam())
    }

    @Test
    fun `NotificationCategoryKey mapping and NotificationPreferences deduplication work cleanly`() {
        assertEquals(NotificationCategoryKey.TASKS, NotificationCategoryKey.categoryForType("task_assigned"))
        assertEquals(NotificationCategoryKey.TASKS, NotificationCategoryKey.categoryForType("task_overdue"))
        assertEquals(NotificationCategoryKey.CALENDAR, NotificationCategoryKey.categoryForType("competition_reminder"))
        assertEquals(NotificationCategoryKey.CALENDAR, NotificationCategoryKey.categoryForType("calendar_event"))
        assertEquals(NotificationCategoryKey.INVENTORY, NotificationCategoryKey.categoryForType("low_stock"))
        assertEquals(NotificationCategoryKey.CHAT, NotificationCategoryKey.categoryForType("message"))
        assertEquals(NotificationCategoryKey.UPDATES, NotificationCategoryKey.categoryForType("update"))
        assertEquals(NotificationCategoryKey.ANNOUNCEMENTS, NotificationCategoryKey.categoryForType("broadcast"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        NotificationPreferences.saveSettings(
            context,
            "test_user_pref",
            NotificationCategorySettings(tasksEnabled = false, inventoryEnabled = true)
        )
        assertFalse(NotificationPreferences.isCategoryEnabledForType(context, "test_user_pref", "task_assigned"))
        assertTrue(NotificationPreferences.isCategoryEnabledForType(context, "test_user_pref", "low_stock"))
        // Mandatory workflow notifications remain enabled even when announcements are silenced
        NotificationPreferences.saveSettings(
            context,
            "test_user_pref",
            NotificationCategorySettings(announcementsEnabled = false)
        )
        assertTrue(NotificationPreferences.isCategoryEnabledForType(context, "test_user_pref", "team_suspended"))

        val baseMs = 1_750_000_000_000L
        assertTrue(NotificationPreferences.shouldEmitDeduplicatedReminder(context, "test_user_pref", "rem_key_1", baseMs))
        assertFalse(NotificationPreferences.shouldEmitDeduplicatedReminder(context, "test_user_pref", "rem_key_1", baseMs + 60_000L))
        assertTrue(NotificationPreferences.shouldEmitDeduplicatedReminder(context, "test_user_pref", "rem_key_1", baseMs + 86_500_000L))
    }
}
