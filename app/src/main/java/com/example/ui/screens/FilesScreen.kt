package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.model.SharedProjectFile
import com.example.model.UgcReportTargetType
import com.example.model.UserProfile
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.FileUploadProgressDialog
import com.example.ui.components.InAppFileViewerDialog
import com.example.ui.components.SharedFileCard
import com.example.ui.components.UgcReportDialog
import com.example.ui.components.UgcTermsAcceptanceDialog
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.blackseaColors
import com.example.util.downloadFileToDevice
import com.example.util.logDebugError
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilesScreen(
    repository: BlackseaRepository,
    currentUserProfile: UserProfile?,
    activeTeam: TeamInfo = TeamInfo.mainBlackseaTeam(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors

    val activeTeamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val activeTeamName = activeTeam.name.ifBlank { "BlackSea Robotics" }
    val storagePrefix = if (activeTeamId == PLATFORM_MAIN_TEAM_ID) "" else "teams/$activeTeamId/"

    val fileTypes = remember {
        listOf("Hepsi", "Kod", "Görsel", "Video", "Ses", "PDF", "CAD", "ZIP", "Belge")
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { fileTypes.size })
    val chipRowState = rememberLazyListState()
    LaunchedEffect(pagerState.currentPage) {
        chipRowState.animateScrollToItem(pagerState.currentPage)
    }

    val blockedIds = remember(currentUserProfile?.blockedUserIds) {
        currentUserProfile?.blockedUserIds.orEmpty().toSet()
    }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()

    val files by remember(activeTeamId, blockedIds) {
        repository.observeSharedFiles(teamId = activeTeamId)
    }.collectAsState(initial = emptyList())
    val visibleFiles = remember(files, blockedIds) {
        if (blockedIds.isEmpty()) files else files.filter { it.uploadedById !in blockedIds }
    }

    // File Preview Modal, UGC Safety & Delete Confirmation
    var activePreviewFile by remember { mutableStateOf<SharedProjectFile?>(null) }
    var fileToDelete by remember { mutableStateOf<SharedProjectFile?>(null) }
    var isDeletingFile by remember { mutableStateOf(false) }
    var showUgcTermsGate by remember { mutableStateOf(false) }
    var isAcceptingTerms by remember { mutableStateOf(false) }
    var fileToReport by remember { mutableStateOf<SharedProjectFile?>(null) }
    var isSubmittingReport by remember { mutableStateOf(false) }
    var userToBlock by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isBlockingUser by remember { mutableStateOf(false) }

    var scopeFilter by remember { mutableStateOf("all") } // all, general, subteam, project
    var uploadScopeType by remember { mutableStateOf("general") }

    // Real File Upload State
    var pickedFileUri by remember { mutableStateOf<Uri?>(null) }
    var pickedFileName by remember { mutableStateOf("") }
    var pickedFileSizeFormatted by remember { mutableStateOf("") }
    var pickedFileType by remember { mutableStateOf("other") }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableIntStateOf(0) }
    var uploadErrorMessage by remember { mutableStateOf<String?>(null) }
    var showUploadModal by remember { mutableStateOf(false) }
    var showPickerOptions by remember { mutableStateOf(false) }

    fun handlePickedUri(uri: Uri) {
        pickedFileUri = uri
        val (name, size) = repository.queryFileMetadata(context, uri)
        val mimeType = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        val type = repository.detectFileType(name, mimeType)
        pickedFileName = name
        pickedFileType = type

        val kb = size / 1024.0
        val mb = kb / 1024.0
        pickedFileSizeFormatted = if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else if (kb >= 1.0) {
            String.format(Locale.US, "%.0f KB", kb)
        } else {
            "$size B"
        }

        uploadErrorMessage = if (size > 100L * 1024L * 1024L) {
            "Dosya boyutu 100 MB sınırını aşıyor."
        } else {
            null
        }
        uploadProgress = 0
        isUploading = false
        showUploadModal = true
    }

    // Zero-permission Photo & Video Picker Launcher
    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    // Real Device File Picker Launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val isManager = currentUserProfile?.isManagerAccount() == true

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("files_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Tabs
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    LazyRow(
                        state = chipRowState,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(fileTypes) { index, type ->
                            val selected = pagerState.currentPage == index
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                                label = { Text(type, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "all" to "Tüm Alanlar",
                            "general" to "Genel",
                            "subteam" to "Alt Ekip",
                            "project" to "Proje"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = scopeFilter == key,
                                onClick = { scopeFilter = key },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(
                        text = "Güvenlik: Kişisel kimlik, telefon, ev adresi veya okul no içeren dosya paylaşmayın.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag("files_pii_notice")
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isUploading && !isDeletingFile,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { pageIndex ->
                val pageTypeFilter = fileTypes[pageIndex]
                val pageFiles = remember(visibleFiles, pageTypeFilter, scopeFilter) {
                    visibleFiles.filter { file ->
                        val matchesType = when (pageTypeFilter) {
                            "Hepsi" -> true
                            "Kod" -> file.fileType == "code"
                            "Görsel" -> file.fileType == "image"
                            "Video" -> file.fileType == "video"
                            "Ses" -> file.fileType == "audio"
                            "PDF" -> file.fileType == "pdf"
                            "CAD" -> file.fileType == "cad"
                            "ZIP" -> file.fileType == "zip"
                            "Belge" -> file.fileType == "doc" || file.fileType == "text"
                            else -> true
                        }
                        val normalizedFileScope = file.scopeType.ifBlank { "general" }
                        val matchesScope = scopeFilter == "all" || normalizedFileScope.equals(scopeFilter, ignoreCase = true)
                        matchesType && matchesScope
                    }
                }

                if (pageFiles.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = ext.textMuted,
                                modifier = Modifier.size(52.dp)
                            )
                            Text(
                                text = "Henüz paylaşılan bir dosya yok",
                                color = ext.textSecondary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Aşağıdaki butona basarak cihazınızdan kod, CAD veya PDF yükleyin",
                                color = ext.textMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = pageFiles,
                            key = { index, file -> "${file.id.ifBlank { file.fileName }}_$index" }
                        ) { _, file ->
                            val canDelete = isManager || file.uploadedById == currentUid
                            val canReportOrBlock = file.uploadedById.isNotBlank() && file.uploadedById != currentUid
                            SharedFileCard(
                                file = file,
                                onOpenFile = { activePreviewFile = it },
                                onDownloadFile = {
                                    downloadFileToDevice(context, it.fileName, it.downloadUrl, it.content)
                                },
                                canDelete = canDelete,
                                onDelete = {
                                    fileToDelete = file
                                },
                                canReportOrBlock = canReportOrBlock,
                                onReportFile = { fileToReport = file },
                                onBlockUploader = {
                                    userToBlock = file.uploadedById to file.uploadedByName.ifBlank { "Kullanıcı" }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Floating Action Button to pick & upload photo/video or general file
        FloatingActionButton(
            onClick = {
                if (currentUserProfile?.hasAcceptedCurrentUgcTerms() == true) {
                    showPickerOptions = true
                } else {
                    showUgcTermsGate = true
                }
            },
            containerColor = ElectricBlue,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("upload_file_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(imageVector = Icons.Default.UploadFile, contentDescription = "Dosya Yükle")
                Text("Dosya Ekle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        if (showPickerOptions) {
            AlertDialog(
                onDismissRequest = { showPickerOptions = false },
                title = { Text("Dosya veya Medya Yükle", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showPickerOptions = false
                                    visualMediaLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                                .testTag("files_pick_media_option"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.emeraldSolid.copy(alpha = 0.15f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = ext.emeraldText, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column {
                                    Text("Görsel / Video Seç", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Önizlemeli fotoğraf veya video yükleyin", fontSize = 11.sp, color = ext.textMuted)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showPickerOptions = false
                                    filePickerLauncher.launch("*/*")
                                }
                                .testTag("files_pick_any_option"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ext.accentBlueContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Column {
                                    Text("Tüm Cihaz Dosyaları", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Text("PDF, Kod, CAD, ZIP, Belge (Maks 100 MB)", fontSize = 11.sp, color = ext.textMuted)
                                }
                            }
                        }
                        Text("Kapsam Alanı", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("general" to "Genel", "subteam" to "Alt Ekip", "project" to "Proje").forEach { (key, label) ->
                                FilterChip(
                                    selected = uploadScopeType == key,
                                    onClick = { uploadScopeType = key },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showPickerOptions = false }) {
                        Text("İptal")
                    }
                }
            )
        }

        // In-App File Viewer Dialog
        if (activePreviewFile != null) {
            InAppFileViewerDialog(
                file = activePreviewFile!!,
                onDismiss = { activePreviewFile = null }
            )
        }

        // File Upload Progress Modal
        if (showUploadModal && pickedFileUri != null) {
            FileUploadProgressDialog(
                fileName = pickedFileName,
                fileSizeFormatted = pickedFileSizeFormatted,
                fileType = pickedFileType,
                previewUri = pickedFileUri,
                isUploading = isUploading,
                uploadProgress = uploadProgress,
                errorMessage = uploadErrorMessage,
                onCancel = {
                    showUploadModal = false
                    pickedFileUri = null
                },
                onConfirmUpload = {
                    val uri = pickedFileUri ?: return@FileUploadProgressDialog
                    scope.launch {
                        isUploading = true
                        uploadErrorMessage = null
                        try {
                            val uploadResult = repository.uploadFile(
                                context = context,
                                uri = uri,
                                folder = "${storagePrefix}workspace_files",
                                onProgress = { prog -> uploadProgress = prog }
                            )

                            repository.addSharedFile(
                                roomId = "general",
                                fileName = uploadResult.fileName,
                                fileType = uploadResult.fileType,
                                fileSize = uploadResult.fileSize,
                                description = "Çalışma dosyası",
                                content = uploadResult.textContent,
                                downloadUrl = uploadResult.downloadUrl,
                                storagePath = uploadResult.storagePath,
                                thumbnailUrl = uploadResult.thumbnailUrl,
                                mediaDurationMs = uploadResult.mediaDurationMs,
                                uploadedByName = currentUserProfile?.getFullName() ?: "Takım Üyesi",
                                uploadedByTeam = currentUserProfile?.team ?: "",
                                uploadedByRoles = currentUserProfile?.roles ?: emptyList(),
                                notifyTeam = true,
                                teamId = activeTeamId,
                                teamName = activeTeamName,
                                scopeType = uploadScopeType,
                                subTeam = if (uploadScopeType == "subteam") (currentUserProfile?.team ?: "") else ""
                            )

                            isUploading = false
                            showUploadModal = false
                            pickedFileUri = null
                            Toast.makeText(context, "Dosya başarıyla gönderildi!", Toast.LENGTH_SHORT).show()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            logDebugError("FilesScreen", "Upload shared file failed", e)
                            isUploading = false
                            uploadErrorMessage = sanitizeUserErrorMessage(e, "Dosya yüklenemedi. Lütfen tekrar deneyin.")
                        }
                    }
                },
                onRetry = {
                    uploadErrorMessage = null
                }
            )
        }

        // Delete Shared File Confirmation Dialog
        if (fileToDelete != null) {
            val targetFile = fileToDelete!!
            AlertDialog(
                onDismissRequest = { if (!isDeletingFile) fileToDelete = null },
                title = { Text("Dosyayı Sil", fontWeight = FontWeight.Bold, color = ext.dangerText) },
                text = {
                    Text(
                        "\"${targetFile.fileName}\" dosyası kalıcı olarak silinsin mi? Emin misiniz?",
                        color = ext.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            isDeletingFile = true
                            scope.launch {
                                try {
                                    repository.deleteSharedFile(targetFile.id, teamId = activeTeamId)
                                    fileToDelete = null
                                    Toast.makeText(context, "Dosya silindi.", Toast.LENGTH_SHORT).show()
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    logDebugError("FilesScreen", "Delete shared file failed", e)
                                    Toast.makeText(context, sanitizeUserErrorMessage(e, "Dosya silinemedi."), Toast.LENGTH_SHORT).show()
                                } finally {
                                    isDeletingFile = false
                                }
                            }
                        },
                        enabled = !isDeletingFile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.dangerSolid,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("confirm_delete_file_button")
                    ) {
                        if (isDeletingFile) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("Evet, Sil", fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { fileToDelete = null },
                        enabled = !isDeletingFile
                    ) {
                        Text("Vazgeç")
                    }
                }
            )
        }

        if (showUgcTermsGate && currentUid.isNotBlank()) {
            UgcTermsAcceptanceDialog(
                isSubmitting = isAcceptingTerms,
                onAccept = {
                    isAcceptingTerms = true
                    scope.launch {
                        val res = repository.acceptUgcTerms(currentUid)
                        isAcceptingTerms = false
                        if (res.isSuccess) {
                            showUgcTermsGate = false
                            showPickerOptions = true
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { if (!isAcceptingTerms) showUgcTermsGate = false }
            )
        }

        fileToReport?.let { target ->
            UgcReportDialog(
                targetType = UgcReportTargetType.FILE,
                targetAuthorName = target.uploadedByName,
                targetPreview = target.fileName,
                isSubmitting = isSubmittingReport,
                onSubmit = { reason, details ->
                    isSubmittingReport = true
                    scope.launch {
                        val res = repository.submitUgcReport(
                            teamId = activeTeamId,
                            targetType = UgcReportTargetType.FILE,
                            targetId = target.id,
                            reportedUserId = target.uploadedById,
                            reportedUserName = target.uploadedByName,
                            reason = reason,
                            details = details,
                            targetPreview = target.fileName
                        )
                        isSubmittingReport = false
                        if (res.isSuccess) {
                            fileToReport = null
                            Toast.makeText(context, "İçerik gizlilik içinde yöneticilere bildirildi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { if (!isSubmittingReport) fileToReport = null }
            )
        }

        userToBlock?.let { (targetUid, targetName) ->
            BlockUserConfirmDialog(
                targetUserName = targetName,
                isSubmitting = isBlockingUser,
                onConfirm = {
                    if (currentUid.isBlank()) return@BlockUserConfirmDialog
                    isBlockingUser = true
                    scope.launch {
                        val res = repository.blockUser(currentUid, targetUid)
                        isBlockingUser = false
                        if (res.isSuccess) {
                            userToBlock = null
                            Toast.makeText(context, "$targetName engellendi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { if (!isBlockingUser) userToBlock = null }
            )
        }
    }
}
