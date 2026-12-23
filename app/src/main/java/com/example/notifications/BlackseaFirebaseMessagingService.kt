package com.example.notifications

import com.example.BuildConfig
import com.example.accounts.MultiAccountManager
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.util.logDebugWarn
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
                // Keep the refreshed FCM token registered under EVERY saved account on this device
                // so inactive accounts continue receiving push alerts.
                val accounts = MultiAccountManager.getSignedInAccountsWithUsers(applicationContext)
                for ((acct, _) in accounts) {
                    try {
                        val repo = MultiAccountManager.getRepositoryForUid(applicationContext, acct.uid)
                        repo?.registerFcmToken(
                            context = applicationContext,
                            explicitToken = token,
                            appVersionName = BuildConfig.VERSION_NAME,
                            appVersionCode = BuildConfig.VERSION_CODE
                        )
                    } catch (acctErr: Exception) {
                        logDebugWarn("FCMService", "Failed syncing refreshed FCM token for ${acct.uid}", acctErr)
                    }
                }
            } catch (e: Exception) {
                logDebugWarn("FCMService", "Failed syncing refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        MultiAccountManager.ensureInitialized(applicationContext)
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

        val savedAccounts = MultiAccountManager.savedAccounts.value
        val activeUid = MultiAccountManager.activeUid.value
        val targetUid = (data["target_uid"] ?: data["recipientUserId"])
            ?.takeIf { it.isNotBlank() && it !in setOf("all", "managers", "platform_admins") }
            ?: activeUid.orEmpty()

        val accountLabel = if (savedAccounts.size > 1 && targetUid.isNotBlank() && targetUid != activeUid) {
            MultiAccountManager.getAccount(targetUid)?.shortLabel().orEmpty()
        } else {
            ""
        }

        TeamNotificationDispatcher.dispatchRemoteNotification(
            context = applicationContext,
            currentUserId = targetUid.ifBlank { null },
            notifId = notifId,
            type = type,
            title = title,
            body = body,
            teamId = teamId,
            teamName = teamName,
            roomId = roomId,
            openUpdateDialog = openUpdate,
            accountLabel = accountLabel
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
