package com.example.notifications

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.accounts.MultiAccountManager
import com.example.util.logDebugWarn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Persistent foreground data-sync service that keeps real-time Firestore message
 * listeners and update checks alive across ALL saved accounts even when the app UI
 * is closed or backgrounded.
 *
 * Shows a minimal silent ongoing notification required by Android for foreground
 * services, and safely falls back to WorkManager if the OS blocks background starts.
 */
class PersistentNotificationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureServiceChannel(applicationContext)
        TeamNotificationDispatcher.ensureNotificationChannels(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val appCtx = applicationContext
        ensureServiceChannel(appCtx)
        val notification = buildOngoingNotification(appCtx)

        val promoted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    SERVICE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(SERVICE_NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            // Android 12+/14+ may reject startForeground if triggered from restricted background state.
            logDebugWarn(TAG, "Unable to promote PersistentNotificationService to foreground", e)
            BackgroundNotificationWorker.schedulePeriodicSync(appCtx)
            BackgroundNotificationWorker.triggerImmediateSync(appCtx)
            false
        }

        if (!promoted) {
            stopSelf()
            return START_NOT_STICKY
        }

        MultiAccountManager.ensureInitialized(appCtx)
        if (MultiAccountManager.getSignedInAccountsWithUsers(appCtx).isEmpty()) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        acquireBriefWakeLock(appCtx)
        RealtimeNotificationService.startIfEnabled(appCtx)
        BackgroundNotificationWorker.schedulePeriodicSync(appCtx)
        ensureHeartbeatLoop(appCtx)

        return START_STICKY
    }

    private fun ensureHeartbeatLoop(appCtx: Context) {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = serviceScope.launch {
            while (isActive) {
                try {
                    MultiAccountManager.ensureInitialized(appCtx)
                    val signedIn = MultiAccountManager.getSignedInAccountsWithUsers(appCtx)
                    if (signedIn.isEmpty()) {
                        stopSelfCleanly()
                        return@launch
                    }
                    if (!RealtimeNotificationService.isRunning.value) {
                        RealtimeNotificationService.startIfEnabled(appCtx)
                    }
                } catch (e: Exception) {
                    logDebugWarn(TAG, "Persistent sync heartbeat check failed", e)
                }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun acquireBriefWakeLock(appCtx: Context) {
        try {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock?.isHeld == true) return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:BsrSyncLock").apply {
                setReferenceCounted(false)
                acquire(INITIAL_WAKELOCK_MS)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }

    private fun stopSelfCleanly() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        releaseWakeLock()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the background listener alive when the user swipes the app away from Recents.
        val appCtx = applicationContext
        try {
            MultiAccountManager.ensureInitialized(appCtx)
            if (MultiAccountManager.getSignedInAccountsWithUsers(appCtx).isNotEmpty()) {
                BackgroundNotificationWorker.schedulePeriodicSync(appCtx)
                BackgroundNotificationWorker.triggerImmediateSync(appCtx)
                start(appCtx)
            }
        } catch (_: Exception) {
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "PersistentNotifService"
        const val CHANNEL_PERSISTENT_SYNC = "bsr_persistent_sync_v2"
        const val SERVICE_NOTIFICATION_ID = 1097
        private const val ACTION_START = "com.example.notifications.ACTION_START_PERSISTENT_SYNC"
        private const val ACTION_STOP = "com.example.notifications.ACTION_STOP_PERSISTENT_SYNC"
        private const val HEARTBEAT_INTERVAL_MS = 60_000L
        private const val INITIAL_WAKELOCK_MS = 10_000L

        fun ensureServiceChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val existing = nm.getNotificationChannel(CHANNEL_PERSISTENT_SYNC)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_PERSISTENT_SYNC,
                        "Arka Plan Bildirim Servisi",
                        NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        description = "Yeni mesajları ve güncellemeleri arka planda anında kontrol eder"
                        setShowBadge(false)
                        setSound(null, null)
                        enableLights(false)
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_SECRET
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        private fun buildOngoingNotification(context: Context): Notification {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                SERVICE_NOTIFICATION_ID,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val accountCount = try {
                MultiAccountManager.savedAccounts.value.size
            } catch (_: Exception) {
                1
            }
            val text = if (accountCount > 1) {
                "$accountCount hesap için mesajlar ve güncellemeler izleniyor"
            } else {
                "Mesajlar ve güncellemeler arka planda izleniyor"
            }

            return NotificationCompat.Builder(context, CHANNEL_PERSISTENT_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Blacksea Robotics aktif")
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setContentIntent(pendingIntent)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }

        /**
         * Starts the persistent foreground listener safely. If Android 12+/14+ denies
         * starting a foreground service from the current app state, falls back cleanly
         * to WorkManager expedited sync so notifications still arrive.
         */
        fun start(context: Context) {
            val appCtx = context.applicationContext
            MultiAccountManager.ensureInitialized(appCtx)
            if (MultiAccountManager.getSignedInAccountsWithUsers(appCtx).isEmpty()) {
                return
            }
            ensureServiceChannel(appCtx)
            RealtimeNotificationService.startIfEnabled(appCtx)
            val intent = Intent(appCtx, PersistentNotificationService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (e: Exception) {
                val blockedByOs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                if (!blockedByOs) {
                    logDebugWarn(TAG, "startForegroundService failed; falling back to WorkManager", e)
                }
                BackgroundNotificationWorker.schedulePeriodicSync(appCtx)
                BackgroundNotificationWorker.triggerImmediateSync(appCtx)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            try {
                val intent = Intent(appCtx, PersistentNotificationService::class.java)
                appCtx.stopService(intent)
            } catch (_: Exception) {
            }
            try {
                appCtx.getSystemService(NotificationManager::class.java)
                    ?.cancel(SERVICE_NOTIFICATION_ID)
            } catch (_: Exception) {
            }
        }
    }
}
