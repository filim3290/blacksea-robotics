package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.BlackseaRepository
import com.example.data.GamificationRepository
import com.example.data.RecentLoginRequiredException
import com.example.data.WorkspaceRepository
import com.example.model.DefaultAchievements
import com.example.model.LegalDocumentType
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.model.UserGrowthStats
import com.example.model.UserProfile
import com.example.model.XpRuleConfig
import com.example.model.buildUserProjectPortfolio
import com.example.model.computeLevelInfo
import com.example.model.evaluateEarnedAchievementIds
import com.example.ui.components.AppUpdatesCard
import com.example.ui.components.BadgesShowcaseCard
import com.example.ui.components.BlockedUsersDialog
import com.example.ui.components.DigitalCardExtrasSection
import com.example.ui.components.EditDigitalProfileDialog
import com.example.ui.components.EditProfileDialog
import com.example.ui.components.LegalDocumentReaderDialog
import com.example.ui.components.PersonalGrowthStatsCard
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.AvatarPickerDialog
import com.example.ui.components.ProjectPortfolioCard
import com.example.ui.components.RecentXpActivityCard
import com.example.ui.components.TeamBadge
import com.example.ui.components.TeamLogoBadge
import com.example.ui.components.TermsOfUseDialog
import com.example.ui.components.UserAvatarImage
import com.example.ui.components.UserRolesRow
import com.example.ui.components.parseTeamColor
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    currentUserProfile: UserProfile?,
    activeTeam: TeamInfo? = TeamInfo.mainBlackseaTeam(),
    activeMembership: TeamMembership? = null,
    repository: BlackseaRepository? = null,
    workspaceRepo: WorkspaceRepository? = null,
    updateManager: com.example.update.AppUpdateManager? = null,
    onShowUpdateDialog: (com.example.update.AppReleaseInfo) -> Unit = {},
    onNavigateToAdmin: () -> Unit = {},
    onNavigateToMembership: (() -> Unit)? = null,
    onOpenProjects: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    onSwitchTeam: () -> Unit = {},
    accountCount: Int = 1,
    inactiveUnreadCount: Int = 0,
    unreadNotificationsCount: Int = 0,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenAccountSwitcher: (() -> Unit)? = null,
    onConfirmDeleteAccount: () -> Unit = {},
    onSignOut: () -> Unit,
    onAccountDeleted: () -> Unit = onSignOut,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var showEditDialog by remember { mutableStateOf(false) }
    var showEditDigitalProfileDialog by remember { mutableStateOf(false) }
    var showSignOutConfirmation by remember { mutableStateOf(false) }
    var showLeaveTeamStep1 by remember { mutableStateOf(false) }
    var showLeaveTeamStep2 by remember { mutableStateOf(false) }
    var isLeavingTeam by remember { mutableStateOf(false) }
    var showDeleteStep1 by remember { mutableStateOf(false) }
    var showDeleteStep2 by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var showBlockedUsersDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var activeLegalDocToRead by remember { mutableStateOf<LegalDocumentType?>(null) }
    var isUpdatingOptionalPref by remember { mutableStateOf(false) }
    var showAvatarPickerDialog by remember { mutableStateOf(false) }
    var isSavingAvatar by remember { mutableStateOf(false) }

    val knownMemberships by remember(repository, activeTeam?.id) {
        if (repository != null && activeTeam != null) {
            repository.observeTeamMemberships(activeTeam.id)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val gamificationRepo = remember(repository) {
        repository?.let { GamificationRepository(it) }
    }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val activeTeamId = activeTeam?.id?.ifBlank { PLATFORM_MAIN_TEAM_ID } ?: PLATFORM_MAIN_TEAM_ID

    val digitalProfile by remember(gamificationRepo, currentUid) {
        if (gamificationRepo != null && currentUid.isNotBlank()) {
            gamificationRepo.observeDigitalProfile(currentUid)
        } else {
            flowOf(null)
        }
    }.collectAsState(initial = null)
    val xpConfig by remember(gamificationRepo) {
        gamificationRepo?.observeXpRuleConfig() ?: flowOf(XpRuleConfig())
    }.collectAsState(initial = XpRuleConfig())
    val userXpTx by remember(gamificationRepo, currentUid) {
        if (gamificationRepo != null && currentUid.isNotBlank()) {
            gamificationRepo.observeUserXpTransactions(currentUid, 120L)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val achievementCatalog by remember(gamificationRepo) {
        gamificationRepo?.observeAchievementCatalog() ?: flowOf(DefaultAchievements.ALL)
    }.collectAsState(initial = DefaultAchievements.ALL)
    val userAchievements by remember(gamificationRepo, currentUid) {
        if (gamificationRepo != null && currentUid.isNotBlank()) {
            gamificationRepo.observeUserAchievements(currentUid)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val teamProjects by remember(workspaceRepo, activeTeam?.id) {
        if (workspaceRepo != null && activeTeam != null) {
            workspaceRepo.observeRobotProjects(activeTeamId)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val teamTasks by remember(repository, activeTeam?.id) {
        if (repository != null && activeTeam != null) {
            repository.observeTeamTasks(activeTeamId)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val isAdmin = activeMembership?.isManagerInTeam() == true || currentUserProfile?.isPlatformManagerAccount() == true
    val activeSubTeam = activeMembership?.subTeam?.ifBlank { currentUserProfile?.team }
        ?: (currentUserProfile?.team ?: TeamType.GENERAL.displayName)
    val activeRoles = activeMembership?.roles?.ifEmpty { currentUserProfile?.roles.orEmpty() }
        ?: currentUserProfile?.roles.orEmpty().ifEmpty { listOf(currentUserProfile?.role ?: "Takım Üyesi") }
    val teamAccent = parseTeamColor(activeTeam?.accentColorHex.orEmpty(), ext.accentBlue)
    val canLeaveCurrentTeam = repository != null && activeTeam != null && activeMembership != null
    val blockedUserIds = currentUserProfile?.blockedUserIds.orEmpty()

    val portfolioItems = remember(currentUid, teamProjects, teamTasks) {
        buildUserProjectPortfolio(currentUid, teamProjects, teamTasks)
    }
    val totalXp = remember(userXpTx) { userXpTx.sumOf { it.amount }.coerceAtLeast(0) }
    val teamXp = remember(userXpTx, activeTeamId) {
        userXpTx.filter { it.teamId == activeTeamId }.sumOf { it.amount }.coerceAtLeast(0)
    }
    val levelInfo = remember(totalXp, xpConfig) { computeLevelInfo(totalXp, xpConfig) }
    val growthStats = remember(totalXp, teamXp, teamTasks, teamProjects, currentUid, digitalProfile, userXpTx) {
        val completedTaskCount = teamTasks.count {
            currentUid in it.effectiveAssigneeIds() && TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE
        }
        val joinedProjCount = portfolioItems.size
        val ledProjCount = teamProjects.count { it.leadUserId == currentUid }
        val eventXpCount = userXpTx.count { it.sourceType == "event_participation" && it.amount > 0 }
        val compXpCount = userXpTx.count { it.sourceType == "competition_participation" && it.amount > 0 }
        val kbXpCount = userXpTx.count { it.sourceType == "kb_approved" && it.amount > 0 }
        UserGrowthStats(
            totalXp = totalXp,
            teamXp = teamXp,
            completedTasks = completedTaskCount,
            joinedProjects = joinedProjCount,
            ledProjects = ledProjCount,
            completedTrainings = digitalProfile?.completedTrainingsCount ?: 0,
            approvedKbContents = kbXpCount,
            eventsParticipated = eventXpCount,
            competitionsParticipated = compXpCount
        )
    }
    val earnedBadgeIds = remember(userAchievements, growthStats) {
        evaluateEarnedAchievementIds(
            stats = growthStats,
            existingIds = userAchievements.map { it.achievementId }.toSet()
        )
    }
    val joinDateMs = digitalProfile?.joinedAt?.toDate()?.time
        ?: activeMembership?.createdAt?.toDate()?.time
        ?: currentUserProfile?.createdAt?.toDate()?.time
        ?: 0L

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("profile_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // User Profile Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, ext.cardBorder),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (onOpenAccountSwitcher != null) {
                    val switchLabel = currentUserProfile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                        ?: currentUserProfile?.getFullName()?.takeIf { it.isNotBlank() }
                        ?: currentUserProfile?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                        ?: "Hesaplarım"
                    com.example.ui.components.ProfileAccountSwitcherPill(
                        label = switchLabel,
                        inactiveUnreadCount = inactiveUnreadCount,
                        accountCount = accountCount,
                        onClick = onOpenAccountSwitcher
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .clickable(enabled = repository != null && currentUserProfile != null) {
                            showAvatarPickerDialog = true
                        }
                        .testTag("profile_avatar_button"),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    UserAvatarImage(
                        photoUrl = currentUserProfile?.photoUrl,
                        fallbackInitial = currentUserProfile?.getFullName()?.take(1)?.uppercase() ?: "U",
                        contentDescription = "Profil resmi seç",
                        size = 80.dp,
                        initialFontSize = 30.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    if (repository != null && currentUserProfile != null) {
                        Surface(
                            shape = CircleShape,
                            color = ext.accentBlueSolid,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Profil resmini değiştir",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = currentUserProfile?.getFullName() ?: "Takım Üyesi",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (currentUserProfile?.username?.isNotBlank() == true) {
                    Text(
                        text = "@${currentUserProfile.username}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = ext.accentBlue
                    )
                }

                Text(
                    text = currentUserProfile?.email ?: "",
                    fontSize = 13.sp,
                    color = ext.textSecondary
                )

                if (activeTeam != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeamBadge(teamName = activeSubTeam)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    UserRolesRow(roles = activeRoles)
                } else if (currentUserProfile?.isPlatformManagerAccount() == true) {
                    Spacer(modifier = Modifier.height(10.dp))
                    UserRolesRow(roles = listOf("Platform Yöneticisi"))
                }

                Spacer(modifier = Modifier.height(14.dp))
                DigitalCardExtrasSection(
                    levelInfo = levelInfo,
                    digitalProfile = digitalProfile,
                    joinDateMs = joinDateMs,
                    onEditDigitalProfile = { showEditDigitalProfileDialog = true }
                )

                if (repository != null && currentUserProfile != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_edit_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentBlue)
                    ) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (activeTeam != null) "Profili ve Ekibi Düzenle" else "Profili Düzenle",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (isAdmin) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onNavigateToAdmin,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.adminRedSolid,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_admin_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (currentUserProfile?.isPlatformManagerAccount() == true) {
                                "Yönetici Paneline Git"
                            } else {
                                "Yetkili Öğretmen Paneline Git"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (repository != null && currentUid.isNotBlank()) {
            PersonalGrowthStatsCard(
                stats = growthStats,
                earnedBadgesCount = earnedBadgeIds.size,
                onOpenLeaderboard = onOpenLeaderboard
            )
            BadgesShowcaseCard(
                catalog = achievementCatalog,
                earnedIds = earnedBadgeIds
            )
            if (activeTeam != null) {
                ProjectPortfolioCard(
                    items = portfolioItems,
                    onOpenProjects = onOpenProjects
                )
            }
            RecentXpActivityCard(transactions = userXpTx)
        }

        if (onOpenNotifications != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNotifications)
                    .testTag("profile_notification_center_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ext.accentBlueContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Bildirim Merkezi",
                                tint = ext.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bildirim Merkezi & Ayarlar",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (unreadNotificationsCount > 0) {
                                "$unreadNotificationsCount okunmamış bildirim"
                            } else {
                                "Bildirimleri görüntüle ve kategori ayarlarını yönet"
                            },
                            fontSize = 11.sp,
                            color = if (unreadNotificationsCount > 0) ext.accentBlue else ext.textSecondary
                        )
                    }
                    if (unreadNotificationsCount > 0) {
                        Badge(
                            containerColor = ext.dangerSolid,
                            contentColor = Color.White
                        ) {
                            Text(
                                text = if (unreadNotificationsCount > 99) "99+" else "$unreadNotificationsCount",
                                fontSize = 11.sp
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Aç",
                        tint = ext.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Active Team & Switcher Card (or Teamless Card)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ext.cardBorder),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeTeam == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.accentBlueContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = "Aktif Takım Yok",
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Aktif Takım Yok",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Bir takıma katılabilir veya yeni takım oluşturabilirsiniz.",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSwitchTeam,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_switch_team_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentBlue)
                    ) {
                        Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Takım Seç / Katıl", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TeamLogoBadge(team = activeTeam, size = 44)
                            Column {
                                Text(
                                    text = "Aktif Çalışma Takımı",
                                    fontSize = 11.sp,
                                    color = ext.textMuted
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = activeTeam.name.ifBlank { "BlackSea Robotics" },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (activeTeam.shortCode.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = teamAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = activeTeam.shortCode,
                                                color = teamAccent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (activeTeam.schoolName.isNotBlank() || activeTeam.city.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = teamAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(text = "Kurum / Okul ve Şehir", fontSize = 11.sp, color = ext.textMuted)
                                Text(
                                    text = listOf(activeTeam.schoolName, activeTeam.city).filter { it.isNotBlank() }.joinToString(" • "),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (activeTeam.competition.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = ext.amberText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(text = "Yarışma / Alan", fontSize = 11.sp, color = ext.textMuted)
                                Text(
                                    text = activeTeam.competition,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val bannerQuote = activeTeam.motto.ifBlank { activeTeam.description }
                    if (bannerQuote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = bannerQuote,
                                color = ext.amberText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSwitchTeam,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_switch_team_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = teamAccent)
                    ) {
                        Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Takım Değiştir / Tüm Takımlar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    if (canLeaveCurrentTeam) {
                        OutlinedButton(
                            onClick = { showLeaveTeamStep1 = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("leave_team_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.dangerText)
                        ) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ekipten Ayrıl (Takım Kaydımı Sil)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // App Updates & Version Card
        val mgr = updateManager ?: remember { com.example.update.AppUpdateManager(context) }
        AppUpdatesCard(
            updateManager = mgr,
            onShowUpdateDialog = onShowUpdateDialog
        )

        com.example.ui.components.SupportCenterButtonCard(
            currentUserProfile = currentUserProfile,
            teamId = activeTeam?.id ?: PLATFORM_MAIN_TEAM_ID,
            teamName = activeTeam?.name ?: "BlackSea Robotics",
            userSubTeam = if (activeTeam != null) activeSubTeam else "Genel Kullanıcı",
            repository = repository,
            updateManager = mgr
        )

        if (onNavigateToMembership != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clickable(onClick = onNavigateToMembership)
                    .testTag("profile_membership_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ext.accentBlueContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "Üyelik",
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text(
                            text = "Üyelik",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = ext.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Security, Blocking & Legal Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ext.cardBorder),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = ext.accentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Güvenlik & Yasal Bilgiler",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (repository != null) {
                    OutlinedButton(
                        onClick = { showBlockedUsersDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_blocked_users_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Engellenen Kullanıcılar (${blockedUserIds.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_privacy_policy_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gizlilik Politikası", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { showTermsDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_terms_of_use_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kullanım Koşulları", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { activeLegalDocToRead = LegalDocumentType.COMMUNITY_RULES },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_community_rules_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Topluluk ve Çocuk Güvenliği Kuralları", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { activeLegalDocToRead = LegalDocumentType.ACCOUNT_DELETION_GUIDE },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_account_deletion_guide_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hesap ve Veri Silme Yönergesi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                if (repository != null && currentUid.isNotBlank()) {
                    HorizontalDivider(color = ext.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = "İsteğe Bağlı Deneyim İyileştirme Tercihi",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Açık rıza niteliğindedir; istediğiniz zaman geri alabilirsiniz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary
                            )
                        }
                        Switch(
                            checked = currentUserProfile?.legalOptionalOptIn == true,
                            enabled = !isUpdatingOptionalPref,
                            onCheckedChange = { newValue ->
                                isUpdatingOptionalPref = true
                                scope.launch {
                                    val res = repository.updateLegalOptionalPreference(currentUid, newValue)
                                    isUpdatingOptionalPref = false
                                    if (res.isSuccess) {
                                        Toast.makeText(
                                            context,
                                            if (newValue) "İsteğe bağlı tercih açıldı." else "İsteğe bağlı tercih kapatıldı.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            sanitizeUserErrorMessage(res.exceptionOrNull(), "Tercih güncellenemedi."),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.testTag("profile_optional_consent_switch")
                        )
                    }
                }
            }
        }

        // Sign Out Button
        OutlinedButton(
            onClick = { showSignOutConfirmation = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("sign_out_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.dangerText)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = null,
                tint = ext.dangerText
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Oturumu Kapat",
                fontWeight = FontWeight.Bold,
                color = ext.dangerText
            )
        }

        if (repository != null) {
            TextButton(
                onClick = { showDeleteStep1 = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("delete_own_account_button"),
                colors = ButtonDefaults.textButtonColors(contentColor = ext.dangerText)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ext.dangerText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Hesabımı Kalıcı Olarak Sil",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.dangerText
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "${(activeTeam?.name ?: "BlackSea Robotics").uppercase()} • BlackSea Robotics Platformu v${mgr.getCurrentVersionName()}",
            fontSize = 11.sp,
            color = ext.textMuted,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp).navigationBarsPadding())
    }

    if (showEditDigitalProfileDialog && gamificationRepo != null && currentUserProfile != null) {
        EditDigitalProfileDialog(
            initialProfile = digitalProfile,
            onDismiss = { showEditDigitalProfileDialog = false },
            onSave = { bio, tags, showBio, showExpertise, showProjects, showBadges, showStats, showActivities ->
                showEditDigitalProfileDialog = false
                scope.launch {
                    val res = gamificationRepo.upsertDigitalProfile(
                        userId = currentUid,
                        displayName = currentUserProfile.getFullName(),
                        username = currentUserProfile.username,
                        photoUrl = currentUserProfile.photoUrl,
                        bio = bio,
                        expertiseTags = tags,
                        showBio = showBio,
                        showExpertise = showExpertise,
                        showProjects = showProjects,
                        showBadges = showBadges,
                        showStats = showStats,
                        showActivities = showActivities
                    )
                    if (res.isSuccess) {
                        Toast.makeText(context, "Dijital üye kartın güncellendi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showBlockedUsersDialog && repository != null) {
        BlockedUsersDialog(
            blockedUserIds = blockedUserIds,
            knownMemberships = knownMemberships,
            onUnblockUser = { targetId ->
                if (currentUid.isNotBlank()) {
                    scope.launch {
                        val res = repository.unblockUser(currentUid, targetId)
                        if (res.isSuccess) {
                            Toast.makeText(context, "Kullanıcının engeli kaldırıldı.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                context,
                                sanitizeUserErrorMessage(res.exceptionOrNull(), "Engel kaldırılamadı."),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            },
            onDismiss = { showBlockedUsersDialog = false }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }
    if (showTermsDialog) {
        TermsOfUseDialog(onDismiss = { showTermsDialog = false })
    }
    activeLegalDocToRead?.let { docType ->
        LegalDocumentReaderDialog(
            docType = docType,
            onDismiss = { activeLegalDocToRead = null }
        )
    }

    if (showLeaveTeamStep1 && repository != null && activeTeam != null) {
        AlertDialog(
            onDismissRequest = { showLeaveTeamStep1 = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = ext.dangerText,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = { Text("${activeTeam.name} Ekibinden Ayrılmak İstiyor musunuz?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${activeTeam.name} ekibindeki üyelik ve rol kaydınız silinecektir. Diğer takımlardaki üyelikleriniz ve Google hesabınız korunur. Devam etmek için sonraki adımda son onay istenecektir.",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveTeamStep1 = false
                        showLeaveTeamStep2 = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("leave_team_step1_confirm")
                ) {
                    Text("Devam Et", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveTeamStep1 = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Vazgeç")
                }
            }
        )
    }

    if (showLeaveTeamStep2 && repository != null && activeTeam != null) {
        AlertDialog(
            onDismissRequest = { if (!isLeavingTeam) showLeaveTeamStep2 = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ext.dangerText,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    "Son Onay: Takım Kaydınız Silinecek",
                    fontWeight = FontWeight.Bold,
                    color = ext.dangerText
                )
            },
            text = {
                Text(
                    "Onayladığınızda ${activeTeam.name} ekibinden ayrılacak ve bu takımdaki üyelik kaydınızı kalıcı olarak sileceksiniz. Yeniden katılmak isterseniz tekrar başvuru göndermeniz gerekir. Emin misiniz?",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isLeavingTeam = true
                        scope.launch {
                            val res = repository.leaveTeam(activeTeam.id)
                            isLeavingTeam = false
                            if (res.isSuccess) {
                                showLeaveTeamStep2 = false
                                Toast.makeText(context, "${activeTeam.name} ekibinden ayrıldınız ve takım kaydınız silindi.", Toast.LENGTH_LONG).show()
                                onSwitchTeam()
                            } else {
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(res.exceptionOrNull()),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isLeavingTeam,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("leave_team_step2_confirm")
                ) {
                    if (isLeavingTeam) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Evet, Ekipten Ayrıl", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveTeamStep2 = false }, enabled = !isLeavingTeam, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("İptal")
                }
            }
        )
    }

    if (showDeleteStep1) {
        AlertDialog(
            onDismissRequest = { showDeleteStep1 = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ext.dangerText,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text("Hesabınızı Silmek İstiyor musunuz?", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Hesabınız ve tüm takım üyelikleriniz sistemden silinecektir. Yanlışlıkla silmeyi önlemek için bir sonraki adımda tekrar onayınız istenecektir.",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteStep1 = false
                        showDeleteStep2 = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("delete_own_account_step1_confirm")
                ) {
                    Text("Devam Et", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteStep1 = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Vazgeç")
                }
            }
        )
    }

    if (showDeleteStep2 && repository != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteStep2 = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ext.dangerText,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    "Son Onay: Hesap Kalıcı Olarak Silinecek",
                    fontWeight = FontWeight.Bold,
                    color = ext.dangerText
                )
            },
            text = {
                Text(
                    "Bu işlem geri alınamaz! Onayladığınızda platform hesabınız kalıcı olarak silinecek ve oturumunuz kapatılacaktır. Emin misiniz?",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteStep2 = false
                        onConfirmDeleteAccount()
                    },
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("delete_own_account_step2_confirm")
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Evet, Hesabımı Sil", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteStep2 = false },
                    enabled = !isDeletingAccount,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("İptal")
                }
            }
        )
    }


    if (showAvatarPickerDialog && repository != null && currentUserProfile != null) {
        val isDeveloperAccount = currentUserProfile.email.trim()
            .equals(com.example.model.PLATFORM_FOUNDER_EMAIL, ignoreCase = true) ||
            repository.currentAuthUser?.email?.trim()
                .equals(com.example.model.PLATFORM_FOUNDER_EMAIL, ignoreCase = true)

        val galleryPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { selectedUri ->
            if (selectedUri == null) return@rememberLauncherForActivityResult
            isSavingAvatar = true
            scope.launch {
                val res = repository.uploadDeveloperAvatar(context, currentUid, selectedUri)
                isSavingAvatar = false
                if (res.isSuccess) {
                    val newUrl = res.getOrNull().orEmpty()
                    com.example.accounts.MultiAccountManager.updateAccountProfileMetadata(
                        context = context,
                        uid = currentUid,
                        displayName = currentUserProfile.getFullName(),
                        username = currentUserProfile.username,
                        photoUrl = newUrl,
                        email = currentUserProfile.email
                    )
                    showAvatarPickerDialog = false
                    Toast.makeText(context, "Profil resmi galeriden güncellendi.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        context,
                        sanitizeUserErrorMessage(res.exceptionOrNull(), "Görsel yüklenemedi. Lütfen tekrar deneyin."),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        AvatarPickerDialog(
            currentPhotoUrl = currentUserProfile.photoUrl,
            isSaving = isSavingAvatar,
            isDeveloperAccount = isDeveloperAccount,
            onPickFromGallery = if (isDeveloperAccount) {
                {
                    galleryPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            } else null,
            onDismiss = { showAvatarPickerDialog = false },
            onSelectAndSave = { chosenKey ->
                isSavingAvatar = true
                scope.launch {
                    val res = repository.updateOwnAvatar(currentUid, chosenKey)
                    isSavingAvatar = false
                    if (res.isSuccess) {
                        com.example.accounts.MultiAccountManager.updateAccountProfileMetadata(
                            context = context,
                            uid = currentUid,
                            displayName = currentUserProfile.getFullName(),
                            username = currentUserProfile.username,
                            photoUrl = chosenKey,
                            email = currentUserProfile.email
                        )
                        showAvatarPickerDialog = false
                        val msg = if (chosenKey.isBlank()) "Profil resmi kaldırıldı." else "Profil resmi güncellendi."
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            context,
                            sanitizeUserErrorMessage(res.exceptionOrNull(), "Profil resmi kaydedilemedi."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showSignOutConfirmation) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmation = false },
            title = {
                Text("Oturumu Kapat", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    if (accountCount > 1) {
                        "Bu hesaptan çıkış yapılacak ve diğer kayıtlı hesabınıza geçilecek."
                    } else {
                        "Oturumu kapatmak istediğinize emin misiniz? Tekrar giriş yapmanız gerekecektir."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirmation = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Çıkış Yap", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirmation = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("İptal")
                }
            }
        )
    }

    if (showEditDialog && currentUserProfile != null && repository != null) {
        var isSavingProfile by remember { mutableStateOf(false) }
        EditProfileDialog(
            currentProfile = currentUserProfile,
            activeSubTeam = activeSubTeam,
            showSubTeamPicker = activeTeam != null,
            isSaving = isSavingProfile,
            onDismiss = { if (!isSavingProfile) showEditDialog = false },
            onSave = { trimmedFirst, trimmedLast, trimmedUsername, selectedTeam ->
                val uid = currentUserProfile.userId.ifBlank { currentUserProfile.id }
                isSavingProfile = true
                scope.launch {
                    try {
                        repository.updateUserDisplayAcrossTeams(
                            userId = uid,
                            firstName = trimmedFirst,
                            lastName = trimmedLast,
                            username = trimmedUsername,
                            activeTeamId = activeTeam?.id.orEmpty(),
                            subTeam = if (activeTeam != null) selectedTeam else ""
                        )
                        showEditDialog = false
                        Toast.makeText(context, "Profil güncellendi!", Toast.LENGTH_SHORT).show()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_LONG).show()
                    } finally {
                        isSavingProfile = false
                    }
                }
            }
        )
    }
}
