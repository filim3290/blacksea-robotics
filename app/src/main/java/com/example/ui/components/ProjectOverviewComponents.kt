package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.ProjectActivityEntry
import com.example.model.RobotLabAttachment
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.TeamMembership
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.ui.theme.blackseaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val trDateFmt = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR"))

fun formatProjectDateMs(ms: Long): String =
    if (ms > 0L) trDateFmt.format(Date(ms)) else "Belirlenmedi"

@Composable
fun ProjectPriorityChip(priorityRaw: String) {
    val ext = MaterialTheme.blackseaColors
    val normalized = TeamTaskPriority.normalize(priorityRaw)
    val (bg, fg) = when (normalized) {
        TeamTaskPriority.URGENT -> ext.dangerText.copy(alpha = 0.16f) to ext.dangerText
        TeamTaskPriority.HIGH -> ext.amberText.copy(alpha = 0.16f) to ext.amberText
        TeamTaskPriority.LOW -> ext.textMuted.copy(alpha = 0.14f) to ext.textSecondary
        else -> ext.accentBlueContainer.copy(alpha = 0.65f) to ext.accentBlue
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = normalized,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectOverviewHeaderCard(
    project: RobotProject,
    linkedTasks: List<TeamTask>,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val (doneTasks, totalTasks) = project.computeTaskCounts(linkedTasks)
    val progress = project.computeProgressPercent(linkedTasks)
    val memberDisplayNames = remember(project) {
        buildList {
            if (project.leadUserName.isNotBlank()) add(project.leadUserName)
            addAll(project.memberNames)
        }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (project.coverImageUrl.isNotBlank()) {
                val model = remember(project.coverImageUrl) { resolveMediaImageModel(project.coverImageUrl) }
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = "${project.name} kapak görseli",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = ext.accentBlueContainer) {
                    Text(
                        text = RobotProjectStatus.displayName(project.status),
                        color = ext.accentBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                ProjectPriorityChip(priorityRaw = project.priority)
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        text = "${project.season} • ${project.category}",
                        color = ext.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    lineHeight = 19.sp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (totalTasks > 0) "Proje İlerlemesi ($doneTasks/$totalTasks görev)" else "Proje İlerlemesi",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "%$progress",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = ext.accentBlue
                    )
                }
                LinearProgressIndicator(
                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = ext.accentBlueSolid,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            HorizontalDivider(color = ext.cardBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(15.dp))
                    Column {
                        Text("Başlangıç", fontSize = 10.sp, color = ext.textMuted)
                        Text(formatProjectDateMs(project.startDateMs), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = ext.amberText, modifier = Modifier.size(15.dp))
                    Column {
                        Text("Hedef Bitiş", fontSize = 10.sp, color = ext.textMuted)
                        Text(formatProjectDateMs(project.targetDateMs), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                Text(
                    text = "Proje Sorumlusu: ${project.leadUserName.ifBlank { "Atanmadı" }}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (memberDisplayNames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Group, contentDescription = null, tint = ext.textSecondary, modifier = Modifier.size(15.dp))
                        Text("Proje Üyeleri (${memberDisplayNames.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        memberDisplayNames.forEach { memberName ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, ext.cardBorder)
                            ) {
                                Text(
                                    text = memberName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectTasksSectionCard(
    linkedTasks: List<TeamTask>,
    currentUid: String,
    canManageProject: Boolean,
    onAddTaskClick: () -> Unit,
    onOpenAllTasks: () -> Unit,
    onUpdateTaskStatus: (TeamTask, String) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val doneCount = linkedTasks.count { TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Proje Görevleri (${linkedTasks.size})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$doneCount tamamlandı • Durum değiştikçe ilerleme otomatik güncellenir",
                        fontSize = 11.sp,
                        color = ext.textSecondary
                    )
                }
                if (canManageProject) {
                    Button(
                        onClick = onAddTaskClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("project_add_task_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Görev Ekle", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (linkedTasks.isEmpty()) {
                Text(
                    text = "Bu projeye henüz görev atanmadı. İlk görevi ekleyerek ilerleme takibini başlatabilirsiniz.",
                    fontSize = 12.sp,
                    color = ext.textMuted
                )
            } else {
                linkedTasks.forEach { task ->
                    val normStatus = TeamTaskStatus.normalize(task.status)
                    val isDone = normStatus == TeamTaskStatus.DONE
                    val isAssignedToMe = currentUid.isNotBlank() && currentUid in task.effectiveAssigneeIds()
                    val canChangeStatus = canManageProject || isAssignedToMe || task.createdById == currentUid

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_task_row_${task.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = if (isDone) TeamTaskStatus.TODO else TeamTaskStatus.DONE
                                        onUpdateTaskStatus(task, next)
                                    },
                                    enabled = canChangeStatus,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (isDone) "Tamamlandı" else "Tamamla",
                                        tint = if (isDone) ext.accentBlue else ext.textMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else null,
                                        color = if (isDone) ext.textMuted else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaParts = buildList {
                                        val names = task.assigneeNames.filter { it.isNotBlank() }
                                        if (names.isNotEmpty()) add(names.joinToString(", "))
                                        else if (task.assignedToName.isNotBlank()) add(task.assignedToName)
                                        if (task.dueDateText.isNotBlank()) add("Teslim: ${task.dueDateText}")
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            fontSize = 11.sp,
                                            color = ext.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                ProjectPriorityChip(priorityRaw = task.priority)
                            }

                            if (canChangeStatus) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        TeamTaskStatus.TODO to "Bekliyor",
                                        TeamTaskStatus.IN_PROGRESS to "Devam Ediyor",
                                        TeamTaskStatus.DONE to "Tamamlandı"
                                    ).forEach { (stKey, stLabel) ->
                                        val selected = normStatus == stKey
                                        FilterChip(
                                            selected = selected,
                                            onClick = { if (!selected) onUpdateTaskStatus(task, stKey) },
                                            label = { Text(stLabel, fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ext.accentBlueContainer,
                                                selectedLabelColor = ext.accentBlue
                                            ),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenAllTasks,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("project_open_all_tasks_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Yorumlar & Ekler İçin Görev Sekmesini Aç", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ProjectFilesAndActivitySummaryCard(
    attachments: List<RobotLabAttachment>,
    activities: List<ProjectActivityEntry>,
    onOpenAttachment: (RobotLabAttachment) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (attachments.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                        Text("Proje Dosyaları (${attachments.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    attachments.take(5).forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAttachment(att) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = att.name.ifBlank { "Ek Dosya" },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = att.tabSection,
                                    fontSize = 10.sp,
                                    color = ext.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ext.cardBorder),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                    Text("Son Aktiviteler ve Geçmiş", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (activities.isEmpty()) {
                    Text("Henüz aktivite kaydı bulunmuyor.", fontSize = 12.sp, color = ext.textMuted)
                } else {
                    activities.take(8).forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.actionText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            val dateStr = entry.createdAt?.toDate()?.let { trDateFmt.format(it) }.orEmpty()
                            Text(
                                text = listOf(entry.actorName, dateStr).filter { it.isNotBlank() }.joinToString(" • "),
                                fontSize = 10.5.sp,
                                color = ext.textMuted
                            )
                        }
                        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickProjectTaskDialog(
    projectName: String,
    members: List<TeamMembership>,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        description: String,
        priority: String,
        dueDateText: String,
        assigneeIds: List<String>,
        assigneeNames: List<String>
    ) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TeamTaskPriority.NORMAL) }
    var dueDateText by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Projeye Görev Ekle", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(projectName, fontSize = 12.sp, color = ext.accentBlue)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Görev Başlığı *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_quick_task_title")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Görev Açıklaması") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueDateText,
                    onValueChange = { dueDateText = it },
                    label = { Text("Teslim Tarihi (ör: 15.05.2026)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Öncelik", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TeamTaskPriority.ALL.forEach { prio ->
                        FilterChip(
                            selected = priority == prio,
                            onClick = { priority = prio },
                            label = { Text(prio, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (members.isNotEmpty()) {
                    Text("Atanacak Kişiler", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.forEach { m ->
                            val label = m.userName.ifBlank { m.userEmail.substringBefore("@") }
                            val selected = m.userId in selectedIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedIds = if (selected) selectedIds - m.userId else selectedIds + m.userId
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = members.filter { it.userId in selectedIds }
                    onCreate(
                        title.trim(),
                        description.trim(),
                        priority,
                        dueDateText.trim(),
                        chosen.map { it.userId },
                        chosen.map { it.userName.ifBlank { it.userEmail.substringBefore("@") } }
                    )
                },
                enabled = title.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.accentBlueSolid,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("project_quick_task_save")
            ) {
                Text("Görevi Oluştur", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("İptal")
            }
        }
    )
}
