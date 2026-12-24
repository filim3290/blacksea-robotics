package com.example.notifications

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.BuildConfig
import com.example.accounts.MultiAccountManager
import com.example.data.BlackseaRepository
import com.example.data.UserProfileLoadState
import com.example.model.PLATFORM_FOUNDER_EMAIL
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamMembership
import com.example.model.UserStatus
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.UpdateCheckResult
import com.example.util.logDebugWarn
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Always-on process-level multi-account notification & update listener coordinator.
 * Runs silently in-process for EVERY saved signed-in account simultaneously so inactive
 * accounts still deliver real-time alerts while another account is active in the UI.
 */
object RealtimeNotificationService {
    private const val TAG = "RealtimeNotifCoordinator"
    private const val GITHUB_POLL_INTERVAL_MS = 45_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mainJob: Job? = null
    private val networkObserverRegistered = AtomicBoolean(false)
    private val lastNetworkTokenSyncMs = java.util.concurrent.atomic.AtomicLong(0L)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _liveDiscoveredUpdates = MutableSharedFlow<AppReleaseInfo>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val liveDiscoveredUpdates: SharedFlow<AppReleaseInfo> = _liveDiscoveredUpdates.asSharedFlow()

    private data class ListenerConfigKey(
        val uid: String,
        val isPlatformAdmin: Boolean,
        val activeTeamsSig: String,
        val joinMs: Long
    )

