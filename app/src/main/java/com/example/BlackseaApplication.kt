package com.example

import android.app.Application
import com.example.accounts.MultiAccountManager
import com.example.notifications.BackgroundNotificationWorker
import com.example.notifications.PersistentNotificationService
import com.example.notifications.RealtimeNotificationService
import com.example.notifications.TeamNotificationDispatcher
import com.example.util.logDebugWarn

class BlackseaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            MultiAccountManager.ensureInitialized(this)
            TeamNotificationDispatcher.ensureNotificationChannels(this)
            TeamNotificationDispatcher.cleanupLegacyRealtimeSyncArtifacts(this)
            PersistentNotificationService.ensureServiceChannel(this)
            RealtimeNotificationService.registerNetworkObserver(this)
            if (MultiAccountManager.getSignedInAccountsWithUsers(this).isNotEmpty()) {
                RealtimeNotificationService.startIfEnabled(this)
                BackgroundNotificationWorker.schedulePeriodicSync(this)
                PersistentNotificationService.start(this)
            }
        } catch (e: Exception) {
            logDebugWarn("BlackseaApplication", "Startup notification initialization failed", e)
        }
    }
}
