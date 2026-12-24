package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.model.BLACKSEA_AUTHORIZED_TEACHER_EMAIL
import com.example.model.PLATFORM_FOUNDER_EMAIL
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.PredefinedRoles
import com.example.model.SupportTicketStatus
import com.example.model.TeamAnnouncement
import com.example.model.TeamAppealStatus
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamStatus
import com.example.model.TeamType
import com.example.model.UgcReportStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.UserStatus
import com.example.model.computeTeamActiveMemberCounts
import com.example.ui.components.AdminSupportTab
import com.example.ui.components.RoleBadge
import com.example.ui.components.TeamBadge
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.PhoenixAmber
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

enum class AdminSection(val key: String, val label: String) {
    MEMBERS("members", "Üyeler"),
    APPROVALS("approvals", "Onaylar"),
    BROADCAST("broadcast", "Bildirim Gönder"),
    ANNOUNCEMENTS("announcements", "Duyurular"),
    TEAM_INFO("team_info", "Takım Bilgileri"),
    MODERATION("moderation", "Moderasyon"),
    PLATFORM_APPLICATIONS("applications", "Başvurular"),
    PLATFORM_TEAMS("teams", "Takımlar"),
    PLATFORM_USERS("users", "Kullanıcılar"),
    PLATFORM_SUPPORT("support", "Destek")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    repository: BlackseaRepository,
    currentUserProfile: UserProfile?,
    activeTeam: TeamInfo? = TeamInfo.mainBlackseaTeam(),
    isPlatformAdmin: Boolean = false,
    @Suppress("UNUSED_PARAMETER")
    updateManager: com.example.update.AppUpdateManager? = null,
    latestRelease: com.example.update.AppReleaseInfo? = null,
    initialSectionKey: String = "members",
    @Suppress("UNUSED_PARAMETER")
    onShowUpdateDialog: (com.example.update.AppReleaseInfo) -> Unit = {},
    onTeamDeleted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors

    val activeTeamId = activeTeam?.id?.ifBlank { PLATFORM_MAIN_TEAM_ID }.orEmpty()
    val teamDisplayName = activeTeam?.name?.ifBlank { "BlackSea Robotics" } ?: "BlackSea Robotics"

