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
import kotlinx.coroutines.launch

class BlackseaFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        // Process-lifetime scope so Android tearing down the Service right after onNewToken()
        // returns does not cancel the Firestore token update mid-flight.
        private val tokenSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun resolveTargetUidsForDevice(
            singleTargetUid: String?,
            targetUidsCsv: String?,
            signedInUids: Set<String>,
            activeUid: String?,
            isUpdate: Boolean
        ): List<String> {
            if (isUpdate) {
                return listOf(activeUid.orEmpty())
            }
            val parsedCsv = targetUidsCsv
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() && it !in setOf("all", "managers", "platform_admins") }
                ?.distinct()
                .orEmpty()
            val single = singleTargetUid
                ?.trim()
                ?.takeIf { it.isNotBlank() && it !in setOf("all", "managers", "platform_admins") }

            val candidateUids = when {
                parsedCsv.isNotEmpty() -> parsedCsv
                single != null -> listOf(single)
                else -> emptyList()
            }
            if (candidateUids.isEmpty()) {
                return listOfNotNull(activeUid?.takeIf { it.isNotBlank() }).ifEmpty { listOf("") }
            }
            return if (signedInUids.isEmpty()) {
                candidateUids
            } else {
                candidateUids.filter { it in signedInUids }
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        tokenSyncScope.launch {
            try {
                MultiAccountManager.syncFcmTokenForAllAccounts(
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
        val roomId = data["notif_room_id"] ?: data["roomId"] ?: data["targetRoomId"] ?: ""
        val deepLink = data["deepLink"] ?: data["deep_link"] ?: ""
        val openUpdate = (data["open_update_dialog"] ?: data["openUpdateDialog"])
            .equals("true", ignoreCase = true) ||
            type.equals("update", ignoreCase = true)

        val savedAccounts = MultiAccountManager.savedAccounts.value
        val signedInUids = savedAccounts.mapTo(mutableSetOf()) { it.uid }
        val activeUid = MultiAccountManager.activeUid.value
        val resolvedTargets = resolveTargetUidsForDevice(
            singleTargetUid = data["target_uid"] ?: data["recipientUserId"],
            targetUidsCsv = data["target_uids"],
            signedInUids = signedInUids,
            activeUid = activeUid,
            isUpdate = openUpdate
        )

        for (targetUid in resolvedTargets) {
            val accountLabel = if (
                !openUpdate &&
                savedAccounts.size > 1 &&
                targetUid.isNotBlank() &&
                targetUid != activeUid
            ) {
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
                accountLabel = accountLabel,
                deepLink = deepLink
            )
        }
    }
}
