package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Home
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.example.model.TeamNotification
import com.example.notifications.NotificationCategoryKey
import com.example.notifications.NotificationCategorySettings
import com.example.notifications.NotificationPreferences
import com.example.notifications.TeamNotificationDispatcher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.flowOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.PLATFORM_FOUNDER_EMAIL
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.example.model.withTeamContext
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.ui.components.ApkDownloadStatusBanner
import com.example.ui.components.BlackseaLogo
import com.example.ui.components.FirstUseLegalConsentGateScreen
import com.example.ui.components.TeamLogoBadge
import com.example.ui.components.TeamModerationWarningScreen
import com.example.ui.components.parseTeamColor
import com.example.update.DistributionChannelResolver
import com.example.membership.MembershipEntitlementService
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MaterialsScreen
import com.example.ui.screens.MembershipScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RoomsScreen
import com.example.ui.screens.TeamsScreen
import com.example.ui.screens.WorkspaceHubScreen
import com.example.ui.screens.appSignOut
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class NavItem(val route: String, val title: String) {
    HOME("home", "Ana Sayfa"),
    ROOMS("rooms", "Odalar"),
    TEAMS("teams", "Topluluk"),
    MATERIALS("materials", "Materyaller"),
    WORKSPACE("workspace", "Atölye"),
    ADMIN("admin", "Yönetici"),
    PROFILE("profile", "Profil")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    currentUserId: String,
    repository: BlackseaRepository,
    updateManager: com.example.update.AppUpdateManager? = null,
    availableUpdate: com.example.update.AppReleaseInfo? = null,
    notificationNavEvent: com.example.NotificationNavEvent? = null,
    isSelfDeleting: Boolean = false,
    onConsumeNotificationNav: () -> Unit = {},
    onShowUpdateDialog: (com.example.update.AppReleaseInfo) -> Unit = {},
    accountCount: Int = 1,
    inactiveUnreadCount: Int = 0,
    onOpenAccountSwitcher: (() -> Unit)? = null,
    onQuickSwitchAccount: () -> Unit = {},
    onConfirmDeleteAccount: () -> Unit = {},
    onSignOut: () -> Unit,
    onAccountDeleted: () -> Unit = onSignOut
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currentUserProfile by remember(currentUserId) {
        repository.observeUserProfile(currentUserId)
    }.collectAsState(initial = null)
    var isSubmittingLegalConsent by remember { mutableStateOf(false) }
    var legalConsentError by remember { mutableStateOf<String?>(null) }

    val gateProfile = currentUserProfile
    if (isSelfDeleting || gateProfile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(color = ext.accentBlue)
                if (isSelfDeleting) {
                    Text(
                        text = "Hesabınız kalıcı olarak siliniyor...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ext.textSecondary
                    )
                }
            }
        }
        return
    }

    if (!gateProfile.hasAcceptedCurrentLegalBundle()) {
        BackHandler(enabled = true) {
            // Consent requires an explicit decision via Accept or Decline buttons.
        }
        FirstUseLegalConsentGateScreen(
            isSubmitting = isSubmittingLegalConsent,
            errorMessage = legalConsentError,
            onAcceptAndContinue = { optionalOptIn ->
                isSubmittingLegalConsent = true
                legalConsentError = null
                scope.launch {
                    val appVer = updateManager?.getCurrentVersionName() ?: BuildConfig.VERSION_NAME
                    val res = repository.saveLegalConsentBundle(
                        userId = currentUserId,
                        optionalOptIn = optionalOptIn,
                        appVersionName = appVer
                    )
                    isSubmittingLegalConsent = false
                    if (res.isFailure) {
                        legalConsentError = sanitizeUserErrorMessage(
                            res.exceptionOrNull(),
                            "Yasal onay kaydedilemedi. Lütfen internet bağlantınızı kontrol edip tekrar deneyin."
                        )
                    }
                }
            },
            onDeclineAndSignOut = {
                onSignOut()
            }
        )
        return
    }

    val approvedTeams by remember {
        repository.observeDiscoverableTeams()
    }.collectAsState(initial = emptyList())
    val watchedTeamIds by remember(currentUserId) {
        repository.observeWatchedTeamIds(currentUserId)
    }.collectAsState(initial = emptySet())
    val myMembershipsState by remember(currentUserId) {
        repository.observeMyMemberships(currentUserId)
    }.collectAsState(initial = null)
    val myMemberships = myMembershipsState.orEmpty()
    val membershipRepository = remember(repository) { com.example.membership.MembershipRepository(repository.db) }
    val accountMembership by remember(currentUserId) {
        membershipRepository.observeAccountMembership(currentUserId)
    }.collectAsState(initial = com.example.membership.AccountMembership.freeFor(currentUserId))
    val myTeamApplications by remember(currentUserId) {
        repository.observeMyTeamApplications(currentUserId)
    }.collectAsState(initial = emptyList())
    LaunchedEffect(currentUserId, approvedTeams, myTeamApplications, accountMembership) {
        val owned = (approvedTeams + myTeamApplications)
            .filter { it.id.isNotBlank() && it.founderId == currentUserId && it.countsTowardCreationQuota() }
            .distinctBy { it.id }
        if (owned.size > 1) {
            repository.syncOwnedTeamGracePeriods(owned, accountMembership)
        }
    }

    val isPlatformAdmin = remember(currentUserProfile) {
        currentUserProfile?.isPlatformManagerAccount() == true ||
            repository.currentAuthUser?.email?.trim().equals(PLATFORM_FOUNDER_EMAIL, ignoreCase = true)
    }

    LaunchedEffect(currentUserId, currentUserProfile?.email, isPlatformAdmin) {
        val p = currentUserProfile ?: return@LaunchedEffect
        if (isPlatformAdmin) {
            repository.removeFounderAutoBsrMembershipIfNeeded(currentUserId)
            repository.ensureMainTeamExists()
        } else {
            repository.ensureBsrAuthorizedTeacherMembershipIfNeeded(p)
            repository.migrateLegacyUserToMainTeamMembershipIfNeeded(p)
        }
    }

    val membershipsByTeam = remember(myMemberships, currentUserProfile, isPlatformAdmin, currentUserId) {
        val map = myMemberships.filter { it.teamId.isNotBlank() }.associateBy { it.teamId }.toMutableMap()
        val p = currentUserProfile
        if (p != null &&
            !isPlatformAdmin &&
            !map.containsKey(PLATFORM_MAIN_TEAM_ID) &&
            (p.isBlackseaAuthorizedTeacherAccount() ||
                (p.activeTeamId.isBlank() &&
                 UserStatus.isActive(p.status) &&
                 p.roles.any { it != "Takım Üyesi" && !it.equals("Yönetici", ignoreCase = true) }))
        ) {
            val isBsrTeacher = p.isBlackseaAuthorizedTeacherAccount()
            map[PLATFORM_MAIN_TEAM_ID] = TeamMembership(
                id = "${PLATFORM_MAIN_TEAM_ID}_$currentUserId",
                teamId = PLATFORM_MAIN_TEAM_ID,
                userId = currentUserId,
                userName = p.getFullName(),
                userEmail = p.email,
                subTeam = if (isBsrTeacher) com.example.model.TeamType.MANAGEMENT.displayName else p.team,
                role = if (isBsrTeacher) "Yetkili Öğretmen" else p.role,
                roles = if (isBsrTeacher) listOf("Yetkili Öğretmen") else p.roles,
                status = UserStatus.ACTIVE.value,
                isTeamAdmin = isBsrTeacher || p.isManagerAccount()
            )
        }
        map.toMap()
    }

    val activeTeamIds = remember(membershipsByTeam) {
        membershipsByTeam.values.filter { it.isActive() }.map { it.teamId }.toSet()
    }

    val myKnownTeamsState by remember(activeTeamIds) {
        if (activeTeamIds.isEmpty()) flowOf(emptyList())
        else repository.observeTeamsByIds(activeTeamIds)
    }.collectAsState(initial = null)
    val myKnownTeams = myKnownTeamsState.orEmpty()

    val knownTeamsById = remember(approvedTeams, myKnownTeams) {
        val map = approvedTeams.associateBy { it.id }.toMutableMap()
        myKnownTeams.forEach { team ->
            if (team.id.isNotBlank()) {
                map[team.id] = team
            }
        }
        if (!map.containsKey(PLATFORM_MAIN_TEAM_ID)) {
            map[PLATFORM_MAIN_TEAM_ID] = TeamInfo.mainBlackseaTeam()
        }
        map
    }

    val workspaceRepo = remember(repository) { WorkspaceRepository(repository) }
    var activeTeamId by rememberSaveable(currentUserId) { mutableStateOf<String?>(null) }
    var currentTab by remember { mutableStateOf(NavItem.HOME) }
    var lastProfileTapMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val handleProfileTabClick: () -> Unit = {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastProfileTapMs > 0L && (now - lastProfileTapMs) in 1L..380L) {
            lastProfileTapMs = 0L
            onQuickSwitchAccount()
        } else {
            lastProfileTapMs = now
            currentTab = NavItem.PROFILE
        }
    }
    var selectedRoomIdForNavigation by remember { mutableStateOf("general") }
    var materialsInitialSection by rememberSaveable { mutableStateOf("files") }
    var adminInitialSection by remember { mutableStateOf("members") }
    var workspaceInitialSection by remember { mutableStateOf("tasks") }

    // Clear stale persisted activeTeamId if it points to a deleted, non-existent, or ended team membership
    LaunchedEffect(currentUserId, currentUserProfile?.activeTeamId, myMembershipsState, activeTeamIds, isPlatformAdmin) {
        if (myMembershipsState == null) return@LaunchedEffect
        val persistedTeamId = currentUserProfile?.activeTeamId?.trim().orEmpty()
        if (persistedTeamId.isNotBlank() &&
            (persistedTeamId !in activeTeamIds || (isPlatformAdmin && persistedTeamId == PLATFORM_MAIN_TEAM_ID))
        ) {
            repository.setActiveTeamId(currentUserId, "")
        }
    }

    // Automatically select an active team when memberships resolve, or fall back to null if user has none
    LaunchedEffect(myMembershipsState, currentUserProfile?.activeTeamId, activeTeamIds) {
        if (myMembershipsState == null) return@LaunchedEffect
        val selected = activeTeamId
        if (selected == null || selected !in activeTeamIds) {
            val preferred = currentUserProfile?.activeTeamId?.trim()?.takeIf { it in activeTeamIds }
                ?: if (PLATFORM_MAIN_TEAM_ID in activeTeamIds) PLATFORM_MAIN_TEAM_ID
                else activeTeamIds.sorted().firstOrNull()
            activeTeamId = preferred
            if (preferred == null && currentTab in setOf(NavItem.ROOMS, NavItem.MATERIALS, NavItem.WORKSPACE)) {
                currentTab = NavItem.HOME
            }
        }
    }

    fun selectActiveTeam(selectedTeamId: String) {
        activeTeamId = selectedTeamId
        currentTab = NavItem.HOME
        selectedRoomIdForNavigation = "general"
        workspaceInitialSection = "tasks"
        scope.launch {
            repository.setActiveTeamId(currentUserId, selectedTeamId)
            val targetTeam = knownTeamsById[selectedTeamId]
            if (targetTeam == null || !targetTeam.isWorkspaceBlocked()) {
                repository.ensureDefaultRoomsExist(selectedTeamId)
            }
        }
    }

    fun resolveSafeDeepLink(rawDeepLink: String): Boolean {
        val clean = rawDeepLink.trim()
        if (clean.isBlank()) return false
        val lowerLink = clean.lowercase()
        // Reject external URLs and script schemes strictly
        if ("://" in lowerLink || lowerLink.startsWith("javascript:") || lowerLink.startsWith("data:") || lowerLink.startsWith("intent:")) {
            return false
        }
        val key = lowerLink.substringBefore(":")
        val arg = clean.substringAfter(":", "").trim()
        return when (key) {
            "update_dialog", "update" -> {
                availableUpdate?.let { onShowUpdateDialog(it) }
                true
            }
            "system", "announcements", "home" -> {
                currentTab = NavItem.HOME
                true
            }
            "tasks", "task" -> {
                workspaceInitialSection = "tasks"
                currentTab = NavItem.WORKSPACE
                true
            }
            "calendar", "event", "events", "competition" -> {
                workspaceInitialSection = "calendar"
                currentTab = NavItem.WORKSPACE
                true
            }
            "inventory" -> {
                workspaceInitialSection = "inventory"
                currentTab = NavItem.WORKSPACE
                true
            }
            "rooms", "room", "chat" -> {
                selectedRoomIdForNavigation = arg.ifBlank { "general" }
                currentTab = NavItem.ROOMS
                true
            }
            "files", "file" -> {
                materialsInitialSection = "files"
                currentTab = NavItem.MATERIALS
                true
            }
            "ideas", "idea" -> {
                materialsInitialSection = "ideas"
                currentTab = NavItem.MATERIALS
                true
            }
            "teams", "team", "invite", "invites" -> {
                currentTab = NavItem.TEAMS
                true
            }
            "profile", "support" -> {
                currentTab = NavItem.PROFILE
                true
            }
            "admin" -> {
                val section = arg.lowercase()
                if (isPlatformAdmin || membershipsByTeam[activeTeamId]?.isManagerInTeam() == true) {
                    adminInitialSection = when (section) {
                        "applications", "approvals", "members", "moderation", "support", "teams", "broadcast" -> section
                        else -> if (isPlatformAdmin) "applications" else "members"
                    }
                    currentTab = NavItem.ADMIN
                } else {
                    currentTab = NavItem.HOME
                }
                true
            }
            else -> false
        }
    }

    fun navigateForNotification(
        type: String,
        roomId: String,
        targetTeamId: String,
        deepLink: String = ""
    ) {
        val lower = type.lowercase()
        if (lower == "team_invite_received" || lower == "team_invite" || lower == "member_rejected") {
            currentTab = NavItem.TEAMS
            return
        }
        if (lower == "system") {
            if (!resolveSafeDeepLink(deepLink)) {
                currentTab = NavItem.HOME
            }
            return
        }
        when (lower) {
            "team_application_pending", "team_appeal" -> {
                if (isPlatformAdmin) {
                    adminInitialSection = if (lower == "team_appeal") "teams" else "applications"
                    currentTab = NavItem.ADMIN
                } else {
                    currentTab = NavItem.TEAMS
                }
                return
            }
            "team_application_rejected", "access_revoked", "member_appeal_rejected" -> {
                if (activeTeamId !in activeTeamIds) {
                    activeTeamId = activeTeamIds.firstOrNull()
                }
                currentTab = NavItem.TEAMS
                return
            }
            "team_application_approved", "team_suspended", "team_under_review", "team_resumed" -> {
                if (targetTeamId.isNotBlank() && targetTeamId in activeTeamIds) {
                    selectActiveTeam(targetTeamId)
                } else {
                    currentTab = NavItem.TEAMS
                }
                return
            }
            "team_reopened_watch" -> {
                currentTab = NavItem.TEAMS
                return
            }
            "support_reply" -> {
                currentTab = NavItem.PROFILE
                return
            }
            "support_ticket" -> {
                if (isPlatformAdmin) {
                    adminInitialSection = "support"
                    currentTab = NavItem.ADMIN
                } else {
                    currentTab = NavItem.PROFILE
                }
                return
            }
            "ugc_report" -> {
                val targetMem = targetTeamId.takeIf { it.isNotBlank() }?.let { membershipsByTeam[it] }
                if (isPlatformAdmin || targetMem?.isManagerInTeam() == true) {
                    if (targetTeamId.isNotBlank() && targetTeamId in activeTeamIds) {
                        activeTeamId = targetTeamId
                    }
                    adminInitialSection = "moderation"
                    currentTab = NavItem.ADMIN
                }
                return
            }
        }

        val effectiveTeam = targetTeamId.ifBlank { activeTeamId ?: PLATFORM_MAIN_TEAM_ID }
        if (effectiveTeam !in activeTeamIds) {
            currentTab = NavItem.TEAMS
            return
        }

        activeTeamId = effectiveTeam
        val targetMembership = membershipsByTeam[effectiveTeam]
        val isManagerInTarget = targetMembership?.isManagerInTeam() == true

        when (lower) {
            "message" -> {
                selectedRoomIdForNavigation = roomId.ifBlank { "general" }
                currentTab = NavItem.ROOMS
            }
            "file" -> {
                materialsInitialSection = "files"
                currentTab = NavItem.MATERIALS
            }
            "idea", "comment" -> {
                materialsInitialSection = "ideas"
                currentTab = NavItem.MATERIALS
            }
            "task", "task_assigned", "task_updated", "task_overdue" -> {
                workspaceInitialSection = "tasks"
                currentTab = NavItem.WORKSPACE
            }
            "calendar_event", "competition_reminder" -> {
                workspaceInitialSection = "calendar"
                currentTab = NavItem.WORKSPACE
            }
            "low_stock" -> {
                workspaceInitialSection = "inventory"
                currentTab = NavItem.WORKSPACE
            }
            "member_pending" -> {
                if (isManagerInTarget) {
                    adminInitialSection = "approvals"
                    currentTab = NavItem.ADMIN
                } else {
                    currentTab = NavItem.HOME
                }
            }
            "member_appeal" -> {
                if (isManagerInTarget) {
                    adminInitialSection = "members"
                    currentTab = NavItem.ADMIN
                } else {
                    currentTab = NavItem.HOME
                }
            }
            "member_approved" -> {
                currentTab = NavItem.HOME
            }
            "announcement", "broadcast", "team_notification" -> {
                if (!resolveSafeDeepLink(deepLink)) {
                    currentTab = NavItem.HOME
                }
            }
            "event" -> {
                workspaceInitialSection = "calendar"
                currentTab = NavItem.WORKSPACE
            }
            "support_reply" -> currentTab = NavItem.PROFILE
            else -> {
                if (!resolveSafeDeepLink(deepLink)) {
                    currentTab = NavItem.HOME
                }
            }
        }
    }

    LaunchedEffect(notificationNavEvent?.nonce, currentUserProfile, activeTeamIds) {
        val event = notificationNavEvent ?: return@LaunchedEffect
        if (currentUserProfile == null) return@LaunchedEffect
        if (!event.openUpdateDialog && (event.type.isNotBlank() || event.deepLink.isNotBlank())) {
            navigateForNotification(event.type, event.roomId, event.teamId, event.deepLink)
            onConsumeNotificationNav()
        }
    }

    val effectiveJoinMs = remember(currentUserId, currentUserProfile?.createdAt) {
        val profileTs = currentUserProfile?.createdAt?.toDate()?.time ?: 0L
        if (profileTs > 0L) {
            TeamNotificationDispatcher.recordUserJoinTimestampIfMissing(context, currentUserId, profileTs)
            profileTs
        } else {
            TeamNotificationDispatcher.getUserJoinTimestampMs(context, currentUserId)
        }
    }

    val notifications by remember(
        currentUserId,
        membershipsByTeam,
        isPlatformAdmin,
        effectiveJoinMs,
        currentUserProfile != null
    ) {
        if (currentUserProfile == null) {
            flowOf(emptyList())
        } else {
            repository.observeNotificationsForUser(
                userId = currentUserId,
                membershipsByTeam = membershipsByTeam,
                isPlatformAdmin = isPlatformAdmin,
                userCreatedAtMs = effectiveJoinMs
            )
        }
    }.collectAsState(initial = emptyList())

    val visibleNotifications = remember(notifications, updateManager) {
        notifications.filterNot { notif ->
            updateManager?.isNotificationUpdateObsolete(
                type = notif.type,
                targetId = notif.targetId,
                message = notif.message
            ) == true
        }
    }
    var locallyReadIds by remember(currentUserId) { mutableStateOf(setOf<String>()) }
    var readUpdateTag by remember(currentUserId) { mutableStateOf<String?>(null) }
    val hasUnreadUpdate = availableUpdate != null && readUpdateTag != availableUpdate.tagName
    val unreadNotificationsCount = remember(visibleNotifications, locallyReadIds, hasUnreadUpdate) {
        visibleNotifications.count { notif ->
            !notif.isReadBy(currentUserId) && !locallyReadIds.contains(notif.id)
        } + if (hasUnreadUpdate) 1 else 0
    }
    var showNotificationsDialog by remember { mutableStateOf(false) }

    val resolvedTeam: TeamInfo? = activeTeamId?.let { knownTeamsById[it] }
    LaunchedEffect(activeTeamId, myKnownTeamsState, myMembershipsState) {
        val sel = activeTeamId ?: return@LaunchedEffect
        if (myMembershipsState != null && myKnownTeamsState != null && knownTeamsById[sel] == null) {
            activeTeamId = null
            currentTab = NavItem.HOME
        }
    }

    val activeMembership = activeTeamId?.let { membershipsByTeam[it] }
    val effectiveProfile = remember(currentUserProfile, activeTeamId, activeMembership) {
        if (activeTeamId != null) currentUserProfile?.withTeamContext(activeTeamId!!, activeMembership)
        else currentUserProfile
    }
    val isTeamAdmin = remember(activeMembership) {
        activeMembership?.isManagerInTeam() == true
    }
    val showAdminTab = isTeamAdmin || isPlatformAdmin

    LaunchedEffect(resolvedTeam == null, showAdminTab) {
        if (resolvedTeam == null && currentTab in setOf(NavItem.ROOMS, NavItem.MATERIALS, NavItem.WORKSPACE)) {
            currentTab = NavItem.HOME
        }
        if (!showAdminTab && currentTab == NavItem.ADMIN) {
            currentTab = NavItem.HOME
        }
    }

    LaunchedEffect(activeTeamId, currentUserId, resolvedTeam?.isWorkspaceBlocked()) {
        val teamIdNonNull = activeTeamId ?: return@LaunchedEffect
        val teamNonNull = resolvedTeam ?: return@LaunchedEffect
        if (teamNonNull.isWorkspaceBlocked() || currentUserProfile == null) return@LaunchedEffect
        delay(1500L)
        try {
            val tasks = repository.observeTeamTasks(teamIdNonNull).first()
            val competitions = workspaceRepo.observeCompetitions(teamIdNonNull).first()
            workspaceRepo.checkAndTriggerTeamReminders(
                context = context,
                teamId = teamIdNonNull,
                teamName = teamNonNull.name,
                currentUserId = currentUserId,
                tasks = tasks,
                competitions = competitions
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
        }
    }

    val teamAccent = parseTeamColor(resolvedTeam?.accentColorHex.orEmpty(), ext.accentBlue)
    val defaultAdminSection = if (resolvedTeam != null) "members" else "applications"

    val membershipEntitlementService = remember { MembershipEntitlementService() }
    val showMembershipEntry = membershipEntitlementService.isMembershipScreenVisible()
    var showMembershipScreen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showMembershipScreen || currentTab != NavItem.HOME) {
        if (showMembershipScreen) {
            showMembershipScreen = false
        } else {
            currentTab = NavItem.HOME
        }
    }

    if (showMembershipScreen && showMembershipEntry) {
        MembershipScreen(
            onBack = { showMembershipScreen = false },
            entitlementService = membershipEntitlementService
        )
        return
    }

    val isWorkspaceBlockedView = resolvedTeam != null &&
        resolvedTeam.isWorkspaceBlocked() &&
        currentTab != NavItem.PROFILE &&
        currentTab != NavItem.TEAMS &&
        !(isPlatformAdmin && currentTab == NavItem.ADMIN)

    key(currentUserId, activeTeamId ?: "teamless") {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            if (isWideScreen) {
                // Adaptive Tablet / Desktop Layout with Navigation Rail
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { currentTab = NavItem.TEAMS }
                                    .padding(vertical = 12.dp, horizontal = 6.dp)
                                    .testTag("nav_rail_switch_team_button")
                            ) {
                                if (resolvedTeam != null) {
                                    TeamLogoBadge(team = resolvedTeam, size = 40)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = resolvedTeam.shortCode.ifBlank { resolvedTeam.name.take(4).uppercase() },
                                        color = teamAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1
                                    )
                                } else {
                                    BlackseaLogo(size = 38)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "BSR",
                                        color = ext.accentBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = if (resolvedTeam != null) "Değiştir" else "Takım Seç",
                                    color = ext.textMuted,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        },
                        modifier = Modifier.fillMaxHeight().testTag("adaptive_navigation_rail")
                    ) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = ext.accentBlue,
                            selectedTextColor = ext.accentBlue,
                            unselectedIconColor = ext.textMuted,
                            unselectedTextColor = ext.textMuted,
                            indicatorColor = ext.accentBlueContainer
                        )

                        NavigationRailItem(
                            selected = currentTab == NavItem.HOME,
                            onClick = { currentTab = NavItem.HOME },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Ana Sayfa") },
                            label = { Text("Ana Sayfa", fontSize = 11.sp) },
                            colors = railColors,
                            modifier = Modifier.testTag("nav_rail_home")
                        )

                        if (resolvedTeam != null) {
                            NavigationRailItem(
                                selected = currentTab == NavItem.ROOMS,
                                onClick = { currentTab = NavItem.ROOMS },
                                icon = { Icon(Icons.Default.ChatBubble, contentDescription = "Odalar") },
                                label = { Text("Odalar", fontSize = 11.sp) },
                                colors = railColors,
                                modifier = Modifier.testTag("nav_rail_rooms")
                            )

                            NavigationRailItem(
                                selected = currentTab == NavItem.TEAMS,
                                onClick = { currentTab = NavItem.TEAMS },
                                icon = { Icon(Icons.Default.Groups, contentDescription = "Topluluk") },
                                label = { Text("Topluluk", fontSize = 11.sp) },
                                colors = railColors,
                                modifier = Modifier.testTag("nav_rail_teams")
                            )

                            NavigationRailItem(
                                selected = currentTab == NavItem.MATERIALS,
                                onClick = { currentTab = NavItem.MATERIALS },
                                icon = { Icon(Icons.Default.FolderCopy, contentDescription = "Materyaller") },
                                label = { Text("Materyaller", fontSize = 10.sp, maxLines = 1) },
                                colors = railColors,
                                modifier = Modifier.testTag("nav_rail_materials")
                            )

                            NavigationRailItem(
                                selected = currentTab == NavItem.WORKSPACE,
                                onClick = { currentTab = NavItem.WORKSPACE },
                                icon = { Icon(Icons.Default.PrecisionManufacturing, contentDescription = "Atölye") },
                                label = { Text("Atölye", fontSize = 11.sp) },
                                colors = railColors,
                                modifier = Modifier.testTag("nav_rail_workspace")
                            )
                        } else {
                            NavigationRailItem(
                                selected = currentTab == NavItem.TEAMS,
                                onClick = { currentTab = NavItem.TEAMS },
                                icon = { Icon(Icons.Default.Groups, contentDescription = "Topluluk") },
                                label = { Text("Topluluk", fontSize = 11.sp) },
                                colors = railColors,
                                modifier = Modifier.testTag("nav_rail_teams")
                            )
                        }

                        if (showAdminTab) {
                            val leaderLabel = if (isPlatformAdmin) "Yönetici" else "Yetkili"
                            NavigationRailItem(
                                selected = currentTab == NavItem.ADMIN,
                                onClick = {
                                    adminInitialSection = defaultAdminSection
                                    currentTab = NavItem.ADMIN
                                },
                                icon = { Icon(Icons.Default.Security, contentDescription = leaderLabel) },
                                label = { Text(leaderLabel, fontSize = 11.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ext.adminRedText,
                                    selectedTextColor = ext.adminRedText,
                                    unselectedIconColor = ext.textMuted,
                                    unselectedTextColor = ext.textMuted,
                                    indicatorColor = ext.adminRedSolid.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("nav_rail_admin")
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        NavigationRailItem(
                            selected = currentTab == NavItem.PROFILE,
                            onClick = handleProfileTabClick,
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (inactiveUnreadCount > 0) {
                                            Badge(
                                                containerColor = ext.dangerSolid,
                                                contentColor = Color.White
                                            ) {
                                                Text(
                                                    text = if (inactiveUnreadCount > 9) "9+" else "$inactiveUnreadCount",
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = "Profil")
                                }
                            },
                            label = { Text("Profil", fontSize = 11.sp) },
                            colors = railColors,
                            modifier = Modifier.testTag("nav_rail_profile")
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .consumeWindowInsets(WindowInsets.navigationBars)
                    ) {
                        val isPlayStoreWide = remember(context) {
                            DistributionChannelResolver.isInstalledFromPlayStore(context)
                        }
                        if (!isPlayStoreWide) {
                            ApkDownloadStatusBanner(onOpenDialog = onShowUpdateDialog)
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isWorkspaceBlockedView && resolvedTeam != null) {
                            TeamModerationWarningScreen(
                                team = resolvedTeam,
                                repository = repository,
                                currentUserProfile = effectiveProfile ?: currentUserProfile,
                                canAppeal = activeMembership?.isManagerInTeam() == true,
                                onBackToHub = { currentTab = NavItem.TEAMS }
                            )
                        } else {
                            ScreenContent(
                                currentTab = currentTab,
                                repository = repository,
                                workspaceRepo = workspaceRepo,
                                activeTeam = resolvedTeam,
                                activeMembership = activeMembership,
                                currentUserId = currentUserId,
                                currentUserProfile = effectiveProfile,
                                approvedTeams = approvedTeams,
                                myKnownTeams = myKnownTeams,
                                myMemberships = myMemberships,
                                myTeamApplications = myTeamApplications,
                                watchedTeamIds = watchedTeamIds,
                                accountMembership = accountMembership,
                                isAdmin = showAdminTab,
                                isPlatformAdmin = isPlatformAdmin,
                                updateManager = updateManager,
                                latestRelease = availableUpdate,
                                materialsInitialSection = materialsInitialSection,
                                adminInitialSection = adminInitialSection,
                                workspaceInitialSection = workspaceInitialSection,
                                onShowUpdateDialog = onShowUpdateDialog,
                                selectedRoomIdForNavigation = selectedRoomIdForNavigation,
                                onSelectTeam = { selectActiveTeam(it) },
                                onNavigateToRoom = { roomId ->
                                    selectedRoomIdForNavigation = roomId
                                    currentTab = NavItem.ROOMS
                                },
                                onNavigateToIdeas = {
                                    materialsInitialSection = "ideas"
                                    currentTab = NavItem.MATERIALS
                                },
                                onNavigateToFiles = {
                                    materialsInitialSection = "files"
                                    currentTab = NavItem.MATERIALS
                                },
                                onNavigateToWorkspace = { section ->
                                    workspaceInitialSection = section
                                    currentTab = NavItem.WORKSPACE
                                },
                                onNavigateToAdmin = {
                                    adminInitialSection = defaultAdminSection
                                    currentTab = NavItem.ADMIN
                                },
                                onNavigateToMembership = if (showMembershipEntry) {
                                    { showMembershipScreen = true }
                                } else null,
                                onSwitchTeam = { currentTab = NavItem.TEAMS },
                                onTeamDeleted = {
                                    activeTeamId = activeTeamIds.firstOrNull { it != activeTeamId }
                                    currentTab = NavItem.HOME
                                },
                                onSignOut = onSignOut,
                                accountCount = accountCount,
                                inactiveUnreadCount = inactiveUnreadCount,
                                onOpenAccountSwitcher = onOpenAccountSwitcher,
                                onConfirmDeleteAccount = onConfirmDeleteAccount,
                                onAccountDeleted = onAccountDeleted
                            )
                        }
                        }
                    }
                }
            } else {
                // Standard Mobile Layout with TopAppBar and NavigationBar
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { currentTab = NavItem.TEAMS }
                                        .testTag("app_top_bar_title")
                                ) {
                                    if (resolvedTeam != null) {
                                        TeamLogoBadge(team = resolvedTeam, size = 30)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = resolvedTeam.name.uppercase(),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.4.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (resolvedTeam.shortCode.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = teamAccent.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = resolvedTeam.shortCode,
                                                    color = teamAccent,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        BlackseaLogo(size = 28)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "BLACKSEA ROBOTICS",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.4.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            },
                            actions = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    IconButton(
                                        onClick = { showNotificationsDialog = true },
                                        modifier = Modifier.testTag("top_bar_notifications_button")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (unreadNotificationsCount > 0) {
                                                    Badge(
                                                        containerColor = ext.dangerSolid,
                                                        contentColor = Color.White
                                                    ) {
                                                        Text(
                                                            text = if (unreadNotificationsCount > 9) "9+" else "$unreadNotificationsCount",
                                                            fontSize = 10.sp
                                                        )
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Notifications,
                                                contentDescription = "Bildirimler",
                                                tint = if (unreadNotificationsCount > 0) ext.accentBlue else ext.textMuted
                                            )
                                        }
                                    }

                                    if (showAdminTab) {
                                        val leaderLabel = if (isPlatformAdmin) "Yönetici" else "Yetkili"
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (currentTab == NavItem.ADMIN) ext.adminRedSolid else ext.adminRedSolid.copy(alpha = 0.14f),
                                            border = if (!ext.isDark && currentTab != NavItem.ADMIN) {
                                                BorderStroke(1.dp, ext.adminRedSolid.copy(alpha = 0.25f))
                                            } else null,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    adminInitialSection = defaultAdminSection
                                                    currentTab = if (currentTab == NavItem.ADMIN) NavItem.HOME else NavItem.ADMIN
                                                }
                                                .testTag("top_bar_admin_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Security,
                                                    contentDescription = if (isPlatformAdmin) "Yönetici Paneli" else "Yetkili Öğretmen Paneli",
                                                    tint = if (currentTab == NavItem.ADMIN) Color.White else ext.adminRedText,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = leaderLabel,
                                                    color = if (currentTab == NavItem.ADMIN) Color.White else ext.adminRedText,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        val navBarColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ext.accentBlue,
                            selectedTextColor = ext.accentBlue,
                            unselectedIconColor = ext.textMuted,
                            unselectedTextColor = ext.textMuted,
                            indicatorColor = ext.accentBlueContainer
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = if (ext.isDark) 8.dp else 2.dp
                        ) {
                            NavigationBarItem(
                                selected = currentTab == NavItem.HOME,
                                onClick = { currentTab = NavItem.HOME },
                                icon = { Icon(Icons.Default.Home, contentDescription = "Ana Sayfa") },
                                label = { Text("Ana Sayfa", fontSize = 11.sp) },
                                colors = navBarColors,
                                modifier = Modifier.testTag("nav_home")
                            )

                            if (resolvedTeam != null) {
                                NavigationBarItem(
                                    selected = currentTab == NavItem.ROOMS,
                                    onClick = { currentTab = NavItem.ROOMS },
                                    icon = { Icon(Icons.Default.ChatBubble, contentDescription = "Odalar") },
                                    label = { Text("Odalar", fontSize = 10.sp, maxLines = 1) },
                                    colors = navBarColors,
                                    modifier = Modifier.testTag("nav_rooms")
                                )

                                NavigationBarItem(
                                    selected = currentTab == NavItem.TEAMS,
                                    onClick = { currentTab = NavItem.TEAMS },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = "Topluluk") },
                                    label = { Text("Topluluk", fontSize = 10.sp, maxLines = 1) },
                                    colors = navBarColors,
                                    modifier = Modifier.testTag("nav_teams")
                                )

                                NavigationBarItem(
                                    selected = currentTab == NavItem.MATERIALS,
                                    onClick = { currentTab = NavItem.MATERIALS },
                                    icon = { Icon(Icons.Default.FolderCopy, contentDescription = "Materyaller") },
                                    label = { Text("Materyaller", fontSize = 9.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                    colors = navBarColors,
                                    modifier = Modifier.testTag("nav_materials")
                                )
                            } else {
                                NavigationBarItem(
                                    selected = currentTab == NavItem.TEAMS,
                                    onClick = { currentTab = NavItem.TEAMS },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = "Topluluk") },
                                    label = { Text("Topluluk", fontSize = 10.sp, maxLines = 1) },
                                    colors = navBarColors,
                                    modifier = Modifier.testTag("nav_teams")
                                )
                                if (showAdminTab) {
                                    val leaderLabel = if (isPlatformAdmin) "Yönetici" else "Yetkili"
                                    NavigationBarItem(
                                        selected = currentTab == NavItem.ADMIN,
                                        onClick = {
                                            adminInitialSection = defaultAdminSection
                                            currentTab = NavItem.ADMIN
                                        },
                                        icon = { Icon(Icons.Default.Security, contentDescription = leaderLabel) },
                                        label = { Text(leaderLabel, fontSize = 10.sp, maxLines = 1) },
                                        colors = navBarColors,
                                        modifier = Modifier.testTag("nav_admin")
                                    )
                                }
                            }

                            NavigationBarItem(
                                selected = currentTab == NavItem.PROFILE,
                                onClick = handleProfileTabClick,
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (inactiveUnreadCount > 0) {
                                                Badge(
                                                    containerColor = ext.dangerSolid,
                                                    contentColor = Color.White
                                                ) {
                                                    Text(
                                                        text = if (inactiveUnreadCount > 9) "9+" else "$inactiveUnreadCount",
                                                        fontSize = 9.sp
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = "Profil")
                                    }
                                },
                                label = { Text("Profil", fontSize = 11.sp) },
                                colors = navBarColors,
                                modifier = Modifier.testTag("nav_profile")
                            )
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        val isPlayStoreMobile = remember(context) {
                            DistributionChannelResolver.isInstalledFromPlayStore(context)
                        }
                        if (!isPlayStoreMobile) {
                            ApkDownloadStatusBanner(onOpenDialog = onShowUpdateDialog)
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (isWorkspaceBlockedView && resolvedTeam != null) {
                            TeamModerationWarningScreen(
                                team = resolvedTeam,
                                repository = repository,
                                currentUserProfile = effectiveProfile ?: currentUserProfile,
                                canAppeal = activeMembership?.isManagerInTeam() == true,
                                onBackToHub = { currentTab = NavItem.TEAMS }
                            )
                        } else {
                            ScreenContent(
                                currentTab = currentTab,
                                repository = repository,
                                workspaceRepo = workspaceRepo,
                                activeTeam = resolvedTeam,
                                activeMembership = activeMembership,
                                currentUserId = currentUserId,
                                currentUserProfile = effectiveProfile,
                                approvedTeams = approvedTeams,
                                myKnownTeams = myKnownTeams,
                                myMemberships = myMemberships,
                                myTeamApplications = myTeamApplications,
                                watchedTeamIds = watchedTeamIds,
                                accountMembership = accountMembership,
                                isAdmin = showAdminTab,
                                isPlatformAdmin = isPlatformAdmin,
                                updateManager = updateManager,
                                latestRelease = availableUpdate,
                                materialsInitialSection = materialsInitialSection,
                                adminInitialSection = adminInitialSection,
                                workspaceInitialSection = workspaceInitialSection,
                                onShowUpdateDialog = onShowUpdateDialog,
                                selectedRoomIdForNavigation = selectedRoomIdForNavigation,
                                onSelectTeam = { selectActiveTeam(it) },
                                onNavigateToRoom = { roomId ->
                                    selectedRoomIdForNavigation = roomId
                                    currentTab = NavItem.ROOMS
                                },
                                onNavigateToIdeas = {
                                    materialsInitialSection = "ideas"
                                    currentTab = NavItem.MATERIALS
                                },
                                onNavigateToFiles = {
                                    materialsInitialSection = "files"
                                    currentTab = NavItem.MATERIALS
                                },
                                onNavigateToWorkspace = { section ->
                                    workspaceInitialSection = section
                                    currentTab = NavItem.WORKSPACE
                                },
                                onNavigateToAdmin = {
                                    adminInitialSection = defaultAdminSection
                                    currentTab = NavItem.ADMIN
                                },
                                onNavigateToMembership = if (showMembershipEntry) {
                                    { showMembershipScreen = true }
                                } else null,
                                onSwitchTeam = { currentTab = NavItem.TEAMS },
                                onTeamDeleted = {
                                    activeTeamId = activeTeamIds.firstOrNull { it != activeTeamId }
                                    currentTab = NavItem.HOME
                                },
                                onSignOut = onSignOut,
                                accountCount = accountCount,
                                inactiveUnreadCount = inactiveUnreadCount,
                                unreadNotificationsCount = unreadNotificationsCount,
                                onOpenNotifications = { showNotificationsDialog = true },
                                onOpenAccountSwitcher = onOpenAccountSwitcher,
                                onConfirmDeleteAccount = onConfirmDeleteAccount,
                                onAccountDeleted = onAccountDeleted
                            )
                        }
                        }
                    }
                }
            }

            if (showNotificationsDialog) {
                TeamNotificationsDialog(
                    notifications = visibleNotifications,
                    currentUserId = currentUserId,
                    locallyReadIds = locallyReadIds,
                    availableUpdate = availableUpdate,
                    isUpdateRead = !hasUnreadUpdate,
                    onUpdateClick = { release ->
                        readUpdateTag = release.tagName
                        showNotificationsDialog = false
                        onShowUpdateDialog(release)
                    },
                    onDismiss = { showNotificationsDialog = false },
                    onMarkAsRead = { notifId ->
                        locallyReadIds = locallyReadIds + notifId
                        val target = visibleNotifications.firstOrNull { it.id == notifId }
                        val isShared = target != null && target.recipientUserId != currentUserId
                        scope.launch {
                            repository.markNotificationAsRead(notifId, currentUserId, isShared = isShared)
                        }
                    },
                    onNotificationClick = { notif ->
                        showNotificationsDialog = false
                        navigateForNotification(
                            type = notif.type,
                            roomId = notif.targetRoomId,
                            targetTeamId = notif.effectiveTeamId(),
                            deepLink = notif.deepLink
                        )
                    },
                    onSaveCategorySettings = { updated ->
                        scope.launch {
                            repository.saveNotificationSettings(currentUserId, updated)
                        }
                    },
                    onMarkAllAsRead = {
                        if (availableUpdate != null) {
                            readUpdateTag = availableUpdate.tagName
                        }
                        val allIds = visibleNotifications.map { it.id }.filter { it.isNotBlank() }.toSet()
                        val personalIds = visibleNotifications
                            .filter { it.recipientUserId == currentUserId && it.id.isNotBlank() }
                            .map { it.id }
                            .toSet()
                        locallyReadIds = locallyReadIds + allIds
                        scope.launch {
                            repository.markAllNotificationsAsRead(
                                userId = currentUserId,
                                notificationIds = allIds.toList(),
                                personalNotificationIds = personalIds
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ScreenContent(
    currentTab: NavItem,
    repository: BlackseaRepository,
    workspaceRepo: WorkspaceRepository,
    activeTeam: TeamInfo?,
    activeMembership: TeamMembership?,
    currentUserId: String,
    currentUserProfile: UserProfile?,
    approvedTeams: List<TeamInfo>,
    myKnownTeams: List<TeamInfo>,
    myMemberships: List<TeamMembership>,
    myTeamApplications: List<TeamInfo>,
    watchedTeamIds: Set<String>,
    accountMembership: com.example.membership.AccountMembership? = null,
    isAdmin: Boolean,
    isPlatformAdmin: Boolean,
    updateManager: com.example.update.AppUpdateManager? = null,
    latestRelease: com.example.update.AppReleaseInfo? = null,
    materialsInitialSection: String = "files",
    adminInitialSection: String = "members",
    workspaceInitialSection: String = "tasks",
    onShowUpdateDialog: (com.example.update.AppReleaseInfo) -> Unit = {},
    selectedRoomIdForNavigation: String,
    onSelectTeam: (String) -> Unit = {},
    onNavigateToRoom: (String) -> Unit,
    onNavigateToIdeas: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToWorkspace: (String) -> Unit = {},
    onNavigateToAdmin: () -> Unit = {},
    onNavigateToMembership: (() -> Unit)? = null,
    onSwitchTeam: () -> Unit = {},
    onTeamDeleted: () -> Unit = onSwitchTeam,
    accountCount: Int = 1,
    inactiveUnreadCount: Int = 0,
    unreadNotificationsCount: Int = 0,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenAccountSwitcher: (() -> Unit)? = null,
    onConfirmDeleteAccount: () -> Unit = {},
    onSignOut: () -> Unit,
    onAccountDeleted: () -> Unit = onSignOut
) {
    AnimatedContent(
        targetState = currentTab,
        transitionSpec = {
            fadeIn(animationSpec = tween(140)) togetherWith fadeOut(animationSpec = tween(140))
        },
        label = "screen_transition"
    ) { targetTab ->
        when (targetTab) {
            NavItem.HOME -> HomeScreen(
                repository = repository,
                currentUserProfile = currentUserProfile,
                activeTeam = activeTeam,
                workspaceRepo = workspaceRepo,
                currentUserId = currentUserId,
                approvedTeams = approvedTeams,
                myKnownTeams = myKnownTeams,
                myMemberships = myMemberships,
                myTeamApplications = myTeamApplications,
                watchedTeamIds = watchedTeamIds,
                isPlatformAdmin = isPlatformAdmin,
                onSelectTeam = onSelectTeam,
                onNavigateToPlatformAdmin = onNavigateToAdmin,
                onNavigateToRoom = onNavigateToRoom,
                onNavigateToIdeas = onNavigateToIdeas,
                onNavigateToFiles = onNavigateToFiles,
                onNavigateToAdmin = onNavigateToAdmin,
                onNavigateToWorkspace = onNavigateToWorkspace,
                onSwitchTeam = onSwitchTeam
            )
            NavItem.ROOMS -> activeTeam?.let { team ->
                RoomsScreen(
                    repository = repository,
                    currentUserProfile = currentUserProfile,
                    activeTeam = team,
                    initialRoomId = selectedRoomIdForNavigation
                )
            }
            NavItem.TEAMS -> TeamsScreen(
                currentUserId = currentUserId,
                currentUserProfile = currentUserProfile,
                activeTeamId = activeTeam?.id,
                approvedTeams = approvedTeams,
                myKnownTeams = myKnownTeams,
                myMemberships = myMemberships,
                myTeamApplications = myTeamApplications,
                watchedTeamIds = watchedTeamIds,
                repository = repository,
                onSelectTeam = onSelectTeam,
                accountMembership = accountMembership
            )
            NavItem.MATERIALS -> activeTeam?.let { team ->
                MaterialsScreen(
                    repository = repository,
                    currentUserProfile = currentUserProfile,
                    activeTeam = team,
                    initialSectionKey = materialsInitialSection
                )
            }
            NavItem.WORKSPACE -> activeTeam?.let { team ->
                WorkspaceHubScreen(
                    workspaceRepo = workspaceRepo,
                    repository = repository,
                    activeTeam = team,
                    currentUserProfile = currentUserProfile,
                    isManager = isAdmin,
                    initialSectionKey = workspaceInitialSection
                )
            }
            NavItem.ADMIN -> AdminScreen(
                repository = repository,
                currentUserProfile = currentUserProfile,
                activeTeam = activeTeam,
                isPlatformAdmin = isPlatformAdmin,
                updateManager = updateManager,
                latestRelease = latestRelease,
                initialSectionKey = adminInitialSection,
                onShowUpdateDialog = onShowUpdateDialog,
                onTeamDeleted = onTeamDeleted
            )
            NavItem.PROFILE -> ProfileScreen(
                currentUserProfile = currentUserProfile,
                activeTeam = activeTeam,
                activeMembership = activeMembership,
                repository = repository,
                workspaceRepo = workspaceRepo,
                updateManager = updateManager,
                onShowUpdateDialog = onShowUpdateDialog,
                onNavigateToAdmin = onNavigateToAdmin,
                onNavigateToMembership = onNavigateToMembership,
                onOpenProjects = { onNavigateToWorkspace("robot_lab") },
                onOpenLeaderboard = { onNavigateToWorkspace("leaderboard") },
                onSwitchTeam = onSwitchTeam,
                accountCount = accountCount,
                inactiveUnreadCount = inactiveUnreadCount,
                unreadNotificationsCount = unreadNotificationsCount,
                onOpenNotifications = onOpenNotifications,
                onOpenAccountSwitcher = onOpenAccountSwitcher,
                onConfirmDeleteAccount = onConfirmDeleteAccount,
                onSignOut = onSignOut,
                onAccountDeleted = onAccountDeleted
            )
        }
    }
}

@Composable
fun TeamNotificationsDialog(
    notifications: List<TeamNotification>,
    currentUserId: String,
    locallyReadIds: Set<String>,
    availableUpdate: com.example.update.AppReleaseInfo? = null,
    isUpdateRead: Boolean = false,
    onUpdateClick: (com.example.update.AppReleaseInfo) -> Unit = {},
    onDismiss: () -> Unit,
    onMarkAsRead: (String) -> Unit,
    onNotificationClick: (TeamNotification) -> Unit = {},
    onSaveCategorySettings: (NotificationCategorySettings) -> Unit = {},
    onMarkAllAsRead: () -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val areSystemNotificationsEnabled = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    var selectedCategory by remember { mutableStateOf(NotificationCategoryKey.ALL) }
    var showPrefsDialog by remember { mutableStateOf(false) }
    var categorySettings by remember(currentUserId) {
        mutableStateOf(NotificationPreferences.getSettings(context, currentUserId))
    }

    val filteredNotifications = remember(notifications, selectedCategory) {
        if (selectedCategory == NotificationCategoryKey.ALL) {
            notifications
        } else {
            notifications.filter { NotificationCategoryKey.categoryForType(it.type) == selectedCategory }
        }
    }
    val showUpdateItem = availableUpdate != null &&
        (selectedCategory == NotificationCategoryKey.ALL || selectedCategory == NotificationCategoryKey.UPDATES)

    val unreadCount = remember(notifications, locallyReadIds, availableUpdate, isUpdateRead) {
        notifications.count { notif ->
            !notif.isReadBy(currentUserId) && !locallyReadIds.contains(notif.id)
        } + if (availableUpdate != null && !isUpdateRead) 1 else 0
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .height(580.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            tonalElevation = 4.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Fixed Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.accentBlueContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Bildirimler",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (unreadCount > 0) "$unreadCount okunmamış" else "Hepsi okundu",
                                fontSize = 11.sp,
                                color = if (unreadCount > 0) ext.accentBlue else ext.textMuted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { showPrefsDialog = true },
                            modifier = Modifier.testTag("notification_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Bildirim Tercihleri",
                                tint = ext.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (unreadCount > 0) {
                            Button(
                                onClick = onMarkAllAsRead,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.accentBlueContainer,
                                    contentColor = ext.accentBlue
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(imageVector = Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tümünü Oku", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Category Filter Chips
                Spacer(modifier = Modifier.height(10.dp))
                val categoryOptions = listOf(
                    NotificationCategoryKey.ALL,
                    NotificationCategoryKey.TASKS,
                    NotificationCategoryKey.CALENDAR,
                    NotificationCategoryKey.INVENTORY,
                    NotificationCategoryKey.CHAT,
                    NotificationCategoryKey.ANNOUNCEMENTS,
                    NotificationCategoryKey.SYSTEM,
                    NotificationCategoryKey.UPDATES
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categoryOptions.forEach { catKey ->
                        val selected = selectedCategory == catKey
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = catKey },
                            label = {
                                Text(
                                    text = NotificationCategoryKey.displayName(catKey),
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ext.accentBlueSolid,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("notif_filter_$catKey")
                        )
                    }
                }

                // System Notification Warning Banner (If system blocked)
                if (!areSystemNotificationsEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ext.dangerContainer,
                        border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = ext.dangerText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sistem Bildirimleri Kapalı",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.dangerText
                                )
                                Text(
                                    text = "Cihaz ayarlarından bildirimlere izin verin.",
                                    fontSize = 10.sp,
                                    color = ext.textSecondary
                                )
                            }
                            TextButton(
                                onClick = {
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
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Ayarlarda Aç", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable List area locked with weight(1f) to prevent any jittering
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (filteredNotifications.isEmpty() && !showUpdateItem) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = ext.textMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (selectedCategory == NotificationCategoryKey.ALL) "Henüz yeni bir bildirim yok." else "Bu kategoride bildirim yok.",
                                    fontSize = 13.sp,
                                    color = ext.textSecondary
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showUpdateItem && availableUpdate != null) {
                                item(key = "app_update_${availableUpdate.tagName}") {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onUpdateClick(availableUpdate) }
                                            .testTag("notification_update_card"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isUpdateRead) ext.cardBorder else ext.emeraldText.copy(alpha = 0.5f)
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isUpdateRead) {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (ext.isDark) 0.5f else 0.65f)
                                            } else {
                                                ext.emeraldSolid.copy(alpha = if (ext.isDark) 0.2f else 0.12f)
                                            }
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = ext.emeraldText.copy(alpha = 0.16f),
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.SystemUpdate,
                                                        contentDescription = "Yeni Güncelleme",
                                                        tint = ext.emeraldText,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Yeni Güncelleme Mevcut: v${availableUpdate.versionName}",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .padding(end = 8.dp)
                                                    )
                                                    if (!isUpdateRead) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = ext.emeraldText,
                                                            modifier = Modifier.size(8.dp)
                                                        ) {}
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "Sürümü incelemek ve güncellemek için dokunun.",
                                                    fontSize = 12.sp,
                                                    color = ext.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            itemsIndexed(
                                items = filteredNotifications,
                                key = { index, notif -> "${notif.id.ifBlank { "notif" }}_$index" }
                            ) { _, notif ->
                                val isRead = notif.isReadBy(currentUserId) || locallyReadIds.contains(notif.id)
                                val (notifIcon, notifTint) = when (notif.type.lowercase()) {
                                    "broadcast", "announcement", "team_resumed" -> Pair(Icons.Default.Campaign, ext.amberText)
                                    "update" -> Pair(Icons.Default.SystemUpdate, ext.emeraldText)
                                    "task", "task_assigned", "task_updated", "task_overdue" -> Pair(
                                        Icons.AutoMirrored.Filled.Assignment,
                                        if (notif.type.equals("task_overdue", true)) ext.dangerText else ext.accentBlue
                                    )
                                    "calendar_event", "competition_reminder" -> Pair(Icons.Default.CalendarMonth, ext.amberText)
                                    "low_stock" -> Pair(Icons.Default.Inventory2, ext.dangerText)
                                    "idea", "comment" -> Pair(Icons.Default.Lightbulb, ext.amberText)
                                    "file" -> Pair(Icons.Default.Folder, if (ext.isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9))
                                    "new_member", "member_pending", "member_approved" -> Pair(Icons.Default.GroupAdd, ext.emeraldText)
                                    "support_ticket", "support_reply" -> Pair(Icons.Default.SupportAgent, ext.accentBlue)
                                    "team_suspended", "access_revoked" -> Pair(Icons.Default.Block, ext.dangerText)
                                    "team_under_review" -> Pair(Icons.Default.ReportProblem, ext.amberText)
                                    "team_appeal" -> Pair(Icons.Default.Gavel, ext.accentBlue)
                                    else -> Pair(Icons.Default.ChatBubble, ext.accentBlue)
                                }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!isRead && notif.id.isNotBlank()) {
                                                onMarkAsRead(notif.id)
                                            }
                                            onNotificationClick(notif)
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (isRead) ext.cardBorder else ext.accentBlue.copy(alpha = 0.35f)),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isRead) {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (ext.isDark) 0.5f else 0.65f)
                                        } else {
                                            ext.accentBlueContainer.copy(alpha = if (ext.isDark) 0.45f else 0.7f)
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = notifTint.copy(alpha = 0.16f),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = notifIcon,
                                                    contentDescription = null,
                                                    tint = notifTint,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = notif.title,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isRead) FontWeight.Medium else FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp)
                                                )
                                                if (!isRead) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = ext.accentBlue,
                                                        modifier = Modifier.size(8.dp)
                                                    ) {}
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = notif.effectiveBody(),
                                                fontSize = 12.sp,
                                                color = ext.textSecondary
                                            )
                                            if (notif.senderName.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Gönderen: ${notif.senderName}",
                                                    fontSize = 10.sp,
                                                    color = ext.textMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Fixed Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Kapat", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (showPrefsDialog) {
        AlertDialog(
            onDismissRequest = { showPrefsDialog = false },
            title = { Text("Bildirim Tercihleri", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Hangi kategorilerden cihaz bildirimi almak istediğinizi seçebilirsiniz:",
                        fontSize = 12.sp,
                        color = ext.textSecondary
                    )
                    NotificationPrefRow("Görev & Hatırlatmalar", categorySettings.tasksEnabled) { checked ->
                        categorySettings = categorySettings.copy(tasksEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Takvim & Yarışma", categorySettings.calendarEnabled) { checked ->
                        categorySettings = categorySettings.copy(calendarEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Envanter & Kritik Stok", categorySettings.inventoryEnabled) { checked ->
                        categorySettings = categorySettings.copy(inventoryEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Sohbet & Dosya", categorySettings.chatEnabled) { checked ->
                        categorySettings = categorySettings.copy(chatEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Duyurular & Takım", categorySettings.announcementsEnabled) { checked ->
                        categorySettings = categorySettings.copy(announcementsEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Sistem Duyuruları", categorySettings.systemEnabled) { checked ->
                        categorySettings = categorySettings.copy(systemEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                    NotificationPrefRow("Uygulama Güncellemeleri", categorySettings.updatesEnabled) { checked ->
                        categorySettings = categorySettings.copy(updatesEnabled = checked)
                        NotificationPreferences.saveSettings(context, currentUserId, categorySettings)
                        onSaveCategorySettings(categorySettings)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPrefsDialog = false }) {
                    Text("Tamam")
                }
            }
        )
    }
}

@Composable
private fun NotificationPrefRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