    val teamMembershipsState by remember(activeTeamId) {
        if (activeTeam != null && activeTeamId.isNotBlank()) repository.observeTeamMemberships(activeTeamId)
        else flowOf<List<TeamMembership>?>(null)
    }.collectAsState(initial = null)
    val teamMemberships = teamMembershipsState.orEmpty()
    val announcements by remember(activeTeamId) {
        if (activeTeam != null && activeTeamId.isNotBlank()) repository.observeAnnouncements(activeTeamId)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val pendingTeamApplicationsForAdmin by remember(isPlatformAdmin) {
        if (isPlatformAdmin) repository.observePendingTeamApplications()
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val allPlatformTeamsForAdmin by remember(isPlatformAdmin) {
        if (isPlatformAdmin) repository.observeAllTeamsForPlatformAdmin()
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val allPlatformUsersForAdmin by remember(isPlatformAdmin) {
        if (isPlatformAdmin) repository.observeAllUsers()
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val allTeamMembershipsForAdmin by remember(isPlatformAdmin) {
        if (isPlatformAdmin) repository.observeAllTeamMembershipsForAdmin()
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val allSupportTicketsForAdmin by remember(isPlatformAdmin) {
        if (isPlatformAdmin) repository.observeAllSupportTickets(PLATFORM_MAIN_TEAM_ID)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val ugcReports by remember(activeTeamId, isPlatformAdmin) {
        when {
            activeTeam != null && activeTeamId.isNotBlank() -> repository.observeUgcReportsForTeam(activeTeamId)
            isPlatformAdmin -> repository.observeAllUgcReports()
            else -> flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(isPlatformAdmin, allTeamMembershipsForAdmin, allPlatformTeamsForAdmin) {
        if (isPlatformAdmin &&
            allPlatformTeamsForAdmin.any { it.isMainTeam || it.id == PLATFORM_MAIN_TEAM_ID } &&
            allTeamMembershipsForAdmin.isNotEmpty()
        ) {
            repository.cleanupOrphanedTeamMembershipsForAdmin(
                memberships = allTeamMembershipsForAdmin,
                allTeams = allPlatformTeamsForAdmin
            )
        }
    }

    val liveMemberCountsForAdmin = remember(isPlatformAdmin, allTeamMembershipsForAdmin, allPlatformUsersForAdmin) {
        if (isPlatformAdmin) {
            computeTeamActiveMemberCounts(
                memberships = allTeamMembershipsForAdmin,
                users = allPlatformUsersForAdmin
            )
        } else {
            null
        }
    }
    val openSupportCountForAdmin = remember(allSupportTicketsForAdmin) {
        allSupportTicketsForAdmin.count { SupportTicketStatus.normalize(it.status) != SupportTicketStatus.RESOLVED }
    }
    val openUgcReportsCount = remember(ugcReports) {
        ugcReports.count { it.status.equals(UgcReportStatus.OPEN, ignoreCase = true) }
    }

    val pendingMembers = remember(teamMemberships) { teamMemberships.filter { it.isPending() } }
    val approvedMembers = remember(teamMemberships) { teamMemberships.filter { it.isActive() } }
    val restrictedMembers = remember(teamMemberships) { teamMemberships.filter { it.isRevoked() || it.isRejected() } }
    val activeManagerCount = remember(approvedMembers) { approvedMembers.count { it.isManagerInTeam() } }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()

    LaunchedEffect(activeTeamId, teamMembershipsState, activeTeam?.memberCount) {
        val loaded = teamMembershipsState ?: return@LaunchedEffect
        val targetTeam = activeTeam ?: return@LaunchedEffect
        val liveActiveCount = loaded.count { it.isActive() }.toLong()
        if (targetTeam.memberCount != liveActiveCount) {
            repository.syncTeamMemberCountIfDrifted(activeTeamId, liveActiveCount)
        }
    }

    fun isProtectedMember(member: TeamMembership): Boolean {
        val targetId = member.userId
        val email = member.userEmail.trim()
        val isBsrProtectedAccount = activeTeamId == PLATFORM_MAIN_TEAM_ID && (
            email.equals(PLATFORM_FOUNDER_EMAIL, ignoreCase = true) ||
                (!isPlatformAdmin && email.equals(BLACKSEA_AUTHORIZED_TEACHER_EMAIL, ignoreCase = true))
            )
        return (currentUid.isNotBlank() && targetId == currentUid) || isBsrProtectedAccount
    }

    val sections = remember(activeTeam != null, isPlatformAdmin) {
        buildList {
            if (activeTeam != null) {
                add(AdminSection.MEMBERS)
                add(AdminSection.APPROVALS)
                add(AdminSection.BROADCAST)
                add(AdminSection.ANNOUNCEMENTS)
                add(AdminSection.TEAM_INFO)
                add(AdminSection.MODERATION)
            }
            if (isPlatformAdmin) {
                add(AdminSection.PLATFORM_APPLICATIONS)
                add(AdminSection.PLATFORM_TEAMS)
                add(AdminSection.PLATFORM_USERS)
                add(AdminSection.PLATFORM_SUPPORT)
                if (activeTeam == null) {
                    add(AdminSection.MODERATION)
                }
            }
        }
    }

    if (sections.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("admin_screen"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Bu alanı görüntülemek için aktif bir takımda yetkili olmalısınız.",
                fontSize = 14.sp,
                color = ext.textSecondary
            )
        }
        return
    }

    val initialSectionIndex = remember(sections, initialSectionKey) {
        sections.indexOfFirst { it.key == initialSectionKey }.takeIf { it >= 0 } ?: 0
    }
    val pagerState = rememberPagerState(
        initialPage = initialSectionIndex,
        pageCount = { sections.size }
    )
    LaunchedEffect(initialSectionKey, sections) {
        val idx = sections.indexOfFirst { it.key == initialSectionKey }
        if (idx >= 0 && pagerState.currentPage != idx) {
            pagerState.scrollToPage(idx)
        }
    }

    // Broadcast Notification State
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastMessage by remember { mutableStateOf("") }
    var broadcastCategory by remember { mutableStateOf("announcement") }
    var broadcastTargetType by remember(isPlatformAdmin) { mutableStateOf(if (isPlatformAdmin) "team" else "team") }
    var broadcastTargetTeamId by remember(activeTeamId) { mutableStateOf(activeTeamId) }
    var broadcastTargetUserId by remember { mutableStateOf("") }
    var broadcastDeepLink by remember { mutableStateOf("") }
    var broadcastIdempotencyKey by remember { mutableStateOf(java.util.UUID.randomUUID().toString()) }
    var broadcastStatusMessage by remember { mutableStateOf<String?>(null) }
    var broadcastStatusIsError by remember { mutableStateOf(false) }
    var isSendingBroadcast by remember { mutableStateOf(false) }

    // Edit Member & Account Action Dialog State
    var memberToEdit by remember { mutableStateOf<TeamMembership?>(null) }
    var memberToRevoke by remember { mutableStateOf<TeamMembership?>(null) }
    var memberToRemove by remember { mutableStateOf<TeamMembership?>(null) }
    var showStepDownConfirm by remember { mutableStateOf(false) }
    var announcementToDelete by remember { mutableStateOf<TeamAnnouncement?>(null) }
    var isPerformingUserAction by remember { mutableStateOf(false) }
    var showNewAnnouncementDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_screen")
    ) {
        // Admin Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = if (ext.isDark) 2.dp else 1.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = ext.adminRedText,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = if (activeTeam != null) {
                            "$teamDisplayName • ${if (isPlatformAdmin) "Yönetici Paneli" else "Yetkili Öğretmen Paneli"}"
                        } else {
                            "BlackSea Robotics • Geliştirici Yönetimi"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (activeTeam != null) {
                        "$teamDisplayName üyelerini, moderasyonu ve duyuruları yönetin."
                    } else {
                        "Tüm platform takımlarını, kullanıcıları, destek taleplerini ve güvenlik raporlarını yönetin."
                    },
                    fontSize = 12.sp,
                    color = ext.textSecondary
                )
            }
        }

        // Dynamic Tabs
        val safeSelectedIndex = pagerState.currentPage.coerceIn(0, (sections.size - 1).coerceAtLeast(0))
        ScrollableTabRow(
            selectedTabIndex = safeSelectedIndex,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            sections.forEachIndexed { index, section ->
                Tab(
                    selected = safeSelectedIndex == index,
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    text = {
                        val badge = when (section) {
                            AdminSection.MEMBERS -> " (${approvedMembers.size})"
                            AdminSection.APPROVALS -> if (pendingMembers.isNotEmpty()) " (${pendingMembers.size})" else ""
                            AdminSection.MODERATION -> if (openUgcReportsCount > 0) " ($openUgcReportsCount)" else ""
                            AdminSection.PLATFORM_APPLICATIONS -> if (pendingTeamApplicationsForAdmin.isNotEmpty()) " (${pendingTeamApplicationsForAdmin.size})" else ""
                            AdminSection.PLATFORM_TEAMS -> " (${allPlatformTeamsForAdmin.size})"
                            AdminSection.PLATFORM_USERS -> " (${allPlatformUsersForAdmin.size})"
                            AdminSection.PLATFORM_SUPPORT -> if (openSupportCountForAdmin > 0) " ($openSupportCountForAdmin)" else ""
                            else -> ""
                        }
                        Text(
                            text = "${section.label}$badge",
                            fontWeight = if (safeSelectedIndex == index) FontWeight.Bold else FontWeight.Normal,
                            color = if (safeSelectedIndex == index) ext.accentBlue else ext.textMuted
                        )
                    }
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { pageIndex ->
            val currentSection = sections.getOrNull(pageIndex) ?: return@HorizontalPager
            when (currentSection) {
                AdminSection.MEMBERS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (approvedMembers.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Bu takımda henüz onaylı üye bulunmuyor.", color = ext.textMuted, fontSize = 13.sp)
                            }
                        }
                    }

                    itemsIndexed(
                        items = approvedMembers,
                        key = { index, m -> "active_${m.userId}_$index" }
                    ) { _, member ->
                        val protected = isProtectedMember(member)
                        val memberRoles = member.roles.ifEmpty { listOf(member.role) }.filter { it.isNotBlank() }.distinct()
                        val displayName = member.userName.ifBlank { member.userEmail.substringBefore("@").ifBlank { "Takım Üyesi" } }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.accentBlueContainer,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = displayName.take(1).uppercase(),
                                                fontWeight = FontWeight.Bold,
                                                color = ext.accentBlue,
                                                fontSize = 16.sp
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = member.userEmail,
                                            fontSize = 11.sp,
                                            color = ext.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (protected) ext.accentBlueContainer else ext.emeraldSolid.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (protected) "Korumalı" else "Aktif",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (protected) ext.accentBlue else ext.emeraldText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TeamBadge(teamName = member.subTeam.ifBlank { TeamType.GENERAL.displayName })
                                    memberRoles.forEach { role ->
                                        RoleBadge(role = role)
                                    }
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { memberToEdit = member },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Rol ve Ekip Düzenle",
                                            tint = ext.accentBlue,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Düzenle", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.accentBlue)
                                    }

                                    if (!protected) {
                                        OutlinedButton(
                                            onClick = { memberToRevoke = member },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.45f)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("revoke_user_${member.userId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = "Takım Erişimini Kaldır",
                                                tint = ext.amberText,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Askıya Al", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.amberText)
                                        }

                                        OutlinedButton(
                                            onClick = { memberToRemove = member },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.45f)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("delete_user_${member.userId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Takımdan Çıkar",
                                                tint = ext.dangerText,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Çıkar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.dangerText)
                                        }
                                    } else if (currentUid.isNotBlank() && member.userId == currentUid && member.isManagerInTeam()) {
                                        if (activeManagerCount >= 2) {
                                            OutlinedButton(
                                                onClick = { showStepDownConfirm = true },
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.55f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("step_down_manager_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Block,
                                                    contentDescription = "Yetkili Olmayı Bırak",
                                                    tint = ext.amberText,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("Yetkili Olmayı Bırak", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.amberText)
                                            }
                                        }
                                    }
                                }
                                if (currentUid.isNotBlank() && member.userId == currentUid && member.isManagerInTeam() && activeManagerCount < 2) {
                                    Text(
                                        text = "Takımda en az 1 yetkili bulunmalıdır; yetkili olmaktan çıkabilmek için önce başka bir üyeye yetki verin.",
                                        fontSize = 11.sp,
                                        color = ext.textMuted,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    if (restrictedMembers.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Erişimi Askıya Alınan / Reddedilenler (${restrictedMembers.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ext.dangerText,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }

                        itemsIndexed(
                            items = restrictedMembers,
                            key = { index, m -> "restricted_${m.userId}_$index" }
                        ) { _, member ->
                            val isRevoked = member.isRevoked()
                            val displayName = member.userName.ifBlank { member.userEmail.substringBefore("@") }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.3f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 1.dp else 0.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                                            Text(text = member.userEmail, fontSize = 11.sp, color = ext.textMuted)
                                        }
                                        Surface(shape = RoundedCornerShape(6.dp), color = ext.dangerContainer) {
                                            Text(
                                                text = if (isRevoked) "Askıda" else "Reddedildi",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ext.dangerText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    if (isRevoked && member.suspensionReason.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ext.dangerContainer.copy(alpha = 0.7f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Askıya Alma Gerekçesi: ${member.suspensionReason}",
                                                fontSize = 12.sp,
                                                color = ext.dangerText,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                    if (isRevoked && member.appealText.isNotBlank()) {
                                        val isPendingAppeal = member.hasPendingAppeal()
                                        val isRejectedAppeal = member.appealStatus.equals(TeamAppealStatus.REJECTED, ignoreCase = true)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isPendingAppeal) ext.accentBlueContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, if (isPendingAppeal) ext.accentBlue.copy(alpha = 0.35f) else ext.cardBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = when {
                                                        isPendingAppeal -> "Üye İtirazı (Yanıt Bekliyor)"
                                                        isRejectedAppeal -> "Üye İtirazı (Reddedildi)"
                                                        else -> "Üye İtirazı"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPendingAppeal) ext.accentBlue else ext.textMuted
                                                )
                                                Text(
                                                    text = member.appealText,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!isProtectedMember(member)) {
                                            OutlinedButton(
                                                onClick = { memberToRemove = member },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = ext.dangerText, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Sil", color = ext.dangerText, fontSize = 12.sp)
                                            }
                                        }

                                        if (isRevoked && member.hasPendingAppeal() && activeTeam != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        val res = repository.dismissMembershipAppeal(activeTeam, member.userId)
                                                        if (res.isSuccess) {
                                                            Toast.makeText(context, "$displayName itirazı reddedildi.", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("İtirazı Reddet", color = ext.textSecondary, fontSize = 12.sp)
                                            }
                                        }

                                        if (activeTeam != null) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val res = repository.updateMembershipRolesAndStatus(
                                                            team = activeTeam,
                                                            targetUserId = member.userId,
                                                            subTeam = member.subTeam,
                                                            roles = member.roles.ifEmpty { listOf(PredefinedRoles.getDefaultTeamRole(member.subTeam)) },
                                                            status = UserStatus.ACTIVE.value
                                                        )
                                                        if (res.isSuccess) {
                                                            Toast.makeText(context, "$displayName erişimi geri verildi.", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White)
                                            ) {
                                            Icon(imageVector = Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Erişimi Geri Ver", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            AdminSection.APPROVALS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (pendingMembers.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$teamDisplayName için onay bekleyen katılma başvurusu bulunmuyor.",
                                    color = ext.textMuted,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = pendingMembers,
                        key = { index, m -> "pending_${m.userId}_$index" }
                    ) { _, member ->
                        val displayName = member.userName.ifBlank { member.userEmail.substringBefore("@") }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = member.userEmail,
                                            fontSize = 12.sp,
                                            color = ext.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = PhoenixAmber.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Onay Bekliyor",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.amberText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TeamBadge(teamName = member.subTeam.ifBlank { TeamType.GENERAL.displayName })
                                    member.roles.filter { it.isNotBlank() }.distinct().forEach { role ->
                                        RoleBadge(role = role)
                                    }
                                }

                                if (member.joinNote.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Başvuru Notu: ${member.joinNote}",
                                            fontSize = 12.sp,
                                            color = ext.textSecondary,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { memberToRemove = member }) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Başvuruyu Sil", tint = ext.dangerText)
                                    }

                                    Spacer(modifier = Modifier.width(4.dp))

                                    OutlinedButton(
                                        onClick = {
                                            val targetTeam = activeTeam ?: return@OutlinedButton
                                            scope.launch {
                                                val res = repository.updateMembershipRolesAndStatus(
                                                    team = targetTeam,
                                                    targetUserId = member.userId,
                                                    subTeam = member.subTeam,
                                                    roles = member.roles,
                                                    status = UserStatus.REJECTED.value
                                                )
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "Katılma başvurusu reddedildi", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Close, contentDescription = null, tint = ext.dangerText, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reddet", color = ext.dangerText)
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Button(
                                        onClick = {
                                            val targetTeam = activeTeam ?: return@Button
                                            scope.launch {
                                                val res = repository.updateMembershipRolesAndStatus(
                                                    team = targetTeam,
                                                    targetUserId = member.userId,
                                                    subTeam = member.subTeam,
                                                    roles = member.roles.ifEmpty { listOf(PredefinedRoles.getDefaultTeamRole(member.subTeam)) },
                                                    status = UserStatus.ACTIVE.value
                                                )
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "$displayName takıma kabul edildi!", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                                    ) {
                                        Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Onayla")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.BROADCAST -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ext.accentBlueContainer,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Campaign,
                                                contentDescription = null,
                                                tint = ext.accentBlue,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = if (isPlatformAdmin) "Yönetilen Bildirim Merkezi (FCM)" else "$teamDisplayName Üyelerine Bildirim Gönder",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isPlatformAdmin) {
                                                "Rol doğrulamalı FCM servisi ile tüm kullanıcılara, belirli bir takıma veya kullanıcıya gönderim yapın."
                                            } else {
                                                "Yalnızca $teamDisplayName üyelerine yetki kontrollü anlık bildirim ve duyuru iletilir."
                                            },
                                            fontSize = 12.sp,
                                            color = ext.textSecondary
                                        )
                                    }
                                }

                                val categoryOptions = remember(isPlatformAdmin) {
                                    buildList {
                                        add("announcement" to "Duyuru")
                                        add("team_notification" to "Takım")
                                        add("task" to "Görev")
                                        add("calendar_event" to "Etkinlik")
                                        if (isPlatformAdmin) {
                                            add("system" to "Sistem")
                                            add("update" to "Güncelleme")
                                        }
                                    }
                                }
                                Text(
                                    text = "Bildirim Kategorisi",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    categoryOptions.forEach { (key, label) ->
                                        FilterChip(
                                            selected = broadcastCategory == key,
                                            onClick = {
                                                broadcastCategory = key
                                                broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                            },
                                            label = { Text(label, fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ext.accentBlueSolid,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier.testTag("broadcast_cat_$key")
                                        )
                                    }
                                }

                                if (isPlatformAdmin) {
                                    Text(
                                        text = "Alıcı Türü",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ext.textSecondary
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(
                                            "team" to "Belirli Takım",
                                            "all" to "Tüm Kullanıcılar",
                                            "user" to "Belirli Kullanıcı"
                                        ).forEach { (key, label) ->
                                            FilterChip(
                                                selected = broadcastTargetType == key,
                                                onClick = {
                                                    broadcastTargetType = key
                                                    broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                                },
                                                label = { Text(label, fontSize = 12.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ext.accentBlueSolid,
                                                    selectedLabelColor = Color.White
                                                ),
                                                modifier = Modifier.testTag("broadcast_target_$key")
                                            )
                                        }
                                    }

                                    if (broadcastTargetType == "team") {
                                        val availableTeams = remember(allPlatformTeamsForAdmin, activeTeam) {
                                            if (allPlatformTeamsForAdmin.isNotEmpty()) {
                                                allPlatformTeamsForAdmin.filter { it.status == TeamStatus.APPROVED || it.id == activeTeamId }
                                            } else {
                                                listOfNotNull(activeTeam)
                                            }
                                        }
                                        if (availableTeams.isNotEmpty()) {
                                            var teamDropdownExpanded by remember { mutableStateOf(false) }
                                            val selectedTeamObj = availableTeams.firstOrNull { it.id == broadcastTargetTeamId } ?: availableTeams.first()
                                            ExposedDropdownMenuBox(
                                                expanded = teamDropdownExpanded,
                                                onExpandedChange = { teamDropdownExpanded = it }
                                            ) {
                                                OutlinedTextField(
                                                    value = selectedTeamObj.name,
                                                    onValueChange = {},
                                                    readOnly = true,
                                                    label = { Text("Hedef Takım") },
                                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = teamDropdownExpanded) },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                ExposedDropdownMenu(
                                                    expanded = teamDropdownExpanded,
                                                    onDismissRequest = { teamDropdownExpanded = false }
                                                ) {
                                                    availableTeams.forEach { t ->
                                                        DropdownMenuItem(
                                                            text = { Text(t.name) },
                                                            onClick = {
                                                                broadcastTargetTeamId = t.id
                                                                broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                                                teamDropdownExpanded = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else if (broadcastTargetType == "user") {
                                        OutlinedTextField(
                                            value = broadcastTargetUserId,
                                            onValueChange = {
                                                broadcastTargetUserId = it
                                                broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                            },
                                            label = { Text("Hedef Kullanıcı UID") },
                                            placeholder = { Text("Kullanıcı kimliğini yapıştırın") },
                                            modifier = Modifier.fillMaxWidth().testTag("broadcast_target_user_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true
                                        )
                                    }
                                }

                                val deepLinkOptions = listOf(
                                    "" to "Varsayılan",
                                    "announcements" to "Duyurular",
                                    "tasks" to "Görevler",
                                    "calendar" to "Takvim",
                                    "rooms:general" to "Sohbet",
                                    "update_dialog" to "Güncelleme"
                                )
                                Text(
                                    text = "Tıklanınca Açılacak Ekran",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    deepLinkOptions.forEach { (key, label) ->
                                        FilterChip(
                                            selected = broadcastDeepLink == key,
                                            onClick = {
                                                broadcastDeepLink = key
                                                broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                            },
                                            label = { Text(label, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = broadcastTitle,
                                    onValueChange = {
                                        broadcastTitle = it
                                        broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                    },
                                    label = { Text("Bildirim Başlığı") },
                                    placeholder = { Text("Örn: Yarın Acil Takım Toplantısı") },
                                    modifier = Modifier.fillMaxWidth().testTag("broadcast_title_input"),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = broadcastMessage,
                                    onValueChange = {
                                        broadcastMessage = it
                                        broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                    },
                                    label = { Text("Bildirim Metni / Açıklama") },
                                    placeholder = { Text("Örn: Yarın saat 15:30'da tüm ekipler test sahasında toplanacaktır.") },
                                    modifier = Modifier.fillMaxWidth().height(130.dp).testTag("broadcast_message_input"),
                                    shape = RoundedCornerShape(10.dp),
                                    maxLines = 5
                                )

                                broadcastStatusMessage?.let { statusMsg ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (broadcastStatusIsError) ext.dangerContainer else ext.accentBlueContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            if (broadcastStatusIsError) ext.dangerText.copy(alpha = 0.25f) else ext.accentBlue.copy(alpha = 0.25f)
                                        )
                                    ) {
                                        Text(
                                            text = statusMsg,
                                            fontSize = 12.sp,
                                            color = if (broadcastStatusIsError) ext.dangerText else ext.accentBlue,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        val cleanTitle = broadcastTitle.trim()
                                        val cleanMsg = broadcastMessage.trim()
                                        if (cleanTitle.length < 2 || cleanMsg.length < 2) {
                                            Toast.makeText(context, "Lütfen başlık ve mesaj metnini doldurun.", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        val resolvedTargetType = if (isPlatformAdmin) broadcastTargetType else "team"
                                        val resolvedTargetId = when (resolvedTargetType) {
                                            "team" -> broadcastTargetTeamId.ifBlank { activeTeamId }
                                            "user" -> broadcastTargetUserId.trim()
                                            else -> ""
                                        }
                                        if (resolvedTargetType == "user" && resolvedTargetId.isBlank()) {
                                            Toast.makeText(context, "Lütfen hedef kullanıcı UID bilgisini girin.", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        val resolvedTeamName = allPlatformTeamsForAdmin
                                            .firstOrNull { it.id == resolvedTargetId }?.name
                                            ?: teamDisplayName
                                        scope.launch {
                                            isSendingBroadcast = true
                                            broadcastStatusMessage = null
                                            try {
                                                val result = repository.sendManagedPushNotification(
                                                    title = cleanTitle,
                                                    body = cleanMsg,
                                                    type = broadcastCategory,
                                                    targetType = resolvedTargetType,
                                                    targetId = resolvedTargetId,
                                                    deepLink = broadcastDeepLink,
                                                    idempotencyKey = broadcastIdempotencyKey,
                                                    senderName = currentUserProfile?.getFullName()
                                                        ?: if (isPlatformAdmin) "Yönetici" else "Yetkili Öğretmen",
                                                    teamName = resolvedTeamName,
                                                    alsoCreateAnnouncement = broadcastCategory == "announcement" && resolvedTargetType == "team"
                                                )
                                                if (result.ok) {
                                                    broadcastStatusIsError = result.usedClientFallback
                                                    broadcastStatusMessage = when {
                                                        result.usedClientFallback -> result.errorMessage
                                                        result.deduplicated -> "Bu bildirim zaten gönderilmiş (mükerrer gönderim engellendi)."
                                                        else -> "Gönderildi • Başarılı cihaz: ${result.sentCount}, Başarısız: ${result.failedCount}" +
                                                            if (result.prunedCount > 0) ", Temizlenen geçersiz token: ${result.prunedCount}" else ""
                                                    }
                                                    broadcastTitle = ""
                                                    broadcastMessage = ""
                                                    broadcastIdempotencyKey = java.util.UUID.randomUUID().toString()
                                                    Toast.makeText(context, broadcastStatusMessage, Toast.LENGTH_LONG).show()
                                                } else {
                                                    broadcastStatusIsError = true
                                                    broadcastStatusMessage = result.errorMessage
                                                    Toast.makeText(context, result.errorMessage, Toast.LENGTH_LONG).show()
                                                }
                                            } catch (ce: CancellationException) {
                                                throw ce
                                            } catch (e: Exception) {
                                                val errMsg = sanitizeUserErrorMessage(e)
                                                broadcastStatusIsError = true
                                                broadcastStatusMessage = errMsg
                                                Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                                            } finally {
                                                isSendingBroadcast = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("broadcast_send_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                                    shape = RoundedCornerShape(10.dp),
                                    enabled = !isSendingBroadcast
                                ) {
                                    if (isSendingBroadcast) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isPlatformAdmin && broadcastTargetType == "all") "Tüm Kullanıcılara Gönder" else "Bildirimi Gönder",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (isPlatformAdmin) {
                        item {
                            com.example.ui.components.XpRulesConfigCard(repository = repository)
                        }
                    }
                }
            }

            AdminSection.ANNOUNCEMENTS -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { showNewAnnouncementDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Campaign, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Yeni Takım Duyurusu Paylaş")
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = announcements,
                            key = { index, ann -> "${ann.id.ifBlank { ann.title }}_$index" }
                        ) { _, announcement ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, ext.cardBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = announcement.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { announcementToDelete = announcement }) {
                                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Duyuruyu Sil", tint = ext.dangerText)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = announcement.content, fontSize = 13.sp, color = ext.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

                AdminSection.TEAM_INFO -> {
                    activeTeam?.let { team ->
                        TeamInfoEditorTab(
                            activeTeam = team,
                            repository = repository,
                            onTeamDeleted = onTeamDeleted
                        )
                    }
                }

                AdminSection.MODERATION -> {
                    UgcModerationTab(
                        reports = ugcReports,
                        repository = repository,
                        currentUserProfile = currentUserProfile
                    )
                }

                AdminSection.PLATFORM_APPLICATIONS -> {
                    TeamApplicationsTab(
                        pendingApplications = pendingTeamApplicationsForAdmin,
                        repository = repository
                    )
                }

                AdminSection.PLATFORM_TEAMS -> {
                    PlatformTeamsOverviewTab(
                        teams = allPlatformTeamsForAdmin,
                        liveMemberCounts = liveMemberCountsForAdmin,
                        repository = repository
                    )
                }

                AdminSection.PLATFORM_USERS -> {
                    AllPlatformUsersTab(
                        users = allPlatformUsersForAdmin,
                        allMemberships = allTeamMembershipsForAdmin,
                        allTeams = allPlatformTeamsForAdmin,
                        latestRelease = latestRelease
                    )
                }

                AdminSection.PLATFORM_SUPPORT -> {
                    AdminSupportTab(
                        tickets = allSupportTicketsForAdmin,
                        repository = repository,
                        currentUserProfile = currentUserProfile,
                        teamId = PLATFORM_MAIN_TEAM_ID,
                        teamName = "BlackSea Robotics"
                    )
                }
            }
        }
    }

    // Comprehensive Member & Role Management Dialog
    if (memberToEdit != null && activeTeam != null) {
        val member = memberToEdit!!
        EditMemberRolesDialog(
            member = member,
            isPlatformAdmin = isPlatformAdmin,
            isLastActiveManager = member.isManagerInTeam() && activeManagerCount <= 1,
            onDismiss = { memberToEdit = null },
            onSave = { newSubTeam, updatedRoles ->
                scope.launch {
                    val res = repository.updateMembershipRolesAndStatus(
                        team = activeTeam,
                        targetUserId = member.userId,
                        subTeam = newSubTeam,
                        roles = updatedRoles,
                        status = member.status
                    )
                    if (res.isSuccess) {
                        memberToEdit = null
                        Toast.makeText(context, "${member.userName.ifBlank { "Üye" }} güncellendi", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showStepDownConfirm && activeTeam != null) {
        AlertDialog(
            onDismissRequest = { if (!isPerformingUserAction) showStepDownConfirm = false },
            title = { Text("Yetkili Olmayı Bırak", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "$teamDisplayName takımında en az bir diğer aktif yetkili bulunduğu için yöneticilik/öğretmen yetkilerinizi devredip standart takım üyesi olarak devam edebilirsiniz. Onaylıyor musunuz?",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isPerformingUserAction = true
                        scope.launch {
                            try {
                                val res = repository.stepDownAsManager(activeTeam)
                                if (res.isSuccess) {
                                    showStepDownConfirm = false
                                    Toast.makeText(context, "Yetkili görevinden ayrıldınız. Artık takım üyesi olarak devam ediyorsunuz.", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        sanitizeUserErrorMessage(res.exceptionOrNull(), "İşlem tamamlanamadı."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                isPerformingUserAction = false
                            }
                        }
                    },
                    enabled = !isPerformingUserAction,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.amberText, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_step_down_manager_button")
                ) {
                    if (isPerformingUserAction) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Evet, Yetkiyi Bırak", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showStepDownConfirm = false }, enabled = !isPerformingUserAction) {
                    Text("Vazgeç")
                }
            }
        )
    }

    // New Announcement Dialog
    if (showNewAnnouncementDialog && activeTeam != null) {
        NewAnnouncementDialog(
            onDismiss = { showNewAnnouncementDialog = false },
            onSubmit = { title, content, isPinned ->
                scope.launch {
                    try {
                        repository.addAnnouncement(
                            title = title,
                            content = content,
                            authorName = currentUserProfile?.getFullName() ?: if (isPlatformAdmin) "Yönetici" else "Yetkili Öğretmen",
                            isPinned = isPinned,
                            teamId = activeTeamId,
                            teamName = teamDisplayName
                        )
                        showNewAnnouncementDialog = false
                        Toast.makeText(context, "Duyuru yayınlandı!", Toast.LENGTH_SHORT).show()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Revoke Team Membership Confirmation Dialog
    if (memberToRevoke != null && activeTeam != null) {
        val target = memberToRevoke!!
        val displayName = target.userName.ifBlank { target.userEmail }
        var revokeReason by remember(target.userId) { mutableStateOf("") }
        val trimmedReason = revokeReason.trim()
        val isReasonValid = trimmedReason.length >= 5
        AlertDialog(
            onDismissRequest = { if (!isPerformingUserAction) memberToRevoke = null },
            title = { Text("Takım Erişimini Askıya Al", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "$displayName kullanıcısının $teamDisplayName erişimi askıya alınacaktır. Üye yeniden başvuru yapmadan askıya alma kararına itiraz edebilir.",
                        color = ext.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    OutlinedTextField(
                        value = revokeReason,
                        onValueChange = { if (it.length <= 500) revokeReason = it },
                        label = { Text("Askıya Alma Gerekçesi (Zorunlu)") },
                        placeholder = { Text("Üyenin göreceği sebebi yazın (en az 5 karakter)...") },
                        minLines = 2,
                        maxLines = 4,
                        isError = revokeReason.isNotBlank() && !isReasonValid,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revoke_member_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isPerformingUserAction = true
                        scope.launch {
                            try {
                                val res = repository.revokeTeamMembership(activeTeam, target.userId, trimmedReason)
                                if (res.isSuccess) {
                                    Toast.makeText(context, "$displayName erişimi askıya alındı.", Toast.LENGTH_SHORT).show()
                                    memberToRevoke = null
                                } else {
                                    Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                isPerformingUserAction = false
                            }
                        }
                    },
                    enabled = isReasonValid && !isPerformingUserAction,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_revoke_member_button")
                ) {
                    if (isPerformingUserAction) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Askıya Al", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToRevoke = null }, enabled = !isPerformingUserAction) {
                    Text("Vazgeç")
                }
            }
        )
    }

    // Remove Member From Team Confirmation Dialog
    if (memberToRemove != null && activeTeam != null) {
        val target = memberToRemove!!
        val displayName = target.userName.ifBlank { target.userEmail }
        AlertDialog(
            onDismissRequest = { if (!isPerformingUserAction) memberToRemove = null },
            title = { Text("Üyeyi Takımdan Çıkar", fontWeight = FontWeight.Bold, color = ext.dangerText) },
            text = {
                Text(
                    "$displayName (${target.userEmail}) kullanıcısının $teamDisplayName üyeliği silinecektir. Devam etmek istiyor musunuz?",
                    color = ext.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isPerformingUserAction = true
                        scope.launch {
                            try {
                                val res = repository.removeTeamMembership(activeTeam, target.userId)
                                if (res.isSuccess) {
                                    Toast.makeText(context, "$displayName takımdan çıkarıldı.", Toast.LENGTH_SHORT).show()
                                    memberToRemove = null
                                } else {
                                    Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                isPerformingUserAction = false
                            }
                        }
                    },
                    enabled = !isPerformingUserAction,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White)
                ) {
                    if (isPerformingUserAction) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Takımdan Çıkar", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToRemove = null }, enabled = !isPerformingUserAction) {
                    Text("Vazgeç")
                }
            }
        )
    }

    // Delete Announcement Confirmation Dialog
    if (announcementToDelete != null) {
        val targetAnnouncement = announcementToDelete!!
        AlertDialog(
            onDismissRequest = { if (!isPerformingUserAction) announcementToDelete = null },
            title = { Text("Duyuruyu Sil", fontWeight = FontWeight.Bold, color = ext.dangerText) },
            text = {
                Text(
                    "\"${targetAnnouncement.title}\" duyurusu kalıcı olarak silinsin mi? Emin misiniz?",
                    color = ext.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isPerformingUserAction = true
                        scope.launch {
                            try {
                                repository.deleteAnnouncement(targetAnnouncement.id, teamId = activeTeamId)
                                announcementToDelete = null
                                Toast.makeText(context, "Duyuru silindi.", Toast.LENGTH_SHORT).show()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_SHORT).show()
                            } finally {
                                isPerformingUserAction = false
                            }
                        }
                    },
                    enabled = !isPerformingUserAction,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_announcement_button")
                ) {
                    if (isPerformingUserAction) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Evet, Sil", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { announcementToDelete = null }, enabled = !isPerformingUserAction) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditMemberRolesDialog(
    member: TeamMembership,
    isPlatformAdmin: Boolean = false,
    isLastActiveManager: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (newTeam: String, updatedRoles: List<String>) -> Unit
) {
    val context = LocalContext.current
    var selectedTeam by remember { mutableStateOf(member.subTeam.ifBlank { TeamType.GENERAL.displayName }) }
    var currentRoles by remember { mutableStateOf(member.roles.ifEmpty { listOf(member.role.ifBlank { "Takım Üyesi" }) }) }
    var customRoleInput by remember { mutableStateOf("") }
    var teamMenuExpanded by remember { mutableStateOf(false) }

    val teams = listOf(
        TeamType.GENERAL.displayName,
        TeamType.MANAGEMENT.displayName,
        TeamType.SOFTWARE.displayName,
        TeamType.MECHANIC.displayName,
        TeamType.PR.displayName
    )

    val quickRoles = remember(isPlatformAdmin) {
        val managementRoles = if (isPlatformAdmin) {
            PredefinedRoles.MANAGEMENT_ROLES
        } else {
            PredefinedRoles.ASSIGNABLE_MANAGEMENT_ROLES
        }
        managementRoles + PredefinedRoles.TEAM_ROLES + PredefinedRoles.SPECIAL_ROLES
    }

    val ext = MaterialTheme.blackseaColors

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(member.userName.ifBlank { member.userEmail }, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(member.userEmail, fontSize = 11.sp, color = ext.textMuted)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = teamMenuExpanded,
                    onExpandedChange = { teamMenuExpanded = !teamMenuExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedTeam,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Alt Ekip") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = teamMenuExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = RoundedCornerShape(10.dp)
                    )

                    ExposedDropdownMenu(
                        expanded = teamMenuExpanded,
                        onDismissRequest = { teamMenuExpanded = false }
                    ) {
                        teams.forEach { team ->
                            DropdownMenuItem(
                                text = { TeamBadge(teamName = team) },
                                onClick = {
                                    selectedTeam = team
                                    teamMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Mevcut Roller:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    currentRoles.forEach { role ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.accentBlueContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp, end = 4.dp)
                            ) {
                                Text(text = role, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                IconButton(
                                    onClick = { currentRoles = currentRoles - role }
                                ) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Rolü Kaldır", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Text("Hızlı Rol Ekle:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = ext.textMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickRoles.filter { !currentRoles.contains(it) }.take(16).forEach { role ->
                        FilterChip(
                            selected = false,
                            onClick = { currentRoles = currentRoles + role },
                            label = { Text(text = "+ $role", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors()
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = customRoleInput,
                        onValueChange = { customRoleInput = it },
                        label = { Text("Özel Rol Yaz") },
                        placeholder = { Text("Örn: Sensör Sorumlusu") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )

                    IconButton(
                        onClick = {
                            val trimmed = customRoleInput.trim()
                            if (!isPlatformAdmin && trimmed.equals(UserRole.ADMIN.displayName, ignoreCase = true)) {
                                Toast.makeText(
                                    context,
                                    "'Yönetici' rolü yalnızca sistem yöneticisi tarafından atanabilir.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (trimmed.isNotBlank() && !currentRoles.contains(trimmed)) {
                                currentRoles = currentRoles + trimmed
                                customRoleInput = ""
                            }
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Ekle", tint = ext.accentBlue)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalRoles = currentRoles.ifEmpty { listOf(PredefinedRoles.getDefaultTeamRole(selectedTeam)) }
                    val keepsManagementRole = finalRoles.any {
                        val lower = it.trim().lowercase(java.util.Locale.forLanguageTag("tr-TR"))
                        lower.contains("yönetici") || lower.contains("yonetici") ||
                            lower.contains("kaptan") || lower.contains("yetkili öğretmen") ||
                            lower.contains("yetkili ogretmen")
                    }
                    if (isLastActiveManager && !keepsManagementRole) {
                        Toast.makeText(
                            context,
                            "Takımdaki tek aktif yetkili düşürülemez. Önce başka bir üyeye yetki verin.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        onSave(selectedTeam, finalRoles)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
            ) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}

@Composable
fun NewAnnouncementDialog(
    onDismiss: () -> Unit,
    onSubmit: (title: String, content: String, isPinned: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var isPinned by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "Yeni Takım Duyurusu", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Duyuru Başlığı") },
                    placeholder = { Text("Örn: Robot Şasi Montaj Tarihi") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Duyuru İçeriği") },
                    placeholder = { Text("Duyuru detaylarını buraya yazın...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    shape = RoundedCornerShape(10.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isPinned = !isPinned }
                ) {
                    Checkbox(
                        checked = isPinned,
                        onCheckedChange = { isPinned = it }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Önemli (Başa Sabitle)", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        onSubmit(title.trim(), content.trim(), isPinned)
                    }
                },
                enabled = title.isNotBlank() && content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
            ) {
                Text("Yayınla")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}
