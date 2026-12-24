package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AchievementDefinition
import com.example.model.ExpertiseTags
import com.example.model.LevelInfo
import com.example.model.ProjectPortfolioItem
import com.example.model.RobotProjectStatus
import com.example.model.UserDigitalProfile
import com.example.model.UserGrowthStats
import com.example.model.XpTransaction
import com.example.ui.theme.blackseaColors
import java.text.SimpleDateFormat
import java.util.Locale

private val cardDateFmt = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR"))

fun badgeIconForKey(iconKey: String): ImageVector = when (iconKey) {
    "task_alt" -> Icons.Default.TaskAlt
    "architecture" -> Icons.Default.Architecture
    "groups" -> Icons.Default.Groups
    "school" -> Icons.Default.School
    "engineering" -> Icons.Default.Engineering
    "emoji_events" -> Icons.Default.EmojiEvents
    else -> Icons.Default.Star
}

@Composable
fun XpEarnedBanner(
    visible: Boolean,
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    AnimatedVisibility(
        visible = visible && message.isNotBlank(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ext.accentBlueSolid,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clickable { onDismiss() }
                .testTag("xp_earned_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(text = message, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LevelUpCelebrationDialog(
    levelInfo: LevelInfo,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(shape = CircleShape, color = ext.accentBlueContainer, modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(30.dp))
                }
            }
        },
        title = {
            Text(
                text = "Seviye Atladın!",
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Seviye ${levelInfo.level}: ${levelInfo.title}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = ext.accentBlue,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Toplam ${levelInfo.totalXp} XP ile takım katkılarına devam ediyorsun.",
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Harika!", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigitalCardExtrasSection(
    levelInfo: LevelInfo,
    digitalProfile: UserDigitalProfile?,
    joinDateMs: Long,
    onEditDigitalProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val bioText = digitalProfile?.bio.orEmpty()
    val tags = digitalProfile?.expertiseTags.orEmpty()
    val joinLabel = if (joinDateMs > 0L) cardDateFmt.format(java.util.Date(joinDateMs)) else "Aktif Üye"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Level & XP Progress strip inside Digital Member Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(listOf(ext.accentBlue.copy(alpha = 0.5f), ext.cardBorder))
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_level_progress_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Seviye ${levelInfo.level} • ${levelInfo.title}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${levelInfo.totalXp} XP",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        color = ext.accentBlue
                    )
                }
                LinearProgressIndicator(
                    progress = { levelInfo.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = ext.accentBlueSolid,
                    trackColor = MaterialTheme.colorScheme.surface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (levelInfo.nextTierMinXp != null) {
                            "Sonraki seviyeye ${levelInfo.xpToNextLevel} XP kaldı"
                        } else {
                            "En yüksek seviyedesin!"
                        },
                        fontSize = 11.sp,
                        color = ext.textSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(11.dp))
                        Text(joinLabel, fontSize = 10.5.sp, color = ext.textMuted)
                    }
                }
            }
        }

        if (bioText.isNotBlank()) {
            Text(
                text = bioText,
                fontSize = 12.5.sp,
                color = ext.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                tags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.accentBlueContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = tag,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.accentBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        TextButton(
            onClick = onEditDigitalProfile,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .heightIn(min = 48.dp)
                .testTag("edit_digital_card_button")
        ) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Biyografi, Uzmanlık & Gizlilik Ayarları",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun PersonalGrowthStatsCard(
    stats: UserGrowthStats,
    earnedBadgesCount: Int,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("personal_growth_stats_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kişisel Gelişim Özeti", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = onOpenLeaderboard,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("profile_open_leaderboard_button")
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp), tint = ext.accentBlue)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sıralama", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GrowthMiniStat(modifier = Modifier.weight(1f), value = "${stats.completedTasks}", label = "Görev")
                GrowthMiniStat(modifier = Modifier.weight(1f), value = "${stats.joinedProjects}", label = "Proje")
                GrowthMiniStat(modifier = Modifier.weight(1f), value = "${stats.completedTrainings}", label = "Eğitim")
                GrowthMiniStat(modifier = Modifier.weight(1f), value = "$earnedBadgesCount", label = "Rozet")
            }
        }
    }
}

