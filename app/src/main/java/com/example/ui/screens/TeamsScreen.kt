package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.backup.TeamBackupManager
import com.example.data.BlackseaRepository
import com.example.membership.AccountMembership
import com.example.membership.PlanEntitlements
import com.example.membership.SubscriptionPlanId
import com.example.model.CommunityUserSummary
import com.example.model.TeamCategory
import com.example.model.TeamInfo
import com.example.model.TeamInvite
import com.example.model.TeamMembership
import com.example.model.UserProfile
import com.example.ui.components.TeamDiscoveryDialogsHost
import com.example.ui.components.UserAvatarImage
import com.example.ui.components.buildCategorizedTeamsState
import com.example.ui.components.filterDiscoverableTeams
import com.example.ui.components.teamDiscoveryListItems
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.launch

/**
 * Full-screen Topluluk tab containing two sections:
 * - Takımlar: incoming invites, active/owned teams (with 15-day grace warnings, SAF backup export,
 *   and close/delete team), instant team creation, and discoverable teams.
 * - Kullanıcılar: privacy-safe public user directory with @username search and team invite sending.
 */
@Composable
fun TeamsScreen(
    currentUserId: String,
    currentUserProfile: UserProfile?,
    activeTeamId: String?,
    approvedTeams: List<TeamInfo>,
    myKnownTeams: List<TeamInfo>,
    myMemberships: List<TeamMembership>,
    myTeamApplications: List<TeamInfo>,
    watchedTeamIds: Set<String>,
    repository: BlackseaRepository,
    onSelectTeam: (String) -> Unit,
    accountMembership: AccountMembership? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var userSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSchoolFilter by rememberSaveable { mutableStateOf("Tümü") }
    var joinTargetTeam by remember { mutableStateOf<TeamInfo?>(null) }
    var appealTargetPair by remember { mutableStateOf<Pair<TeamInfo, TeamMembership>?>(null) }
    var showCreateTeamOverlay by rememberSaveable { mutableStateOf(false) }
    var showCreateTeamSuccessDialog by rememberSaveable { mutableStateOf(false) }
    var watchUpdatingTeamIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var inviteTargetUser by remember { mutableStateOf<CommunityUserSummary?>(null) }
    var deleteConfirmTeam by remember { mutableStateOf<TeamInfo?>(null) }
    var isDeletingTeam by remember { mutableStateOf(false) }
    var pendingBackupTeam by remember { mutableStateOf<TeamInfo?>(null) }
    var isExportingBackup by remember { mutableStateOf(false) }
    var respondingInviteIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = showCreateTeamOverlay) {
        showCreateTeamOverlay = false
    }

    val categorized = remember(approvedTeams, myKnownTeams, myMemberships) {
        buildCategorizedTeamsState(approvedTeams, myKnownTeams, myMemberships)
    }
    val discoverableTeams = remember(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter) {
        filterDiscoverableTeams(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter)
    }

    // Teams owned by current user (used for free 1-team cap & 15-day grace banner)
    val ownedTeams = remember(approvedTeams, myKnownTeams, myTeamApplications, currentUserId) {
        val merged = linkedMapOf<String, TeamInfo>()
        (approvedTeams + myKnownTeams + myTeamApplications).forEach { team ->
            if (team.id.isNotBlank() && team.founderId == currentUserId && team.countsTowardCreationQuota()) {
                merged[team.id] = team
            }
        }
        merged.values.toList()
    }
    val ownedQuotaCount = ownedTeams.size
    val activePlan = accountMembership?.effectiveActivePlan() ?: SubscriptionPlanId.FREE
    val maxTeamsAllowed = when (activePlan) {
        SubscriptionPlanId.FREE -> PlanEntitlements.FREE_MAX_TEAMS
        SubscriptionPlanId.PLUS -> PlanEntitlements.PLUS_MAX_TEAMS
        SubscriptionPlanId.PRO -> Int.MAX_VALUE
    }

    // Active teams where current user is a manager (can send invites from Topluluk > Kullanıcılar)
    val manageableTeams = remember(categorized.myActiveTeams) {
        categorized.myActiveTeams
            .filter { (team, membership) -> membership.isManagerInTeam() && team.isApproved() }
            .map { it.first }
    }

    val communityUsers by remember {
        repository.observePublicCommunityUsers()
    }.collectAsState(initial = emptyList())
    val incomingInvites by remember(currentUserId) {
        repository.observeMyIncomingTeamInvites(currentUserId)
    }.collectAsState(initial = emptyList())

    val filteredUsers = remember(communityUsers, userSearchQuery) {
        val q = userSearchQuery.trim().lowercase().removePrefix("@")
        if (q.isBlank()) communityUsers
        else communityUsers.filter {
            it.displayName.lowercase().contains(q) ||
                it.username.lowercase().contains(q)
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val teamToExport = pendingBackupTeam
        pendingBackupTeam = null
        if (uri != null && teamToExport != null) {
            isExportingBackup = true
            scope.launch {
                val res = repository.exportTeamBackup(teamToExport.id)
                if (res.isSuccess) {
                    val data = res.getOrThrow()
                    val json = TeamBackupManager.serialize(data)
                    val writeResult = runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                            writer.write(json)
                        } ?: throw IllegalStateException("Dosya yazılamadı.")
                    }
                    isExportingBackup = false
                    if (writeResult.isSuccess) {
                        Toast.makeText(
                            context,
                            "${teamToExport.name} yedeği kaydedildi (${data.summaryLine()}).",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Yedek dosyası kaydedilemedi.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    isExportingBackup = false
                    Toast.makeText(
                        context,
                        sanitizeUserErrorMessage(res.exceptionOrNull(), "Yedek oluşturulamadı."),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("teams_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ext.accentBlueContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = "Topluluk",
                        tint = ext.accentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Topluluk",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Takımları keşfet, ekip kur ve kullanıcıları davet et",
                    fontSize = 12.sp,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        TabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = ext.accentBlue
        ) {
            Tab(
                selected = pagerState.currentPage == 0,
                onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("community_tab_teams"),
                text = {
                    val label = if (incomingInvites.isNotEmpty()) "Takımlar (${incomingInvites.size})" else "Takımlar"
                    Text(
                        text = label,
                        fontWeight = if (pagerState.currentPage == 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            )
            Tab(
                selected = pagerState.currentPage == 1,
                onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("community_tab_users"),
                text = {
                    Text(
                        text = "Kullanıcılar",
                        fontWeight = if (pagerState.currentPage == 1) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            )
        }

        HorizontalDivider(color = ext.cardBorder)

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("community_horizontal_pager")
        ) { page ->
            if (page == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (incomingInvites.isNotEmpty()) {
                    item(key = "incoming_invites_header") {
                        Text(
                            text = "Gelen Takım Davetleri (${incomingInvites.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(incomingInvites, key = { "invite_${it.id}" }) { invite ->
                        IncomingInviteCard(
                            invite = invite,
                            isProcessing = respondingInviteIds.contains(invite.id),
                            onRespond = { accept ->
                                respondingInviteIds = respondingInviteIds + invite.id
                                scope.launch {
                                    val res = repository.respondToTeamInvite(invite, accept, currentUserProfile)
                                    respondingInviteIds = respondingInviteIds - invite.id
                                    if (res.isSuccess) {
                                        Toast.makeText(
                                            context,
                                            if (accept) "${invite.teamName} ekibine katıldınız!" else "Davet reddedildi.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        if (accept) onSelectTeam(invite.teamId)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            sanitizeUserErrorMessage(res.exceptionOrNull(), "İşlem tamamlanamadı."),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }

                // Grace period & owner backup/close cards for owned teams
                if (ownedTeams.isNotEmpty()) {
                    items(ownedTeams, key = { "owned_manage_${it.id}" }) { team ->
                        OwnedTeamManagementCard(
                            team = team,
                            isExporting = isExportingBackup && pendingBackupTeam?.id == team.id,
                            onExportBackup = {
                                pendingBackupTeam = team
                                backupExportLauncher.launch(
                                    TeamBackupManager.suggestedFileName(team.shortCode, team.name)
                                )
                            },
                            onCloseTeam = { deleteConfirmTeam = team }
                        )
                    }
                }

                item(key = "create_team_cta") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = { showCreateTeamOverlay = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("teams_create_team_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.accentBlueSolid,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kendi Ekibini Oluştur", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        if (maxTeamsAllowed != Int.MAX_VALUE) {
                            Text(
                                text = "Plan hakkınız: $ownedQuotaCount / $maxTeamsAllowed ekip (Ekibinizi kapatırsanız yenisini açabilirsiniz)",
                                fontSize = 11.sp,
                                color = ext.textMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                teamDiscoveryListItems(
                    activeTeamId = activeTeamId,
                    myActiveTeams = categorized.myActiveTeams,
                    mySuspendedTeams = categorized.mySuspendedTeams,
                    myTeamApplications = myTeamApplications,
                    discoverableTeams = discoverableTeams,
                    availableSchools = categorized.availableSchools,
                    membershipByTeamId = categorized.membershipByTeamId,
                    watchedTeamIds = watchedTeamIds,
                    watchUpdatingTeamIds = watchUpdatingTeamIds,
                    searchQuery = searchQuery,
                    selectedSchoolFilter = selectedSchoolFilter,
                    onSearchQueryChange = { searchQuery = it },
                    onSchoolFilterChange = { selectedSchoolFilter = it },
                    onEnterTeam = { teamId -> onSelectTeam(teamId) },
                    onAppealClick = { team, mem -> appealTargetPair = team to mem },
                    onApplyClick = { team -> joinTargetTeam = team },
                    onToggleWatchClick = { team ->
                        if (!watchUpdatingTeamIds.contains(team.id)) {
                            val nextWatch = !watchedTeamIds.contains(team.id)
                            watchUpdatingTeamIds = watchUpdatingTeamIds + team.id
                            scope.launch {
                                val res = repository.setTeamReopenWatch(team, nextWatch)
                                watchUpdatingTeamIds = watchUpdatingTeamIds - team.id
                                if (res.isSuccess) {
                                    Toast.makeText(
                                        context,
                                        if (nextWatch) {
                                            "${team.name} çalışma alanı açıldığında size bildirim gönderilecek."
                                        } else {
                                            "${team.name} için açılış bildirimi takibi iptal edildi."
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        sanitizeUserErrorMessage(res.exceptionOrNull(), "İşlem tamamlanamadı."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                )
            }
            } else {
                // Kullanıcılar tab (privacy-safe public directory: displayName + @username + avatar ONLY)
                CommunityUsersDirectory(
                    currentUserId = currentUserId,
                    users = filteredUsers,
                    searchQuery = userSearchQuery,
                    onSearchQueryChange = { userSearchQuery = it },
                    canInvite = manageableTeams.isNotEmpty(),
                    onInviteClick = { user -> inviteTargetUser = user },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Send Team Invite Dialog
    inviteTargetUser?.let { targetUser ->
        var selectedTeamId by remember(targetUser.userId, manageableTeams) {
            mutableStateOf(
                manageableTeams.firstOrNull { it.id == activeTeamId }?.id
                    ?: manageableTeams.firstOrNull()?.id.orEmpty()
            )
        }
        var inviteMessage by remember(targetUser.userId) { mutableStateOf("") }
        var isSendingInvite by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSendingInvite) inviteTargetUser = null },
            title = {
                Text(
                    text = "Ekibe Davet Et",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = buildString {
                            append(targetUser.displayName)
                            val un = targetUser.formattedUsername()
                            if (un.isNotBlank()) append(" ($un)")
                            append(" kullanıcısını hangi ekibinize davet etmek istiyorsunuz?")
                        },
                        fontSize = 13.sp,
                        color = ext.textSecondary
                    )
                    if (manageableTeams.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            manageableTeams.forEach { t ->
                                FilterChip(
                                    selected = selectedTeamId == t.id,
                                    onClick = { selectedTeamId = t.id },
                                    label = { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ext.accentBlueContainer,
                                        selectedLabelColor = ext.accentBlue
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                )
                            }
                        }
                    } else if (manageableTeams.size == 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.accentBlueContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = manageableTeams.first().name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ext.accentBlue,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = inviteMessage,
                        onValueChange = { if (it.length <= 240) inviteMessage = it },
                        label = { Text("Davet Mesajı (Opsiyonel)") },
                        placeholder = { Text("Ekibimize katılmaya ne dersin?") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosenTeam = manageableTeams.firstOrNull { it.id == selectedTeamId }
                            ?: return@Button
                        isSendingInvite = true
                        scope.launch {
                            val inviterName = currentUserProfile?.getFullName()?.ifBlank { "Takım Yetkilisi" }
                                ?: "Takım Yetkilisi"
                            val res = repository.sendTeamInvite(
                                team = chosenTeam,
                                targetUser = targetUser,
                                inviterName = inviterName,
                                message = inviteMessage
                            )
                            isSendingInvite = false
                            if (res.isSuccess) {
                                inviteTargetUser = null
                                Toast.makeText(
                                    context,
                                    "${targetUser.displayName} kullanıcısına davet gönderildi.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(res.exceptionOrNull(), "Davet gönderilemedi."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isSendingInvite && selectedTeamId.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.accentBlueSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_send_invite_button")
                ) {
                    if (isSendingInvite) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Davet Gönder", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { inviteTargetUser = null },
                    enabled = !isSendingInvite,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("İptal")
                }
            }
        )
    }

    // Close / Delete Owned Team Confirm Dialog
    deleteConfirmTeam?.let { teamToClose ->
        AlertDialog(
            onDismissRequest = { if (!isDeletingTeam) deleteConfirmTeam = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Ekibi Kapat",
                    tint = ext.dangerText,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = { Text("${teamToClose.name} Ekibini Kapat", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Bu işlem ekibi ve çalışma alanındaki verileri kalıcı olarak siler. İsterseniz önce \"Yedeği İndir (.json)\" ile verilerinizi cihazınıza kaydedebilirsiniz. Ekibi kapattığınızda yeni bir ekip oluşturma hakkınız tekrar açılır.",
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletingTeam = true
                        scope.launch {
                            val res = repository.deleteTeamCompletely(teamToClose.id)
                            isDeletingTeam = false
                            if (res.isSuccess) {
                                deleteConfirmTeam = null
                                Toast.makeText(
                                    context,
                                    "${teamToClose.name} kapatıldı. Artık yeni bir ekip oluşturabilirsiniz.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(res.exceptionOrNull(), "Ekip kapatılamadı."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isDeletingTeam,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerText,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_close_team_button")
                ) {
                    if (isDeletingTeam) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Kalıcı Olarak Kapat", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmTeam = null },
                    enabled = !isDeletingTeam,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Vazgeç")
                }
            }
        )
    }

    TeamDiscoveryDialogsHost(
        currentUserId = currentUserId,
        currentUserProfile = currentUserProfile,
        repository = repository,
        membershipByTeamId = categorized.membershipByTeamId,
        joinTargetTeam = joinTargetTeam,
        onDismissJoin = { joinTargetTeam = null },
        appealTargetPair = appealTargetPair,
        onDismissAppeal = { appealTargetPair = null },
        showCreateTeamOverlay = showCreateTeamOverlay,
        onDismissCreateTeam = { showCreateTeamOverlay = false },
        onTeamCreatedSuccess = {
            showCreateTeamOverlay = false
            showCreateTeamSuccessDialog = true
        },
        showCreateTeamSuccessDialog = showCreateTeamSuccessDialog,
        onDismissCreateTeamSuccess = { showCreateTeamSuccessDialog = false },
        accountMembership = accountMembership,
        currentOwnedTeamsCount = ownedQuotaCount
    )
}

@Composable
private fun IncomingInviteCard(
    invite: TeamInvite,
    isProcessing: Boolean,
    onRespond: (Boolean) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incoming_invite_card_${invite.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, ext.accentBlue.copy(alpha = 0.5f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = ext.accentBlueContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MailOutline,
                            contentDescription = "Takım Daveti",
                            tint = ext.accentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invite.teamName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${invite.invitedByName.ifBlank { "Takım Yetkilisi" }} • ${TeamCategory.displayName(invite.teamCategory)}",
                        fontSize = 11.5.sp,
                        color = ext.textSecondary
                    )
                }
            }
            if (invite.message.isNotBlank()) {
                Text(
                    text = invite.message,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onRespond(false) },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("reject_invite_button_${invite.id}")
                ) {
                    Text("Reddet", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Button(
                    onClick = { onRespond(true) },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.accentBlueSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("accept_invite_button_${invite.id}")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Kabul Et", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnedTeamManagementCard(
    team: TeamInfo,
    isExporting: Boolean,
    onExportBackup: () -> Unit,
    onCloseTeam: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val inGrace = team.isInGracePeriod()
    val graceExpired = team.isGraceExpired()
    val highlightBorder = when {
        graceExpired -> ext.dangerText.copy(alpha = 0.6f)
        inGrace -> ext.amberText.copy(alpha = 0.6f)
        else -> ext.cardBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owned_team_manage_card_${team.id}"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, highlightBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = team.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Kurduğunuz Ekip • ${TeamCategory.displayName(team.teamCategory)}",
                        fontSize = 11.sp,
                        color = ext.textMuted
                    )
                }
                if (inGrace) {
                    Surface(shape = RoundedCornerShape(8.dp), color = ext.amberText.copy(alpha = 0.16f)) {
                        Text(
                            text = "${team.remainingGraceDays()} gün kaldı",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.amberText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (graceExpired) {
                    Surface(shape = RoundedCornerShape(8.dp), color = ext.dangerContainer) {
                        Text(
                            text = "Süre Doldu",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.dangerText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (inGrace || graceExpired) {
                Text(
                    text = if (inGrace) {
                        "Üyelik süreniz dolduğu için bu ekibe ${team.remainingGraceDays()} gün ek süre tanındı. Üyeliğinizi yenileyebilir veya verileri .json dosyası olarak alıp başka bir hesapta geri yükleyebilirsiniz."
                    } else {
                        "15 günlük ek süre sona erdi. Verilerinizi .json dosyası olarak dışa aktarıp yeni bir ekipte devam edebilirsiniz."
                    },
                    fontSize = 11.5.sp,
                    color = if (graceExpired) ext.dangerText else ext.amberText,
                    lineHeight = 16.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportBackup,
                    enabled = !isExporting,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_team_backup_button_${team.id}")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Yedeği İndir", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onCloseTeam,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.dangerText),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("close_owned_team_button_${team.id}")
                ) {
                    Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekibi Kapat", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun CommunityUsersDirectory(
    currentUserId: String,
    users: List<CommunityUserSummary>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    canInvite: Boolean,
    onInviteClick: (CommunityUserSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("community_users_directory")
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Kullanıcı adı veya isim ara...", fontSize = 13.sp) },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = "Ara", tint = ext.textMuted)
            },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Temizle", tint = ext.textMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("community_users_search_input")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (users.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "Aramanızla eşleşen kullanıcı bulunamadı."
                    } else {
                        "Henüz listelenecek kullanıcı yok."
                    },
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(users, key = { "community_user_${it.userId}" }) { user ->
                    val isMe = user.userId == currentUserId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("community_user_card_${user.userId}"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            UserAvatarImage(
                                photoUrl = user.photoUrl,
                                fallbackInitial = user.avatarInitial(),
                                contentDescription = "${user.displayName} profil resmi",
                                size = 42.dp,
                                initialFontSize = 16.sp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isMe) "${user.displayName} (Sen)" else user.displayName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val formatted = user.formattedUsername()
                                Text(
                                    text = if (formatted.isNotBlank()) formatted else "Kullanıcı adı tanımlanmadı",
                                    fontSize = 12.sp,
                                    color = if (formatted.isNotBlank()) ext.accentBlue else ext.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (canInvite && !isMe) {
                                OutlinedButton(
                                    onClick = { onInviteClick(user) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ext.accentBlue),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentBlue),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("invite_user_button_${user.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = "Davet Et",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Davet Et", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
