package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.backup.BackupRecord
import com.example.backup.BackupRoomRecord
import com.example.backup.BackupTaskRecord
import com.example.backup.BackupTeamMetadata
import com.example.backup.TeamBackupData
import com.example.backup.TeamBackupManager
import com.example.membership.AccountMembership
import com.example.membership.GracePeriodEvaluator
import com.example.membership.MembershipEntitlementService
import com.example.membership.SubscriptionPlanId
import com.example.membership.SubscriptionStatus
import com.example.membership.TeamCreationDecision
import com.example.model.CommunityUserSummary
import com.example.model.TEAM_GRACE_PERIOD_MS
import com.example.model.TeamCategory
import com.example.model.TeamInfo
import com.example.model.TeamStatus
import com.example.model.UserProfile
import com.example.ui.screens.CommunityUsersDirectory
import com.example.ui.theme.BlackseaRoboticsTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommunityAndBackupTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `TeamCategory normalizes school and personal teams accurately`() {
        assertEquals(TeamCategory.SCHOOL, TeamCategory.normalize(null))
        assertEquals(TeamCategory.SCHOOL, TeamCategory.normalize("unknown"))
        assertEquals(TeamCategory.PERSONAL, TeamCategory.normalize("personal"))
        assertEquals(TeamCategory.PERSONAL, TeamCategory.normalize(" PERSONAL "))
        assertEquals("Kişisel Takım", TeamCategory.displayName("personal"))
        assertEquals("Okul Takımı", TeamCategory.displayName("school"))
    }

    @Test
    fun `evaluateOwnedTeamCreationLimit enforces Free 1-team, Plus 3-team, and Pro unlimited quotas`() {
        val service = MembershipEntitlementService()
        val nowMs = 1_800_000_000_000L
        val futureTs = Timestamp(Date(nowMs + 86_400_000L))
        val freeUser = AccountMembership.freeFor("u_free")
        val plusUser = AccountMembership(
            userId = "u_plus",
            planId = SubscriptionPlanId.PLUS.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = futureTs
        )
        val proUser = AccountMembership(
            userId = "u_pro",
            planId = SubscriptionPlanId.PRO.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = futureTs
        )

        assertTrue(service.evaluateOwnedTeamCreationLimit(freeUser, 0, nowMs).isAllowed)
        assertTrue(service.evaluateOwnedTeamCreationLimit(freeUser, 1, nowMs) is TeamCreationDecision.DeniedLimitReached)

        assertTrue(service.evaluateOwnedTeamCreationLimit(plusUser, 2, nowMs).isAllowed)
        assertTrue(service.evaluateOwnedTeamCreationLimit(plusUser, 3, nowMs) is TeamCreationDecision.DeniedLimitReached)

        assertTrue(service.evaluateOwnedTeamCreationLimit(proUser, 25, nowMs) is TeamCreationDecision.AllowedUnlimited)
    }

    @Test
    fun `GracePeriodEvaluator starts 15-day grace on excess teams and expires after 15 days`() {
        val nowMs = 1_800_000_000_000L
        val olderTeam = TeamInfo(
            id = "team_1",
            name = "First Team",
            status = TeamStatus.APPROVED,
            createdAt = Timestamp(Date(nowMs - 10_000_000L))
        )
        val secondTeam = TeamInfo(
            id = "team_2",
            name = "Second Team",
            status = TeamStatus.APPROVED,
            createdAt = Timestamp(Date(nowMs - 5_000_000L))
        )

        val initialStates = GracePeriodEvaluator.evaluate(
            ownedTeams = listOf(secondTeam, olderTeam),
            membership = AccountMembership.freeFor("u1"),
            nowMs = nowMs
        )
        assertEquals("team_1", initialStates[0].teamId)
        assertFalse(initialStates[0].isExcess)
        assertEquals("team_2", initialStates[1].teamId)
        assertTrue(initialStates[1].isExcess)
        assertTrue(initialStates[1].shouldStartGrace)
        assertEquals(15, initialStates[1].remainingDays)

        // 10 days later -> 5 days remaining
        val inGrace = secondTeam.copy(gracePeriodEndsAtMs = nowMs + TEAM_GRACE_PERIOD_MS)
        val midStates = GracePeriodEvaluator.evaluate(
            ownedTeams = listOf(olderTeam, inGrace),
            membership = AccountMembership.freeFor("u1"),
            nowMs = nowMs + 10L * 24L * 60L * 60L * 1000L
        )
        assertFalse(midStates[1].isGraceExpired)
        assertEquals(5, midStates[1].remainingDays)

        // 16 days later -> expired
        val expiredStates = GracePeriodEvaluator.evaluate(
            ownedTeams = listOf(olderTeam, inGrace),
            membership = AccountMembership.freeFor("u1"),
            nowMs = nowMs + 16L * 24L * 60L * 60L * 1000L
        )
        assertTrue(expiredStates[1].isGraceExpired)
    }

    @Test
    fun `TeamBackupManager round-trips JSON safely, rejects invalid files, and blocks privilege escalation`() {
        val original = TeamBackupData(
            team = BackupTeamMetadata(
                name = "Kuzey Yıldızı",
                shortCode = "KYR",
                teamCategory = TeamCategory.PERSONAL,
                description = "Kişisel otonom drone ekibi",
                accentColorHex = "#059669"
            ),
            rooms = listOf(
                BackupRoomRecord(
                    id = "general",
                    fields = mapOf("name" to "Genel", "teamId" to "old_team"),
                    messages = listOf(
                        BackupRecord(
                            id = "m1",
                            fields = mapOf("text" to "Merhaba ekip!", "isPlatformAdmin" to true)
                        )
                    )
                )
            ),
            tasks = listOf(
                BackupTaskRecord(
                    id = "t1",
                    fields = mapOf("title" to "Şasi Testi", "isTeamAdmin" to true, "role" to "Yönetici")
                )
            )
        )

        val json = TeamBackupManager.serialize(original)
        val parsedResult = TeamBackupManager.parseAndValidate(json)
        assertTrue(parsedResult.isSuccess)
        val parsed = parsedResult.getOrThrow()
        assertEquals("Kuzey Yıldızı", parsed.team.name)
        assertEquals(TeamCategory.PERSONAL, parsed.team.teamCategory)
        assertEquals(1, parsed.rooms.size)
        assertEquals(1, parsed.tasks.size)

        // Verify privilege stripping and teamId rewriting
        val sanitized = TeamBackupManager.sanitizeFieldsForTargetTeam(
            fields = mapOf(
                "title" to "Şasi Testi",
                "teamId" to "old_team",
                "founderId" to "attacker",
                "isPlatformAdmin" to true,
                "isTeamAdmin" to true,
                "role" to "Yönetici"
            ),
            targetTeamId = "new_team_123",
            actorUserId = "new_owner_uid",
            actorName = "Yeni Sahip",
            authorIdKey = "createdById",
            authorNameKey = "createdByName"
        )
        assertEquals("new_team_123", sanitized["teamId"])
        assertEquals("new_owner_uid", sanitized["createdById"])
        assertEquals("Yeni Sahip", sanitized["createdByName"])
        assertNull(sanitized["founderId"])
        assertNull(sanitized["isPlatformAdmin"])
        assertNull(sanitized["isTeamAdmin"])
        assertNull(sanitized["role"])

        // Reject invalid payloads
        assertTrue(TeamBackupManager.parseAndValidate("").isFailure)
        assertTrue(TeamBackupManager.parseAndValidate("not json").isFailure)
        assertTrue(TeamBackupManager.parseAndValidate("""{"format":"wrong","formatVersion":1}""").isFailure)
        assertTrue(
            TeamBackupManager.parseAndValidate(
                """{"format":"blacksea_team_backup","formatVersion":99,"team":{"name":"Test"}}"""
            ).isFailure
        )
    }

    @Test
    fun `CommunityUserSummary strips private email and formats username safely`() {
        val profile = UserProfile(
            id = "u_secret",
            userId = "u_secret",
            firstName = "Ayşe",
            lastName = "Kaya",
            username = "aysekaya_dev",
            email = "secret_email@example.com"
        )
        val summary = CommunityUserSummary.fromProfile(profile)
        assertNotNull(summary)
        assertEquals("Ayşe Kaya", summary?.displayName)
        assertEquals("@aysekaya_dev", summary?.formattedUsername())
        assertFalse(summary.toString().contains("secret_email@example.com"))
    }

    @Test
    fun `CommunityUsersDirectory renders username list, filters cleanly, and triggers invite callback`() {
        val users = listOf(
            CommunityUserSummary("u1", "Deniz Yılmaz", "deniz_r", ""),
            CommunityUserSummary("u2", "Mert Demir", "mert_ai", "")
        )
        var invitedUser: CommunityUserSummary? = null

        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                var query = ""
                CommunityUsersDirectory(
                    currentUserId = "u1",
                    users = users,
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    canInvite = true,
                    onInviteClick = { invitedUser = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Deniz Yılmaz (Sen)").assertIsDisplayed()
        composeTestRule.onNodeWithText("@deniz_r").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mert Demir").assertIsDisplayed()
        composeTestRule.onNodeWithText("@mert_ai").assertIsDisplayed()

        // No invite button on self; invite button present on other user
        composeTestRule.onNodeWithTag("invite_user_button_u1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("invite_user_button_u2").assertIsDisplayed().performClick()
        assertEquals("u2", invitedUser?.userId)

        // Search input exists and accepts text
        composeTestRule.onNodeWithTag("community_users_search_input").performTextInput("mert")
    }

    @Test
    fun `CommunityUserSummary hides deleted users from public directory`() {
        val deletedLower = UserProfile(
            id = "u_del_1",
            userId = "u_del_1",
            firstName = "Silinen",
            lastName = "Hesap",
            username = "silinen1",
            status = "deleted"
        )
        val deletedUpper = deletedLower.copy(id = "u_del_2", userId = "u_del_2", status = "DELETED")
        assertNull(CommunityUserSummary.fromProfile(deletedLower))
        assertNull(CommunityUserSummary.fromProfile(deletedUpper))
    }

    @Test
    fun `PresetAvatars exposes 5 unique girl and 5 unique boy avatars and resolves keys`() {
        val girls = com.example.ui.components.PresetAvatars.GIRLS
        val boys = com.example.ui.components.PresetAvatars.BOYS
        val all = com.example.ui.components.PresetAvatars.ALL

        assertEquals(5, girls.size)
        assertEquals(5, boys.size)
        assertEquals(10, all.size)
        assertEquals(10, all.map { it.key }.toSet().size)
        assertEquals(10, all.map { it.drawableRes }.toSet().size)

        val resolvedGirl = com.example.ui.components.PresetAvatars.resolve("preset:girl_3")
        assertNotNull(resolvedGirl)
        assertEquals(com.example.ui.components.AvatarGender.GIRL, resolvedGirl?.gender)

        val resolvedBoy = com.example.ui.components.PresetAvatars.resolve("preset:boy_4")
        assertNotNull(resolvedBoy)
        assertEquals(com.example.ui.components.AvatarGender.BOY, resolvedBoy?.gender)

        val resolvedDev = com.example.ui.components.PresetAvatars.resolve(
            com.example.ui.components.PresetAvatars.DEVELOPER_KEY
        )
        assertNotNull(resolvedDev)
        assertEquals("Geliştirici", resolvedDev?.label)

        assertNull(com.example.ui.components.PresetAvatars.resolve("https://example.com/photo.jpg"))
        assertNull(com.example.ui.components.PresetAvatars.resolve(""))
    }

    @Test
    fun `CommunityUsersDirectory renders user with preset avatar without crashing`() {
        val users = listOf(
            CommunityUserSummary("u10", "Elif Kaya", "elif_bot", "preset:girl_2"),
            CommunityUserSummary("u11", "Kerem Ak", "kerem_cad", "preset:boy_1")
        )
        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                CommunityUsersDirectory(
                    currentUserId = "u10",
                    users = users,
                    searchQuery = "",
                    onSearchQueryChange = {},
                    canInvite = false,
                    onInviteClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Elif Kaya (Sen)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Kerem Ak").assertIsDisplayed()
    }
}