@Composable
private fun GrowthMiniStat(modifier: Modifier, value: String, label: String) {
    val ext = MaterialTheme.blackseaColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Black, color = ext.accentBlue)
            Text(label, fontSize = 10.5.sp, color = ext.textSecondary, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BadgesShowcaseCard(
    catalog: List<AchievementDefinition>,
    earnedIds: Set<String>,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_badges_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Başarı Rozetleri", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "${earnedIds.size}/${catalog.size} Kazanıldı",
                    fontSize = 11.5.sp,
                    color = ext.accentBlue,
                    fontWeight = FontWeight.SemiBold
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                catalog.forEach { badge ->
                    val unlocked = badge.id in earnedIds
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (unlocked) ext.accentBlueContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, if (unlocked) ext.accentBlue.copy(alpha = 0.45f) else ext.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth(0.48f)
                            .alpha(if (unlocked) 1f else 0.7f)
                            .testTag("badge_item_${badge.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (unlocked) ext.accentBlueSolid else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (unlocked) badgeIconForKey(badge.iconKey) else Icons.Default.Lock,
                                        contentDescription = badge.title,
                                        tint = if (unlocked) Color.White else ext.textMuted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = badge.title,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (unlocked) "Kazanıldı" else badge.criteriaLabel,
                                    fontSize = 9.5.sp,
                                    color = if (unlocked) ext.accentBlue else ext.textMuted,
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

@Composable
fun ProjectPortfolioCard(
    items: List<ProjectPortfolioItem>,
    onOpenProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_portfolio_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Proje Portfolyosu (${items.size})", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenProjects, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Projeler", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (items.isEmpty()) {
                Text(
                    text = "Henüz aktif olarak yer aldığın bir proje kaydı bulunmuyor.",
                    fontSize = 12.sp,
                    color = ext.textMuted
                )
            } else {
                items.take(5).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenProjects)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (item.coverImageUrl.isNotBlank()) {
                                val model = remember(item.coverImageUrl) { resolveMediaImageModel(item.coverImageUrl) }
                                if (model != null) {
                                    AsyncImage(
                                        model = model,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ext.accentBlueContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Architecture, contentDescription = null, tint = ext.accentBlue)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${item.roleInProject} • ${RobotProjectStatus.displayName(item.status)}",
                                    fontSize = 11.sp,
                                    color = ext.accentBlue,
                                    maxLines = 1
                                )
                                Text(
                                    text = "İlerleme %${item.progressPercent} • Katkı: ${item.tasksCompleted}/${item.tasksAssigned} görev",
                                    fontSize = 10.5.sp,
                                    color = ext.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentXpActivityCard(
    transactions: List<XpTransaction>,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_xp_history_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Son XP ve Takım Aktiviteleri", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (transactions.isEmpty()) {
                Text(
                    text = "Henüz doğrulanmış XP hareketi yok. Görev ve etkinlik katkıları burada listelenir.",
                    fontSize = 12.sp,
                    color = ext.textMuted
                )
            } else {
                transactions.take(6).forEach { tx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.reason, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val dateStr = tx.createdAt?.toDate()?.let { cardDateFmt.format(it) }.orEmpty()
                            if (dateStr.isNotBlank()) {
                                Text(dateStr, fontSize = 10.sp, color = ext.textMuted)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val isPositive = tx.amount >= 0
                        Text(
                            text = if (isPositive) "+${tx.amount} XP" else "${tx.amount} XP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isPositive) ext.accentBlue else ext.dangerText
                        )
                    }
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDigitalProfileDialog(
    initialProfile: UserDigitalProfile?,
    onDismiss: () -> Unit,
    onSave: (
        bio: String,
        expertiseTags: List<String>,
        showBio: Boolean,
        showExpertise: Boolean,
        showProjects: Boolean,
        showBadges: Boolean,
        showStats: Boolean,
        showActivities: Boolean
    ) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    var bio by remember { mutableStateOf(initialProfile?.bio.orEmpty()) }
    var selectedTags by remember { mutableStateOf(initialProfile?.expertiseTags?.toSet() ?: emptySet()) }
    var showBio by remember { mutableStateOf(initialProfile?.showBio ?: true) }
    var showExpertise by remember { mutableStateOf(initialProfile?.showExpertise ?: true) }
    var showProjects by remember { mutableStateOf(initialProfile?.showProjects ?: true) }
    var showBadges by remember { mutableStateOf(initialProfile?.showBadges ?: true) }
    var showStats by remember { mutableStateOf(initialProfile?.showStats ?: true) }
    var showActivities by remember { mutableStateOf(initialProfile?.showActivities ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dijital Üye Kartı & Gizlilik", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 600) bio = it },
                    label = { Text("Kısa Biyografi (${bio.length}/600)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("digital_profile_bio_input")
                )

                Text("Uzmanlık Alanları", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExpertiseTags.ALL.forEach { tag ->
                        val selected = tag in selectedTags
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedTags = if (selected) selectedTags - tag else selectedTags + tag
                            },
                            label = { Text(tag, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ext.accentBlueContainer,
                                selectedLabelColor = ext.accentBlue
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                HorizontalDivider(color = ext.cardBorder)
                Text("Takım Arkadaşlarına Görünürlük", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                Text("E-posta adresin ve hesap ayarların hiçbir zaman paylaşılmaz. Takım rollerin yalnızca yöneticiler tarafından değiştirilebilir.", fontSize = 10.5.sp, color = ext.textMuted)

                PrivacyToggleRow("Biyografiyi göster", showBio) { showBio = it }
                PrivacyToggleRow("Uzmanlık etiketlerini göster", showExpertise) { showExpertise = it }
                PrivacyToggleRow("Proje portfolyosunu göster", showProjects) { showProjects = it }
                PrivacyToggleRow("Başarı rozetlerini göster", showBadges) { showBadges = it }
                PrivacyToggleRow("İstatistikleri göster", showStats) { showStats = it }
                PrivacyToggleRow("Son aktiviteleri göster", showActivities) { showActivities = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        bio.trim(),
                        selectedTags.toList(),
                        showBio,
                        showExpertise,
                        showProjects,
                        showBadges,
                        showStats,
                        showActivities
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp).testTag("digital_profile_save_button")
            ) {
                Text("Kaydet", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("İptal") }
        }
    )
}

@Composable
private fun PrivacyToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
