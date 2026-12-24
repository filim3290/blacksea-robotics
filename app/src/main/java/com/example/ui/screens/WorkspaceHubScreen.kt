package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.data.GamificationRepository
import com.example.data.WorkspaceRepository
import com.example.model.LevelInfo
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamTaskStatus
import com.example.model.UserProfile
import com.example.model.XpRuleConfig
import com.example.model.XpSourceType
import com.example.model.computeLevelInfo
import com.example.ui.components.LevelUpCelebrationDialog
import com.example.ui.components.XpEarnedBanner
import com.example.ui.theme.blackseaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class WorkspaceTabSpec(
    val key: String,
    val label: String,
    val icon: ImageVector
)

private val WORKSPACE_TABS = listOf(
    WorkspaceTabSpec("tasks", "Görevler", Icons.AutoMirrored.Filled.Assignment),
    WorkspaceTabSpec("robot_lab", "Projeler", Icons.Default.PrecisionManufacturing),
    WorkspaceTabSpec("calendar", "Takvim & Yarışma", Icons.Default.CalendarMonth),
    WorkspaceTabSpec("inventory", "Envanter", Icons.Default.Inventory2),
    WorkspaceTabSpec("leaderboard", "Sıralama", Icons.Default.EmojiEvents),
    WorkspaceTabSpec("stats", "İstatistikler", Icons.Default.Analytics)
)

