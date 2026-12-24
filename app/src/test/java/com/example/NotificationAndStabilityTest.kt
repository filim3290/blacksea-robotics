package com.example

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.example.data.shouldUserReceiveNotification
import com.example.model.SupportFaqData
import com.example.model.SupportTicketStatus
import com.example.model.TeamInfo
import com.example.model.TeamNotification
import com.example.model.filterChatDisplayRoles
import com.example.notifications.RealtimeNotificationService
import com.example.notifications.TeamNotificationDispatcher
import com.example.ui.screens.findActivity
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationAndStabilityTest {

    @Test
    fun `shouldUserReceiveNotification excludes sender across all notification types`() {
        val uid = "user_1"
        val types = listOf("message", "file", "idea", "broadcast", "announcement", "update", "new_member", "member_approved")

        types.forEach { type ->
            val notif = TeamNotification(
                id = "n_$type",
                recipientUserId = "all",
                type = type,
                targetRoomId = "general",
                senderId = uid
            )
            assertFalse(
                "Sender must not receive own $type notification",
                shouldUserReceiveNotification(notif, userId = uid, isManager = true, userTeam = "Yazılım Ekibi")
            )
        }
    }

    @Test
    fun `shouldUserReceiveNotification excludes newly approved user from new_member team alert`() {
        val newMemberId = "new_uid"
        val adminId = "admin_uid"
        val notif = TeamNotification(
            id = "n_join",
            recipientUserId = "all",
            type = "new_member",
            targetId = newMemberId,
            senderId = adminId
        )

        assertFalse(
            "Newly approved user should not receive new_member notification about themselves",
            shouldUserReceiveNotification(notif, userId = newMemberId, isManager = false, userTeam = "Mekanik Ekibi")
        )
        assertTrue(
            "Teammates should receive new_member notification",
            shouldUserReceiveNotification(notif, userId = "other_uid", isManager = false, userTeam = "Yazılım Ekibi")
        )
    }

    @Test
    fun `shouldUserReceiveNotification enforces room filtering by user team and manager role`() {
        val softwareMsg = TeamNotification(
            id = "m_sw",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "software",
            senderId = "sender_sw"
        )
        val mechanicFile = TeamNotification(
            id = "f_mech",
            recipientUserId = "all",
            type = "file",
            targetRoomId = "mechanic",
            senderId = "sender_mech"
        )
        val prMsg = TeamNotification(
            id = "m_pr",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "pr",
            senderId = "sender_pr"
        )
        val generalMsg = TeamNotification(
            id = "m_gen",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "general",
            senderId = "sender_gen"
        )

        // Software member sees general & software, not mechanic or pr
        assertTrue(shouldUserReceiveNotification(generalMsg, "u_sw", isManager = false, userTeam = "Yazılım Ekibi"))
        assertTrue(shouldUserReceiveNotification(softwareMsg, "u_sw", isManager = false, userTeam = "Yazılım Ekibi"))
        assertFalse(shouldUserReceiveNotification(mechanicFile, "u_sw", isManager = false, userTeam = "Yazılım Ekibi"))
        assertFalse(shouldUserReceiveNotification(prMsg, "u_sw", isManager = false, userTeam = "Yazılım Ekibi"))

        // Mechanic member sees general & mechanic, not software or pr
        assertTrue(shouldUserReceiveNotification(generalMsg, "u_mech", isManager = false, userTeam = "Mekanik Ekibi"))
        assertTrue(shouldUserReceiveNotification(mechanicFile, "u_mech", isManager = false, userTeam = "Mekanik Ekibi"))
        assertFalse(shouldUserReceiveNotification(softwareMsg, "u_mech", isManager = false, userTeam = "Mekanik Ekibi"))
        assertFalse(shouldUserReceiveNotification(prMsg, "u_mech", isManager = false, userTeam = "Mekanik Ekibi"))

        // PR member sees general & pr, not software or mechanic
        assertTrue(shouldUserReceiveNotification(generalMsg, "u_pr", isManager = false, userTeam = "PR & Medya"))
        assertTrue(shouldUserReceiveNotification(prMsg, "u_pr", isManager = false, userTeam = "PR & Medya"))
        assertFalse(shouldUserReceiveNotification(softwareMsg, "u_pr", isManager = false, userTeam = "PR & Medya"))
        assertFalse(shouldUserReceiveNotification(mechanicFile, "u_pr", isManager = false, userTeam = "PR & Medya"))

        // Manager sees all rooms (except own sent items)
        assertTrue(shouldUserReceiveNotification(softwareMsg, "u_mgr", isManager = true, userTeam = "Yazılım Ekibi"))
        assertTrue(shouldUserReceiveNotification(mechanicFile, "u_mgr", isManager = true, userTeam = "Yazılım Ekibi"))
        assertTrue(shouldUserReceiveNotification(prMsg, "u_mgr", isManager = true, userTeam = "Yazılım Ekibi"))
    }

    @Test
    fun `shouldUserReceiveNotification delivers ideas broadcasts updates globally and pending only to managers`() {
        val idea = TeamNotification(id = "i1", recipientUserId = "all", type = "idea", senderId = "other")
        val broadcast = TeamNotification(id = "b1", recipientUserId = "all", type = "broadcast", senderId = "mgr")
        val announcement = TeamNotification(id = "a1", recipientUserId = "all", type = "announcement", senderId = "mgr")
        val update = TeamNotification(id = "u1", recipientUserId = "all", type = "update", senderId = "mgr")
        val pending = TeamNotification(id = "p1", recipientUserId = "managers", type = "member_pending", senderId = "applicant")

        assertTrue(shouldUserReceiveNotification(idea, "u_pr", isManager = false, userTeam = "PR"))
        assertTrue(shouldUserReceiveNotification(broadcast, "u_pr", isManager = false, userTeam = "PR"))
        assertTrue(shouldUserReceiveNotification(announcement, "u_pr", isManager = false, userTeam = "PR"))
        assertTrue(shouldUserReceiveNotification(update, "u_pr", isManager = false, userTeam = "PR"))

        assertFalse(shouldUserReceiveNotification(pending, "u_pr", isManager = false, userTeam = "PR"))
        assertTrue(shouldUserReceiveNotification(pending, "u_mgr", isManager = true, userTeam = "Yazılım Ekibi"))
    }

    @Test
    fun `selectNotificationsToDispatch seeds baseline silently on first run without firing stale notifications`() {
        val now = 1_700_000_000_000L
        val historical = listOf(
            TeamNotification(
                id = "old_1",
                type = "message",
                senderId = "other",
                createdAt = Timestamp(Date(now - 600_000L))
            ),
            TeamNotification(
                id = "old_2",
                type = "idea",
                senderId = "other",
                createdAt = Timestamp(Date(now - 10_000L))
            )
        )

        val firstRun = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = historical,
            userId = "me",
            hasSeededBaseline = false,
            baselineTimestampMs = 0L,
            dispatchedIds = emptySet(),
            nowMs = now
        )

        assertTrue(firstRun.shouldSeedBaseline)
        assertTrue(firstRun.toDispatch.isEmpty())
        assertEquals(listOf("old_1", "old_2"), firstRun.seedIds)
        assertEquals(now - 10_000L, firstRun.newBaselineTimestampMs)
    }

    @Test
    fun `selectNotificationsToDispatch does not drop server notifications when device clock runs ahead`() {
        val serverNow = 1_700_000_000_000L
        val skewedDeviceNow = serverNow + 60 * 60_000L // device clock 1 hour ahead
        val initial = listOf(
            TeamNotification(
                id = "init_1",
                type = "idea",
                senderId = "other",
                createdAt = Timestamp(Date(serverNow))
            )
        )
        val firstRun = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = initial,
            userId = "me",
            hasSeededBaseline = false,
            baselineTimestampMs = 0L,
            dispatchedIds = emptySet(),
            nowMs = skewedDeviceNow
        )
        assertEquals(serverNow, firstRun.newBaselineTimestampMs)

        val genuineNew = TeamNotification(
            id = "new_idea_1",
            type = "idea",
            senderId = "other",
            createdAt = Timestamp(Date(serverNow + 15_000L))
        )
        val secondRun = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = initial + genuineNew,
            userId = "me",
            hasSeededBaseline = true,
            baselineTimestampMs = firstRun.newBaselineTimestampMs,
            dispatchedIds = firstRun.seedIds.toSet(),
            nowMs = skewedDeviceNow + 20_000L
        )
        assertEquals(listOf("new_idea_1"), secondRun.toDispatch.map { it.id })
    }

    @Test
    fun `selectNotificationsToDispatch dispatches only genuine new notifications in chronological order`() {
        val baseline = 1_700_000_000_000L
        val staleOutsideWindow = TeamNotification(
            id = "stale_old",
            type = "message",
            senderId = "other",
            createdAt = Timestamp(Date(baseline - 15 * 60_000L))
        )
        val alreadySeen = TeamNotification(
            id = "seen_id",
            type = "message",
            senderId = "other",
            createdAt = Timestamp(Date(baseline + 10_000L))
        )
        val alreadyRead = TeamNotification(
            id = "read_id",
            type = "idea",
            senderId = "other",
            readBy = listOf("me"),
            createdAt = Timestamp(Date(baseline + 20_000L))
        )
        val ownAction = TeamNotification(
            id = "own_id",
            type = "message",
            senderId = "me",
            createdAt = Timestamp(Date(baseline + 30_000L))
        )
        val newSecond = TeamNotification(
            id = "new_2",
            type = "broadcast",
            senderId = "mgr",
            createdAt = Timestamp(Date(baseline + 50_000L))
        )
        val newFirst = TeamNotification(
            id = "new_1",
            type = "message",
            senderId = "teammate",
            createdAt = Timestamp(Date(baseline + 40_000L))
        )

        val result = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = listOf(staleOutsideWindow, alreadySeen, alreadyRead, ownAction, newSecond, newFirst),
            userId = "me",
            hasSeededBaseline = true,
            baselineTimestampMs = baseline,
            dispatchedIds = setOf("seen_id"),
            nowMs = baseline + 60_000L
        )

        assertFalse(result.shouldSeedBaseline)
        assertEquals(listOf("new_1", "new_2"), result.toDispatch.map { it.id })
    }

    @Test
    fun `resolveChannelId maps notification types to dedicated OS channels`() {
        assertEquals(TeamNotificationDispatcher.CHANNEL_UPDATES, TeamNotificationDispatcher.resolveChannelId("update"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_UPDATES, TeamNotificationDispatcher.resolveChannelId("UPDATE"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_ANNOUNCEMENTS, TeamNotificationDispatcher.resolveChannelId("broadcast"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_ANNOUNCEMENTS, TeamNotificationDispatcher.resolveChannelId("announcement"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_MESSAGES_SILENT, TeamNotificationDispatcher.resolveChannelId("message"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_TEAM, TeamNotificationDispatcher.resolveChannelId("file"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_TEAM, TeamNotificationDispatcher.resolveChannelId("idea"))
        assertEquals(TeamNotificationDispatcher.CHANNEL_TEAM, TeamNotificationDispatcher.resolveChannelId("new_member"))
    }

    @Test
    fun `processNotifications seeds silently on first call and deduplicates across calls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testUid = "test_user_${System.nanoTime()}"

        val firstBatch = listOf(
            TeamNotification(id = "hist_1", type = "message", senderId = "other", title = "Eski Mesaj")
        )
        // First run seeds silently -> 0 notifications posted
        assertEquals(0, TeamNotificationDispatcher.processNotifications(context, testUid, firstBatch))

        // Repeating same batch -> still 0
        assertEquals(0, TeamNotificationDispatcher.processNotifications(context, testUid, firstBatch))
    }

    @Test
    fun `shouldUserReceiveNotification hides historical shared alerts before userCreatedAtMs while keeping personal alerts`() {
        val joinTimeMs = 1_700_000_000_000L
        val oldMessage = TeamNotification(
            id = "old_msg",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "general",
            senderId = "other",
            createdAt = Timestamp(Date(joinTimeMs - 120_000L))
        )
        val oldBroadcast = TeamNotification(
            id = "old_bcast",
            recipientUserId = "all",
            type = "broadcast",
            senderId = "mgr",
            createdAt = Timestamp(Date(joinTimeMs - 60_000L))
        )
        val newIdea = TeamNotification(
            id = "new_idea",
            recipientUserId = "all",
            type = "idea",
            senderId = "other",
            createdAt = Timestamp(Date(joinTimeMs + 10_000L))
        )
        val personalWelcome = TeamNotification(
            id = "personal_welcome",
            recipientUserId = "new_user",
            type = "member_approved",
            senderId = "mgr",
            createdAt = Timestamp(Date(joinTimeMs - 60_000L))
        )

        assertFalse(
            shouldUserReceiveNotification(
                notif = oldMessage,
                userId = "new_user",
                isManager = false,
                userTeam = "Yazılım Ekibi",
                userCreatedAtMs = joinTimeMs
            )
        )
        assertFalse(
            shouldUserReceiveNotification(
                notif = oldBroadcast,
                userId = "new_user",
                isManager = false,
                userTeam = "Yazılım Ekibi",
                userCreatedAtMs = joinTimeMs
            )
        )
        assertTrue(
            shouldUserReceiveNotification(
                notif = newIdea,
                userId = "new_user",
                isManager = false,
                userTeam = "Yazılım Ekibi",
                userCreatedAtMs = joinTimeMs
            )
        )
        assertTrue(
            shouldUserReceiveNotification(
                notif = personalWelcome,
                userId = "new_user",
                isManager = false,
                userTeam = "Yazılım Ekibi",
                userCreatedAtMs = joinTimeMs
            )
        )
    }

    @Test
    fun `selectNotificationsToDispatch excludes notifications created before userCreatedAtMs`() {
        val joinTimeMs = 1_700_000_500_000L
        val baseline = joinTimeMs - 30_000L
        val preJoin = TeamNotification(
            id = "pre_join",
            recipientUserId = "all",
            type = "message",
            senderId = "other",
            createdAt = Timestamp(Date(joinTimeMs - 20_000L))
        )
        val postJoin = TeamNotification(
            id = "post_join",
            recipientUserId = "all",
            type = "message",
            senderId = "other",
            createdAt = Timestamp(Date(joinTimeMs + 15_000L))
        )

        val result = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = listOf(preJoin, postJoin),
            userId = "new_user",
            hasSeededBaseline = true,
            baselineTimestampMs = baseline,
            dispatchedIds = emptySet(),
            nowMs = joinTimeMs + 20_000L,
            userCreatedAtMs = joinTimeMs
        )

        assertEquals(listOf("post_join"), result.toDispatch.map { it.id })
    }

    @Test
    fun `syncBaselineSilently marks backlog as seen and skips empty snapshot false seeding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testUid = "sync_user_${System.nanoTime()}"

        // Empty snapshot on first call should not mark baseline seeded
        assertEquals(0, TeamNotificationDispatcher.processNotifications(context, testUid, emptyList()))
        assertFalse(TeamNotificationDispatcher.hasSeededBaseline(context, testUid))

        val backlog = listOf(
            TeamNotification(
                id = "backlog_1",
                type = "idea",
                senderId = "other",
                createdAt = Timestamp(Date(System.currentTimeMillis() - 10_000L))
            )
        )
        TeamNotificationDispatcher.syncBaselineSilently(context, testUid, backlog)
        assertTrue(TeamNotificationDispatcher.hasSeededBaseline(context, testUid))

        // Calling processNotifications with same backlog must not fire notifications
        assertEquals(0, TeamNotificationDispatcher.processNotifications(context, testUid, backlog))
    }

    @Test
    fun `findActivity safely unwraps nested ContextWrappers and returns null for Application context`() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertNull(appContext.findActivity())

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrappedOnce = ContextWrapper(activity)
        val wrappedTwice = ContextWrapper(wrappedOnce)

        assertSame(activity, activity.findActivity())
        assertSame(activity, wrappedTwice.findActivity())
    }

    @Test
    fun `cleanupLegacyRealtimeSyncArtifacts clears legacy toggle pref and foreground sync channel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("bsr_notif_dispatch_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("realtime_sync_opt_in", true).commit()

        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "bsr_realtime_sync",
                "Legacy",
                android.app.NotificationManager.IMPORTANCE_MIN
            )
        )
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "bsr_chat_messages_silent",
                "Legacy Silent",
                android.app.NotificationManager.IMPORTANCE_LOW
            )
        )
        nm.createNotificationChannel(
            android.app.NotificationChannel(
                "bsr_chat_messages_v2",
                "Legacy v2",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        TeamNotificationDispatcher.ensureNotificationChannels(context)
        TeamNotificationDispatcher.cleanupLegacyRealtimeSyncArtifacts(context)

        assertFalse(prefs.contains("realtime_sync_opt_in"))
        assertNull(nm.getNotificationChannel("bsr_realtime_sync"))
        assertNull(nm.getNotificationChannel("bsr_chat_messages_silent"))
        assertNull(nm.getNotificationChannel("bsr_chat_messages_v2"))
        assertTrue(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_TEAM) != null)
        val messagesChannel = nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_MESSAGES)
        assertTrue(messagesChannel != null)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, messagesChannel!!.importance)
        assertTrue(messagesChannel.sound != null)
        assertTrue(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_ANNOUNCEMENTS) != null)
        assertTrue(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_UPDATES) != null)
    }

    @Test
    fun `filterChatDisplayRoles shows only Kaptan and Ogretmen and hides all other roles`() {
        assertEquals(
            emptyList<String>(),
            filterChatDisplayRoles(listOf("Yazılım Üyesi", "Elektronik Sorumlusu", "Yönetici", "Takım Kaptan Yardımcısı"))
        )
        assertEquals(
            listOf("Kaptan"),
            filterChatDisplayRoles(listOf("Takım Kaptanı", "Yazılım Üyesi", "Yönetici"))
        )
        assertEquals(
            listOf("Öğretmen"),
            filterChatDisplayRoles(listOf("Yetkili Öğretmen", "Danışman", "PR Sorumlusu"))
        )
        assertEquals(
            listOf("Öğretmen", "Kaptan"),
            filterChatDisplayRoles(listOf("Yetkili Öğretmen", "Takım Kaptanı", "Kaptan"))
        )
    }

    @Test
    fun `active chat room suppresses all OS notifications even beyond 10 messages`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()

        val uid = "active_user_${System.nanoTime()}"
        try {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            TeamNotificationDispatcher.syncBaselineSilently(context, uid, emptyList())
            TeamNotificationDispatcher.setAppForeground(context, uid, true)
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, "general")

            val msgs = (1..12).map { idx ->
                TeamNotification(
                    id = "active_msg_$idx",
                    recipientUserId = "all",
                    type = "message",
                    targetRoomId = "general",
                    senderId = "other_sender",
                    title = "Yeni Mesaj",
                    message = "Mesaj $idx",
                    createdAt = Timestamp(Date(System.currentTimeMillis() + idx * 100L))
                )
            }

            val posted = TeamNotificationDispatcher.processNotifications(context, uid, msgs)
            assertEquals(0, posted)
            assertEquals(0, shadowNm.size())
            assertEquals(0, TeamNotificationDispatcher.getPendingMessageCount(context, uid, "general"))
        } finally {
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, null)
            TeamNotificationDispatcher.setAppForeground(false)
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
        }
    }

    @Test
    fun `inactive chat dispatches quiet room-grouped notifications immediately and clears on entering room`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()

        val uid = "quiet_chat_user_${System.nanoTime()}"
        try {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            TeamNotificationDispatcher.syncBaselineSilently(context, uid, emptyList())
            TeamNotificationDispatcher.setAppForeground(false)
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, null)

            // 1st message in inactive room posts immediately as a quiet notification on CHANNEL_MESSAGES
            val first = TeamNotification(
                id = "sw_msg_1",
                recipientUserId = "all",
                type = "message",
                targetRoomId = "software",
                senderId = "other_sender",
                title = "Yazılım Odası",
                message = "İlk mesaj",
                createdAt = Timestamp(Date(System.currentTimeMillis() + 100L))
            )
            assertEquals(1, TeamNotificationDispatcher.processNotifications(context, uid, listOf(first)))
            assertEquals(1, shadowNm.size())
            assertEquals(1, TeamNotificationDispatcher.getPendingMessageCount(context, uid, "software"))

            val postedMsgNotif = shadowNm.allNotifications.first()
            assertEquals(TeamNotificationDispatcher.CHANNEL_MESSAGES, postedMsgNotif.channelId)

            // 2nd message updates the grouped room summary count and does not duplicate notification IDs
            val second = TeamNotification(
                id = "sw_msg_2",
                recipientUserId = "all",
                type = "message",
                targetRoomId = "software",
                senderId = "other_sender",
                title = "Yazılım Odası",
                message = "İkinci mesaj",
                createdAt = Timestamp(Date(System.currentTimeMillis() + 200L))
            )
            assertEquals(1, TeamNotificationDispatcher.processNotifications(context, uid, listOf(first, second)))
            assertEquals(2, TeamNotificationDispatcher.getPendingMessageCount(context, uid, "software"))

            // Opening the room clears pending count and summary notification
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, "software")
            assertEquals(0, TeamNotificationDispatcher.getPendingMessageCount(context, uid, "software"))

            // Non-message notifications (e.g. idea) dispatch immediately on CHANNEL_TEAM
            val idea = TeamNotification(
                id = "instant_idea_1",
                recipientUserId = "all",
                type = "idea",
                senderId = "other_sender",
                title = "Yeni Fikir",
                message = "Otonom hedefleme",
                createdAt = Timestamp(Date(System.currentTimeMillis() + 3000L))
            )
            assertEquals(1, TeamNotificationDispatcher.processNotifications(context, uid, listOf(idea)))
            assertTrue(shadowNm.allNotifications.any { it.channelId == TeamNotificationDispatcher.CHANNEL_TEAM })
        } finally {
            TeamNotificationDispatcher.setAppForeground(false)
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, null)
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
        }
    }

    @Test
    fun `notifications arriving while POST_NOTIFICATIONS is denied are retained and dispatch after grant`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        val shadowApp = Shadows.shadowOf(app)
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()

        val uid = "perm_retry_user_${System.nanoTime()}"
        try {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            TeamNotificationDispatcher.syncBaselineSilently(context, uid, emptyList())
            TeamNotificationDispatcher.setAppForeground(false)
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, null)

            val pendingIdea = TeamNotification(
                id = "perm_idea_1",
                recipientUserId = "all",
                type = "idea",
                senderId = "other_sender",
                title = "Yeni Fikir",
                message = "İzin verildikten sonra gösterilmeli",
                createdAt = Timestamp(Date(System.currentTimeMillis() + 1000L))
            )

            // Denied permission -> 0 OS notifications posted, NOT dropped
            assertEquals(0, TeamNotificationDispatcher.processNotifications(context, uid, listOf(pendingIdea)))
            assertEquals(0, shadowNm.size())

            // Grant permission -> same notification dispatches cleanly
            shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            assertEquals(1, TeamNotificationDispatcher.processNotifications(context, uid, listOf(pendingIdea)))
            assertEquals(1, shadowNm.size())
        } finally {
            shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            TeamNotificationDispatcher.setAppForeground(false)
            TeamNotificationDispatcher.setActiveChatRoom(context, uid, null)
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
        }
    }

    @Test
    fun `empty baseline seeding uses 0L so ahead device clock never drops first real messages`() {
        val serverNow = 1_700_000_000_000L
        val skewedDeviceNow = serverNow + 24 * 60 * 60_000L // device clock 24 hours ahead!
        val emptyFirstRun = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = emptyList(),
            userId = "me",
            hasSeededBaseline = false,
            baselineTimestampMs = 0L,
            dispatchedIds = emptySet(),
            nowMs = skewedDeviceNow
        )

        assertTrue(emptyFirstRun.shouldSeedBaseline)
        assertEquals(0L, emptyFirstRun.newBaselineTimestampMs)

        val incomingMsg = TeamNotification(
            id = "first_real_msg",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "general",
            senderId = "teammate_1",
            createdAt = Timestamp(Date(serverNow))
        )
        val secondRun = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = listOf(incomingMsg),
            userId = "me",
            hasSeededBaseline = true,
            baselineTimestampMs = emptyFirstRun.newBaselineTimestampMs,
            dispatchedIds = emptySet(),
            nowMs = skewedDeviceNow + 5_000L
        )
        assertEquals(listOf("first_real_msg"), secondRun.toDispatch.map { it.id })
        assertEquals(serverNow, secondRun.newBaselineTimestampMs)
    }

    @Test
    fun `background listener runs silently without persistent foreground channel and continuous sync defaults enabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TeamNotificationDispatcher.ensureNotificationChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java)!!
        assertNull(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_BACKGROUND_SERVICE))
        assertTrue(nm.getNotificationChannel(TeamNotificationDispatcher.CHANNEL_MESSAGES) != null)
        assertTrue(RealtimeNotificationService.isContinuousSyncEnabled(context))
    }

    @Test
    fun `TeamInfo preserves custom uploaded logoUrl cleanly`() {
        val defaultTeam = TeamInfo(id = "t1", name = "Fatsa Robotik")
        assertEquals("", defaultTeam.logoUrl)

        val customLogoTeam = defaultTeam.copy(logoUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==")
        assertEquals("data:image/jpeg;base64,/9j/4AAQSkZJRg==", customLogoTeam.logoUrl)
    }

    @Test
    fun `shouldUserReceiveNotification routes support tickets to managers and support replies to requester`() {
        val ticketNotif = TeamNotification(
            id = "sup_t1",
            recipientUserId = "managers",
            type = "support_ticket",
            senderId = "member_1",
            title = "Yeni Destek Talebi"
        )
        assertTrue(shouldUserReceiveNotification(ticketNotif, "mgr_1", isManager = true, userTeam = "Genel Yönetim"))
        assertFalse(shouldUserReceiveNotification(ticketNotif, "member_2", isManager = false, userTeam = "Yazılım Ekibi"))
        assertFalse(shouldUserReceiveNotification(ticketNotif, "member_1", isManager = true, userTeam = "Yazılım Ekibi"))

        val replyNotif = TeamNotification(
            id = "sup_r1",
            recipientUserId = "member_1",
            type = "support_reply",
            senderId = "mgr_1",
            title = "Destek Talebiniz Güncellendi"
        )
        assertTrue(shouldUserReceiveNotification(replyNotif, "member_1", isManager = false, userTeam = "Yazılım Ekibi"))
        assertFalse(shouldUserReceiveNotification(replyNotif, "member_2", isManager = false, userTeam = "Yazılım Ekibi"))

        val mechMsg = TeamNotification(
            id = "msg_mech_1",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "mechanic",
            senderId = "mech_sender"
        )
        assertTrue(shouldUserReceiveNotification(mechMsg, "mgmt_u", isManager = false, userTeam = "Genel Yönetim"))
    }

    @Test
    fun `support models and curated FAQs provide valid categories and statuses`() {
        assertTrue(SupportFaqData.ITEMS.isNotEmpty())
        assertTrue(SupportFaqData.ITEMS.all { it.question.isNotBlank() && it.answer.isNotBlank() && it.category in SupportFaqData.CATEGORIES })
        assertEquals("Açık", SupportTicketStatus.displayName(SupportTicketStatus.OPEN))
        assertEquals("İnceleniyor", SupportTicketStatus.displayName(SupportTicketStatus.IN_PROGRESS))
        assertEquals("Çözüldü", SupportTicketStatus.displayName(SupportTicketStatus.RESOLVED))
        assertEquals(SupportTicketStatus.OPEN, SupportTicketStatus.normalize("unknown"))
    }

    @Test
    fun `unread actionable manager approvals bypass join and baseline cutoffs without duplicating`() {
        val now = 1_700_000_000_000L
        val joinOrBaselineTs = now - 60_000L
        val earlierPending = TeamNotification(
            id = "pending_req_1",
            teamId = "team_alpha",
            recipientUserId = "managers",
            type = "member_pending",
            senderId = "applicant_1",
            title = "Yeni Katılma İsteği",
            message = "Katılmak istiyor",
            createdAt = Timestamp(Date(joinOrBaselineTs - 3_600_000L))
        )
        val earlierAppeal = TeamNotification(
            id = "appeal_req_1",
            teamId = "team_alpha",
            recipientUserId = "managers",
            type = "member_appeal",
            senderId = "suspended_1",
            title = "Askıya Alma İtirazı",
            message = "İtiraz gönderdi",
            createdAt = Timestamp(Date(joinOrBaselineTs - 120_000L))
        )
        val regularChatBeforeJoin = TeamNotification(
            id = "old_chat_1",
            teamId = "team_alpha",
            recipientUserId = "all",
            type = "message",
            targetRoomId = "general",
            senderId = "other_member",
            createdAt = Timestamp(Date(joinOrBaselineTs - 120_000L))
        )

        val firstSelection = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = listOf(earlierPending, earlierAppeal, regularChatBeforeJoin),
            userId = "new_manager",
            hasSeededBaseline = true,
            baselineTimestampMs = joinOrBaselineTs,
            dispatchedIds = emptySet(),
            userCreatedAtMs = joinOrBaselineTs,
            nowMs = now
        )
        assertEquals(listOf("pending_req_1", "appeal_req_1"), firstSelection.toDispatch.map { it.id })

        assertTrue(
            shouldUserReceiveNotification(
                notif = earlierPending,
                userId = "new_manager",
                membershipsByTeam = mapOf(
                    "team_alpha" to com.example.model.TeamMembership(
                        teamId = "team_alpha",
                        userId = "new_manager",
                        role = "Takım Kaptanı",
                        roles = listOf("Takım Kaptanı"),
                        status = com.example.model.UserStatus.ACTIVE.value,
                        isTeamAdmin = true
                    )
                ),
                isPlatformAdmin = false,
                userCreatedAtMs = joinOrBaselineTs
            )
        )

        val secondSelection = TeamNotificationDispatcher.selectNotificationsToDispatch(
            notifications = listOf(earlierPending, earlierAppeal),
            userId = "new_manager",
            hasSeededBaseline = true,
            baselineTimestampMs = joinOrBaselineTs,
            dispatchedIds = setOf("pending_req_1", "appeal_req_1"),
            userCreatedAtMs = joinOrBaselineTs,
            nowMs = now + 5_000L
        )
        assertTrue("Already dispatched approvals must never repeat", secondSelection.toDispatch.isEmpty())
    }

    @Test
    fun `update notifications reach users without teams or post-join cutoffs and dedup with AppUpdateManager`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()
        context.getSharedPreferences("bsr_update_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val uid = "teamless_new_user_${System.nanoTime()}"
        val now = 1_700_000_000_000L
        val joinMs = now + 60_000L
        val updateNotif = TeamNotification(
            id = "upd_doc_1",
            teamId = "platform",
            teamName = "BlackSea Robotics Platform",
            recipientUserId = "all",
            type = "update",
            targetId = "update_v9.8.7",
            senderId = "admin_1",
            title = "Yeni Güncelleme Mevcut",
            message = "Blacksea Robotics için yeni bir sürüm (v9.8.7) yayınlandı.",
            createdAt = Timestamp(Date(now))
        )

        assertTrue(
            "Teamless new user must receive platform update notifications even if created before join",
            shouldUserReceiveNotification(
                notif = updateNotif,
                userId = uid,
                membershipsByTeam = emptyMap(),
                isPlatformAdmin = false,
                userCreatedAtMs = joinMs
            )
        )

        try {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            TeamNotificationDispatcher.syncBaselineSilently(context, uid, emptyList())

            val posted = TeamNotificationDispatcher.processNotifications(
                context = context,
                userId = uid,
                notifications = listOf(updateNotif),
                userCreatedAtMs = joinMs
            )
            assertEquals(1, posted)
            assertEquals(1, shadowNm.size())
            assertEquals(TeamNotificationDispatcher.CHANNEL_UPDATES, shadowNm.allNotifications.first().channelId)

            val mgr = com.example.update.AppUpdateManager(context)
            assertTrue(
                "AppUpdateManager must know v9.8.7 was already notified via Firestore notification",
                mgr.hasNotifiedForRelease(0, "v9.8.7")
            )
        } finally {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            context.getSharedPreferences("bsr_update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun `resolveTargetUidsForDevice routes shared-device FCM pushes to signed-in accounts and updates once`() {
        val signedIn = setOf("uid_1", "uid_2")

        // Shared multi-account message keeps both signed-in accounts and drops unknown UIDs
        assertEquals(
            listOf("uid_1", "uid_2"),
            com.example.notifications.BlackseaFirebaseMessagingService.resolveTargetUidsForDevice(
                singleTargetUid = "",
                targetUidsCsv = "uid_1,uid_2,uid_other",
                signedInUids = signedIn,
                activeUid = "uid_2",
                isUpdate = false
            )
        )

        // Single target routes exclusively to that signed-in account
        assertEquals(
            listOf("uid_1"),
            com.example.notifications.BlackseaFirebaseMessagingService.resolveTargetUidsForDevice(
                singleTargetUid = "uid_1",
                targetUidsCsv = "",
                signedInUids = signedIn,
                activeUid = "uid_2",
                isUpdate = false
            )
        )

        // Broadcast update push always dispatches ONCE (active account slot, no duplicate per account)
        assertEquals(
            listOf("uid_2"),
            com.example.notifications.BlackseaFirebaseMessagingService.resolveTargetUidsForDevice(
                singleTargetUid = "",
                targetUidsCsv = "uid_1,uid_2",
                signedInUids = signedIn,
                activeUid = "uid_2",
                isUpdate = true
            )
        )
    }

    @Test
    fun `dispatchRemoteNotification deduplicates update pushes with AppUpdateManager and skips duplicate notifId`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()
        context.getSharedPreferences("bsr_update_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val uid = "fcm_remote_user_${System.nanoTime()}"
        try {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            assertTrue(
                TeamNotificationDispatcher.dispatchRemoteNotification(
                    context = context,
                    currentUserId = uid,
                    notifId = "app_update_20_1.2.0",
                    type = "update",
                    title = "Yeni Güncelleme Mevcut",
                    body = "v1.2.0 yayında",
                    teamId = "platform",
                    openUpdateDialog = true
                )
            )
            assertEquals(1, shadowNm.size())
            // Repeating the exact same notifId is suppressed
            assertFalse(
                TeamNotificationDispatcher.dispatchRemoteNotification(
                    context = context,
                    currentUserId = uid,
                    notifId = "app_update_20_1.2.0",
                    type = "update",
                    title = "Yeni Güncelleme Mevcut",
                    body = "v1.2.0 yayında",
                    teamId = "platform",
                    openUpdateDialog = true
                )
            )
            assertTrue(com.example.update.AppUpdateManager(context).hasNotifiedForRelease(0, "v1.2.0"))
        } finally {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            context.getSharedPreferences("bsr_update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun `notificationSettings Firestore round trip preserves system toggle and mandatory alerts stay enabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "prefs_user_${System.nanoTime()}"
        val original = com.example.notifications.NotificationCategorySettings(
            chatEnabled = false,
            tasksEnabled = true,
            calendarEnabled = false,
            inventoryEnabled = true,
            announcementsEnabled = false,
            systemEnabled = false,
            updatesEnabled = true
        )
        val firestoreMap = original.toFirestoreMap()
        val restored = com.example.notifications.NotificationCategorySettings.fromFirestoreMap(firestoreMap)
        assertEquals(original, restored)
        assertFalse(com.example.notifications.NotificationPreferences.isTypeEnabled(restored, "system"))
        assertFalse(com.example.notifications.NotificationPreferences.isTypeEnabled(restored, "announcement"))
        assertTrue(com.example.notifications.NotificationPreferences.isTypeEnabled(restored, "task_assigned"))
        assertTrue(com.example.notifications.NotificationPreferences.isTypeEnabled(restored, "update"))

        com.example.notifications.NotificationPreferences.saveSettings(context, uid, original)
        // Mandatory workflow alert bypasses disabled announcement/team toggle
        assertTrue(com.example.notifications.NotificationPreferences.isCategoryEnabledForType(context, uid, "member_pending"))
        assertTrue(com.example.notifications.NotificationPreferences.isCategoryEnabledForType(context, uid, "team_application_approved"))
        assertFalse(com.example.notifications.NotificationPreferences.isCategoryEnabledForType(context, uid, "system"))
    }

    @Test
    fun `dispatchRemoteNotification respects disabled category preferences and attaches deepLink extra`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifManager = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(notifManager)
        notifManager.cancelAll()

        val uid = "prefs_fcm_${System.nanoTime()}"
        try {
            com.example.notifications.NotificationPreferences.saveSettings(
                context,
                uid,
                com.example.notifications.NotificationCategorySettings(systemEnabled = false)
            )
            // Disabled system category should be suppressed on device too
            assertFalse(
                TeamNotificationDispatcher.dispatchRemoteNotification(
                    context = context,
                    currentUserId = uid,
                    notifId = "sys_disabled_1",
                    type = "system",
                    title = "Bakım Duyurusu",
                    body = "Test",
                    teamId = "platform",
                    deepLink = "system"
                )
            )
            assertEquals(0, shadowNm.size())

            // Enabled task category dispatches and forwards deep_link extra on tap intent
            assertTrue(
                TeamNotificationDispatcher.dispatchRemoteNotification(
                    context = context,
                    currentUserId = uid,
                    notifId = "task_dl_1",
                    type = "task_assigned",
                    title = "Yeni Görev",
                    body = "Sensör kalibrasyonu",
                    teamId = "team_alpha",
                    deepLink = "tasks:t123"
                )
            )
            assertEquals(1, shadowNm.size())
            val posted = shadowNm.allNotifications.first()
            val pendingIntentShadow = Shadows.shadowOf(posted.contentIntent)
            assertEquals(
                "tasks:t123",
                pendingIntentShadow.savedIntent.getStringExtra(TeamNotificationDispatcher.EXTRA_DEEP_LINK)
            )
        } finally {
            TeamNotificationDispatcher.clearUserSyncState(context, uid)
            notifManager.cancelAll()
        }
    }

    @Test
    fun `ManagedPushResult parses success, dedupe, and Turkish error responses accurately`() {
        val ok = com.example.data.ManagedPushResult.fromJson(
            200,
            """{"ok":true,"sentCount":4,"failedCount":1,"prunedCount":2,"deduplicated":false,"notificationId":"n1"}"""
        )
        assertTrue(ok.ok)
        assertEquals(4, ok.sentCount)
        assertEquals(1, ok.failedCount)
        assertEquals(2, ok.prunedCount)
        assertFalse(ok.deduplicated)
        assertEquals("n1", ok.notificationId)

        val forbidden = com.example.data.ManagedPushResult.fromJson(403, "{}")
        assertFalse(forbidden.ok)
        assertTrue(forbidden.errorMessage.contains("yetkiniz"))

        val rateLimited = com.example.data.ManagedPushResult.fromJson(429, "{}")
        assertFalse(rateLimited.ok)
        assertTrue(rateLimited.errorMessage.contains("dakika"))

        val missingFn = com.example.data.ManagedPushResult.fromJson(404, "")
        assertFalse(missingFn.ok)
        assertTrue(missingFn.errorMessage.contains("Cloud Functions"))

        val serverOnlyNotif = TeamNotification(id = "n_srv", message = "", body = "Sunucu mesajı")
        assertEquals("Sunucu mesajı", serverOnlyNotif.effectiveBody())
    }

    @Test
    fun `FcmPushClient accepts only HTTPS worker URLs and strips trailing slashes`() {
        assertEquals(
            "https://blacksea-fcm-worker.example.workers.dev",
            com.example.notifications.FcmPushClient.normalizeWorkerBaseUrl(
                "  https://blacksea-fcm-worker.example.workers.dev/  "
            )
        )
        assertEquals(
            "",
            com.example.notifications.FcmPushClient.normalizeWorkerBaseUrl(
                "http://insecure.workers.dev"
            )
        )
        assertEquals(
            "https://blacksea-fcm-worker.example.workers.dev/send-managed-notification",
            com.example.notifications.FcmPushClient.resolveManagedEndpointUrl(
                "https://blacksea-fcm-worker.example.workers.dev/"
            )
        )
        assertEquals(
            com.example.notifications.FcmPushClient.CLOUD_FUNCTIONS_MANAGED_URL,
            com.example.notifications.FcmPushClient.resolveManagedEndpointUrl("")
        )
        assertTrue(
            com.example.notifications.FcmPushClient.DEFAULT_WORKER_URL.startsWith("https://")
        )
        assertTrue(
            com.example.notifications.FcmPushClient.getWorkerBaseUrl().startsWith("https://")
        )
        assertTrue(
            com.example.notifications.FcmPushClient.getManagedEndpointUrl().endsWith("/send-managed-notification")
        )
    }
}
