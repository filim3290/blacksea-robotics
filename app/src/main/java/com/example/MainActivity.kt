package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.BlackseaRepository
import com.example.data.RecentLoginRequiredException
import com.example.data.UserProfileLoadState
import com.example.model.UserStatus
import com.example.notifications.BackgroundNotificationWorker
import com.example.notifications.RealtimeNotificationService
import com.example.notifications.TeamNotificationDispatcher
import com.example.ui.MainScreen
import com.example.ui.screens.AccountSwitchOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlackseaSplashScreen
import com.example.ui.screens.findActivity
import com.example.ui.theme.BlackseaRoboticsTheme
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.blackseaColors
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.UpdateCheckResult
import com.example.util.logDebug
import com.example.util.logDebugWarn
import com.example.util.sanitizeUserErrorMessage
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class NotificationNavEvent(
    val type: String = "",
    val roomId: String = "",
    val teamId: String = "",
    val targetUid: String = "",
    val deepLink: String = "",
    val openUpdateDialog: Boolean = false,
    val nonce: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    private val pendingNavEvent = mutableStateOf<NotificationNavEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        TeamNotificationDispatcher.ensureNotificationChannels(this)
        handleNotificationIntent(intent)

        val repository = BlackseaRepository(this)

        setContent {
            BlackseaRoboticsTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppContent(
                        repository = repository,
                        notificationNavEvent = pendingNavEvent.value,
                        onConsumeNotificationNav = { pendingNavEvent.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val notifType = intent.getStringExtra(TeamNotificationDispatcher.EXTRA_NOTIF_TYPE)
            ?: intent.getStringExtra("notif_type")
            ?: intent.getStringExtra("type")
            ?: ""
        val roomId = intent.getStringExtra(TeamNotificationDispatcher.EXTRA_NOTIF_ROOM_ID)
            ?: intent.getStringExtra("notif_room_id")
            ?: intent.getStringExtra("roomId")
            ?: intent.getStringExtra("targetRoomId")
            ?: ""
        val teamId = intent.getStringExtra(TeamNotificationDispatcher.EXTRA_NOTIF_TEAM_ID)
            ?: intent.getStringExtra("notif_team_id")
            ?: intent.getStringExtra("teamId")
            ?: ""
        val targetUidRaw = intent.getStringExtra(TeamNotificationDispatcher.EXTRA_TARGET_UID)
            ?: intent.getStringExtra("target_uid")
            ?: intent.getStringExtra("recipientUserId")
            ?: intent.getStringExtra("target_uids")?.split(",")?.firstOrNull()?.trim()
            ?: ""
        val targetUid = targetUidRaw.takeIf { it !in setOf("all", "managers", "platform_admins") }.orEmpty()
        val deepLink = intent.getStringExtra(TeamNotificationDispatcher.EXTRA_DEEP_LINK)
            ?: intent.getStringExtra("deepLink")
            ?: intent.getStringExtra("deep_link")
            ?: ""
        val openUpdate = intent.getBooleanExtra(TeamNotificationDispatcher.EXTRA_OPEN_UPDATE_DIALOG, false) ||
            intent.getStringExtra(TeamNotificationDispatcher.EXTRA_OPEN_UPDATE_DIALOG).equals("true", ignoreCase = true) ||
            intent.getStringExtra("open_update_dialog").equals("true", ignoreCase = true) ||
            intent.getStringExtra("openUpdateDialog").equals("true", ignoreCase = true) ||
            notifType.equals("update", ignoreCase = true) ||
            deepLink.equals("update_dialog", ignoreCase = true)
        if (notifType.isNotBlank() || deepLink.isNotBlank() || openUpdate) {
            pendingNavEvent.value = NotificationNavEvent(
                type = notifType,
                roomId = roomId,
                teamId = teamId,
                targetUid = targetUid,
                deepLink = deepLink,
                openUpdateDialog = openUpdate,
                nonce = System.nanoTime()
            )
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_NOTIF_TYPE)
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_NOTIF_ROOM_ID)
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_NOTIF_TEAM_ID)
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_TARGET_UID)
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_DEEP_LINK)
            intent.removeExtra(TeamNotificationDispatcher.EXTRA_OPEN_UPDATE_DIALOG)
            intent.removeExtra("notif_type")
            intent.removeExtra("notif_room_id")
            intent.removeExtra("notif_team_id")
            intent.removeExtra("deepLink")
            intent.removeExtra("deep_link")
            intent.removeExtra("open_update_dialog")
            intent.removeExtra("type")
            intent.removeExtra("roomId")
            intent.removeExtra("targetRoomId")
            intent.removeExtra("teamId")
            intent.removeExtra("target_uid")
            intent.removeExtra("target_uids")
            intent.removeExtra("recipientUserId")
            intent.removeExtra("openUpdateDialog")
        }
    }
}

