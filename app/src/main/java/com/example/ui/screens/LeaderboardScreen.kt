package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GamificationRepository
import com.example.model.LeaderboardEntry
import com.example.model.LeaderboardWindow
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.buildLeaderboardEntries
import com.example.ui.components.UserAvatarImage
import com.example.ui.theme.blackseaColors

@Composable
fun LeaderboardScreen(
    gamificationRepo: GamificationRepository,
    activeTeam: TeamInfo,
    members: List<TeamMembership>,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }

    var selectedWindow by remember { mutableStateOf(LeaderboardWindow.WEEKLY) }
    var isTeamScope by remember { mutableStateOf(true) }
    var pageLimit by remember { mutableLongStateOf(200L) }

    val xpConfig by remember(gamificationRepo) {
        gamificationRepo.observeXpRuleConfig()
    }.collectAsState(initial = com.example.model.XpRuleConfig())

    val teamTx by remember(gamificationRepo, teamId, pageLimit) {
        gamificationRepo.observeTeamXpTransactions(teamId, pageLimit)
    }.collectAsState(initial = emptyList())

    val globalTx by remember(gamificationRepo, isTeamScope, pageLimit) {
        if (isTeamScope) kotlinx.coroutines.flow.flowOf(emptyList())
        else gamificationRepo.observeGlobalXpTransactions(pageLimit)
    }.collectAsState(initial = emptyList())

    val digitalProfiles by remember(gamificationRepo) {
        gamificationRepo.observeAllDigitalProfiles(120L)
    }.collectAsState(initial = emptyList())

    val profilesByUid = remember(digitalProfiles) {
        digitalProfiles.associateBy { it.userId.ifBlank { it.id } }
    }
    val membershipsByUid = remember(members) {
        members.associateBy { it.userId }
    }

    val entries = remember(teamTx, globalTx, isTeamScope, selectedWindow, teamId, profilesByUid, membershipsByUid, xpConfig) {
        buildLeaderboardEntries(
            transactions = if (isTeamScope) teamTx else globalTx,
            window = selectedWindow,
            teamIdFilter = if (isTeamScope) teamId else null,
            profilesByUid = profilesByUid,
            membershipsByUid = membershipsByUid,
            config = xpConfig
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("leaderboard_screen")
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column {
                TabRow(
                    selectedTabIndex = LeaderboardWindow.entries.indexOf(selectedWindow),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = ext.accentBlue
                ) {
                    LeaderboardWindow.entries.forEach { window ->
                        val selected = selectedWindow == window
                        Tab(
                            selected = selected,
                            onClick = { selectedWindow = window },
                            text = {
                                Text(
                                    text = window.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("leaderboard_tab_${window.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isTeamScope,
                        onClick = { isTeamScope = true },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Takım Katkısı", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ext.accentBlueContainer,
                            selectedLabelColor = ext.accentBlue
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("leaderboard_scope_team")
                    )
                    FilterChip(
                        selected = !isTeamScope,
                        onClick = { isTeamScope = false },
                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Genel Platform", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ext.accentBlueContainer,
                            selectedLabelColor = ext.accentBlue
                        ),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("leaderboard_scope_global")
                    )
                }
            }
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = ext.textMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Bu dönem için henüz XP kaydı yok",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Görev tamamlama, proje katkısı ve takım etkinliklerinden doğrulanmış XP kazanıldığında sıralama otomatik güncellenir.",
                        fontSize = 12.sp,
                        color = ext.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.accentBlueContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isTeamScope) {
                                "${activeTeam.name} • Takım içi doğrulanmış katkı puanı (${selectedWindow.label})"
                            } else {
                                "BlackSea Robotics Platformu • Genel XP sıralaması (${selectedWindow.label})"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.accentBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (entries.size >= 3) {
                    item {
                        PodiumSummaryCard(entries = entries.take(3))
                    }
                }

                items(items = entries, key = { it.userId }) { entry ->
                    LeaderboardRowCard(
                        entry = entry,
                        isCurrentUser = entry.userId == currentUserId
                    )
                }

                if ((if (isTeamScope) teamTx.size else globalTx.size) >= pageLimit.toInt()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(
                                onClick = { pageLimit += 200L },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Daha Fazla Kayıt Yükle", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumSummaryCard(entries: List<LeaderboardEntry>) {
    val ext = MaterialTheme.blackseaColors
    val ordered = listOfNotNull(entries.getOrNull(1), entries.getOrNull(0), entries.getOrNull(2))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            ordered.forEach { entry ->
                val isFirst = entry.rank == 1
                val medalColor = when (entry.rank) {
                    1 -> Color(0xFFFFB300)
                    2 -> Color(0xFFB0BEC5)
                    else -> Color(0xFFCD7F32)
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = medalColor.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, medalColor)
                    ) {
                        Text(
                            text = "#${entry.rank}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = medalColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    UserAvatarImage(
                        photoUrl = entry.photoUrl,
                        fallbackInitial = entry.displayName.take(1).uppercase(),
                        contentDescription = entry.displayName,
                        size = if (isFirst) 56.dp else 44.dp,
                        initialFontSize = if (isFirst) 20.sp else 16.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.displayName,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "${entry.xp} XP",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = medalColor
                    )
                    Text(
                        text = "Sv.${entry.levelInfo.level}",
                        fontSize = 10.sp,
                        color = ext.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowCard(
    entry: LeaderboardEntry,
    isCurrentUser: Boolean
) {
    val ext = MaterialTheme.blackseaColors
    val borderColor = if (isCurrentUser) ext.accentBlue else ext.cardBorder
    val rankColor = when (entry.rank) {
        1 -> Color(0xFFFFB300)
        2 -> Color(0xFFB0BEC5)
        3 -> Color(0xFFCD7F32)
        else -> ext.textSecondary
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_row_${entry.userId}"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isCurrentUser) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentUser) ext.accentBlueContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "#${entry.rank}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = rankColor,
                modifier = Modifier.width(34.dp),
                textAlign = TextAlign.Center
            )
            UserAvatarImage(
                photoUrl = entry.photoUrl,
                fallbackInitial = entry.displayName.take(1).uppercase(),
                contentDescription = entry.displayName,
                size = 42.dp,
                initialFontSize = 16.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCurrentUser) "${entry.displayName} (Sen)" else entry.displayName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.username.isNotBlank()) {
                        Text("@${entry.username}", fontSize = 11.sp, color = ext.textMuted, maxLines = 1)
                    }
                    Text(
                        text = "Sv.${entry.levelInfo.level} • ${entry.levelInfo.title}",
                        fontSize = 10.5.sp,
                        color = ext.accentBlue,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ext.accentBlueContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(13.dp))
                    Text(
                        text = "${entry.xp} XP",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = ext.accentBlue
                    )
                }
            }
        }
    }
}