@Composable
fun WorkspaceHubScreen(
    workspaceRepo: WorkspaceRepository,
    repository: BlackseaRepository,
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    isManager: Boolean,
    initialSectionKey: String = "tasks",
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"
    val gamificationRepo = remember(repository) { GamificationRepository(repository) }

    val initialIdx = remember(initialSectionKey) {
        WORKSPACE_TABS.indexOfFirst { it.key == initialSectionKey }.takeIf { it >= 0 } ?: 0
    }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { WORKSPACE_TABS.size })
    var projectFilterForTasks by remember(teamId) { mutableStateOf("") }
    var xpBannerText by remember { mutableStateOf("") }
    var levelUpInfo by remember { mutableStateOf<LevelInfo?>(null) }

    LaunchedEffect(xpBannerText) {
        if (xpBannerText.isNotBlank()) {
            delay(3200L)
            xpBannerText = ""
        }
    }

    LaunchedEffect(initialSectionKey) {
        val target = WORKSPACE_TABS.indexOfFirst { it.key == initialSectionKey }
        if (target >= 0 && pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Team-isolated live streams collected once per active team
    val projects by remember(teamId) { workspaceRepo.observeRobotProjects(teamId) }.collectAsState(initial = emptyList())
    val tasks by remember(teamId) { repository.observeTeamTasks(teamId) }.collectAsState(initial = emptyList())
    val events by remember(teamId) { workspaceRepo.observeCalendarEvents(teamId) }.collectAsState(initial = emptyList())
    val competitions by remember(teamId) { workspaceRepo.observeCompetitions(teamId) }.collectAsState(initial = emptyList())
    val inventoryItems by remember(teamId) { workspaceRepo.observeInventoryItems(teamId) }.collectAsState(initial = emptyList())
    val members by remember(teamId) { repository.observeTeamMemberships(teamId) }.collectAsState(initial = emptyList())
    val files by remember(teamId) { repository.observeSharedFiles(teamId) }.collectAsState(initial = emptyList())
    val ideas by remember(teamId) { repository.observeIdeas(teamId = teamId) }.collectAsState(initial = emptyList())
    val xpConfig by remember(gamificationRepo) { gamificationRepo.observeXpRuleConfig() }.collectAsState(initial = XpRuleConfig())
    val myXpTx by remember(gamificationRepo, currentUid) {
        gamificationRepo.observeUserXpTransactions(currentUid, 120L)
    }.collectAsState(initial = emptyList())
    val myTotalXp = remember(myXpTx) { myXpTx.sumOf { it.amount }.coerceAtLeast(0) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("workspace_hub_screen")
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                ScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    edgePadding = 8.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = ext.accentBlue
                ) {
                    WORKSPACE_TABS.forEachIndexed { idx, spec ->
                        val selected = pagerState.currentPage == idx
                        Tab(
                            selected = selected,
                            onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                            text = {
                                Text(
                                    text = spec.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            icon = { Icon(spec.icon, contentDescription = spec.label, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (WORKSPACE_TABS[page].key) {
                    "tasks" -> TasksScreen(
                        workspaceRepo = workspaceRepo,
                        activeTeam = activeTeam,
                        currentUserProfile = currentUserProfile,
                        tasks = tasks,
                        projects = projects,
                        members = members,
                        isManager = isManager,
                        initialProjectFilterId = projectFilterForTasks
                    )
                    "robot_lab" -> RobotLabScreen(
                        workspaceRepo = workspaceRepo,
                        activeTeam = activeTeam,
                        currentUserProfile = currentUserProfile,
                        projects = projects,
                        tasks = tasks,
                        members = members,
                        isManager = isManager,
                        onOpenTasksForProject = { projId ->
                            projectFilterForTasks = projId
                            scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onTaskStatusChanged = { task, newStatus ->
                            val targets = task.effectiveAssigneeIds().ifEmpty {
                                listOfNotNull(currentUid.takeIf { it.isNotBlank() })
                            }
                            scope.launch {
                                val normalized = TeamTaskStatus.normalize(newStatus)
                                val prevLevel = computeLevelInfo(myTotalXp, xpConfig).level
                                if (normalized == TeamTaskStatus.DONE) {
                                    var awardedAny = 0
                                    targets.forEach { targetUid ->
                                        val res = gamificationRepo.awardXpVerified(
                                            targetUserId = targetUid,
                                            teamId = teamId,
                                            sourceType = XpSourceType.TASK_COMPLETED,
                                            sourceId = task.id,
                                            reason = "Görev tamamlandı: ${task.title}",
                                            actorName = actorName,
                                            config = xpConfig,
                                            canWriteAsManager = isManager
                                        )
                                        val data = res.getOrNull()
                                        if (data != null && !data.duplicate && data.awardedXp > 0 && targetUid == currentUid) {
                                            awardedAny = data.awardedXp
                                        }
                                    }
                                    if (awardedAny > 0) {
                                        val nextLevel = computeLevelInfo(myTotalXp + awardedAny, xpConfig)
                                        if (nextLevel.level > prevLevel) {
                                            levelUpInfo = nextLevel
                                        } else {
                                            xpBannerText = "+$awardedAny XP kazandın!"
                                        }
                                    }
                                } else if (TeamTaskStatus.normalize(task.status) == TeamTaskStatus.DONE) {
                                    targets.forEach { targetUid ->
                                        gamificationRepo.revokeXpVerified(
                                            targetUserId = targetUid,
                                            teamId = teamId,
                                            originalSourceType = XpSourceType.TASK_COMPLETED,
                                            sourceId = task.id,
                                            reason = "Görev geri alındı: ${task.title}",
                                            actorName = actorName,
                                            canWriteAsManager = isManager
                                        )
                                    }
                                }
                            }
                        }
                    )
                    "calendar" -> CalendarCompetitionScreen(
                        workspaceRepo = workspaceRepo,
                        activeTeam = activeTeam,
                        currentUserProfile = currentUserProfile,
                        events = events,
                        competitions = competitions,
                        projects = projects,
                        tasks = tasks,
                        isManager = isManager
                    )
                    "inventory" -> InventoryScreen(
                        workspaceRepo = workspaceRepo,
                        activeTeam = activeTeam,
                        currentUserProfile = currentUserProfile,
                        items = inventoryItems,
                        members = members,
                        isManager = isManager
                    )
                    "leaderboard" -> LeaderboardScreen(
                        gamificationRepo = gamificationRepo,
                        activeTeam = activeTeam,
                        members = members,
                        currentUserId = currentUid
                    )
                    else -> TeamStatisticsScreen(
                        activeTeam = activeTeam,
                        members = members,
                        projects = projects,
                        tasks = tasks,
                        competitions = competitions,
                        events = events,
                        inventoryItems = inventoryItems,
                        files = files,
                        ideas = ideas
                    )
                }
            }
        }

        XpEarnedBanner(
            visible = xpBannerText.isNotBlank(),
            message = xpBannerText,
            onDismiss = { xpBannerText = "" },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (levelUpInfo != null) {
        LevelUpCelebrationDialog(
            levelInfo = levelUpInfo!!,
            onDismiss = { levelUpInfo = null }
        )
    }
}
