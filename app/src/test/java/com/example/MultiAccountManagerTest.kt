package com.example

import com.example.accounts.MAX_SAVED_ACCOUNTS
import com.example.accounts.SavedAccount
import com.example.accounts.SavedAccountCodec
import com.example.notifications.TeamNotificationDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MultiAccountManagerTest {

    @Test
    fun savedAccountCodecRoundTripsAllFieldsSafely() {
        val original = listOf(
            SavedAccount(
                uid = "uid_1",
                email = "one@example.com",
                displayName = "Birinci Hesap",
                username = "hesap_bir",
                photoUrl = "avatar:girl_1",
                usesDefaultApp = true,
                addedAtMs = 1000L,
                lastUsedMs = 5000L
            ),
            SavedAccount(
                uid = "uid_2",
                email = "two@example.com",
                displayName = "İkinci Hesap",
                username = "hesap_iki",
                photoUrl = "avatar:boy_2",
                usesDefaultApp = false,
                addedAtMs = 2000L,
                lastUsedMs = 6000L
            )
        )

        val encoded = SavedAccountCodec.encode(original)
        val decoded = SavedAccountCodec.decode(encoded)

        assertEquals(original, decoded)
        assertTrue(SavedAccountCodec.decode("not-valid-json").isEmpty())
    }

    @Test
    fun upsertPreservesOriginAndRespectsMaxAccounts() {
        val initial = (1..MAX_SAVED_ACCOUNTS).map { idx ->
            SavedAccount(
                uid = "u$idx",
                email = "u$idx@example.com",
                displayName = "User $idx",
                usesDefaultApp = idx == 1,
                addedAtMs = idx * 100L,
                lastUsedMs = idx * 1000L
            )
        }

        // Updating existing account preserves addedAtMs & usesDefaultApp
        val updatedFirst = SavedAccountCodec.upsert(
            initial,
            SavedAccount(
                uid = "u1",
                email = "u1@example.com",
                displayName = "Updated User 1",
                username = "new_u1",
                usesDefaultApp = false,
                addedAtMs = 99999L,
                lastUsedMs = 99999L
            )
        )
        assertEquals(MAX_SAVED_ACCOUNTS, updatedFirst.size)
        assertEquals(100L, updatedFirst.first { it.uid == "u1" }.addedAtMs)
        assertTrue(updatedFirst.first { it.uid == "u1" }.usesDefaultApp)
        assertEquals("@new_u1", updatedFirst.first { it.uid == "u1" }.shortLabel())

        // Adding beyond limit keeps most recent MAX_SAVED_ACCOUNTS
        val capped = SavedAccountCodec.upsert(
            initial,
            SavedAccount(uid = "u6", email = "u6@example.com", displayName = "User 6")
        )
        assertEquals(MAX_SAVED_ACCOUNTS, capped.size)
        assertTrue(capped.any { it.uid == "u6" })
    }

    @Test
    fun selectFallbackActiveUidPicksPreferredOrMostRecent() {
        val accounts = listOf(
            SavedAccount(uid = "a", lastUsedMs = 100L),
            SavedAccount(uid = "b", lastUsedMs = 500L),
            SavedAccount(uid = "c", lastUsedMs = 300L)
        )
        assertEquals("c", SavedAccountCodec.selectFallbackActiveUid(accounts, preferredUid = "c"))
        assertEquals("b", SavedAccountCodec.selectFallbackActiveUid(accounts, preferredUid = "missing"))
        assertNull(SavedAccountCodec.selectFallbackActiveUid(emptyList(), preferredUid = "a"))
    }

    @Test
    fun shortLabelAndDisplayTitleUseExpectedPriority() {
        val withHandle = SavedAccount(
            uid = "1",
            email = "ali@example.com",
            displayName = "Ali Yılmaz",
            username = "@aliyilmaz"
        )
        assertEquals("@aliyilmaz", withHandle.shortLabel())
        assertEquals("Ali Yılmaz", withHandle.displayTitle())

        val emailOnly = SavedAccount(uid = "2", email = "testuser@gmail.com")
        assertEquals("testuser", emailOnly.shortLabel())
        assertEquals("testuser@gmail.com", emailOnly.displayTitle())
    }

    @Test
    fun activeChatSuppressionNeverSilencesInactiveAccountInSameRoom() {
        val ctx = RuntimeEnvironment.getApplication()
        TeamNotificationDispatcher.setAppForeground(ctx, userId = "account_2", inForeground = true)
        TeamNotificationDispatcher.setActiveChatRoom(
            context = ctx,
            userId = "account_2",
            roomId = "general",
            teamId = "team_alpha"
        )

        // Active account viewing the exact same room IS suppressed
        assertTrue(
            TeamNotificationDispatcher.isActivelyChattingInRoom(
                roomId = "general",
                teamId = "team_alpha",
                targetUid = "account_2"
            )
        )

        // Inactive account MUST NOT be suppressed even for the exact same room & team!
        assertFalse(
            TeamNotificationDispatcher.isActivelyChattingInRoom(
                roomId = "general",
                teamId = "team_alpha",
                targetUid = "account_1"
            )
        )

        // Clean up foreground state
        TeamNotificationDispatcher.setActiveChatRoom(ctx, userId = "", roomId = null)
        TeamNotificationDispatcher.setAppForeground(ctx, userId = null, inForeground = false)
    }

    @Test
    fun selectNextQuickSwitchAccountPrioritizesUnreadThenRoundRobins() {
        val a = SavedAccount(uid = "a", displayName = "Bir")
        val b = SavedAccount(uid = "b", displayName = "İki")
        val c = SavedAccount(uid = "c", displayName = "Üç")

        // Single account -> null (UI opens add-account switcher instead)
        assertNull(SavedAccountCodec.selectNextQuickSwitchAccount(listOf(a), activeUid = "a"))

        // No unread -> strict round-robin with wrap-around
        assertEquals("b", SavedAccountCodec.selectNextQuickSwitchAccount(listOf(a, b, c), activeUid = "a")?.uid)
        assertEquals("c", SavedAccountCodec.selectNextQuickSwitchAccount(listOf(a, b, c), activeUid = "b")?.uid)
        assertEquals("a", SavedAccountCodec.selectNextQuickSwitchAccount(listOf(a, b, c), activeUid = "c")?.uid)

        // Inactive account with unread takes priority over round-robin order
        assertEquals(
            "c",
            SavedAccountCodec.selectNextQuickSwitchAccount(
                accounts = listOf(a, b, c),
                activeUid = "a",
                unreadByUid = mapOf("a" to 5, "c" to 1)
            )?.uid
        )

        // Active account missing -> picks first non-matching account
        assertEquals("a", SavedAccountCodec.selectNextQuickSwitchAccount(listOf(a, b), activeUid = "missing")?.uid)
    }

    @Test
    fun persistentServiceChannelIsRemovedByCleanupSoNoOngoingNotificationShows() {
        val ctx = RuntimeEnvironment.getApplication()
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)!!
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "bsr_persistent_sync_v2",
                "Old Persistent Sync",
                android.app.NotificationManager.IMPORTANCE_MIN
            )
        )
        TeamNotificationDispatcher.ensureNotificationChannels(ctx)
        TeamNotificationDispatcher.cleanupLegacyRealtimeSyncArtifacts(ctx)
        assertNull(nm.getNotificationChannel("bsr_persistent_sync_v2"))
        assertNull(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_BACKGROUND_SERVICE))
    }
}
