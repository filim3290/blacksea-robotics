package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.RobotProject
import com.example.model.SharedProjectFile
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.model.UserProfile
import com.example.ui.components.FileUploadProgressDialog
import com.example.ui.components.InAppFileViewerDialog
import com.example.ui.components.SharedFileCard
import com.example.ui.components.TeamBadge
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    workspaceRepo: WorkspaceRepository,
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    tasks: List<TeamTask>,
    projects: List<RobotProject>,
    members: List<TeamMembership>,
    isManager: Boolean,
    initialProjectFilterId: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"
    val approvedMembers = remember(members) { members.filter { it.isActive() } }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var priorityFilter by remember { mutableStateOf("all") }
    var subTeamFilter by remember { mutableStateOf("all") }
    var projectFilterId by remember(initialProjectFilterId) { mutableStateOf(initialProjectFilterId) }
    var onlyMyTasks by remember { mutableStateOf(false) }
    var onlyOverdue by remember { mutableStateOf(false) }
    var isCompactListView by remember { mutableStateOf(false) }

    var showTaskFormDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TeamTask?>(null) }
    var selectedTaskForDetail by remember { mutableStateOf<TeamTask?>(null) }

    val nowMs = remember(tasks.size) { System.currentTimeMillis() }

    val filteredTasks = remember(
        tasks,
        searchQuery,
        statusFilter,
        priorityFilter,
        subTeamFilter,
        projectFilterId,
        onlyMyTasks,
        onlyOverdue,
        currentUid
    ) {
        val q = searchQuery.trim().lowercase(Locale.forLanguageTag("tr-TR"))
        tasks.filter { task ->
            val matchesQuery = q.isBlank() ||
                task.title.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) ||
                task.description.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) ||
                task.projectName.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) ||
                task.effectiveAssigneeNames().any { it.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) }
            val matchesStatus = statusFilter == "all" || TeamTaskStatus.normalize(task.status) == statusFilter
            val matchesPriority = priorityFilter == "all" || TeamTaskPriority.normalize(task.priority) == priorityFilter
            val matchesSubTeam = subTeamFilter == "all" || task.subTeam.equals(subTeamFilter, ignoreCase = true)
            val matchesProject = projectFilterId.isBlank() || task.projectId == projectFilterId
            val matchesMine = !onlyMyTasks || (currentUid.isNotBlank() && currentUid in task.effectiveAssigneeIds())
            val matchesOverdue = !onlyOverdue || task.isOverdue(nowMs)
            matchesQuery && matchesStatus && matchesPriority && matchesSubTeam && matchesProject && matchesMine && matchesOverdue
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("enhanced_tasks_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search & Filter Controls
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Görev, sorumlu veya proje ara...", fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = "Ara", tint = ext.textMuted)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Temizle")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tasks_search_input")
                        )

                        IconButton(
                            onClick = { isCompactListView = !isCompactListView },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("tasks_view_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isCompactListView) Icons.Default.ViewAgenda else Icons.Default.ViewList,
                                contentDescription = if (isCompactListView) "Kart Görünümü" else "Liste Görünümü",
                                tint = ext.accentBlue
                            )
                        }
                    }

                    // Status Chips
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == "all",
                            onClick = { statusFilter = "all" },
                            label = { Text("Tümü (${tasks.size})", fontSize = 11.sp) }
                        )
                        TeamTaskStatus.ALL.forEach { st ->
                            val count = tasks.count { TeamTaskStatus.normalize(it.status) == st }
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) "all" else st },
                                label = { Text("${TeamTaskStatus.displayName(st)} ($count)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.accentBlueContainer,
                                    selectedLabelColor = ext.accentBlue
                                )
                            )
                        }
                    }

                    // Quick secondary filters (Mine, Overdue, Priority, SubTeam, Project)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = onlyMyTasks,
                            onClick = { onlyMyTasks = !onlyMyTasks },
                            label = { Text("Bana Atananlar", fontSize = 11.sp) }
                        )
                        val overdueCount = tasks.count { it.isOverdue(nowMs) }
                        FilterChip(
                            selected = onlyOverdue,
                            onClick = { onlyOverdue = !onlyOverdue },
                            label = { Text("Gecikenler ($overdueCount)", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ext.dangerContainer,
                                selectedLabelColor = ext.dangerText
                            )
                        )
                        TeamTaskPriority.ALL.forEach { prio ->
                            FilterChip(
                                selected = priorityFilter == prio,
                                onClick = { priorityFilter = if (priorityFilter == prio) "all" else prio },
                                label = { Text(prio, fontSize = 11.sp) }
                            )
                        }
                        listOf(
                            TeamType.SOFTWARE.displayName,
                            TeamType.MECHANIC.displayName,
                            TeamType.PR.displayName,
                            TeamType.MANAGEMENT.displayName
                        ).forEach { sub ->
                            FilterChip(
                                selected = subTeamFilter == sub,
                                onClick = { subTeamFilter = if (subTeamFilter == sub) "all" else sub },
                                label = { Text(sub, fontSize = 11.sp) }
                            )
                        }
                        projects.forEach { proj ->
                            FilterChip(
                                selected = projectFilterId == proj.id,
                                onClick = { projectFilterId = if (projectFilterId == proj.id) "" else proj.id },
                                label = { Text(proj.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Assignment,
                            contentDescription = null,
                            tint = ext.textMuted,
                            modifier = Modifier.size(46.dp)
                        )
                        Text(
                            text = if (tasks.isEmpty()) "Bu takım için henüz görev yok" else "Filtreye uygun görev bulunamadı",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sağ alttaki 'Görev Ekle' butonuyla sorumlular, son tarih ve robot projesi bağlantısı ekleyebilirsiniz.",
                            fontSize = 12.sp,
                            color = ext.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactListView) 6.dp else 10.dp)
                ) {
                    items(items = filteredTasks, key = { it.id }) { task ->
                        EnhancedTaskItemCard(
                            task = task,
                            compact = isCompactListView,
                            nowMs = nowMs,
                            onClick = { selectedTaskForDetail = task },
                            onQuickAdvanceStatus = {
                                val next = when (TeamTaskStatus.normalize(task.status)) {
                                    TeamTaskStatus.TODO -> TeamTaskStatus.IN_PROGRESS
                                    TeamTaskStatus.IN_PROGRESS -> TeamTaskStatus.IN_REVIEW
                                    TeamTaskStatus.IN_REVIEW -> TeamTaskStatus.DONE
                                    else -> TeamTaskStatus.TODO
                                }
                                scope.launch {
                                    val res = workspaceRepo.updateTaskStatusWithNotify(
                                        teamId = teamId,
                                        task = task,
                                        newStatus = next,
                                        actorName = actorName,
                                        teamName = activeTeam.name
                                    )
                                    if (res.isFailure) {
                                        Toast.makeText(
                                            context,
                                            sanitizeUserErrorMessage(res.exceptionOrNull()),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingTask = null
                showTaskFormDialog = true
            },
            containerColor = ext.accentBlueSolid,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("enhanced_add_task_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Yeni Görev")
                Text("Görev Ekle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    if (showTaskFormDialog) {
        val storagePrefix = if (teamId == PLATFORM_MAIN_TEAM_ID) "" else "teams/$teamId/"
        EnhancedTaskFormDialog(
            existingTask = editingTask,
            members = approvedMembers,
            projects = projects,
            baseRepo = workspaceRepo.baseRepo,
            storagePrefix = storagePrefix,
            onDismiss = { showTaskFormDialog = false },
            onSave = { title, desc, subTeam, prio, status, assigneeIds, assigneeNames, projId, projName, dueMs, dueText, attName, attUrl, attType, attStoragePath, attSize ->
                scope.launch {
                    try {
                        val effectiveType = when {
                            attType.isNotBlank() -> attType
                            attUrl.isNotBlank() -> "link"
                            else -> ""
                        }
                        val res = if (editingTask == null) {
                            workspaceRepo.baseRepo.addTeamTask(
                                teamId = teamId,
                                title = title,
                                description = desc,
                                subTeam = subTeam,
                                createdByName = actorName,
                                priority = prio,
                                dueDateText = dueText,
                                teamName = activeTeam.name,
                                assigneeIds = assigneeIds,
                                assigneeNames = assigneeNames,
                                projectId = projId,
                                projectName = projName,
                                dueDateMs = dueMs,
                                attachmentUrl = attUrl,
                                attachmentName = attName,
                                attachmentType = effectiveType,
                                attachmentStoragePath = attStoragePath,
                                attachmentSize = attSize
                            )
                        } else {
                            workspaceRepo.updateTeamTaskFull(
                                teamId = teamId,
                                task = editingTask!!,
                                title = title,
                                description = desc,
                                subTeam = subTeam,
                                priority = prio,
                                status = status,
                                assigneeIds = assigneeIds,
                                assigneeNames = assigneeNames,
                                projectId = projId,
                                projectName = projName,
                                startDateMs = editingTask!!.startDateMs,
                                dueDateMs = dueMs,
                                dueDateText = dueText,
                                attachmentUrl = attUrl,
                                attachmentName = attName,
                                attachmentType = effectiveType,
                                attachmentStoragePath = attStoragePath,
                                attachmentSize = attSize,
                                actorName = actorName,
                                teamName = activeTeam.name
                            ).map { editingTask!!.id }
                        }
                        if (res.isSuccess) {
                            showTaskFormDialog = false
                            editingTask = null
                            Toast.makeText(context, "Görev kaydedildi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    val liveDetailTask = selectedTaskForDetail?.let { sel ->
        tasks.firstOrNull { it.id == sel.id } ?: sel
    }
    if (liveDetailTask != null) {
        val canEditOrDelete = isManager || (currentUid.isNotBlank() && liveDetailTask.createdById == currentUid)
        TaskDetailDialog(
            task = liveDetailTask,
            teamId = teamId,
            teamName = activeTeam.name,
            currentUid = currentUid,
            currentUserProfile = currentUserProfile,
            isManager = isManager,
            canEditOrDelete = canEditOrDelete,
            workspaceRepo = workspaceRepo,
            onDismiss = { selectedTaskForDetail = null },
            onEdit = {
                editingTask = liveDetailTask
                selectedTaskForDetail = null
                showTaskFormDialog = true
            },
            onDelete = {
                scope.launch {
                    val res = workspaceRepo.baseRepo.deleteTeamTask(teamId, liveDetailTask.id)
                    if (res.isSuccess) {
                        selectedTaskForDetail = null
                        Toast.makeText(context, "Görev silindi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnhancedTaskItemCard(
    task: TeamTask,
    compact: Boolean,
    nowMs: Long,
    onClick: () -> Unit,
    onQuickAdvanceStatus: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val normalizedStatus = TeamTaskStatus.normalize(task.status)
    val normalizedPriority = TeamTaskPriority.normalize(task.priority)
    val isOverdue = task.isOverdue(nowMs)

    val (statusColor, statusBg) = when (normalizedStatus) {
        TeamTaskStatus.DONE -> ext.emeraldText to ext.emeraldSolid.copy(alpha = 0.14f)
        TeamTaskStatus.IN_REVIEW -> Color(0xFF8B5CF6) to Color(0xFF8B5CF6).copy(alpha = 0.14f)
        TeamTaskStatus.IN_PROGRESS -> ext.amberText to ext.amberText.copy(alpha = 0.16f)
        TeamTaskStatus.CANCELLED -> ext.textMuted to MaterialTheme.colorScheme.surfaceVariant
        else -> ext.accentBlue to ext.accentBlueContainer
    }
    val priorityColor = when (normalizedPriority) {
        TeamTaskPriority.URGENT -> ext.dangerText
        TeamTaskPriority.HIGH -> Color(0xFFF97316)
        TeamTaskPriority.LOW -> ext.emeraldText
        else -> ext.accentBlue
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("task_item_card_${task.id}"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isOverdue) ext.dangerText.copy(alpha = 0.45f) else ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg,
                    modifier = Modifier.clickable { onQuickAdvanceStatus() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (normalizedStatus == TeamTaskStatus.DONE) Icons.Default.CheckCircle else Icons.Default.Schedule,
                            contentDescription = "Durumu İlerlet",
                            tint = statusColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = TeamTaskStatus.displayName(normalizedStatus),
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isOverdue) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ext.dangerContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = ext.dangerText, modifier = Modifier.size(11.dp))
                                Text("Gecikti", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ext.dangerText)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = priorityColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = normalizedPriority,
                            color = priorityColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = task.title,
                fontSize = if (compact) 13.5.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )

            if (!compact && task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    fontSize = 12.sp,
                    color = ext.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TeamBadge(teamName = task.subTeam.ifBlank { TeamType.GENERAL.displayName })
                if (task.projectName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ext.accentBlueContainer.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.PrecisionManufacturing, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(11.dp))
                            Text(task.projectName, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ext.accentBlue)
                        }
                    }
                }
                val assignees = task.effectiveAssigneeNames()
                if (assignees.isNotEmpty()) {
                    Text(
                        text = "• ${assignees.joinToString(", ")}",
                        fontSize = 11.sp,
                        color = ext.textSecondary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                if (task.dueDateText.isNotBlank()) {
                    Text(
                        text = "• ${task.dueDateText}",
                        fontSize = 11.sp,
                        color = if (isOverdue) ext.dangerText else ext.textMuted,
                        fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EnhancedTaskFormDialog(
    existingTask: TeamTask?,
    members: List<TeamMembership>,
    projects: List<RobotProject>,
    baseRepo: BlackseaRepository,
    storagePrefix: String,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        subTeam: String,
        priority: String,
        status: String,
        assigneeIds: List<String>,
        assigneeNames: List<String>,
        projectId: String,
        projectName: String,
        dueDateMs: Long,
        dueDateText: String,
        attachmentName: String,
        attachmentUrl: String,
        attachmentType: String,
        attachmentStoragePath: String,
        attachmentSize: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR")) }
    var title by remember { mutableStateOf(existingTask?.title.orEmpty()) }
    var description by remember { mutableStateOf(existingTask?.description.orEmpty()) }
    var selectedSubTeam by remember { mutableStateOf(existingTask?.subTeam?.ifBlank { TeamType.GENERAL.displayName } ?: TeamType.GENERAL.displayName) }
    var selectedPriority by remember { mutableStateOf(TeamTaskPriority.normalize(existingTask?.priority)) }
    var selectedStatus by remember { mutableStateOf(TeamTaskStatus.normalize(existingTask?.status)) }
    var selectedAssigneeIds by remember { mutableStateOf(existingTask?.effectiveAssigneeIds()?.toSet().orEmpty()) }
    var selectedProjectId by remember { mutableStateOf(existingTask?.projectId.orEmpty()) }
    var dueDateMs by remember { mutableLongStateOf(existingTask?.dueDateMs ?: 0L) }
    var dueDateText by remember { mutableStateOf(existingTask?.dueDateText.orEmpty()) }
    var attachmentName by remember { mutableStateOf(existingTask?.attachmentName.orEmpty()) }
    var attachmentUrl by remember { mutableStateOf(existingTask?.attachmentUrl.orEmpty()) }
    var attachmentType by remember { mutableStateOf(existingTask?.attachmentType.orEmpty()) }
    var attachmentStoragePath by remember { mutableStateOf(existingTask?.attachmentStoragePath.orEmpty()) }
    var attachmentSize by remember { mutableLongStateOf(existingTask?.attachmentSize ?: 0L) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedType by remember { mutableStateOf("doc") }
    var pickedSizeFormatted by remember { mutableStateOf("") }
    var showUploadModal by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableIntStateOf(0) }
    var uploadErrorMessage by remember { mutableStateOf<String?>(null) }

    fun handlePickedUri(uri: Uri) {
        pickedUri = uri
        val (name, size) = baseRepo.queryFileMetadata(context, uri)
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        pickedName = name
        pickedType = baseRepo.detectFileType(name, mime)
        pickedSizeFormatted = SharedProjectFile(fileSize = size).getFormattedSize().ifBlank { "$size B" }
        uploadErrorMessage = if (size > 100L * 1024L * 1024L) {
            "Dosya boyutu 100 MB sınırını aşıyor."
        } else {
            null
        }
        uploadProgress = 0
        isUploading = false
        showUploadModal = true
    }

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val subTeams = listOf(
        TeamType.GENERAL.displayName,
        TeamType.SOFTWARE.displayName,
        TeamType.MECHANIC.displayName,
        TeamType.PR.displayName,
        TeamType.MANAGEMENT.displayName
    )

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 660.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (existingTask == null) "Yeni Görev Oluştur" else "Görevi Düzenle",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Görev Başlığı *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Açıklama") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp)
                )

                Text("Alt Ekip", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    subTeams.forEach { st ->
                        FilterChip(
                            selected = selectedSubTeam == st,
                            onClick = { selectedSubTeam = st },
                            label = { Text(st, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Öncelik", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TeamTaskPriority.ALL.forEach { prio ->
                        FilterChip(
                            selected = selectedPriority == prio,
                            onClick = { selectedPriority = prio },
                            label = { Text(prio, fontSize = 11.sp) }
                        )
                    }
                }

                if (existingTask != null) {
                    Text("Durum", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TeamTaskStatus.ALL.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(TeamTaskStatus.displayName(st), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (projects.isNotEmpty()) {
                    Text("Bağlı Robot Projesi (İsteğe Bağlı)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedProjectId.isBlank(),
                            onClick = { selectedProjectId = "" },
                            label = { Text("Proje Yok", fontSize = 11.sp) }
                        )
                        projects.forEach { proj ->
                            FilterChip(
                                selected = selectedProjectId == proj.id,
                                onClick = { selectedProjectId = proj.id },
                                label = { Text(proj.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (members.isNotEmpty()) {
                    Text("Sorumlu Üyeler (Çoklu Seçim)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.forEach { m ->
                            val uid = m.userId
                            val name = m.userName.ifBlank { m.userEmail.substringBefore("@") }
                            val selected = uid in selectedAssigneeIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedAssigneeIds = if (selected) selectedAssigneeIds - uid else selectedAssigneeIds + uid
                                },
                                label = { Text(name, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = dueDateText,
                        onValueChange = { dueDateText = it },
                        label = { Text("Teslim Tarihi / Not") },
                        placeholder = { Text("Örn: 20 Mayıs 17:00") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Tarih Seç", modifier = Modifier.size(16.dp))
                    }
                }

                Text("Cihazdan Ek Yükle veya Link Gir", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            visualMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("task_pick_media_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Fotoğraf veya Video Seç", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Foto / Video", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { filePickerLauncher.launch("*/*") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("task_pick_file_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Cihazdan Dosya Seç", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Dosya Seç", fontSize = 12.sp)
                    }
                }

                if (attachmentUrl.isNotBlank() || attachmentStoragePath.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ext.accentBlueContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                                Column {
                                    Text(
                                        text = attachmentName.ifBlank { "Görev Eki" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeLabel = SharedProjectFile(fileSize = attachmentSize).getFormattedSize()
                                    if (sizeLabel.isNotBlank() || attachmentType.isNotBlank()) {
                                        Text(
                                            text = listOfNotNull(
                                                attachmentType.uppercase().takeIf { it.isNotBlank() },
                                                sizeLabel.takeIf { it.isNotBlank() }
                                            ).joinToString(" · "),
                                            fontSize = 10.5.sp,
                                            color = ext.textSecondary
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    attachmentName = ""
                                    attachmentUrl = ""
                                    attachmentType = ""
                                    attachmentStoragePath = ""
                                    attachmentSize = 0L
                                },
                                modifier = Modifier.size(48.dp).testTag("task_clear_attachment_btn")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Eki Kaldır", tint = ext.dangerText, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = attachmentName,
                    onValueChange = { attachmentName = it },
                    label = { Text("Ek Dosya / Link Adı (İsteğe Bağlı)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = attachmentUrl,
                    onValueChange = {
                        attachmentUrl = it
                        if (attachmentStoragePath.isNotBlank()) {
                            attachmentStoragePath = ""
                            attachmentType = if (it.isNotBlank()) "link" else ""
                            attachmentSize = 0L
                        }
                    },
                    label = { Text("Ek Link URL (Drive, GitHub vb.)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, enabled = !isSaving) {
                        Text("İptal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.trim().length < 2) return@Button
                            isSaving = true
                            val assignedMembers = members.filter { it.userId in selectedAssigneeIds }
                            val ids = assignedMembers.map { it.userId }
                            val names = assignedMembers.map { it.userName.ifBlank { it.userEmail.substringBefore("@") } }
                            val linkedProj = projects.firstOrNull { it.id == selectedProjectId }
                            onSave(
                                title.trim(),
                                description.trim(),
                                selectedSubTeam,
                                selectedPriority,
                                selectedStatus,
                                ids,
                                names,
                                linkedProj?.id.orEmpty(),
                                linkedProj?.name.orEmpty(),
                                dueDateMs,
                                dueDateText.trim(),
                                attachmentName.trim(),
                                attachmentUrl.trim(),
                                attachmentType.trim(),
                                attachmentStoragePath.trim(),
                                attachmentSize
                            )
                        },
                        enabled = !isSaving && title.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("Kaydet", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showUploadModal && pickedUri != null) {
        FileUploadProgressDialog(
            fileName = pickedName,
            fileSizeFormatted = pickedSizeFormatted,
            fileType = pickedType,
            previewUri = pickedUri,
            isUploading = isUploading,
            uploadProgress = uploadProgress,
            errorMessage = uploadErrorMessage,
            onCancel = {
                showUploadModal = false
                pickedUri = null
            },
            onConfirmUpload = {
                val uri = pickedUri ?: return@FileUploadProgressDialog
                scope.launch {
                    isUploading = true
                    uploadErrorMessage = null
                    try {
                        val res = baseRepo.uploadFile(
                            context = context,
                            uri = uri,
                            folder = "${storagePrefix}task_attachments",
                            onProgress = { prog -> uploadProgress = prog }
                        )
                        attachmentName = res.fileName
                        attachmentUrl = res.downloadUrl
                        attachmentType = res.fileType
                        attachmentStoragePath = res.remoteStoragePath.ifBlank { res.storagePath }
                        attachmentSize = res.fileSize
                        isUploading = false
                        showUploadModal = false
                        pickedUri = null
                        Toast.makeText(context, "Görev eki yüklendi!", Toast.LENGTH_SHORT).show()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        isUploading = false
                        uploadErrorMessage = sanitizeUserErrorMessage(e, "Dosya yüklenemedi.")
                    }
                }
            },
            onRetry = { uploadErrorMessage = null }
        )
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = if (dueDateMs > 0L) dueDateMs else System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = state.selectedDateMillis
                        if (picked != null) {
                            dueDateMs = picked
                            dueDateText = dateFmt.format(Date(picked))
                        }
                        showDatePicker = false
                    }
                ) { Text("Seç") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("İptal") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskDetailDialog(
    task: TeamTask,
    teamId: String,
    teamName: String,
    currentUid: String,
    currentUserProfile: UserProfile?,
    isManager: Boolean,
    canEditOrDelete: Boolean,
    workspaceRepo: WorkspaceRepository,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"
    val comments by remember(teamId, task.id) {
        workspaceRepo.observeTaskComments(teamId, task.id)
    }.collectAsState(initial = emptyList())

    var commentInput by remember { mutableStateOf("") }
    var isSendingComment by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<SharedProjectFile?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = task.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f)
                    )
                    if (canEditOrDelete) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = "Düzenle", tint = ext.accentBlue)
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Sil", tint = ext.dangerText)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (task.description.isNotBlank()) {
                        Text(task.description, fontSize = 13.sp, color = ext.textSecondary, lineHeight = 19.sp)
                    }

                    Text("Durumu Değiştir", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TeamTaskStatus.ALL.forEach { st ->
                            val selected = TeamTaskStatus.normalize(task.status) == st
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        scope.launch {
                                            val res = workspaceRepo.updateTaskStatusWithNotify(
                                                teamId = teamId,
                                                task = task,
                                                newStatus = st,
                                                actorName = actorName,
                                                teamName = teamName
                                            )
                                            if (res.isFailure) {
                                                Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                label = { Text(TeamTaskStatus.displayName(st), fontSize = 11.sp) }
                            )
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TeamBadge(teamName = task.subTeam.ifBlank { TeamType.GENERAL.displayName })
                        if (task.projectName.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(8.dp), color = ext.accentBlueContainer) {
                                Text(
                                    text = "Proje: ${task.projectName}",
                                    fontSize = 11.sp,
                                    color = ext.accentBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (task.dueDateText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (task.isOverdue()) ext.dangerContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "Teslim: ${task.dueDateText}",
                                    fontSize = 11.sp,
                                    color = if (task.isOverdue()) ext.dangerText else ext.textSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val assignees = task.effectiveAssigneeNames()
                    if (assignees.isNotEmpty()) {
                        Text(
                            text = "Sorumlular: ${assignees.joinToString(", ")}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (task.attachmentUrl.isNotBlank() || task.attachmentName.isNotBlank() || task.attachmentStoragePath.isNotBlank()) {
                        val isUploadedAttachment = task.attachmentStoragePath.isNotBlank() ||
                            (task.attachmentType.isNotBlank() && !task.attachmentType.equals("link", ignoreCase = true)) ||
                            task.attachmentUrl.startsWith("data:", ignoreCase = true)
                        if (isUploadedAttachment) {
                            val sharedAttachment = remember(task) {
                                SharedProjectFile(
                                    id = "task_${task.id}",
                                    teamId = teamId,
                                    uploadedById = task.createdById,
                                    uploadedByName = task.createdByName,
                                    uploadedByTeam = task.subTeam,
                                    fileName = task.attachmentName.ifBlank { "Görev Eki" },
                                    fileType = task.attachmentType.ifBlank { "doc" },
                                    fileSize = task.attachmentSize,
                                    downloadUrl = task.attachmentUrl,
                                    storagePath = task.attachmentStoragePath
                                )
                            }
                            SharedFileCard(
                                file = sharedAttachment,
                                onOpenFile = { previewFile = it },
                                onDownloadFile = { previewFile = it }
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ext.accentBlueContainer.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = task.attachmentUrl.startsWith("http")) {
                                        try {
                                            uriHandler.openUri(task.attachmentUrl)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Bağlantı açılamadı.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                                    Column {
                                        Text(task.attachmentName.ifBlank { "Ek Bağlantı" }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                        if (task.attachmentUrl.isNotBlank()) {
                                            Text(task.attachmentUrl, fontSize = 11.sp, color = ext.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = "Görev Yorumları (${comments.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (comments.isEmpty()) {
                        Text("Henüz yorum eklenmedi.", fontSize = 12.sp, color = ext.textMuted)
                    } else {
                        comments.forEach { c ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.authorName, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(c.text, fontSize = 12.sp, color = ext.textSecondary)
                                    }
                                    if (isManager || c.authorId == currentUid) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    workspaceRepo.deleteTaskComment(teamId, task.id, c.id)
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Yorumu Sil", tint = ext.dangerText, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commentInput,
                        onValueChange = { commentInput = it },
                        placeholder = { Text("Yorum yaz...", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (commentInput.isNotBlank()) ext.accentBlueSolid else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(44.dp)
                            .clickable(enabled = commentInput.isNotBlank() && !isSendingComment) {
                                val text = commentInput.trim()
                                commentInput = ""
                                isSendingComment = true
                                scope.launch {
                                    val res = workspaceRepo.addTaskComment(
                                        teamId = teamId,
                                        task = task,
                                        text = text,
                                        authorName = actorName,
                                        authorRoles = currentUserProfile?.roles.orEmpty(),
                                        teamName = teamName
                                    )
                                    isSendingComment = false
                                    if (res.isFailure) {
                                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Yorum Gönder",
                                tint = if (commentInput.isNotBlank()) Color.White else ext.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Görevi Sil", fontWeight = FontWeight.Bold, color = ext.dangerText) },
            text = { Text("\"${task.title}\" görevi kalıcı olarak silinsin mi?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White)
                ) { Text("Evet, Sil") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") }
            }
        )
    }

    if (previewFile != null) {
        InAppFileViewerDialog(
            file = previewFile!!,
            onDismiss = { previewFile = null }
        )
    }
}
