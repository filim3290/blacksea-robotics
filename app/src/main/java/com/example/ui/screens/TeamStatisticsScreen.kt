package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.computeTeamStatistics
import com.example.model.IdeaItem
import com.example.model.InventoryItem
import com.example.model.RobotProject
import com.example.model.SharedProjectFile
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamTask
import com.example.ui.theme.blackseaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamStatisticsScreen(
    activeTeam: TeamInfo,
    members: List<TeamMembership>,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    competitions: List<TeamCompetition>,
    events: List<TeamCalendarEvent>,
    inventoryItems: List<InventoryItem>,
    files: List<SharedProjectFile>,
    ideas: List<IdeaItem>,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val stats = remember(members, projects, tasks, competitions, events, inventoryItems, files, ideas) {
        computeTeamStatistics(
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("team_statistics_screen"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ext.accentBlueContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(20.dp))
                    Column {
                        Text("${activeTeam.name} • Canlı İstatistikler", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Tüm metrikler yalnızca aktif çalışma alanındaki gerçek Firestore kayıtlarından hesaplanır.", fontSize = 11.sp, color = ext.textSecondary)
                    }
                }
            }
        }

        // KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatKpiCard(
                        title = "Aktif Üyeler",
                        value = "${stats.totalMembers}",
                        subtitle = if (stats.pendingMembers > 0) "+${stats.pendingMembers} onay bekleyen" else "Aktif kadro",
                        icon = Icons.Default.Groups,
                        accent = ext.accentBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        title = "Robot Projeleri",
                        value = "${stats.activeProjects + stats.completedProjects}",
                        subtitle = "${stats.activeProjects} aktif • ${stats.completedProjects} tamamlanan",
                        icon = Icons.Default.PrecisionManufacturing,
                        accent = Color(0xFF8B5CF6),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatKpiCard(
                        title = "Görev Durumu",
                        value = "${stats.completedTasks}/${stats.totalTasks}",
                        subtitle = "${stats.inProgressTasks} sürüyor • ${stats.overdueTasks} geciken",
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        accent = if (stats.overdueTasks > 0) ext.dangerText else ext.emeraldText,
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        title = "Takvim & Yarışma",
                        value = "${stats.upcomingCompetitions} / ${stats.upcomingEvents}",
                        subtitle = "Yarışma / Yaklaşan etkinlik",
                        icon = Icons.Default.EmojiEvents,
                        accent = ext.amberText,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatKpiCard(
                        title = "Envanter",
                        value = "${stats.totalInventoryItems} çeşit",
                        subtitle = "${stats.totalInventoryUnits} birim • ${stats.lowStockItems} kritik",
                        icon = Icons.Default.Inventory2,
                        accent = if (stats.lowStockItems > 0) ext.dangerText else ext.emeraldText,
                        modifier = Modifier.weight(1f)
                    )
                    StatKpiCard(
                        title = "Bilgi Bankası",
                        value = "${stats.sharedFilesCount} / ${stats.ideasCount}",
                        subtitle = "Paylaşılan dosya / Fikir",
                        icon = Icons.Default.Folder,
                        accent = ext.accentBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7-day Real Activity Chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Son 7 Günlük Gerçek İşlem Akışı", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Görev oluşturma, tamamlama ve dosya paylaşımı toplamı", fontSize = 11.sp, color = ext.textMuted)
                    val maxCount = (stats.weeklyTaskTrend.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                    val total7d = stats.weeklyTaskTrend.sumOf { it.second }
                    if (total7d == 0) {
                        Text("Son 7 günde kaydedilmiş görev veya dosya hareketi yok.", fontSize = 12.sp, color = ext.textSecondary)
                    } else {
                        val barColor = ext.accentBlueSolid
                        val trackColor = MaterialTheme.colorScheme.surfaceVariant
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val count = stats.weeklyTaskTrend.size.coerceAtLeast(1)
                            val slotWidth = size.width / count
                            val barWidth = (slotWidth * 0.48f).coerceAtMost(36.dp.toPx())
                            stats.weeklyTaskTrend.forEachIndexed { idx, (_, value) ->
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                                if (value > 0) {
                                    val barHeight = (value.toFloat() / maxCount.toFloat()) * size.height
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, size.height - barHeight),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            stats.weeklyTaskTrend.forEach { (day, value) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$value", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                    Text(day, fontSize = 10.sp, color = ext.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sub-Team Completion Progress
        if (stats.subTeamProgress.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Alt Ekip Görev Tamamlama", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        stats.subTeamProgress.forEach { sub ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(sub.subTeam, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${sub.doneTasks}/${sub.totalTasks}", fontSize = 12.sp, color = ext.accentBlue, fontWeight = FontWeight.Bold)
                                }
                                LinearProgressIndicator(
                                    progress = { sub.progressRatio.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = ext.emeraldSolid,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Member Activity Overview (factual, non-comparative)
        if (stats.memberContributions.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Üye Katkı Özeti", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        stats.memberContributions.forEach { mc ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mc.userName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(mc.subTeam, fontSize = 10.5.sp, color = ext.textMuted)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${mc.completedTasks}/${mc.assignedTasks} görev", fontSize = 11.sp, color = ext.accentBlue, fontWeight = FontWeight.Medium)
                                    Text("${mc.filesShared} dosya", fontSize = 11.sp, color = ext.emeraldText, fontWeight = FontWeight.Medium)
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
private fun StatKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ext.textSecondary)
            }
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 10.5.sp, color = ext.textMuted)
        }
    }
}
