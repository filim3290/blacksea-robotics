package com.example.notifications

import com.example.BuildConfig
import com.example.data.BlackseaRepository
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.util.logDebugWarn
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BlackseaFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        serviceScope.launch {
            try {
                val repo = BlackseaRepository(applicationContext)
                repo.registerFcmToken(
                    context = applicationContext,
                    explicitToken = token,
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE
                )
            } catch (e: Exception) {
                logDebugWarn("FCMService", "Failed syncing refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title?.takeIf { it.isNotBlank() }
            ?: "BlackSea Robotics"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.body?.takeIf { it.isNotBlank() }
            ?: title

        val notifId = data["notif_id"] ?: data["notifId"] ?: message.messageId.orEmpty()
        val type = data["notif_type"] ?: data["type"] ?: "info"
        val teamId = data["notif_team_id"] ?: data["teamId"] ?: PLATFORM_MAIN_TEAM_ID
        val teamName = data["teamName"].orEmpty()
        val roomId = data["notif_room_id"] ?: data["roomId"] ?: ""
        val openUpdate = (data["open_update_dialog"] ?: data["openUpdateDialog"])
            .equals("true", ignoreCase = true)

        TeamNotificationDispatcher.dispatchRemoteNotification(
            context = applicationContext,
            currentUserId = try { Firebase.auth.currentUser?.uid } catch (_: Exception) { null },
            notifId = notifId,
            type = type,
            title = title,
            body = body,
            teamId = teamId,
            teamName = teamName,
            roomId = roomId,
            openUpdateDialog = openUpdate
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
