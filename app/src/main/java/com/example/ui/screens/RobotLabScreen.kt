package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.RobotLabAttachment
import com.example.model.RobotMilestone
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.RobotTestLog
import com.example.model.SharedProjectFile
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.model.UserProfile
import com.example.ui.components.CodeSnippetViewer
import com.example.ui.components.FileUploadProgressDialog
import com.example.ui.components.InAppFileViewerDialog
import com.example.ui.components.ProjectFilesAndActivitySummaryCard
import com.example.ui.components.ProjectOverviewHeaderCard
import com.example.ui.components.ProjectPriorityChip
import com.example.ui.components.ProjectTasksSectionCard
import com.example.ui.components.QuickProjectTaskDialog
import com.example.ui.components.SharedFileCard
import com.example.ui.components.formatProjectDateMs
import com.example.ui.components.resolveMediaImageModel
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RobotLabScreen(
    workspaceRepo: WorkspaceRepository,
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    members: List<TeamMembership>,
    isManager: Boolean,
    onOpenTasksForProject: (String) -> Unit = {},
    onTaskStatusChanged: (TeamTask, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"

    var statusFilter by remember { mutableStateOf("all") }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var showProjectForm by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<RobotProject?>(null) }

    val selectedProject = selectedProjectId?.let { id -> projects.firstOrNull { it.id == id } }

    if (selectedProject != null) {
        BackHandler { selectedProjectId = null }
        RobotProjectDetailView(
            project = selectedProject,
            linkedTasks = remember(tasks, selectedProject.id) { tasks.filter { it.projectId == selectedProject.id } },
            members = members.filter { it.isActive() },
            workspaceRepo = workspaceRepo,
            teamId = teamId,
            teamName = activeTeam.name,
            currentUid = currentUid,
            actorName = actorName,
            isManager = isManager,
            onBack = { selectedProjectId = null },
            onEditProject = {
                editingProject = selectedProject
                showProjectForm = true
            },
            onOpenTasks = { onOpenTasksForProject(selectedProject.id) },
            onTaskStatusChanged = onTaskStatusChanged
        )
    } else {
        val filteredProjects = remember(projects, statusFilter) {
            if (statusFilter == "all") projects
            else projects.filter { RobotProjectStatus.normalize(it.status) == statusFilter }
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("robot_lab_screen")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == "all",
                            onClick = { statusFilter = "all" },
                            label = { Text("Tümü (${projects.size})", fontSize = 11.sp) }
                        )
                        RobotProjectStatus.ALL.forEach { st ->
                            val count = projects.count { RobotProjectStatus.normalize(it.status) == st }
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) "all" else st },
                                label = { Text("${RobotProjectStatus.displayName(st)} ($count)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.accentBlueContainer,
                                    selectedLabelColor = ext.accentBlue
                                )
                            )
                        }
                    }
                }

                if (filteredProjects.isEmpty()) {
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
                            Icon(Icons.Default.PrecisionManufacturing, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(48.dp))
                            Text(
                                text = "Henüz robot projesi eklenmedi",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Mekanik CAD linkleri, elektronik devre notları, yazılım sürümü ve test geçmişini yönetmek için yeni proje oluşturun.",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items = filteredProjects, key = { it.id }) { proj ->
                            val linkedTasks = tasks.filter { it.projectId == proj.id }
                            val progress = proj.computeProgressPercent(linkedTasks)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedProjectId = proj.id }
                                    .testTag("robot_project_card_${proj.id}"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = ext.accentBlueContainer
                                            ) {
                                                Text(
                                                    text = RobotProjectStatus.displayName(proj.status),
                                                    color = ext.accentBlue,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            ProjectPriorityChip(priorityRaw = proj.priority)
                                        }
                                        Text(
                                            text = "${proj.season} • ${proj.category}",
                                            fontSize = 11.sp,
                                            color = ext.textMuted,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (proj.coverImageUrl.isNotBlank()) {
                                        val coverModel = remember(proj.coverImageUrl) { resolveMediaImageModel(proj.coverImageUrl) }
                                        if (coverModel != null) {
                                            AsyncImage(
                                                model = coverModel,
                                                contentDescription = "${proj.name} kapak görseli",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(120.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        }
                                    }

                                    Text(
                                        text = proj.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (proj.description.isNotBlank()) {
                                        Text(
                                            text = proj.description,
                                            fontSize = 12.sp,
                                            color = ext.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("İlerleme", fontSize = 11.sp, color = ext.textSecondary)
                                            Text("%$progress", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                        }
                                        LinearProgressIndicator(
                                            progress = { (progress / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = ext.accentBlueSolid,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (proj.leadUserName.isNotBlank()) {
                                            Text("Sorumlu: ${proj.leadUserName}", fontSize = 11.sp, color = ext.textMuted)
                                        }
                                        Text("Üye: ${proj.effectiveMemberIds().size}", fontSize = 11.sp, color = ext.textMuted)
                                        val (doneCount, totalCount) = proj.computeTaskCounts(linkedTasks)
                                        Text("Görev: $doneCount/$totalCount", fontSize = 11.sp, color = ext.textMuted)
                                        if (proj.targetDateMs > 0L) {
                                            Text("Hedef: ${formatProjectDateMs(proj.targetDateMs)}", fontSize = 11.sp, color = ext.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isManager) {
                FloatingActionButton(
                    onClick = {
                        editingProject = null
                        showProjectForm = true
                    },
                    containerColor = ext.accentBlueSolid,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(18.dp)
                        .testTag("add_robot_project_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Yeni Proje")
                        Text("Yeni Proje", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    if (showProjectForm) {
        val storagePrefix = if (teamId == PLATFORM_MAIN_TEAM_ID) "" else "teams/$teamId/"
        RobotProjectFormDialog(
            existing = editingProject,
            members = members.filter { it.isActive() },
            defaultLeadName = actorName,
            baseRepo = workspaceRepo.baseRepo,
            storagePrefix = storagePrefix,
            onDismiss = { showProjectForm = false },
            onSave = { updatedProj ->
                scope.launch {
                    try {
                        val res = workspaceRepo.saveRobotProject(
                            teamId = teamId,
                            project = updatedProj,
                            actorName = actorName
                        )
                        if (res.isSuccess) {
                            showProjectForm = false
                            editingProject = null
                            Toast.makeText(context, "Robot projesi kaydedildi.", Toast.LENGTH_SHORT).show()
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RobotProjectDetailView(
    project: RobotProject,
    linkedTasks: List<TeamTask>,
    members: List<TeamMembership>,
    workspaceRepo: WorkspaceRepository,
    teamId: String,
    teamName: String,
    currentUid: String,
    actorName: String,
    isManager: Boolean,
    onBack: () -> Unit,
    onEditProject: () -> Unit,
    onOpenTasks: () -> Unit,
    onTaskStatusChanged: (TeamTask, String) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors

    var activeTab by remember { mutableIntStateOf(0) }
    var showQuickTaskDialog by remember { mutableStateOf(false) }
    val testLogs by remember(teamId, project.id) {
        workspaceRepo.observeProjectTestLogs(teamId, project.id)
    }.collectAsState(initial = emptyList())
    val activityLogs by remember(teamId, project.id) {
        workspaceRepo.observeProjectActivity(teamId, project.id)
    }.collectAsState(initial = emptyList())

    var confirmDeleteProject by remember { mutableStateOf(false) }
    var showAddTestLogDialog by remember { mutableStateOf(false) }
    var newCadLink by remember { mutableStateOf("") }
    var newComponent by remember { mutableStateOf("") }
    var newBug by remember { mutableStateOf("") }
    var newMilestoneTitle by remember { mutableStateOf("") }
    var previewFile by remember { mutableStateOf<SharedProjectFile?>(null) }

    val storagePrefix = if (teamId == PLATFORM_MAIN_TEAM_ID) "" else "teams/$teamId/"
    var targetAttachmentSection by remember { mutableStateOf("mechanical") }
    var pickedLabUri by remember { mutableStateOf<Uri?>(null) }
    var pickedLabName by remember { mutableStateOf("") }
    var pickedLabSizeFormatted by remember { mutableStateOf("") }
    var pickedLabType by remember { mutableStateOf("doc") }
    var showLabUploadDialog by remember { mutableStateOf(false) }
    var isUploadingLabFile by remember { mutableStateOf(false) }
    var labUploadProgress by remember { mutableIntStateOf(0) }
    var labUploadError by remember { mutableStateOf<String?>(null) }

    fun handlePickedLabUri(uri: Uri) {
        pickedLabUri = uri
        val (name, size) = workspaceRepo.baseRepo.queryFileMetadata(context, uri)
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        pickedLabName = name
        pickedLabType = workspaceRepo.baseRepo.detectFileType(name, mime)
        pickedLabSizeFormatted = SharedProjectFile(fileSize = size).getFormattedSize().ifBlank { "$size B" }
        labUploadError = if (size > 100L * 1024L * 1024L) {
            "Dosya boyutu 100 MB sınırını aşıyor."
        } else {
            null
        }
        labUploadProgress = 0
        isUploadingLabFile = false
        showLabUploadDialog = true
    }

    val labMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedLabUri(uri)
    }

    val labFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) handlePickedLabUri(uri)
    }

    val canModify = workspaceRepo.canManageProject(project, currentUid, isManager)
    val canDelete = isManager
    val progress = project.computeProgressPercent(linkedTasks)

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                        }
                        Column {
                            Text(project.name, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${project.season} • ${RobotProjectStatus.displayName(project.status)} • %$progress", fontSize = 11.sp, color = ext.accentBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (canModify || canDelete) {
                        Row {
                            if (canModify) {
                                IconButton(onClick = onEditProject) {
                                    Icon(Icons.Default.Edit, contentDescription = "Projeyi Düzenle", tint = ext.accentBlue)
                                }
                            }
                            if (canDelete) {
                                IconButton(onClick = { confirmDeleteProject = true }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Projeyi Sil", tint = ext.dangerText)
                                }
                            }
                        }
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = activeTab,
                    edgePadding = 8.dp
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("Genel & Görevler", fontSize = 11.sp, maxLines = 1) },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("Mekanik", fontSize = 11.sp, maxLines = 1) },
                        icon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = { activeTab = 2 },
                        text = { Text("Elektronik", fontSize = 11.sp, maxLines = 1) },
                        icon = { Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    Tab(
                        selected = activeTab == 3,
                        onClick = { activeTab = 3 },
                        text = { Text("Yazılım", fontSize = 11.sp, maxLines = 1) },
                        icon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    Tab(
                        selected = activeTab == 4,
                        onClick = { activeTab = 4 },
                        text = { Text("Test & Akış", fontSize = 11.sp, maxLines = 1) },
                        icon = { Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        ProjectOverviewHeaderCard(
                            project = project,
                            linkedTasks = linkedTasks
                        )
                    }
                    item {
                        ProjectTasksSectionCard(
                            linkedTasks = linkedTasks,
                            currentUid = currentUid,
                            canManageProject = canModify,
                            onAddTaskClick = { showQuickTaskDialog = true },
                            onOpenAllTasks = onOpenTasks,
                            onUpdateTaskStatus = { task, newStatus ->
                                scope.launch {
                                    val res = workspaceRepo.updateTaskStatusWithNotify(
                                        teamId = teamId,
                                        task = task,
                                        newStatus = newStatus,
                                        actorName = actorName,
                                        teamName = teamName
                                    )
                                    if (res.isSuccess) {
                                        onTaskStatusChanged(task, newStatus)
                                        Toast.makeText(context, "Görev durumu: ${TeamTaskStatus.displayName(newStatus)}", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                    item {
                        ProjectFilesAndActivitySummaryCard(
                            attachments = project.attachments,
                            activities = activityLogs,
                            onOpenAttachment = { att ->
                                previewFile = SharedProjectFile(
                                    id = att.id,
                                    teamId = teamId,
                                    fileName = att.name,
                                    downloadUrl = att.url,
                                    fileType = att.fileType,
                                    fileSize = att.fileSize,
                                    storagePath = att.storagePath,
                                    uploadedByName = att.uploadedByName
                                )
                            }
                        )
                    }
                }
                1 -> {
                    item {
                        LabSectionCard(title = "Mekanik Tasarım Notları") {
                            Text(
                                text = project.mechanicalNotes.ifBlank { "Mekanik tasarım notu henüz girilmedi. Düzenle butonundan ekleyebilirsiniz." },
                                fontSize = 13.sp,
                                color = ext.textSecondary
                            )
                            if (project.mechanicalDrawingsNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Teknik Çizim / Ölçü Notları:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(project.mechanicalDrawingsNotes, fontSize = 12.sp, color = ext.textSecondary)
                            }
                        }
                    }
                    item {
                        LabSectionCard(title = "CAD & Onshape / SolidWorks Bağlantıları (${project.mechanicalCadLinks.size})") {
                            project.mechanicalCadLinks.forEach { link ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ext.accentBlueContainer.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clickable(enabled = link.startsWith("http")) {
                                            try { uriHandler.openUri(link) } catch (_: Exception) {}
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(16.dp))
                                        Text(link, fontSize = 12.sp, color = ext.accentBlue, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newCadLink,
                                    onValueChange = { newCadLink = it },
                                    placeholder = { Text("https://cad.onshape.com/...", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = newCadLink.trim()
                                        if (clean.isNotBlank()) {
                                            newCadLink = ""
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(mechanicalCadLinks = project.mechanicalCadLinks + clean),
                                                    actorName = actorName,
                                                    activitySummary = "CAD bağlantısı eklendi"
                                                )
                                            }
                                        }
                                    },
                                    enabled = newCadLink.isNotBlank()
                                ) { Text("Ekle", fontSize = 12.sp) }
                            }
                        }
                    }
                    item {
                        ProjectTabAttachmentsCard(
                            title = "Mekanik CAD / Teknik Dosyalar",
                            sectionKey = "mechanical",
                            attachments = project.attachments.filter { it.tabSection.ifBlank { "mechanical" } == "mechanical" },
                            teamId = teamId,
                            currentUid = currentUid,
                            isManager = isManager,
                            onPickMedia = {
                                targetAttachmentSection = "mechanical"
                                labMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFile = {
                                targetAttachmentSection = "mechanical"
                                labFileLauncher.launch("*/*")
                            },
                            onOpenAttachment = { previewFile = it },
                            onDeleteAttachment = { att ->
                                scope.launch {
                                    workspaceRepo.removeProjectAttachment(teamId, project, att, actorName)
                                }
                            }
                        )
                    }
                }

                2 -> {
                    item {
                        LabSectionCard(title = "Elektronik Bileşen Listesi (${project.electronicComponents.size})") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                project.electronicComponents.forEach { comp ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = ext.accentBlueContainer) {
                                        Text(comp, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ext.accentBlue, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newComponent,
                                    onValueChange = { newComponent = it },
                                    placeholder = { Text("Örn: RoboRIO 2.0, TalonFX", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = newComponent.trim()
                                        if (clean.isNotBlank()) {
                                            newComponent = ""
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(electronicComponents = (project.electronicComponents + clean).distinct()),
                                                    actorName = actorName,
                                                    activitySummary = "Elektronik bileşen eklendi: $clean"
                                                )
                                            }
                                        }
                                    },
                                    enabled = newComponent.isNotBlank()
                                ) { Text("Ekle", fontSize = 12.sp) }
                            }
                        }
                    }
                    item {
                        LabSectionCard(title = "Bağlantı, Sensör & Test Notları") {
                            Text("Kablolama & Güç Dağıtımı:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(project.electronicWiringNotes.ifBlank { "Henüz eklenmedi." }, fontSize = 12.sp, color = ext.textSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Sensör & Sürücü Özellikleri:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(project.electronicSensorSpecs.ifBlank { "Henüz eklenmedi." }, fontSize = 12.sp, color = ext.textSecondary)
                            if (project.electronicTestNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Elektronik Test Notları:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(project.electronicTestNotes, fontSize = 12.sp, color = ext.textSecondary)
                            }
                        }
                    }
                    item {
                        ProjectTabAttachmentsCard(
                            title = "Elektronik Şema / PCB & Veri Sayfaları",
                            sectionKey = "electronic",
                            attachments = project.attachments.filter { it.tabSection == "electronic" },
                            teamId = teamId,
                            currentUid = currentUid,
                            isManager = isManager,
                            onPickMedia = {
                                targetAttachmentSection = "electronic"
                                labMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFile = {
                                targetAttachmentSection = "electronic"
                                labFileLauncher.launch("*/*")
                            },
                            onOpenAttachment = { previewFile = it },
                            onDeleteAttachment = { att ->
                                scope.launch {
                                    workspaceRepo.removeProjectAttachment(teamId, project, att, actorName)
                                }
                            }
                        )
                    }
                }

                3 -> {
                    item {
                        LabSectionCard(title = "Yazılım Deposu & Sürüm") {
                            Text("Sürüm: ${project.softwareVersion}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ext.emeraldText)
                            if (project.softwareRepoUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ext.accentBlueContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = project.softwareRepoUrl.startsWith("http")) {
                                        try { uriHandler.openUri(project.softwareRepoUrl) } catch (_: Exception) {}
                                    }
                                ) {
                                    Text(
                                        text = project.softwareRepoUrl,
                                        fontSize = 12.sp,
                                        color = ext.accentBlue,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            if (project.softwareNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(project.softwareNotes, fontSize = 12.sp, color = ext.textSecondary)
                            }
                        }
                    }
                    if (project.softwareCodeSnippet.isNotBlank()) {
                        item {
                            CodeSnippetViewer(
                                fileName = "${project.name.take(18)}_snippet (${project.softwareVersion})",
                                codeContent = project.softwareCodeSnippet
                            )
                        }
                    }
                    item {
                        LabSectionCard(title = "Bilinen Hatalar / İyileştirmeler (${project.softwareBugs.size})") {
                            project.softwareBugs.forEachIndexed { idx, bug ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("• $bug", fontSize = 12.sp, color = ext.textSecondary, modifier = Modifier.weight(1f))
                                    TextButton(
                                        onClick = {
                                            val updated = project.softwareBugs.toMutableList().apply { removeAt(idx) }
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(softwareBugs = updated),
                                                    actorName = actorName,
                                                    activitySummary = "Yazılım hatası çözüldü olarak işaretlendi"
                                                )
                                            }
                                        }
                                    ) { Text("Çözüldü", fontSize = 11.sp, color = ext.emeraldText) }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newBug,
                                    onValueChange = { newBug = it },
                                    placeholder = { Text("Örn: Otonom gyro drift", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = newBug.trim()
                                        if (clean.isNotBlank()) {
                                            newBug = ""
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(softwareBugs = project.softwareBugs + clean),
                                                    actorName = actorName,
                                                    activitySummary = "Yazılım hatası kaydedildi"
                                                )
                                            }
                                        }
                                    },
                                    enabled = newBug.isNotBlank()
                                ) { Text("Ekle", fontSize = 12.sp) }
                            }
                        }
                    }
                    item {
                        ProjectTabAttachmentsCard(
                            title = "Yazılım Kod / Konfigürasyon Dosyaları",
                            sectionKey = "software",
                            attachments = project.attachments.filter { it.tabSection == "software" },
                            teamId = teamId,
                            currentUid = currentUid,
                            isManager = isManager,
                            onPickMedia = {
                                targetAttachmentSection = "software"
                                labMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFile = {
                                targetAttachmentSection = "software"
                                labFileLauncher.launch("*/*")
                            },
                            onOpenAttachment = { previewFile = it },
                            onDeleteAttachment = { att ->
                                scope.launch {
                                    workspaceRepo.removeProjectAttachment(teamId, project, att, actorName)
                                }
                            }
                        )
                    }
                }

                else -> {
                    // Milestones
                    item {
                        LabSectionCard(title = "Kilometre Taşları (${project.milestones.count { it.isDone }}/${project.milestones.size})") {
                            project.milestones.forEachIndexed { idx, milestone ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = project.milestones.toMutableList().apply {
                                                set(idx, milestone.copy(isDone = !milestone.isDone))
                                            }
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(milestones = updated),
                                                    actorName = actorName,
                                                    activitySummary = "Kilometre taşı güncellendi: ${milestone.title}"
                                                )
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (milestone.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (milestone.isDone) ext.emeraldText else ext.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(milestone.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newMilestoneTitle,
                                    onValueChange = { newMilestoneTitle = it },
                                    placeholder = { Text("Yeni kilometre taşı...", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = newMilestoneTitle.trim()
                                        if (clean.isNotBlank()) {
                                            newMilestoneTitle = ""
                                            val added = RobotMilestone(id = "m_${System.currentTimeMillis()}", title = clean, isDone = false)
                                            scope.launch {
                                                workspaceRepo.saveRobotProject(
                                                    teamId = teamId,
                                                    project = project.copy(milestones = project.milestones + added),
                                                    actorName = actorName,
                                                    activitySummary = "Kilometre taşı eklendi: $clean"
                                                )
                                            }
                                        }
                                    },
                                    enabled = newMilestoneTitle.isNotBlank()
                                ) { Text("Ekle", fontSize = 12.sp) }
                            }
                        }
                    }

                    // Linked Tasks Summary
                    item {
                        LabSectionCard(title = "Bağlı Görevler (${linkedTasks.size})") {
                            if (linkedTasks.isEmpty()) {
                                Text("Bu projeye bağlı görev henüz yok.", fontSize = 12.sp, color = ext.textMuted)
                            } else {
                                linkedTasks.take(4).forEach { t ->
                                    Text("• ${t.title} (${t.subTeam})", fontSize = 12.sp, color = ext.textSecondary)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenTasks,
                                modifier = Modifier.padding(top = 6.dp)
                            ) { Text("Görevler Sekmesinde Gör", fontSize = 12.sp) }
                        }
                    }

                    // Test Logs
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Test & Geliştirme Kayıtları (${testLogs.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = { showAddTestLogDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                            ) {
                                Text("+ Test Kaydı", fontSize = 12.sp)
                            }
                        }
                    }

                    items(items = testLogs, key = { it.id }) { log ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(log.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when (log.resultStatus) {
                                            "Başarılı" -> ext.emeraldSolid.copy(alpha = 0.14f)
                                            "Başarısız" -> ext.dangerContainer
                                            else -> ext.amberText.copy(alpha = 0.16f)
                                        }
                                    ) {
                                        Text(
                                            text = "${log.subsystem} • ${log.resultStatus}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (log.testNotes.isNotBlank()) {
                                    Text(log.testNotes, fontSize = 12.sp, color = ext.textSecondary)
                                }
                                if (log.issuesFound.isNotBlank()) {
                                    Text("Sorun: ${log.issuesFound}", fontSize = 11.sp, color = ext.dangerText)
                                }
                                if (log.solutionApplied.isNotBlank()) {
                                    Text("Çözüm: ${log.solutionApplied}", fontSize = 11.sp, color = ext.emeraldText)
                                }
                                if (log.mediaUrl.isNotBlank() || log.mediaStoragePath.isNotBlank()) {
                                    val logFile = remember(log) {
                                        SharedProjectFile(
                                            id = "log_${log.id}",
                                            teamId = teamId,
                                            uploadedById = log.authorId,
                                            uploadedByName = log.authorName,
                                            uploadedByTeam = log.subsystem,
                                            fileName = log.mediaName.ifBlank { "${log.title} Medyası" },
                                            fileType = log.mediaType.ifBlank { "image" },
                                            fileSize = log.mediaSize,
                                            downloadUrl = log.mediaUrl,
                                            storagePath = log.mediaStoragePath
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    SharedFileCard(
                                        file = logFile,
                                        onOpenFile = { previewFile = it },
                                        onDownloadFile = { previewFile = it }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Kaydeden: ${log.authorName}", fontSize = 10.sp, color = ext.textMuted)
                                    if (isManager || log.authorId == currentUid) {
                                        TextButton(
                                            onClick = {
                                                scope.launch { workspaceRepo.deleteProjectTestLog(teamId, project.id, log.id) }
                                            }
                                        ) { Text("Sil", fontSize = 11.sp, color = ext.dangerText) }
                                    }
                                }
                            }
                        }
                    }

                    if (activityLogs.isNotEmpty()) {
                        item {
                            LabSectionCard(title = "Son Proje Aktiviteleri") {
                                val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR")) }
                                activityLogs.take(10).forEach { act ->
                                    val timeStr = act.createdAt?.toDate()?.let { fmt.format(it) }.orEmpty()
                                    Text("• ${act.actorName}: ${act.actionText} ($timeStr)", fontSize = 11.sp, color = ext.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLabUploadDialog && pickedLabUri != null) {
        FileUploadProgressDialog(
            fileName = pickedLabName,
            fileSizeFormatted = pickedLabSizeFormatted,
            fileType = pickedLabType,
            previewUri = pickedLabUri,
            isUploading = isUploadingLabFile,
            uploadProgress = labUploadProgress,
            errorMessage = labUploadError,
            onCancel = {
                showLabUploadDialog = false
                pickedLabUri = null
            },
            onConfirmUpload = {
                val uri = pickedLabUri ?: return@FileUploadProgressDialog
                scope.launch {
                    isUploadingLabFile = true
                    labUploadError = null
                    try {
                        val res = workspaceRepo.baseRepo.uploadFile(
                            context = context,
                            uri = uri,
                            folder = "${storagePrefix}robot_lab/$targetAttachmentSection",
                            onProgress = { prog -> labUploadProgress = prog }
                        )
                        val addRes = workspaceRepo.addProjectAttachment(
                            teamId = teamId,
                            project = project,
                            attachment = RobotLabAttachment(
                                id = "att_${System.currentTimeMillis()}",
                                name = res.fileName,
                                url = res.downloadUrl,
                                fileType = res.fileType,
                                fileSize = res.fileSize,
                                storagePath = res.remoteStoragePath.ifBlank { res.storagePath },
                                tabSection = targetAttachmentSection,
                                uploadedById = currentUid,
                                uploadedByName = actorName
                            ),
                            actorName = actorName
                        )
                        isUploadingLabFile = false
                        if (addRes.isSuccess) {
                            showLabUploadDialog = false
                            pickedLabUri = null
                            Toast.makeText(context, "Dosya projeye eklendi!", Toast.LENGTH_SHORT).show()
                        } else {
                            labUploadError = sanitizeUserErrorMessage(addRes.exceptionOrNull(), "Kayıt eklenemedi.")
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        isUploadingLabFile = false
                        labUploadError = sanitizeUserErrorMessage(e, "Dosya yüklenemedi.")
                    }
                }
            },
            onRetry = { labUploadError = null }
        )
    }

    if (showAddTestLogDialog) {
        AddTestLogDialog(
            baseRepo = workspaceRepo.baseRepo,
            storagePrefix = storagePrefix,
            onDismiss = { showAddTestLogDialog = false },
            onSave = { title, subsystem, result, notes, issues, solution, mediaUrl, mediaType, mediaName, mediaStoragePath, mediaSize ->
                scope.launch {
                    val res = workspaceRepo.addProjectTestLog(
                        teamId = teamId,
                        log = RobotTestLog(
                            teamId = teamId,
                            projectId = project.id,
                            title = title,
                            subsystem = subsystem,
                            resultStatus = result,
                            testNotes = notes,
                            issuesFound = issues,
                            solutionApplied = solution,
                            mediaUrl = mediaUrl,
                            mediaType = mediaType,
                            mediaName = mediaName,
                            mediaStoragePath = mediaStoragePath,
                            mediaSize = mediaSize,
                            authorName = actorName
                        )
                    )
                    if (res.isSuccess) {
                        showAddTestLogDialog = false
                        Toast.makeText(context, "Test kaydı eklendi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (confirmDeleteProject) {
        AlertDialog(
            onDismissRequest = { confirmDeleteProject = false },
            title = { Text("Robot Projesini Sil", fontWeight = FontWeight.Bold, color = ext.dangerText) },
            text = { Text("\"${project.name}\" projesi ve tüm test/aktivite geçmişi silinsin mi?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteProject = false
                        scope.launch {
                            val res = workspaceRepo.deleteRobotProject(teamId, project.id)
                            if (res.isSuccess) {
                                Toast.makeText(context, "Proje silindi.", Toast.LENGTH_SHORT).show()
                                onBack()
                            } else {
                                Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White)
                ) { Text("Evet, Sil") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteProject = false }) { Text("Vazgeç") } }
        )
    }

    if (showQuickTaskDialog) {
        QuickProjectTaskDialog(
            projectName = project.name,
            members = members,
            onDismiss = { showQuickTaskDialog = false },
            onCreate = { title, desc, priority, dueText, assigneeIds, assigneeNames ->
                showQuickTaskDialog = false
                scope.launch {
                    val res = workspaceRepo.baseRepo.addTeamTask(
                        teamId = teamId,
                        title = title,
                        description = desc,
                        subTeam = TeamType.GENERAL.displayName,
                        assignedToId = assigneeIds.firstOrNull().orEmpty(),
                        assignedToName = assigneeNames.joinToString(", "),
                        createdByName = actorName,
                        priority = priority,
                        dueDateText = dueText,
                        teamName = teamName,
                        assigneeIds = assigneeIds,
                        assigneeNames = assigneeNames,
                        projectId = project.id,
                        projectName = project.name
                    )
                    if (res.isSuccess) {
                        Toast.makeText(context, "Görev projeye eklendi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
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

@Composable
private fun ProjectTabAttachmentsCard(
    title: String,
    sectionKey: String,
    attachments: List<RobotLabAttachment>,
    teamId: String,
    currentUid: String,
    isManager: Boolean,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onOpenAttachment: (SharedProjectFile) -> Unit,
    onDeleteAttachment: (RobotLabAttachment) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    LabSectionCard(title = "$title (${attachments.size})") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPickMedia,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("lab_pick_media_$sectionKey"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Görsel veya Video Seç", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Foto / Video", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onPickFile,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("lab_pick_file_$sectionKey"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = "Cihazdan Dosya Seç", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Dosya Seç", fontSize = 12.sp)
            }
        }
        if (attachments.isEmpty()) {
            Text(
                text = "Bu sekmeye henüz teknik dosya, CAD, şema veya medya yüklenmedi.",
                fontSize = 12.sp,
                color = ext.textMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                attachments.forEach { att ->
                    val sharedFile = remember(att) {
                        SharedProjectFile(
                            id = att.id,
                            teamId = teamId,
                            uploadedById = att.uploadedById,
                            uploadedByName = att.uploadedByName,
                            uploadedByTeam = sectionKey,
                            fileName = att.name.ifBlank { "Proje Dosyası" },
                            fileType = att.fileType.ifBlank { "doc" },
                            fileSize = att.fileSize,
                            downloadUrl = att.url,
                            storagePath = att.storagePath
                        )
                    }
                    SharedFileCard(
                        file = sharedFile,
                        onOpenFile = onOpenAttachment,
                        onDownloadFile = onOpenAttachment,
                        canDelete = isManager || (currentUid.isNotBlank() && att.uploadedById == currentUid),
                        onDelete = { onDeleteAttachment(att) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LabSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RobotProjectFormDialog(
    existing: RobotProject?,
    members: List<TeamMembership>,
    defaultLeadName: String,
    baseRepo: BlackseaRepository,
    storagePrefix: String,
    onDismiss: () -> Unit,
    onSave: (RobotProject) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var coverImageUrl by remember { mutableStateOf(existing?.coverImageUrl.orEmpty()) }
    var coverImageStoragePath by remember { mutableStateOf(existing?.coverImageStoragePath.orEmpty()) }
    var isUploadingCover by remember { mutableStateOf(false) }
    var season by remember { mutableStateOf(existing?.season?.ifBlank { "2026" } ?: "2026") }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "FRC / TEKNOFEST" } ?: "FRC / TEKNOFEST") }
    var priority by remember { mutableStateOf(TeamTaskPriority.normalize(existing?.priority)) }
    var status by remember { mutableStateOf(RobotProjectStatus.normalize(existing?.status)) }
    var leadName by remember { mutableStateOf(existing?.leadUserName?.ifBlank { defaultLeadName } ?: defaultLeadName) }
    var leadId by remember { mutableStateOf(existing?.leadUserId.orEmpty()) }
    var selectedMemberIds by remember { mutableStateOf(existing?.effectiveMemberIds()?.toSet() ?: emptySet()) }
    var startDateMs by remember { mutableLongStateOf(existing?.startDateMs ?: 0L) }
    var targetDateMs by remember { mutableLongStateOf(existing?.targetDateMs ?: 0L) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var mechanicalNotes by remember { mutableStateOf(existing?.mechanicalNotes.orEmpty()) }
    var electronicWiringNotes by remember { mutableStateOf(existing?.electronicWiringNotes.orEmpty()) }
    var electronicSensorSpecs by remember { mutableStateOf(existing?.electronicSensorSpecs.orEmpty()) }
    var softwareRepoUrl by remember { mutableStateOf(existing?.softwareRepoUrl.orEmpty()) }
    var softwareVersion by remember { mutableStateOf(existing?.softwareVersion?.ifBlank { "v1.0.0" } ?: "v1.0.0") }
    var softwareNotes by remember { mutableStateOf(existing?.softwareNotes.orEmpty()) }
    var softwareCodeSnippet by remember { mutableStateOf(existing?.softwareCodeSnippet.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingCover = true
                try {
                    val res = baseRepo.uploadFile(
                        context = context,
                        uri = uri,
                        folder = "${storagePrefix}robot_lab/covers"
                    )
                    coverImageUrl = res.downloadUrl
                    coverImageStoragePath = res.remoteStoragePath.ifBlank { res.storagePath }
                    Toast.makeText(context, "Kapak görseli yüklendi.", Toast.LENGTH_SHORT).show()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Toast.makeText(context, sanitizeUserErrorMessage(e, "Kapak görseli yüklenemedi."), Toast.LENGTH_SHORT).show()
                } finally {
                    isUploadingCover = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving && !isUploadingCover) onDismiss() },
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
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (existing == null) "Yeni Robot Projesi" else "Projeyi Düzenle", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                Text("Robot Kapak Fotoğrafı", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                if (coverImageUrl.isNotBlank()) {
                    val coverModel = remember(coverImageUrl) { resolveMediaImageModel(coverImageUrl) }
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = "Proje Kapak Görseli",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            coverPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploadingCover && !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("robot_project_pick_cover_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isUploadingCover) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Yükleniyor...", fontSize = 12.sp)
                        } else {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Kapak Görseli Seç", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (coverImageUrl.isBlank()) "Galeriden Kapak Seç" else "Görseli Değiştir", fontSize = 12.sp)
                        }
                    }
                    if (coverImageUrl.isNotBlank()) {
                        TextButton(
                            onClick = {
                                coverImageUrl = ""
                                coverImageStoragePath = ""
                            },
                            enabled = !isUploadingCover && !isSaving,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Kaldır", color = ext.dangerText, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Robot / Proje Adı *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Genel Açıklama") }, minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = season, onValueChange = { season = it }, label = { Text("Sezon") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true, modifier = Modifier.weight(1.4f))
                }

                Text("Proje Durumu", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RobotProjectStatus.ALL.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(RobotProjectStatus.displayName(st), fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text("Öncelik Seviyesi", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TeamTaskPriority.ALL.forEach { prio ->
                        FilterChip(
                            selected = priority == prio,
                            onClick = { priority = prio },
                            label = { Text(prio, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (startDateMs > 0L) "Baş: ${formatProjectDateMs(startDateMs)}" else "Başlangıç Tarihi",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { showTargetPicker = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (targetDateMs > 0L) "Bitiş: ${formatProjectDateMs(targetDateMs)}" else "Hedef Bitiş",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (members.isNotEmpty()) {
                    Text("Proje Sorumlusu", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEach { m ->
                            val mName = m.userName.ifBlank { m.userEmail.substringBefore("@") }
                            FilterChip(
                                selected = leadId == m.userId || (leadId.isBlank() && leadName == mName),
                                onClick = {
                                    leadId = m.userId
                                    leadName = mName
                                    selectedMemberIds = selectedMemberIds + m.userId
                                },
                                label = { Text(mName, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text("Projeye Katılan Üyeler (${selectedMemberIds.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        members.forEach { m ->
                            val mName = m.userName.ifBlank { m.userEmail.substringBefore("@") }
                            val isSelected = m.userId in selectedMemberIds || m.userId == leadId
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedMemberIds = if (isSelected && m.userId != leadId) {
                                        selectedMemberIds - m.userId
                                    } else {
                                        selectedMemberIds + m.userId
                                    }
                                },
                                label = { Text(mName, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(value = mechanicalNotes, onValueChange = { mechanicalNotes = it }, label = { Text("Mekanik Tasarım Notları") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = electronicWiringNotes, onValueChange = { electronicWiringNotes = it }, label = { Text("Elektronik Kablolama & Güç Notları") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = electronicSensorSpecs, onValueChange = { electronicSensorSpecs = it }, label = { Text("Sensör / Sürücü Özellikleri") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = softwareVersion, onValueChange = { softwareVersion = it }, label = { Text("Yazılım Sürümü") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = softwareRepoUrl, onValueChange = { softwareRepoUrl = it }, label = { Text("GitHub Repo URL") }, singleLine = true, modifier = Modifier.weight(1.6f))
                }
                OutlinedTextField(value = softwareNotes, onValueChange = { softwareNotes = it }, label = { Text("Yazılım & Kontrol Notları") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = softwareCodeSnippet, onValueChange = { softwareCodeSnippet = it }, label = { Text("Örnek Kod Parçası (İsteğe Bağlı)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !isSaving && !isUploadingCover, modifier = Modifier.heightIn(min = 48.dp)) { Text("İptal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.trim().length < 2) return@Button
                            isSaving = true
                            val base = existing ?: RobotProject()
                            val chosenMembers = members.filter { it.userId in selectedMemberIds || it.userId == leadId }
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    description = description.trim(),
                                    coverImageUrl = coverImageUrl.trim(),
                                    coverImageStoragePath = coverImageStoragePath.trim(),
                                    season = season.trim(),
                                    category = category.trim(),
                                    priority = priority,
                                    status = status,
                                    leadUserId = leadId,
                                    leadUserName = leadName.trim(),
                                    memberIds = (chosenMembers.map { it.userId } + leadId).filter { it.isNotBlank() }.distinct(),
                                    memberNames = (chosenMembers.map { it.userName.ifBlank { it.userEmail.substringBefore("@") } } + leadName.trim()).filter { it.isNotBlank() }.distinct(),
                                    startDateMs = startDateMs,
                                    targetDateMs = targetDateMs,
                                    mechanicalNotes = mechanicalNotes.trim(),
                                    electronicWiringNotes = electronicWiringNotes.trim(),
                                    electronicSensorSpecs = electronicSensorSpecs.trim(),
                                    softwareRepoUrl = softwareRepoUrl.trim(),
                                    softwareVersion = softwareVersion.trim(),
                                    softwareNotes = softwareNotes.trim(),
                                    softwareCodeSnippet = softwareCodeSnippet
                                )
                            )
                        },
                        enabled = !isSaving && !isUploadingCover && name.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Kaydet", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showStartPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = startDateMs.takeIf { it > 0L })
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    startDateMs = pickerState.selectedDateMillis ?: 0L
                    showStartPicker = false
                }) { Text("Seç") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("İptal") } }
        ) { DatePicker(state = pickerState) }
    }

    if (showTargetPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = targetDateMs.takeIf { it > 0L })
        DatePickerDialog(
            onDismissRequest = { showTargetPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    targetDateMs = pickerState.selectedDateMillis ?: 0L
                    showTargetPicker = false
                }) { Text("Seç") }
            },
            dismissButton = { TextButton(onClick = { showTargetPicker = false }) { Text("İptal") } }
        ) { DatePicker(state = pickerState) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTestLogDialog(
    baseRepo: BlackseaRepository,
    storagePrefix: String,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        subsystem: String,
        resultStatus: String,
        notes: String,
        issues: String,
        solution: String,
        mediaUrl: String,
        mediaType: String,
        mediaName: String,
        mediaStoragePath: String,
        mediaSize: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    var title by remember { mutableStateOf("") }
    var subsystem by remember { mutableStateOf("Genel") }
    var resultStatus by remember { mutableStateOf("Başarılı") }
    var notes by remember { mutableStateOf("") }
    var issues by remember { mutableStateOf("") }
    var solution by remember { mutableStateOf("") }
    var mediaUrl by remember { mutableStateOf("") }
    var mediaType by remember { mutableStateOf("") }
    var mediaName by remember { mutableStateOf("") }
    var mediaStoragePath by remember { mutableStateOf("") }
    var mediaSize by remember { mutableLongStateOf(0L) }

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedType by remember { mutableStateOf("image") }
    var pickedSizeFormatted by remember { mutableStateOf("") }
    var showUploadModal by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableIntStateOf(0) }
    var uploadErrorMessage by remember { mutableStateOf<String?>(null) }

    fun handlePickedUri(uri: Uri) {
        pickedUri = uri
        val (fName, fSize) = baseRepo.queryFileMetadata(context, uri)
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        pickedName = fName
        pickedType = baseRepo.detectFileType(fName, mime)
        pickedSizeFormatted = SharedProjectFile(fileSize = fSize).getFormattedSize().ifBlank { "$fSize B" }
        uploadErrorMessage = if (fSize > 100L * 1024L * 1024L) {
            "Dosya boyutu 100 MB sınırını aşıyor."
        } else {
            null
        }
        uploadProgress = 0
        isUploading = false
        showUploadModal = true
    }

    val testMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val testFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yeni Test Kaydı", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Test Başlığı *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Alt Sistem", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Genel", "Mekanik", "Elektronik", "Yazılım").forEach { sub ->
                        FilterChip(selected = subsystem == sub, onClick = { subsystem = sub }, label = { Text(sub, fontSize = 11.sp) })
                    }
                }
                Text("Sonuç", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Başarılı", "Kısmi", "Başarısız").forEach { res ->
                        FilterChip(selected = resultStatus == res, onClick = { resultStatus = res }, label = { Text(res, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Test Notları") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = issues, onValueChange = { issues = it }, label = { Text("Bulunan Sorun (İsteğe Bağlı)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = solution, onValueChange = { solution = it }, label = { Text("Uygulanan Çözüm (İsteğe Bağlı)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Test Medyası / Log Dosyası (İsteğe Bağlı)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { testMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("testlog_pick_media_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Test Fotoğrafı veya Videosu Seç", modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Foto/Video", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { testFileLauncher.launch("*/*") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("testlog_pick_file_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Test Log Dosyası Seç", modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Log/Dosya", fontSize = 11.sp)
                    }
                }

                if (mediaUrl.isNotBlank() || mediaStoragePath.isNotBlank()) {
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(15.dp))
                                Text(mediaName.ifBlank { "Test Medyası" }, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    mediaUrl = ""
                                    mediaType = ""
                                    mediaName = ""
                                    mediaStoragePath = ""
                                    mediaSize = 0L
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Medyayı Kaldır", tint = ext.dangerText, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title.trim(),
                        subsystem,
                        resultStatus,
                        notes.trim(),
                        issues.trim(),
                        solution.trim(),
                        mediaUrl.trim(),
                        mediaType.trim(),
                        mediaName.trim(),
                        mediaStoragePath.trim(),
                        mediaSize
                    )
                },
                enabled = title.trim().length >= 2
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )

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
                            folder = "${storagePrefix}robot_lab/test_logs",
                            onProgress = { prog -> uploadProgress = prog }
                        )
                        mediaUrl = res.downloadUrl
                        mediaType = res.fileType
                        mediaName = res.fileName
                        mediaStoragePath = res.remoteStoragePath.ifBlank { res.storagePath }
                        mediaSize = res.fileSize
                        isUploading = false
                        showUploadModal = false
                        pickedUri = null
                        Toast.makeText(context, "Test dosyası yüklendi.", Toast.LENGTH_SHORT).show()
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
}
