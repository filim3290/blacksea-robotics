package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.ChatRoom
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.model.UserProfile
import com.example.ui.components.DynamicTeamBanner
import com.example.ui.components.TeamBadge
import com.example.ui.components.TeamDiscoveryDialogsHost
import com.example.ui.components.UserRolesRow
import com.example.ui.components.buildCategorizedTeamsState
import com.example.ui.components.filterDiscoverableTeams
import com.example.ui.components.teamDiscoveryListItems
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import android.widget.Toast
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    repository: BlackseaRepository,
    currentUserProfile: UserProfile?,
    activeTeam: TeamInfo? = TeamInfo.mainBlackseaTeam(),
    workspaceRepo: WorkspaceRepository? = null,
    currentUserId: String = "",
    approvedTeams: List<TeamInfo> = emptyList(),
    myKnownTeams: List<TeamInfo> = emptyList(),
    myMemberships: List<TeamMembership> = emptyList(),
    myTeamApplications: List<TeamInfo> = emptyList(),
    watchedTeamIds: Set<String> = emptySet(),
    isPlatformAdmin: Boolean = false,
    onSelectTeam: (String) -> Unit = {},
    onNavigateToPlatformAdmin: () -> Unit = {},
    onNavigateToRoom: (String) -> Unit = {},
    onNavigateToIdeas: () -> Unit = {},
    onNavigateToFiles: () -> Unit = {},
    onNavigateToAdmin: () -> Unit = {},
    onNavigateToWorkspace: (String) -> Unit = {},
    onSwitchTeam: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors

    if (activeTeam == null) {
        TeamlessHomeScreen(
            repository = repository,
            currentUserId = currentUserId.ifBlank {
                currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
            },
            currentUserProfile = currentUserProfile,
            approvedTeams = approvedTeams,
            myKnownTeams = myKnownTeams,
            myMemberships = myMemberships,
            myTeamApplications = myTeamApplications,
            watchedTeamIds = watchedTeamIds,
            isPlatformAdmin = isPlatformAdmin,
            onSelectTeam = onSelectTeam,
            onNavigateToPlatformAdmin = onNavigateToPlatformAdmin,
            modifier = modifier
        )
        return
    }

    val activeTeamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }

    val announcements by remember(activeTeamId) {
        repository.observeAnnouncements(activeTeamId)
    }.collectAsState(initial = emptyList())
    val rooms by remember(activeTeamId) {
        repository.observeRooms(activeTeamId)
    }.collectAsState(initial = emptyList())
    val ideas by remember(activeTeamId) {
        repository.observeIdeas(teamId = activeTeamId)
    }.collectAsState(initial = emptyList())
    val files by remember(activeTeamId) {
        repository.observeSharedFiles(teamId = activeTeamId)
    }.collectAsState(initial = emptyList())
    val teamMembershipsState by remember(activeTeamId) {
        repository.observeTeamMemberships(activeTeamId)
    }.collectAsState(initial = null)
    val teamMemberships = teamMembershipsState.orEmpty()
    val approvedMembers = remember(teamMemberships) {
        teamMemberships.filter { it.isActive() }
    }
    val activities by remember(activeTeamId) {
        repository.observeTeamActivity(activeTeamId)
    }.collectAsState(initial = emptyList())
    val tasks by remember(activeTeamId) {
        repository.observeTeamTasks(activeTeamId)
    }.collectAsState(initial = emptyList())
    val robotProjects by remember(activeTeamId, workspaceRepo) {
        workspaceRepo?.observeRobotProjects(activeTeamId) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val calendarEvents by remember(activeTeamId, workspaceRepo) {
        workspaceRepo?.observeCalendarEvents(activeTeamId) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val competitions by remember(activeTeamId, workspaceRepo) {
        workspaceRepo?.observeCompetitions(activeTeamId) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val inventoryItems by remember(activeTeamId, workspaceRepo) {
        workspaceRepo?.observeInventoryItems(activeTeamId) ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val isAdmin = currentUserProfile?.isManagerAccount() == true || isPlatformAdmin
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()

    LaunchedEffect(activeTeamId, teamMembershipsState, approvedMembers.size, activeTeam.memberCount, currentUid) {
        if (teamMembershipsState != null && currentUid.isNotBlank() && activeTeam.memberCount != approvedMembers.size.toLong()) {
            repository.syncTeamMemberCountIfDrifted(activeTeamId, approvedMembers.size.toLong())
        }
    }

    val openTasks = remember(tasks) { tasks.filter { !TeamTaskStatus.isTerminal(it.status) } }
    val completedTaskCount = remember(tasks) { tasks.count { TeamTaskStatus.isTerminal(it.status) } }
    val overdueTaskCount = remember(tasks) { tasks.count { it.isOverdue() } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Dynamic Hero Team Banner
        item {
            DynamicTeamBanner(
                team = activeTeam,
                memberCount = approvedMembers.size.toLong(),
                onSwitchTeamClick = onSwitchTeam
            )
        }

        // Welcome Card with Real Name & Team-Scoped Roles
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Hoş Geldin, ${currentUserProfile?.getFullName() ?: "Takım Üyesi"}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TeamBadge(teamName = currentUserProfile?.team ?: TeamType.GENERAL.displayName)
                        UserRolesRow(roles = currentUserProfile?.roles?.ifEmpty { listOf(currentUserProfile.role) } ?: listOf("Takım Üyesi"))
                    }

                    if (isAdmin) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.adminRedSolid.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, ext.adminRedSolid.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onNavigateToAdmin() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Security,
                                        contentDescription = null,
                                        tint = ext.adminRedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${activeTeam.name} ${if (isPlatformAdmin || currentUserProfile?.isPlatformManagerAccount() == true) "Yönetici Paneli" else "Yetkili Öğretmen Paneli"}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.adminRedText
                                    )
                                }
                                Text("Aç >", fontSize = 11.sp, color = ext.adminRedText, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Quick Stats Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickStatCard(
                    title = "Odalar",
                    count = rooms.size.coerceAtLeast(4).toString(),
                    icon = Icons.Default.ChatBubble,
                    color = ext.accentBlue,
                    modifier = Modifier.weight(1f).clickable { onNavigateToRoom("general") }
                )
                QuickStatCard(
                    title = "Fikirler",
                    count = ideas.size.toString(),
                    icon = Icons.Default.Lightbulb,
                    color = ext.amberText,
                    modifier = Modifier.weight(1f).clickable { onNavigateToIdeas() }
                )
                QuickStatCard(
                    title = "Dosyalar",
                    count = files.size.toString(),
                    icon = Icons.Default.Folder,
                    color = ext.emeraldText,
                    modifier = Modifier.weight(1f).clickable { onNavigateToFiles() }
                )
                QuickStatCard(
                    title = "Üyeler",
                    count = approvedMembers.size.toString(),
                    icon = Icons.Default.Person,
                    color = if (ext.isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Atölye Modülleri Quick Access Grid (Team Scoped)
        item {
            val openTaskCount = openTasks.size
            val upcomingCalCount = remember(calendarEvents, competitions) {
                val now = System.currentTimeMillis()
                calendarEvents.count { it.isUpcoming(now) } + competitions.count { (it.daysUntilCompetition(now) ?: -1L) >= 0L }
            }
            val lowStockCount = remember(inventoryItems) { inventoryItems.count { it.isLowStock() } }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Atölye & Çalışma Modülleri",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickStatCard(
                        title = "Görevler",
                        count = "$openTaskCount açık",
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        color = ext.accentBlue,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("tasks") }
                            .testTag("home_module_tasks")
                    )
                    QuickStatCard(
                        title = "Robot Lab",
                        count = "${robotProjects.size} proje",
                        icon = Icons.Default.PrecisionManufacturing,
                        color = if (ext.isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("robot_lab") }
                            .testTag("home_module_robot_lab")
                    )
                    QuickStatCard(
                        title = "Takvim",
                        count = "$upcomingCalCount yakında",
                        icon = Icons.Default.CalendarMonth,
                        color = ext.amberText,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("calendar") }
                            .testTag("home_module_calendar")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickStatCard(
                        title = "Envanter",
                        count = if (lowStockCount > 0) "$lowStockCount kritik" else "${inventoryItems.size} kayıt",
                        icon = Icons.Default.Inventory2,
                        color = if (lowStockCount > 0) ext.dangerText else ext.emeraldText,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("inventory") }
                            .testTag("home_module_inventory")
                    )
                    QuickStatCard(
                        title = "İstatistik",
                        count = "Canlı",
                        icon = Icons.Default.Analytics,
                        color = ext.emeraldText,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("stats") }
                            .testTag("home_module_stats")
                    )
                    QuickStatCard(
                        title = "Gemini AI",
                        count = "Asistan",
                        icon = Icons.Default.AutoAwesome,
                        color = ext.accentBlue,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToWorkspace("ai") }
                            .testTag("home_module_ai")
                    )
                }
            }
        }

        // Deduplicated Compact Task Summary Card -> Single source of truth in WorkspaceHub("tasks")
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_tasks_summary_card"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Assignment,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Aktif Takım Görevleri Özeti",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskSummaryPill(
                            label = "${openTasks.size} Açık",
                            fg = ext.accentBlue,
                            bg = ext.accentBlueContainer
                        )
                        TaskSummaryPill(
                            label = "$completedTaskCount Tamamlandı",
                            fg = ext.emeraldText,
                            bg = ext.emeraldSolid.copy(alpha = 0.14f)
                        )
                        if (overdueTaskCount > 0) {
                            TaskSummaryPill(
                                label = "$overdueTaskCount Gecikmiş",
                                fg = ext.dangerText,
                                bg = ext.dangerContainer
                            )
                        }
                    }

                    if (openTasks.isEmpty()) {
                        Text(
                            text = "${activeTeam.name} için şu anda açık görev bulunmuyor. Atölye > Görevler üzerinden yeni görev oluşturabilirsiniz.",
                            fontSize = 12.sp,
                            color = ext.textSecondary,
                            lineHeight = 18.sp
                        )
                    } else {
                        HorizontalDivider(color = ext.cardBorder)
                        openTasks.take(2).forEach { task ->
                            val isOverdue = task.isOverdue()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOverdue) Icons.Default.Warning else Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = if (isOverdue) ext.dangerText else ext.amberText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOfNotNull(
                                        task.subTeam.takeIf { it.isNotBlank() },
                                        task.assignedToName.takeIf { it.isNotBlank() },
                                        task.dueDateText.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            fontSize = 11.sp,
                                            color = ext.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onNavigateToWorkspace("tasks") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("home_open_tasks_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Assignment,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Görevleri Aç", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }

        // "Bugün Takımda Neler Oldu?" - Activity Feed Stream
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.ElectricBolt, contentDescription = null, tint = ext.amberText, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Bugün Takımda Neler Oldu?",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (activities.isNotEmpty()) {
                        activities.take(5).forEach { act ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.accentBlue,
                                    modifier = Modifier.size(8.dp)
                                ) {}

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${act.userName} ${act.actionText}: \"${act.targetTitle}\"",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${act.userTeam} • ${act.timeAgo}",
                                        fontSize = 11.sp,
                                        color = ext.textMuted
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Bugün henüz yeni bir aktivite kaydedilmedi. Odalarda mesajlaşabilir, yeni bir fikir ekleyebilir, görev oluşturabilir veya teknik çalışma dosyası yükleyebilirsiniz.",
                            fontSize = 12.sp,
                            color = ext.textSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        // Announcements Section
        if (announcements.isNotEmpty()) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Campaign, contentDescription = null, tint = ext.amberText, modifier = Modifier.size(20.dp))
                        Text(text = "Takım Duyuruları", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    announcements.take(3).forEach { announcement ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            colors = CardDefaults.cardColors(
                                containerColor = if (announcement.isPinned) ext.accentBlueContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (announcement.isPinned) {
                                        Icon(imageVector = Icons.Default.PushPin, contentDescription = "Sabitlendi", tint = ext.amberText, modifier = Modifier.size(14.dp))
                                    }
                                    Text(text = announcement.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = announcement.content, fontSize = 13.sp, color = ext.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = "Yayınlayan: ${announcement.authorName}", fontSize = 11.sp, color = ext.textMuted)
                            }
                        }
                    }
                }
            }
        }

        // Quick Room Shortcuts (Team Scoped)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Sohbet & Çalışma Odaları", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.height(8.dp))

                val roomList = if (rooms.isNotEmpty()) rooms else listOf(
                    ChatRoom(roomId = "general", teamId = activeTeamId, name = "GENEL EKİP ODASI", description = "Tüm takım üyelerinin ortak iletişim alanı"),
                    ChatRoom(roomId = "software", teamId = activeTeamId, name = "YAZILIM EKİBİ ODASI", description = "Otonom ve algoritma geliştirme"),
                    ChatRoom(roomId = "mechanic", teamId = activeTeamId, name = "MEKANİK EKİBİ ODASI", description = "Robot şasisi ve mekanik montaj"),
                    ChatRoom(roomId = "pr", teamId = activeTeamId, name = "PR EKİBİ ODASI", description = "Sponsorluk ve sosyal medya")
                )

                roomList.forEach { room ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onNavigateToRoom(room.roomId) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ext.accentBlueContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(imageVector = Icons.Default.QuestionAnswer, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(20.dp))
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = room.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(text = room.description, fontSize = 12.sp, color = ext.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Active Team Members Carousel (Team Scoped)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Takım Üyeleri (${approvedMembers.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(
                        items = approvedMembers,
                        key = { index, m -> "${m.userId.ifBlank { m.id }}_$index" }
                    ) { _, member ->
                        val displayName = member.userName.ifBlank {
                            member.userEmail.substringBefore("@").ifBlank { "Takım Üyesi" }
                        }
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.width(146.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.accentBlueContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = displayName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = ext.accentBlue, fontSize = 15.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = displayName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                TeamBadge(teamName = member.subTeam.ifBlank { TeamType.GENERAL.displayName })
                                if (member.role.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = member.role,
                                        fontSize = 10.sp,
                                        color = ext.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamlessHomeScreen(
    repository: BlackseaRepository,
    currentUserId: String,
    currentUserProfile: UserProfile?,
    approvedTeams: List<TeamInfo>,
    myKnownTeams: List<TeamInfo>,
    myMemberships: List<TeamMembership>,
    myTeamApplications: List<TeamInfo>,
    watchedTeamIds: Set<String>,
    isPlatformAdmin: Boolean,
    onSelectTeam: (String) -> Unit,
    onNavigateToPlatformAdmin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSchoolFilter by rememberSaveable { mutableStateOf("Tümü") }
    var joinTargetTeam by remember { mutableStateOf<TeamInfo?>(null) }
    var appealTargetPair by remember { mutableStateOf<Pair<TeamInfo, TeamMembership>?>(null) }
    var showCreateTeamOverlay by rememberSaveable { mutableStateOf(false) }
    var showCreateTeamSuccessDialog by rememberSaveable { mutableStateOf(false) }
    var watchUpdatingTeamIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val categorized = remember(approvedTeams, myKnownTeams, myMemberships) {
        buildCategorizedTeamsState(approvedTeams, myKnownTeams, myMemberships)
    }
    val discoverableTeams = remember(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter) {
        filterDiscoverableTeams(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Hoş Geldin, ${currentUserProfile?.getFullName()?.ifBlank { "Kullanıcı" } ?: "Kullanıcı"}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Henüz aktif bir takım çalışma alanınız seçili değil. Aşağıdan mevcut robotik takımlarına katılma başvurusu yapabilir veya kendi ekibinizi kurabilirsiniz.",
                        fontSize = 13.sp,
                        color = ext.textSecondary,
                        lineHeight = 19.sp
                    )
                    Button(
                        onClick = { showCreateTeamOverlay = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("home_create_team_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(imageVector = Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kendi Ekibini Oluştur", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    if (isPlatformAdmin) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.adminRedSolid.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, ext.adminRedSolid.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onNavigateToPlatformAdmin() }
                                .testTag("home_platform_admin_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = ext.adminRedText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Uygulama Geliştirici Yönetimi",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.adminRedText
                                    )
                                }
                                Text("Aç >", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.adminRedText)
                            }
                        }
                    }
                }
            }
        }

        teamDiscoveryListItems(
            activeTeamId = null,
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
            onEnterTeam = onSelectTeam,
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
        onDismissCreateTeamSuccess = { showCreateTeamSuccessDialog = false }
    )
}

@Composable
private fun TaskSummaryPill(
    label: String,
    fg: Color,
    bg: Color
) {
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun QuickStatCard(
    title: String,
    count: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = count,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                fontSize = 10.sp,
                color = ext.textSecondary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