    private data class ListenerConfig(
        val key: ListenerConfigKey,
        val membershipsByTeam: Map<String, TeamMembership>,
        val stopAccount: Boolean = false
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ListenerConfig) return false
            return key == other.key && stopAccount == other.stopAccount
        }

        override fun hashCode(): Int {
            var result = key.hashCode()
            result = 31 * result + stopAccount.hashCode()
            return result
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun isContinuousSyncEnabled(context: Context): Boolean = true

    fun registerNetworkObserver(context: Context) {
        val appCtx = context.applicationContext
        if (!networkObserverRegistered.compareAndSet(false, true)) return
        try {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                networkObserverRegistered.set(false)
                return
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (MultiAccountManager.getSignedInAccountsWithUsers(appCtx).isNotEmpty()) {
                        startIfEnabled(appCtx)
                        val nowMs = System.currentTimeMillis()
                        val prevMs = lastNetworkTokenSyncMs.get()
                        if (nowMs - prevMs >= 30_000L && lastNetworkTokenSyncMs.compareAndSet(prevMs, nowMs)) {
                            scope.launch {
                                try {
                                    MultiAccountManager.syncFcmTokenForAllAccounts(
                                        context = appCtx,
                                        appVersionName = BuildConfig.VERSION_NAME,
                                        appVersionCode = BuildConfig.VERSION_CODE
                                    )
                                } catch (e: Exception) {
                                    logDebugWarn(TAG, "Reconnect FCM token sync skipped", e)
                                }
                            }
                        }
                    }
                    BackgroundNotificationWorker.triggerImmediateSync(appCtx)
                }
            })
        } catch (e: Exception) {
            networkObserverRegistered.set(false)
            logDebugWarn(TAG, "Network observer registration skipped", e)
        }
    }

    fun startIfEnabled(context: Context) {
        val appCtx = context.applicationContext
        registerNetworkObserver(appCtx)
        if (MultiAccountManager.getSignedInAccountsWithUsers(appCtx).isEmpty()) return
        synchronized(this) {
            if (mainJob?.isActive == true) {
                _isRunning.value = true
                return
            }
            _isRunning.value = true
            mainJob = scope.launch {
                val updateManager = AppUpdateManager(appCtx)
                val perAccountJobs = mutableMapOf<String, Job>()
                var updateJob: Job? = null
                val githubUpdateJob = launch {
                    monitorGithubReleasesLoop(appCtx, updateManager)
                }
                try {
                    MultiAccountManager.savedAccounts
                        .collectLatest { accounts ->
                            val activeUids = accounts.mapTo(mutableSetOf()) { it.uid }

                            // Cancel listeners for removed accounts
                            val removed = perAccountJobs.keys.filter { it !in activeUids }
                            removed.forEach { uid ->
                                perAccountJobs.remove(uid)?.cancel()
                            }

                            if (activeUids.isEmpty()) {
                                updateJob?.cancel()
                                updateJob = null
                                _isRunning.value = false
                                return@collectLatest
                            }

                            // Ensure shared Firestore update observer uses the active/first signed-in account
                            if (updateJob?.isActive != true) {
                                val updateRepo = MultiAccountManager.getActiveRepository(appCtx)
                                updateJob = launch {
                                    var updateRetryMs = 5_000L
                                    while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                                        val done = observeRemoteAppUpdates(appCtx, updateRepo, updateManager)
                                        if (done) break
                                        delay(updateRetryMs)
                                        updateRetryMs = (updateRetryMs * 2L).coerceAtMost(30_000L)
                                    }
                                }
                            }

                            // Spawn a dedicated real-time notification listener for every saved account
                            accounts.forEach { acct ->
                                if (perAccountJobs[acct.uid]?.isActive != true) {
                                    val repo = MultiAccountManager.getRepositoryForUid(appCtx, acct.uid)
                                        ?: return@forEach
                                    val user = MultiAccountManager.getFirebaseUserForUid(appCtx, acct.uid)
                                        ?: return@forEach
                                    perAccountJobs[acct.uid] = launch {
                                        var retryDelayMs = 3_000L
                                        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                                            val completedNormally = listenForAccountNotifications(
                                                appCtx = appCtx,
                                                uid = acct.uid,
                                                userEmail = user.email.orEmpty(),
                                                repository = repo
                                            )
                                            if (completedNormally) break
                                            delay(retryDelayMs)
                                            retryDelayMs = (retryDelayMs * 2L).coerceAtMost(30_000L)
                                        }
                                    }
                                }
                            }
                        }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    logDebugWarn(TAG, "RealtimeNotificationService coordinator error", e)
                } finally {
                    perAccountJobs.values.forEach { it.cancel() }
                    perAccountJobs.clear()
                    updateJob?.cancel()
                    githubUpdateJob.cancel()
                    _isRunning.value = false
                }
            }
        }
    }

    private suspend fun listenForAccountNotifications(
        appCtx: Context,
        uid: String,
        userEmail: String,
        repository: BlackseaRepository
    ): Boolean {
        try {
            combine(
                repository.observeUserProfileState(uid),
                repository.observeMyMemberships(uid)
            ) { state, memberships ->
                when (state) {
                    is UserProfileLoadState.Loading -> null
                    is UserProfileLoadState.Missing -> {
                        val isFounderEmail = userEmail.trim()
                            .equals(PLATFORM_FOUNDER_EMAIL, ignoreCase = true)
                        if (!isFounderEmail) {
                            ListenerConfig(
                                key = ListenerConfigKey(uid, false, "", 0L),
                                membershipsByTeam = emptyMap(),
                                stopAccount = true
                            )
                        } else {
                            null
                        }
                    }
                    is UserProfileLoadState.Found -> {
                        val profile = state.profile
                        MultiAccountManager.updateAccountProfileMetadata(
                            context = appCtx,
                            uid = uid,
                            displayName = profile.getFullName(),
                            username = profile.username,
                            photoUrl = profile.photoUrl,
                            email = profile.email
                        )
                        val isPlatformAdmin = profile.isPlatformManagerAccount() ||
                            userEmail.trim().equals(PLATFORM_FOUNDER_EMAIL, ignoreCase = true)

                        val membershipsByTeam = memberships
                            .filter { it.teamId.isNotBlank() }
                            .associateBy { it.teamId }
                            .toMutableMap()

                        if (!isPlatformAdmin &&
                            !membershipsByTeam.containsKey(PLATFORM_MAIN_TEAM_ID) &&
                            (profile.isBlackseaAuthorizedTeacherAccount() ||
                                (profile.activeTeamId.isBlank() &&
                                 UserStatus.isActive(profile.status) &&
                                 profile.roles.any { it != "Takım Üyesi" && !it.equals("Yönetici", ignoreCase = true) }))
                        ) {
                            val isBsrTeacher = profile.isBlackseaAuthorizedTeacherAccount()
                            membershipsByTeam[PLATFORM_MAIN_TEAM_ID] = TeamMembership(
                                id = "${PLATFORM_MAIN_TEAM_ID}_$uid",
                                teamId = PLATFORM_MAIN_TEAM_ID,
                                userId = uid,
                                userName = profile.getFullName(),
                                userEmail = profile.email,
                                subTeam = if (isBsrTeacher) com.example.model.TeamType.MANAGEMENT.displayName else profile.team,
                                role = if (isBsrTeacher) "Yetkili Öğretmen" else profile.role,
                                roles = if (isBsrTeacher) listOf("Yetkili Öğretmen") else profile.roles,
                                status = UserStatus.ACTIVE.value,
                                isTeamAdmin = isBsrTeacher || profile.isManagerAccount()
                            )
                        }

                        val profileJoinMs = profile.createdAt?.toDate()?.time ?: 0L
                        if (profileJoinMs > 0L) {
                            TeamNotificationDispatcher.recordUserJoinTimestampIfMissing(
                                appCtx,
                                uid,
                                profileJoinMs
                            )
                        }
                        val effectiveJoinMs = if (profileJoinMs > 0L) {
                            profileJoinMs
                        } else {
                            TeamNotificationDispatcher.getUserJoinTimestampMs(appCtx, uid)
                        }

                        val activeSig = membershipsByTeam.values
                            .filter { it.isActive() }
                            .sortedBy { it.teamId }
                            .joinToString("|") { m ->
                                "${m.teamId}:${m.subTeam}:${m.isManagerInTeam()}:${m.role}:${m.roles.joinToString(",")}"
                            }

                        ListenerConfig(
                            key = ListenerConfigKey(
                                uid = uid,
                                isPlatformAdmin = isPlatformAdmin,
                                activeTeamsSig = activeSig,
                                joinMs = effectiveJoinMs
                            ),
                            membershipsByTeam = membershipsByTeam.toMap(),
                            stopAccount = false
                        )
                    }
                }
            }
                .distinctUntilChanged()
                .collectLatest { config ->
                    if (config == null || config.stopAccount) return@collectLatest

                    val key = config.key
                    if (!TeamNotificationDispatcher.hasSeededBaseline(appCtx, key.uid)) {
                        var initialSnapshot: List<com.example.model.TeamNotification>? = null
                        for (attempt in 0 until 2) {
                            initialSnapshot = repository.fetchNotificationsOnceForUser(
                                userId = key.uid,
                                membershipsByTeam = config.membershipsByTeam,
                                isPlatformAdmin = key.isPlatformAdmin,
                                userCreatedAtMs = key.joinMs
                            )
                            if (initialSnapshot != null) break
                            delay(600L)
                        }
                        if (initialSnapshot != null) {
                            TeamNotificationDispatcher.syncBaselineSilently(
                                context = appCtx,
                                userId = key.uid,
                                notifications = initialSnapshot
                            )
                        }
                    }

                    repository.observeNotificationsForUser(
                        userId = key.uid,
                        membershipsByTeam = config.membershipsByTeam,
                        isPlatformAdmin = key.isPlatformAdmin,
                        userCreatedAtMs = key.joinMs
                    ).collect { notifications ->
                        val allSaved = MultiAccountManager.savedAccounts.value
                        val activeUid = MultiAccountManager.activeUid.value
                        val accountLabel = if (allSaved.size > 1 && key.uid != activeUid) {
                            MultiAccountManager.getAccount(key.uid)?.shortLabel().orEmpty()
                        } else {
                            ""
                        }
                        TeamNotificationDispatcher.processNotifications(
                            context = appCtx,
                            userId = key.uid,
                            notifications = notifications,
                            userCreatedAtMs = key.joinMs,
                            accountLabel = accountLabel
                        )
                    }
                }
            return true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logDebugWarn(TAG, "RealtimeNotificationService stream error for $uid", e)
            return false
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun stop(context: Context) {
        synchronized(this) {
            mainJob?.cancel()
            mainJob = null
            _isRunning.value = false
        }
    }

    private suspend fun monitorGithubReleasesLoop(
        appCtx: Context,
        updateManager: AppUpdateManager
    ) {
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            try {
                when (val result = updateManager.checkLatestReleaseDetailed(forceRefresh = true)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val release = result.release
                        _liveDiscoveredUpdates.tryEmit(release)
                        TeamNotificationDispatcher.dispatchUpdateNotificationIfNeeded(
                            context = appCtx,
                            updateManager = updateManager,
                            release = release
                        )
                    }
                    else -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                logDebugWarn(TAG, "GitHub release monitor cycle error", e)
            }
            delay(GITHUB_POLL_INTERVAL_MS)
        }
    }

    private suspend fun observeRemoteAppUpdates(
        appCtx: Context,
        repository: BlackseaRepository,
        updateManager: AppUpdateManager
    ): Boolean {
        try {
            repository.db.collection("app_config").document("latest_update")
                .snapshots()
                .collect { doc ->
                    if (!doc.exists()) return@collect

                    val vCode = doc.getLong("versionCode")?.toInt() ?: 0
                    val vName = doc.getString("versionName") ?: return@collect
                    if (updateManager.isUpdateAlreadyInstalled(vCode, vName)) {
                        TeamNotificationDispatcher.clearPendingUpdateNotification(appCtx)
                        return@collect
                    }

                    val resolvedUrl = updateManager.normalizeDownloadUrl(doc.getString("apkDownloadUrl"), vName)
                    if (!resolvedUrl.startsWith("https://") || !resolvedUrl.endsWith(".apk", ignoreCase = true)) {
                        return@collect
                    }

                    val minSupportedCode = doc.getLong("minSupportedVersionCode")?.toInt() ?: 0
                    val minSupportedName = doc.getString("minSupportedVersionName").orEmpty()
                    val rawRelease = AppReleaseInfo(
                        tagName = doc.getString("tagName") ?: "v$vName",
                        versionName = vName,
                        versionCode = vCode,
                        title = doc.getString("title") ?: "Yeni Güncelleme Mevcut",
                        changelog = doc.getString("changelog") ?: "• Performans iyileştirmeleri ve hata düzeltmeleri",
                        publishedAt = doc.getString("publishedAt") ?: "Bugün",
                        apkDownloadUrl = resolvedUrl,
                        apkFileName = doc.getString("apkFileName") ?: "BlackseaRobotics-v$vName.apk",
                        apkSize = doc.getLong("apkSize") ?: (20 * 1024 * 1024L),
                        expectedSha256 = doc.getString("expectedSha256") ?: "",
                        expectedCertSha256 = doc.getString("expectedCertSha256") ?: "",
                        isForceUpdate = doc.getBoolean("isForceUpdate") ?: false
                    )
                    val effectiveForce = AppUpdateManager.isVersionForceUpdateRequired(
                        release = rawRelease,
                        currentCode = updateManager.getCurrentVersionCode(),
                        currentName = updateManager.getCurrentVersionName(),
                        minSupportedVersionName = minSupportedName,
                        minSupportedVersionCode = minSupportedCode
                    )
                    val release = rawRelease.copy(isForceUpdate = effectiveForce)
                    _liveDiscoveredUpdates.tryEmit(release)
                    TeamNotificationDispatcher.dispatchUpdateNotificationIfNeeded(
                        context = appCtx,
                        updateManager = updateManager,
                        release = release
                    )
                }
            return true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logDebugWarn(TAG, "Remote app update observation error", e)
            return false
        }
    }
}
