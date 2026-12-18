package com.example.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AI_MAX_PROMPT_CHARS
import com.example.ai.AiAssistantViewModel
import com.example.ai.AiChatMessage
import com.example.ai.AiUiState
import com.example.ai.SelectedAiImage
import com.example.ai.buildTeamContextSummary
import com.example.ai.decodeAndScaleAiBitmap
import com.example.data.WorkspaceRepository
import com.example.model.InventoryItem
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.RobotProject
import com.example.model.SharedProjectFile
import com.example.model.TeamAnnouncement
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamInfo
import com.example.model.TeamTask
import com.example.model.UserProfile
import com.example.ui.components.AiReportDialog
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun isDeviceNetworkConnected(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    workspaceRepo: WorkspaceRepository,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    events: List<TeamCalendarEvent>,
    competitions: List<TeamCompetition>,
    inventoryItems: List<InventoryItem>,
    announcements: List<TeamAnnouncement>,
    aiViewModel: AiAssistantViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"

    LaunchedEffect(context) {
        aiViewModel.updateEnvironmentChecks(
            isOnline = { isDeviceNetworkConnected(context) },
            isSignedIn = {
                try {
                    Firebase.auth.currentUser != null
                } catch (_: Exception) {
                    false
                }
            }
        )
    }

    LaunchedEffect(teamId) {
        aiViewModel.bindTeam(teamId)
    }

    val uiState by aiViewModel.uiState.collectAsState()
    val messages by aiViewModel.messages.collectAsState()
    val attachedImage by aiViewModel.attachedImage.collectAsState()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var draftMode by remember { mutableStateOf(false) }
    var reportTargetMessage by remember { mutableStateOf<AiChatMessage?>(null) }
    var isSubmittingReport by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val (label, _) = workspaceRepo.baseRepo.queryFileMetadata(context, uri)
                    val decoded = decodeAndScaleAiBitmap(context, uri)
                    decoded.onSuccess { (bitmap, sizeBytes) ->
                        aiViewModel.setAttachedImage(
                            SelectedAiImage(
                                bitmap = bitmap,
                                label = label.ifBlank { "Görsel" },
                                sizeBytes = sizeBytes
                            )
                        )
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Görsel yüklenemedi.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        sanitizeUserErrorMessage(e, "Görsel işlenemedi."),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val teamContext = remember(
        activeTeam,
        projects,
        tasks,
        events,
        competitions,
        inventoryItems,
        announcements
    ) {
        buildTeamContextSummary(
            team = activeTeam,
            projects = projects,
            tasks = tasks,
            events = events,
            competitions = competitions,
            inventoryItems = inventoryItems,
            announcements = announcements
        )
    }

    LaunchedEffect(messages.size, uiState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val isBusy = uiState is AiUiState.Loading || uiState is AiUiState.Streaming

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("ai_assistant_screen")
    ) {
        // Explicit AI Isolation & Disclaimer Banner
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
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Gemini Robotik Asistanı", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Bağlam: Yalnızca ${activeTeam.name} • Taslaklar onayınız olmadan kaydedilmez", fontSize = 10.5.sp, color = ext.textMuted)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            inputText = ""
                            aiViewModel.startNewChat()
                        },
                        enabled = messages.isNotEmpty() || attachedImage != null || isBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_new_chat_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Yeni Sohbet",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Yeni Sohbet", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Text(
                    text = "Kişisel veri paylaşmayın: TCKN, telefon numarası, ev adresi veya okul no yazmayın.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    modifier = Modifier.testTag("ai_pii_notice")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !draftMode,
                        onClick = { draftMode = false },
                        label = { Text("Soru & Analiz", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ext.accentBlueContainer, selectedLabelColor = ext.accentBlue)
                    )
                    FilterChip(
                        selected = draftMode,
                        onClick = { draftMode = true },
                        leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Taslak Oluştur (Onaylı)", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ext.emeraldSolid.copy(alpha = 0.16f), selectedLabelColor = ext.emeraldText)
                    )
                }

                val suggestions = if (draftMode) {
                    listOf(
                        "Otonom sürüş PID kalibrasyonu için görev taslağı oluştur",
                        "Cumartesi 14:00 atölye şasi montaj toplantısı planla",
                        "2026 TEKNOFEST Savaşan İHA robot projesi taslağı hazırla"
                    )
                } else {
                    listOf(
                        "Takımımızın haftalık görev ve proje özetini çıkar",
                        "Geciken görevler ve kritik stoklar hakkında ne yapmalıyız?",
                        "Swerve sürüş için PID + odometri hata ayıklama adımları neler?"
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { s ->
                        AssistChip(
                            onClick = {
                                if (!isBusy) {
                                    aiViewModel.askAssistant(
                                        prompt = s,
                                        teamContext = teamContext,
                                        generateDraft = draftMode
                                    )
                                }
                            },
                            label = { Text(s, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        // Conversation Stream
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && uiState is AiUiState.Idle) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Merhaba $actorName!", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Ben ${activeTeam.name} için robotik mühendislik, PID/sensör sorunları, yarışma hazırlığı ve görev özetlerinde yardımcı olabilirim. İstersen 'Taslak Oluştur' moduna geçip tek dokunuşla onaylanabilir görev, etkinlik veya robot projesi taslağı isteyebilirsin.",
                                fontSize = 12.5.sp,
                                color = ext.textSecondary,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            items(items = messages, key = { it.id }) { msg ->
                AiMessageBubble(
                    message = msg,
                    onReportMessage = { reportTargetMessage = msg },
                    onConfirmDraft = { draft ->
                        aiViewModel.applyConfirmedDraft(
                            messageId = msg.id,
                            draft = draft,
                            teamId = teamId,
                            teamName = activeTeam.name,
                            actorName = actorName,
                            workspaceRepo = workspaceRepo
                        ) { res ->
                            if (res.isSuccess) {
                                Toast.makeText(context, "Taslak aktif takıma eklendi!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            when (val st = uiState) {
                is AiUiState.Loading -> {
                    item(key = "ai_loading") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.accentBlue)
                            Text("Gemini ${activeTeam.name} verilerini inceliyor...", fontSize = 12.sp, color = ext.textSecondary)
                        }
                    }
                }
                is AiUiState.Streaming -> {
                    item(key = "ai_streaming") {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.35f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Yapay Zekâ Yanıtlıyor...", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                Text(st.text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 19.sp)
                            }
                        }
                    }
                }
                is AiUiState.Error -> {
                    item(key = "ai_error") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.dangerContainer,
                            border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_error_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.dangerText)
                                    Text(
                                        text = st.message,
                                        fontSize = 12.5.sp,
                                        color = ext.dangerText,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (aiViewModel.canRetry()) {
                                        TextButton(
                                            onClick = { aiViewModel.retryLastFailedRequest() },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("ai_retry_btn")
                                        ) {
                                            Text("Tekrar Dene", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(
                                        onClick = { aiViewModel.clearError() },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Kapat", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> Unit
            }
        }

        // Composer
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val selectedImg = attachedImage
                if (selectedImg != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.accentBlueContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = selectedImg.bitmap.asImageBitmap(),
                                contentDescription = "Seçilen Görsel Önizleme",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedImg.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                val sizeLabel = SharedProjectFile(fileSize = selectedImg.sizeBytes).getFormattedSize()
                                Text(
                                    text = "Görsel analiz için hazır${if (sizeLabel.isNotBlank()) " · $sizeLabel" else ""}",
                                    fontSize = 10.5.sp,
                                    color = ext.textSecondary
                                )
                            }
                            IconButton(
                                onClick = { aiViewModel.clearAttachedImage() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("ai_clear_image_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Görseli Kaldır",
                                    tint = ext.dangerText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                val canSend = (inputText.isNotBlank() || selectedImg != null) && !isBusy
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!isBusy) {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_attach_image_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Fotoğraf veya Devre Şeması Ekle",
                            tint = if (selectedImg != null) ext.accentBlue else ext.textSecondary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { next ->
                                if (next.length <= AI_MAX_PROMPT_CHARS) {
                                    inputText = next
                                }
                            },
                            placeholder = {
                                Text(
                                    text = when {
                                        selectedImg != null -> "Görsel hakkında sorunu yaz (veya doğrudan gönder)..."
                                        draftMode -> "Oluşturulacak görev, etkinlik veya projeyi yazın..."
                                        else -> "${activeTeam.name} asistanına sor..."
                                    },
                                    fontSize = 13.sp
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_prompt_input")
                        )
                        Text(
                            text = "${inputText.length} / $AI_MAX_PROMPT_CHARS",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (inputText.length >= AI_MAX_PROMPT_CHARS) ext.dangerText else ext.textMuted,
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 2.dp, end = 4.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (canSend) ext.accentBlueSolid else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_send_btn"),
                        onClick = {
                            val clean = inputText.trim()
                            if (canSend) {
                                inputText = ""
                                aiViewModel.askAssistant(
                                    prompt = clean,
                                    teamContext = teamContext,
                                    generateDraft = draftMode,
                                    attachedBitmap = selectedImg?.bitmap
                                )
                            }
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Gönder",
                                tint = if (canSend) Color.White else ext.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    reportTargetMessage?.let { targetMsg ->
        val precedingPrompt = remember(targetMsg.id, messages) {
            val idx = messages.indexOfFirst { it.id == targetMsg.id }
            if (idx > 0) messages.take(idx).lastOrNull { it.isUser }?.text.orEmpty() else ""
        }
        AiReportDialog(
            promptPreview = precedingPrompt,
            responsePreview = targetMsg.text,
            isSubmitting = isSubmittingReport,
            onSubmit = { reason ->
                isSubmittingReport = true
                scope.launch {
                    val res = workspaceRepo.baseRepo.submitAiResponseReport(
                        teamId = teamId,
                        reason = reason,
                        promptPreview = precedingPrompt,
                        responsePreview = targetMsg.text
                    )
                    isSubmittingReport = false
                    if (res.isSuccess) {
                        reportTargetMessage = null
                        Toast.makeText(context, "AI yanıtı moderasyon ekibine bildirildi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            context,
                            sanitizeUserErrorMessage(res.exceptionOrNull(), "Bildirim gönderilemedi."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onDismiss = { if (!isSubmittingReport) reportTargetMessage = null }
        )
    }
}

@Composable
private fun AiMessageBubble(
    message: AiChatMessage,
    onReportMessage: () -> Unit = {},
    onConfirmDraft: (com.example.model.AiDraftAction) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 330.dp),
            shape = RoundedCornerShape(14.dp),
            border = if (message.isUser) null else BorderStroke(1.dp, ext.cardBorder),
            colors = CardDefaults.cardColors(
                containerColor = if (message.isUser) ext.accentBlueSolid else MaterialTheme.colorScheme.surface
            )
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!message.isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Yapay Zekâ Çıktısı • Doğrulayarak Kullanın",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.accentBlue,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onReportMessage,
                            modifier = Modifier.testTag("report_ai_reply_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "AI Yanıtını Bildir",
                                tint = ext.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (message.imageBitmap != null) {
                    Image(
                        bitmap = message.imageBitmap.asImageBitmap(),
                        contentDescription = "Eklenen Görsel",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Text(
                    text = message.text,
                    fontSize = 13.sp,
                    color = if (message.isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                    lineHeight = 19.sp
                )
                val draft = message.draft
                if (draft != null && draft.hasActionableDraft()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(draft.title, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (draft.description.isNotBlank()) {
                                Text(draft.description, fontSize = 11.5.sp, color = ext.textSecondary)
                            }
                            Text("Alt Ekip: ${draft.subTeam} • Öncelik: ${draft.priority}", fontSize = 11.sp, color = ext.textMuted)
                            Spacer(modifier = Modifier.height(4.dp))
                            if (message.draftApplied) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ext.emeraldText, modifier = Modifier.size(16.dp))
                                    Text("Takıma Eklendi", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.emeraldText)
                                }
                            } else {
                                Button(
                                    onClick = { onConfirmDraft(draft) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Onayla ve Takıma Ekle", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