@Composable
fun AppContent(
    repository: BlackseaRepository,
    notificationNavEvent: NotificationNavEvent? = null,
    onConsumeNotificationNav: () -> Unit = {}
) {
    val context = LocalContext.current
    remember(context) { com.example.accounts.MultiAccountManager.ensureInitialized(context) }
    val savedAccounts by com.example.accounts.MultiAccountManager.savedAccounts.collectAsState()
    val managedActiveUid by com.example.accounts.MultiAccountManager.activeUid.collectAsState()
    val unreadByUid by com.example.accounts.MultiAccountManager.unreadByUid.collectAsState()
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }
    var switchingTargetAccount by remember { mutableStateOf<com.example.accounts.SavedAccount?>(null) }
    var switchOverlayNonce by remember { mutableStateOf(0L) }

    val activeUser = remember(managedActiveUid, savedAccounts) {
        if (!managedActiveUid.isNullOrBlank()) {
            com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, managedActiveUid!!)
        } else {
            Firebase.auth.currentUser
        }
    }
    val activeRepository = remember(managedActiveUid, savedAccounts, repository) {
        if (!managedActiveUid.isNullOrBlank()) {
            com.example.accounts.MultiAccountManager.getRepositoryForUid(context, managedActiveUid!!) ?: repository
        } else {
            repository
        }
    }
    val inactiveUnreadCount = remember(unreadByUid, managedActiveUid) {
        unreadByUid.entries.filter { it.key != managedActiveUid }.sumOf { it.value }
    }

    var currentUser by remember { mutableStateOf(activeUser ?: Firebase.auth.currentUser) }
    LaunchedEffect(activeUser?.uid) {
        currentUser = activeUser
    }
    var isAuthCompleted by remember { mutableStateOf(activeUser != null) }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var hasPromptedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val updateManager = remember { AppUpdateManager(context) }
    val isPlayStoreInstall = remember(context) {
        com.example.update.DistributionChannelResolver.isInstalledFromPlayStore(context)
    }
    val updateCheckMutex = remember { Mutex() }
    var availableUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var inAppLatestUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var githubLatestUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var firestoreLatestUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var showNotificationRationale by remember { mutableStateOf(false) }
    var isSelfDeleting by remember { mutableStateOf(false) }
    var showDeleteReauthDialog by remember { mutableStateOf(false) }
    var isReauthDeleting by remember { mutableStateOf(false) }
    var permissionGrantCount by remember { mutableIntStateOf(0) }

    fun reconcileLatestUpdates() {
        val activeGithub = githubLatestUpdate?.takeUnless {
            updateManager.isUpdateAlreadyInstalled(it.versionCode, it.versionName)
        }
        val activeFirestore = firestoreLatestUpdate?.takeUnless {
            updateManager.isUpdateAlreadyInstalled(it.versionCode, it.versionName)
        }
        val chosen = when {
            activeGithub != null && activeFirestore != null -> {
                val cmp = AppUpdateManager.compareSemver(activeGithub.versionName, activeFirestore.versionName)
                when {
                    cmp > 0 -> activeGithub
                    cmp < 0 -> activeFirestore
                    activeGithub.versionCode >= activeFirestore.versionCode -> activeGithub
                    else -> activeFirestore
                }
            }
            activeGithub != null -> activeGithub
            else -> activeFirestore
        }
        inAppLatestUpdate = chosen
        if (chosen == null) {
            availableUpdate = null
            TeamNotificationDispatcher.clearPendingUpdateNotification(context)
        } else if (chosen.isForceUpdate) {
            availableUpdate = chosen
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        logDebug("Notifications", "POST_NOTIFICATIONS granted: $isGranted")
        if (isGranted) {
            permissionGrantCount++
            BackgroundNotificationWorker.schedulePeriodicSync(context)
            BackgroundNotificationWorker.triggerImmediateSync(context)
            RealtimeNotificationService.startIfEnabled(context)
        } else {
            val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            if (!enabled) {
                showNotificationRationale = true
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    fun showSwitchLoadingFor(account: com.example.accounts.SavedAccount?) {
        if (account == null) return
        switchOverlayNonce++
        switchingTargetAccount = account
    }

    fun quickSwitchToNextAccount() {
        val currentActiveUid = managedActiveUid ?: currentUser?.uid
        val targetAccount = com.example.accounts.SavedAccountCodec.selectNextQuickSwitchAccount(
            accounts = savedAccounts,
            activeUid = currentActiveUid,
            unreadByUid = unreadByUid
        )
        if (targetAccount == null) {
            showAccountSwitcherSheet = true
            return
        }
        if (com.example.accounts.MultiAccountManager.switchActiveAccount(context, targetAccount.uid)) {
            showSwitchLoadingFor(targetAccount)
            val switchedUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, targetAccount.uid)
            currentUser = switchedUser
            isAuthCompleted = switchedUser != null
            TeamNotificationDispatcher.setAppForeground(context, targetAccount.uid, true)
            RealtimeNotificationService.startIfEnabled(context)
        } else {
            showAccountSwitcherSheet = true
        }
    }

    fun runPermanentAccountDeletion(skipRecencyCheck: Boolean) {
        val targetUid = activeRepository.currentAuthUser?.uid ?: currentUser?.uid.orEmpty()
        if (targetUid.isBlank()) {
            isSelfDeleting = false
            currentUser = null
            isAuthCompleted = false
            return
        }
        isSelfDeleting = true
        showDeleteReauthDialog = false
        scope.launch {
            try {
                activeRepository.deleteOwnAccount(skipRecencyCheck = skipRecencyCheck)
                TeamNotificationDispatcher.clearUserSyncState(context, targetUid)
                val nextActiveUid = com.example.accounts.MultiAccountManager.removeAccount(
                    context = context,
                    uid = targetUid,
                    unregisterFcm = false
                )
                if (nextActiveUid != null) {
                    currentUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, nextActiveUid)
                    isAuthCompleted = currentUser != null
                } else {
                    BackgroundNotificationWorker.cancelPeriodicSync(context)
                    RealtimeNotificationService.stop(context)
                    try {
                        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                    } catch (_: Exception) {
                    }
                    currentUser = null
                    isAuthCompleted = false
                }
                isSelfDeleting = false
                Toast.makeText(context, "Hesabınız kalıcı olarak silindi.", Toast.LENGTH_LONG).show()
            } catch (ce: CancellationException) {
                isSelfDeleting = false
                throw ce
            } catch (_: RecentLoginRequiredException) {
                isSelfDeleting = false
                showDeleteReauthDialog = true
            } catch (e: Exception) {
                isSelfDeleting = false
                Toast.makeText(
                    context,
                    sanitizeUserErrorMessage(e, "Hesap silinemedi. Lütfen tekrar deneyin."),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    suspend fun performUpdateCheckAndNotify(
        forceRefresh: Boolean = false,
        notifyOs: Boolean = true,
        openDialogRegardlessOfSignature: Boolean = false
    ) {
        if (isPlayStoreInstall) {
            if (openDialogRegardlessOfSignature) {
                availableUpdate = AppReleaseInfo(
                    tagName = "play-store",
                    versionName = updateManager.getCurrentVersionName(),
                    versionCode = updateManager.getCurrentVersionCode(),
                    title = "Google Play Güncelleme",
                    changelog = "",
                    publishedAt = "",
                    apkDownloadUrl = "",
                    apkFileName = "",
                    apkSize = 0L
                )
            }
            return
        }
        updateCheckMutex.withLock {
            val result = updateManager.checkLatestReleaseDetailed(forceRefresh = forceRefresh)
            if (result is UpdateCheckResult.UpdateAvailable) {
                val update = result.release
                githubLatestUpdate = update
                reconcileLatestUpdates()
                val displayRelease = inAppLatestUpdate ?: update
                if (openDialogRegardlessOfSignature || displayRelease.isForceUpdate) {
                    availableUpdate = displayRelease
                }
                if (notifyOs) {
                    TeamNotificationDispatcher.dispatchUpdateNotificationIfNeeded(
                        context = context,
                        updateManager = updateManager,
                        release = displayRelease
                    )
                }
            } else if (result is UpdateCheckResult.UpToDate || result is UpdateCheckResult.NoReleaseFound) {
                githubLatestUpdate = null
                reconcileLatestUpdates()
                if (openDialogRegardlessOfSignature) {
                    inAppLatestUpdate?.let { availableUpdate = it }
                }
            }
        }
    }

    // Splash completion is driven directly by BlackseaSplashScreen once all 5 scenes finish (~3.22s + 0.28s fade)

    // Request notification permission only after splash exits so OS prompt never covers splash
    LaunchedEffect(showSplash) {
        if (!showSplash && !hasPromptedNotificationPermission) {
            hasPromptedNotificationPermission = true
            val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            if (!enabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    showNotificationRationale = true
                }
            }
        }
    }

    // Handle notification tap: auto-switch to target account when notification belongs to another saved account
    LaunchedEffect(notificationNavEvent?.nonce) {
        val event = notificationNavEvent ?: return@LaunchedEffect
        val targetUid = event.targetUid.trim()
        if (!event.openUpdateDialog && targetUid.isNotBlank() && targetUid != managedActiveUid) {
            val switched = com.example.accounts.MultiAccountManager.switchActiveAccount(context, targetUid)
            if (switched) {
                val switchedUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, targetUid)
                currentUser = switchedUser
                isAuthCompleted = switchedUser != null
                TeamNotificationDispatcher.setAppForeground(context, targetUid, true)
                showSwitchLoadingFor(com.example.accounts.MultiAccountManager.getAccount(targetUid))
            }
        }
        if (event.openUpdateDialog) {
            inAppLatestUpdate?.let { availableUpdate = it }
            performUpdateCheckAndNotify(
                forceRefresh = true,
                notifyOs = false,
                openDialogRegardlessOfSignature = true
            )
            onConsumeNotificationNav()
        }
    }

    // Collect real-time release discoveries from coordinator loop immediately (standalone APK mode only)
    LaunchedEffect(isPlayStoreInstall) {
        if (isPlayStoreInstall) return@LaunchedEffect
        RealtimeNotificationService.liveDiscoveredUpdates.collect { discovered ->
            if (!updateManager.isUpdateAlreadyInstalled(discovered.versionCode, discovered.versionName)) {
                val current = githubLatestUpdate
                if (current == null ||
                    AppUpdateManager.compareSemver(discovered.versionName, current.versionName) >= 0
                ) {
                    githubLatestUpdate = discovered
                }
                reconcileLatestUpdates()
            }
        }
    }

    // Check updates on app launch and listen to Firestore real-time updates (standalone APK mode only)
    LaunchedEffect(isPlayStoreInstall) {
        TeamNotificationDispatcher.cleanupLegacyRealtimeSyncArtifacts(context)
        BackgroundNotificationWorker.schedulePeriodicSync(context)
        if (isPlayStoreInstall) return@LaunchedEffect
        performUpdateCheckAndNotify(forceRefresh = true, notifyOs = true)

        // Real-time listener for Firestore app_config/latest_update
        try {
            repository.db.collection("app_config").document("latest_update")
                .snapshots()
                .collect { doc ->
                    if (doc.exists()) {
                        val vCode = doc.getLong("versionCode")?.toInt() ?: 0
                        val vName = doc.getString("versionName") ?: ""
                        if (!updateManager.isUpdateAlreadyInstalled(vCode, vName)) {
                            val effectiveVName = vName.ifBlank { "1.0.5" }
                            val resolvedUrl = updateManager.normalizeDownloadUrl(doc.getString("apkDownloadUrl"), effectiveVName)
                            if (resolvedUrl.startsWith("https://") && resolvedUrl.endsWith(".apk", ignoreCase = true)) {
                                val minSupportedCode = doc.getLong("minSupportedVersionCode")?.toInt() ?: 0
                                val minSupportedName = doc.getString("minSupportedVersionName").orEmpty()
                                val rawRelease = AppReleaseInfo(
                                    tagName = doc.getString("tagName") ?: "v$effectiveVName",
                                    versionName = effectiveVName,
                                    versionCode = vCode,
                                    title = doc.getString("title") ?: "Yeni Güncelleme Mevcut",
                                    changelog = doc.getString("changelog") ?: "• Yeni medya ve dosya paylaşım deneyimi\n• Otomatik güncelleme desteği\n• Hata düzeltmeleri ve iyileştirmeler",
                                    publishedAt = doc.getString("publishedAt") ?: "Bugün",
                                    apkDownloadUrl = resolvedUrl,
                                    apkFileName = doc.getString("apkFileName") ?: "BlackseaRobotics-v$effectiveVName.apk",
                                    apkSize = doc.getLong("apkSize") ?: (29 * 1024 * 1024L),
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
                                firestoreLatestUpdate = release
                                reconcileLatestUpdates()
                                TeamNotificationDispatcher.dispatchUpdateNotificationIfNeeded(
                                    context = context,
                                    updateManager = updateManager,
                                    release = release
                                )
                            }
                        } else {
                            firestoreLatestUpdate = null
                            reconcileLatestUpdates()
                        }
                    } else {
                        firestoreLatestUpdate = null
                        reconcileLatestUpdates()
                    }
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logDebugWarn("MainActivity", "Live update stream error", e)
        }
    }

    // Check updates and schedule background notification sync after user logs in
    LaunchedEffect(currentUser?.uid, isAuthCompleted) {
        val activeUid = currentUser?.uid
        if (activeUid != null && isAuthCompleted) {
            isSelfDeleting = false
            BackgroundNotificationWorker.schedulePeriodicSync(context)
            performUpdateCheckAndNotify(forceRefresh = true, notifyOs = true)
        }
    }

    // Live profile observation for instant kick-out when revoked/deleted + event-driven notifications
    val authenticatedUid = if (isAuthCompleted) currentUser?.uid else null
    val profileState by remember(authenticatedUid, activeRepository) {
        if (authenticatedUid.isNullOrBlank()) {
            flowOf(UserProfileLoadState.Loading)
        } else {
            activeRepository.observeUserProfileState(authenticatedUid)
        }
    }.collectAsState(initial = UserProfileLoadState.Loading)

    val activeProfile = (profileState as? UserProfileLoadState.Found)?.profile
    val isPlatformAdmin = remember(activeProfile, currentUser?.email) {
        activeProfile?.isPlatformManagerAccount() == true ||
            currentUser?.email?.trim().equals(com.example.model.PLATFORM_FOUNDER_EMAIL, ignoreCase = true)
    }

    val myMemberships by remember(authenticatedUid, activeRepository) {
        if (authenticatedUid.isNullOrBlank()) {
            flowOf(emptyList())
        } else {
            activeRepository.observeMyMemberships(authenticatedUid)
        }
    }.collectAsState(initial = emptyList())

    val membershipsByTeam = remember(myMemberships) {
        myMemberships.associateBy { it.teamId }
    }

    LaunchedEffect(authenticatedUid, profileState, isSelfDeleting) {
        if (authenticatedUid == null) return@LaunchedEffect
        when (val state = profileState) {
            is UserProfileLoadState.Loading -> Unit
            is UserProfileLoadState.Missing -> {
                val isFounderEmail = currentUser?.email?.trim()
                    .equals(com.example.model.PLATFORM_FOUNDER_EMAIL, ignoreCase = true)
                if (!isFounderEmail && !isSelfDeleting) {
                    val nextActiveUid = com.example.accounts.MultiAccountManager.removeAccount(
                        context = context,
                        uid = authenticatedUid,
                        unregisterFcm = false
                    )
                    if (nextActiveUid != null) {
                        currentUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, nextActiveUid)
                        isAuthCompleted = currentUser != null
                    } else {
                        BackgroundNotificationWorker.cancelPeriodicSync(context)
                        RealtimeNotificationService.stop(context)
                        currentUser = null
                        isAuthCompleted = false
                    }
                    Toast.makeText(
                        context,
                        "Hesabınız kaldırıldığı için oturum kapatıldı.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            is UserProfileLoadState.Found -> {
                val profile = state.profile
                com.example.accounts.MultiAccountManager.updateAccountProfileMetadata(
                    context = context,
                    uid = authenticatedUid,
                    displayName = profile.getFullName(),
                    username = profile.username,
                    photoUrl = profile.photoUrl,
                    email = profile.email
                )
                BackgroundNotificationWorker.schedulePeriodicSync(context)
                RealtimeNotificationService.startIfEnabled(context)
                try {
                    if (isPlatformAdmin) {
                        val devAvatarPrefs = context.getSharedPreferences("bsr_dev_avatar_prefs", android.content.Context.MODE_PRIVATE)
                        val seededKey = "dev_avatar_seeded_v1_$authenticatedUid"
                        if (profile.email.trim().equals(com.example.model.PLATFORM_FOUNDER_EMAIL, ignoreCase = true) &&
                            !devAvatarPrefs.getBoolean(seededKey, false)
                        ) {
                            val devKey = com.example.ui.components.PresetAvatars.DEVELOPER_KEY
                            if (profile.photoUrl != devKey) {
                                activeRepository.updateOwnAvatar(authenticatedUid, devKey)
                                com.example.accounts.MultiAccountManager.updateAccountProfileMetadata(
                                    context = context,
                                    uid = authenticatedUid,
                                    displayName = profile.getFullName(),
                                    username = profile.username,
                                    photoUrl = devKey,
                                    email = profile.email
                                )
                            }
                            devAvatarPrefs.edit().putBoolean(seededKey, true).apply()
                        }
                        activeRepository.removeFounderAutoBsrMembershipIfNeeded(authenticatedUid)
                        activeRepository.ensureMainTeamExists()
                        activeRepository.ensureDefaultRoomsExist()
                    } else {
                        activeRepository.ensureBsrAuthorizedTeacherMembershipIfNeeded(profile)
                        activeRepository.migrateLegacyUserToMainTeamMembershipIfNeeded(profile)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    LaunchedEffect(authenticatedUid, activeProfile?.appVersionName, activeProfile?.appVersionCode) {
        val uid = authenticatedUid ?: return@LaunchedEffect
        val profile = activeProfile ?: return@LaunchedEffect
        val runningName = updateManager.getCurrentVersionName()
        val runningCode = updateManager.getCurrentVersionCode()
        if (profile.appVersionName != runningName || profile.appVersionCode != runningCode) {
            activeRepository.syncCurrentUserAppVersion(uid, runningName, runningCode)
        }
    }

    LaunchedEffect(authenticatedUid, savedAccounts.size, permissionGrantCount, activeRepository) {
        val uid = authenticatedUid ?: return@LaunchedEffect
        if (uid.isBlank()) return@LaunchedEffect
        RealtimeNotificationService.startIfEnabled(context)
        com.example.accounts.MultiAccountManager.syncFcmTokenForAllAccounts(
            context = context,
            appVersionName = updateManager.getCurrentVersionName(),
            appVersionCode = updateManager.getCurrentVersionCode()
        )
        activeRepository.fetchAndCacheNotificationSettings(context, uid)
        if (permissionGrantCount > 0) {
            BackgroundNotificationWorker.triggerImmediateSync(context)
        }
    }

    // Check updates when returning from background and trigger expedited background sync on stop
    DisposableEffect(lifecycleOwner, currentUser?.uid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                TeamNotificationDispatcher.setAppForeground(context, currentUser?.uid, true)
                RealtimeNotificationService.startIfEnabled(context)
                scope.launch {
                    performUpdateCheckAndNotify(forceRefresh = true, notifyOs = true)
                }
            } else if (event == Lifecycle.Event.ON_STOP) {
                TeamNotificationDispatcher.setAppForeground(context, currentUser?.uid, false)
                RealtimeNotificationService.startIfEnabled(context)
                BackgroundNotificationWorker.schedulePeriodicSync(context)
                BackgroundNotificationWorker.triggerImmediateSync(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (!showSplash && showNotificationRationale) {
        AlertDialog(
            onDismissRequest = { showNotificationRationale = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = ElectricBlue,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Bildirimlere İzin Verin",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Takım mesajları, önemli duyurular ve başvuru onay durumunuzdan anında haberdar olmak için lütfen bildirimlere izin verin. Ayarlarda engellenmiş görünüyorsa 'Ayarlarda Aç' butonuna basarak bildirimleri etkinleştirebilirsiniz.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotificationRationale = false
                        try {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text("Ayarlarda Aç")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationRationale = false }) {
                    Text("Daha Sonra")
                }
            }
        )
    }

    // Show App Update Dialog whenever a newer version is found and splash has exited
    if (!showSplash) {
        availableUpdate?.let { release ->
            com.example.ui.components.AppUpdateDialog(
                releaseInfo = release,
                updateManager = updateManager,
                onDismiss = { availableUpdate = null }
            )
        }
    }

    if (showDeleteReauthDialog) {
        val ext = MaterialTheme.blackseaColors
        AlertDialog(
            onDismissRequest = { if (!isReauthDeleting) showDeleteReauthDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Yeniden Doğrulama",
                    tint = ext.dangerText,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text("Google Hesabınızı Doğrulayın", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Güvenlik gereği hesabınızı kalıcı olarak silmeden önce Google hesabınızla yeniden doğrulama yapmanız gerekiyor.",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val activity = context.findActivity()
                        val clientId = try {
                            context.getString(R.string.default_web_client_id)
                        } catch (_: Exception) {
                            ""
                        }
                        if (activity == null || clientId.isBlank()) {
                            Toast.makeText(context, "Google doğrulama başlatılamadı.", Toast.LENGTH_LONG).show()
                            return@Button
                        }
                        isReauthDeleting = true
                        scope.launch {
                            try {
                                val credentialManager = CredentialManager.create(context)
                                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                                val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                                val result = credentialManager.getCredential(activity, request)
                                val credential = result.credential
                                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                                    val authCred = GoogleAuthProvider.getCredential(googleIdToken, null)
                                    val firebaseUser = activeRepository.currentAuthUser
                                        ?: throw IllegalStateException("Oturum bulunamadı.")
                                    firebaseUser.reauthenticate(authCred).await()
                                    isReauthDeleting = false
                                    runPermanentAccountDeletion(skipRecencyCheck = true)
                                } else {
                                    isReauthDeleting = false
                                    Toast.makeText(context, "Google kimlik doğrulaması geçersiz.", Toast.LENGTH_LONG).show()
                                }
                            } catch (ce: CancellationException) {
                                isReauthDeleting = false
                                throw ce
                            } catch (_: GetCredentialCancellationException) {
                                isReauthDeleting = false
                                Toast.makeText(context, "Doğrulama iptal edildi.", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                isReauthDeleting = false
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(e, "Yeniden doğrulama başarısız oldu."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isReauthDeleting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("reauth_delete_account_button")
                ) {
                    if (isReauthDeleting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Google ile Yeniden Doğrula ve Sil", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteReauthDialog = false },
                    enabled = !isReauthDeleting,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("İptal")
                }
            }
        )
    }

    if (showAccountSwitcherSheet) {
        com.example.ui.components.AccountSwitcherSheet(
            accounts = savedAccounts,
            activeUid = managedActiveUid ?: currentUser?.uid,
            unreadByUid = unreadByUid,
            onDismiss = { showAccountSwitcherSheet = false },
            onSwitchAccount = { targetUid ->
                if (com.example.accounts.MultiAccountManager.switchActiveAccount(context, targetUid)) {
                    showSwitchLoadingFor(com.example.accounts.MultiAccountManager.getAccount(targetUid))
                    val switchedUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, targetUid)
                    currentUser = switchedUser
                    isAuthCompleted = switchedUser != null
                    TeamNotificationDispatcher.setAppForeground(context, targetUid, true)
                    RealtimeNotificationService.startIfEnabled(context)
                }
            },
            onAccountAdded = { addedAccount ->
                showSwitchLoadingFor(addedAccount)
                val newUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, addedAccount.uid)
                currentUser = newUser
                isAuthCompleted = newUser != null
                TeamNotificationDispatcher.setAppForeground(context, addedAccount.uid, true)
                RealtimeNotificationService.startIfEnabled(context)
                BackgroundNotificationWorker.schedulePeriodicSync(context)
                BackgroundNotificationWorker.triggerImmediateSync(context)
                scope.launch {
                    com.example.accounts.MultiAccountManager.syncFcmTokenForAllAccounts(
                        context = context,
                        appVersionName = updateManager.getCurrentVersionName(),
                        appVersionCode = updateManager.getCurrentVersionCode()
                    )
                }
            },
            onRemoveAccount = { targetAccount ->
                scope.launch {
                    val nextActiveUid = com.example.accounts.MultiAccountManager.removeAccount(
                        context = context,
                        uid = targetAccount.uid,
                        unregisterFcm = true
                    )
                    if (nextActiveUid == null) {
                        BackgroundNotificationWorker.cancelPeriodicSync(context)
                        RealtimeNotificationService.stop(context)
                        currentUser = null
                        isAuthCompleted = false
                        showAccountSwitcherSheet = false
                    } else if (nextActiveUid != currentUser?.uid) {
                        showSwitchLoadingFor(com.example.accounts.MultiAccountManager.getAccount(nextActiveUid))
                        currentUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, nextActiveUid)
                        isAuthCompleted = currentUser != null
                        TeamNotificationDispatcher.setAppForeground(context, nextActiveUid, true)
                    }
                    Toast.makeText(context, "${targetAccount.shortLabel()} hesabı kaldırıldı.", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val currentActive = com.example.accounts.MultiAccountManager.activeUid.value
            val usesDefault = currentActive.isNullOrBlank() ||
                com.example.accounts.MultiAccountManager.getAccount(currentActive)?.usesDefaultApp == true
            if (usesDefault) {
                val defaultUser = auth.currentUser
                if (defaultUser != null) {
                    currentUser = defaultUser
                } else {
                    val fallbackUid = com.example.accounts.MultiAccountManager.savedAccounts.value
                        .firstOrNull { !it.usesDefaultApp }?.uid
                    if (fallbackUid != null && com.example.accounts.MultiAccountManager.switchActiveAccount(context, fallbackUid)) {
                        val fallbackUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, fallbackUid)
                        currentUser = fallbackUser
                        isAuthCompleted = fallbackUser != null
                        TeamNotificationDispatcher.setAppForeground(context, fallbackUid, true)
                    } else if (fallbackUid == null) {
                        currentUser = null
                        isAuthCompleted = false
                    }
                }
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (currentUser == null || !isAuthCompleted) {
            AuthScreen(
                repository = repository,
                onAuthSuccess = {
                    val registered = com.example.accounts.MultiAccountManager.registerDefaultAppCurrentUser(context)
                    currentUser = registered?.let {
                        com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, it.uid)
                    } ?: Firebase.auth.currentUser
                    isAuthCompleted = currentUser != null
                    if (isAuthCompleted) {
                        TeamNotificationDispatcher.setAppForeground(context, currentUser?.uid, true)
                        RealtimeNotificationService.startIfEnabled(context)
                        BackgroundNotificationWorker.schedulePeriodicSync(context)
                    }
                }
            )
        } else {
            val uid = currentUser!!.uid
            key(uid) {
                MainScreen(
                    currentUserId = uid,
                    repository = activeRepository,
                    updateManager = updateManager,
                    availableUpdate = inAppLatestUpdate,
                    notificationNavEvent = notificationNavEvent,
                    isSelfDeleting = isSelfDeleting,
                    onConsumeNotificationNav = onConsumeNotificationNav,
                    onShowUpdateDialog = { release -> availableUpdate = release },
                    accountCount = savedAccounts.size.coerceAtLeast(1),
                    inactiveUnreadCount = inactiveUnreadCount,
                    onOpenAccountSwitcher = { showAccountSwitcherSheet = true },
                    onQuickSwitchAccount = { quickSwitchToNextAccount() },
                    onConfirmDeleteAccount = { runPermanentAccountDeletion(skipRecencyCheck = false) },
                    onSignOut = {
                        scope.launch {
                            val nextActiveUid = com.example.accounts.MultiAccountManager.removeAccount(
                                context = context,
                                uid = uid,
                                unregisterFcm = true
                            )
                            if (nextActiveUid != null) {
                                showSwitchLoadingFor(com.example.accounts.MultiAccountManager.getAccount(nextActiveUid))
                                currentUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, nextActiveUid)
                                isAuthCompleted = currentUser != null
                                TeamNotificationDispatcher.setAppForeground(context, nextActiveUid, true)
                            } else {
                                BackgroundNotificationWorker.cancelPeriodicSync(context)
                                RealtimeNotificationService.stop(context)
                                try {
                                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                                } catch (_: Exception) {
                                }
                                currentUser = null
                                isAuthCompleted = false
                            }
                        }
                    },
                    onAccountDeleted = {
                        isSelfDeleting = true
                        TeamNotificationDispatcher.clearUserSyncState(context, uid)
                        scope.launch {
                            val nextActiveUid = com.example.accounts.MultiAccountManager.removeAccount(
                                context = context,
                                uid = uid,
                                unregisterFcm = false
                            )
                            if (nextActiveUid != null) {
                                showSwitchLoadingFor(com.example.accounts.MultiAccountManager.getAccount(nextActiveUid))
                                currentUser = com.example.accounts.MultiAccountManager.getFirebaseUserForUid(context, nextActiveUid)
                                isAuthCompleted = currentUser != null
                                TeamNotificationDispatcher.setAppForeground(context, nextActiveUid, true)
                            } else {
                                BackgroundNotificationWorker.cancelPeriodicSync(context)
                                RealtimeNotificationService.stop(context)
                                try {
                                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                                } catch (_: Exception) {
                                }
                                currentUser = null
                                isAuthCompleted = false
                            }
                            isSelfDeleting = false
                        }
                    }
                )
            }
        }

        AccountSwitchOverlay(
            targetAccount = switchingTargetAccount,
            switchNonce = switchOverlayNonce,
            onFinished = { switchingTargetAccount = null }
        )

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(280))
        ) {
            BlackseaSplashScreen(
                onAnimationFinished = { showSplash = false }
            )
        }
    }
}
