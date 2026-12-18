package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WorkspaceRepository
import com.example.model.AiDraftAction
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.TeamCalendarEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class SelectedAiImage(
    val bitmap: Bitmap,
    val label: String,
    val sizeBytes: Long
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val imageBitmap: Bitmap? = null,
    val draft: AiDraftAction? = null,
    val draftApplied: Boolean = false
)

private data class LastAiAttempt(
    val prompt: String,
    val teamContext: String,
    val generateDraft: Boolean,
    val attachedBitmap: Bitmap?
)

class AiAssistantViewModel(
    private val aiRepository: RoboticsAiRepository = RoboticsAiRepository(),
    private var networkChecker: () -> Boolean = { true },
    private var authChecker: () -> Boolean = { true },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    companion object {
        private const val TAG = "AiAssistantViewModel"
        const val MIN_REQUEST_INTERVAL_MS = 2_500L
        const val MAX_PROMPT_CHARS = AI_MAX_PROMPT_CHARS
    }

    private var boundTeamId: String = ""
    private var lastAttempt: LastAiAttempt? = null
    private var activeRequestJob: Job? = null
    private var lastRequestStartedAtMs: Long = 0L

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _attachedImage = MutableStateFlow<SelectedAiImage?>(null)
    val attachedImage: StateFlow<SelectedAiImage?> = _attachedImage.asStateFlow()

    fun updateEnvironmentChecks(
        isOnline: () -> Boolean,
        isSignedIn: () -> Boolean
    ) {
        networkChecker = isOnline
        authChecker = isSignedIn
    }

    /**
     * Strictly resets AI conversation memory when switching between teams so context from one
     * team never bleeds into another team's assistant window.
     */
    fun bindTeam(teamId: String) {
        val clean = teamId.trim()
        if (clean != boundTeamId) {
            boundTeamId = clean
            startNewChat()
        }
    }

    fun startNewChat() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        lastAttempt = null
        lastRequestStartedAtMs = 0L
        _attachedImage.value = null
        _messages.value = emptyList()
        _uiState.value = AiUiState.Idle
    }

    fun setAttachedImage(image: SelectedAiImage) {
        _attachedImage.value = image
    }

    fun clearAttachedImage() {
        _attachedImage.value = null
    }

    fun clearError() {
        if (_uiState.value is AiUiState.Error) {
            _uiState.value = AiUiState.Idle
        }
    }

    fun canRetry(): Boolean = lastAttempt != null

    fun retryLastFailedRequest() {
        retryLastPrompt()
    }

    fun retryLastPrompt() {
        val attempt = lastAttempt ?: return
        executeRequest(
            cleanPrompt = attempt.prompt,
            teamContext = attempt.teamContext,
            generateDraft = attempt.generateDraft,
            attachedBitmap = attempt.attachedBitmap,
            appendUserMessage = false,
            bypassCooldown = true
        )
    }

    fun askAssistant(
        prompt: String,
        teamContext: String,
        generateDraft: Boolean = false,
        attachedBitmap: Bitmap? = _attachedImage.value?.bitmap
    ) {
        val rawPrompt = prompt.trim()
        val effectiveBitmap = attachedBitmap
        if (rawPrompt.isBlank() && effectiveBitmap == null) return
        if (activeRequestJob?.isActive == true ||
            _uiState.value is AiUiState.Loading ||
            _uiState.value is AiUiState.Streaming
        ) {
            return
        }
        if (rawPrompt.length > MAX_PROMPT_CHARS) {
            _uiState.value = AiUiState.Error(
                "Soru en fazla $MAX_PROMPT_CHARS karakter olabilir. Lütfen metni kısaltın."
            )
            return
        }

        val effectivePrompt = rawPrompt.ifBlank {
            "Bu görseli teknik açıdan incele, gördüğün bileşenleri, bağlantıları ve önerilerini paylaş."
        }
        _attachedImage.value = null
        executeRequest(
            cleanPrompt = effectivePrompt,
            teamContext = teamContext,
            generateDraft = generateDraft,
            attachedBitmap = effectiveBitmap,
            appendUserMessage = true,
            bypassCooldown = false
        )
    }

    private fun executeRequest(
        cleanPrompt: String,
        teamContext: String,
        generateDraft: Boolean,
        attachedBitmap: Bitmap?,
        appendUserMessage: Boolean,
        bypassCooldown: Boolean
    ) {
        if (activeRequestJob?.isActive == true ||
            _uiState.value is AiUiState.Loading ||
            _uiState.value is AiUiState.Streaming
        ) {
            return
        }

        val now = clockMs()
        if (!bypassCooldown && lastRequestStartedAtMs > 0L && (now - lastRequestStartedAtMs) < MIN_REQUEST_INTERVAL_MS) {
            _uiState.value = AiUiState.Error("Çok sık istek gönderildi. Lütfen birkaç saniye bekleyip tekrar deneyin.")
            return
        }

        lastAttempt = LastAiAttempt(
            prompt = cleanPrompt,
            teamContext = teamContext,
            generateDraft = generateDraft,
            attachedBitmap = attachedBitmap
        )

        if (!authChecker()) {
            _uiState.value = AiUiState.Error(AiFailureReason.Unauthenticated().userMessage)
            return
        }

        if (!networkChecker()) {
            _uiState.value = AiUiState.Error(AiFailureReason.Offline().userMessage)
            return
        }

        lastRequestStartedAtMs = now
        val historyPairs = _messages.value.map { it.isUser to it.text }
        if (appendUserMessage) {
            val userMsg = AiChatMessage(
                id = "u_${System.nanoTime()}",
                isUser = true,
                text = cleanPrompt,
                imageBitmap = attachedBitmap
            )
            _messages.value = _messages.value + userMsg
        }
        _uiState.value = AiUiState.Loading

        activeRequestJob = viewModelScope.launch {
            try {
                if (generateDraft) {
                    val draft = aiRepository.generateStructuredDraft(
                        teamContext = teamContext,
                        userRequest = cleanPrompt,
                        attachedBitmap = attachedBitmap
                    )
                    val summaryText = if (draft.hasActionableDraft()) {
                        val kindLabel = when (draft.kind) {
                            "task" -> "Görev Taslağı"
                            "calendar_event" -> "Takvim Etkinliği Taslağı"
                            "robot_project" -> "Robot Projesi Taslağı"
                            else -> "Taslak"
                        }
                        "$kindLabel hazırlandı: \"${draft.title}\"\nOnaylarsanız doğrudan aktif takım çalışma alanınıza eklenecek."
                    } else {
                        "Bu istekten otomatik görev, etkinlik veya proje taslağı çıkarılamadı. Lütfen yapmak istediğiniz işlemi biraz daha açık yazın."
                    }
                    _messages.value = _messages.value + AiChatMessage(
                        id = "ai_${System.nanoTime()}",
                        isUser = false,
                        text = summaryText,
                        draft = draft.takeIf { it.hasActionableDraft() }
                    )
                    lastAttempt = null
                    _uiState.value = AiUiState.Success(summaryText)
                } else {
                    val accumulated = StringBuilder()
                    aiRepository.streamReply(
                        teamContext = teamContext,
                        history = historyPairs,
                        userMessage = cleanPrompt,
                        attachedBitmap = attachedBitmap
                    ).collect { chunk ->
                        accumulated.append(chunk)
                        _uiState.value = AiUiState.Streaming(accumulated.toString())
                    }
                    val finalReply = accumulated.toString().trim()
                    if (finalReply.isNotEmpty()) {
                        _messages.value = _messages.value + AiChatMessage(
                            id = "ai_${System.nanoTime()}",
                            isUser = false,
                            text = finalReply
                        )
                        lastAttempt = null
                        _uiState.value = AiUiState.Success(finalReply)
                    } else {
                        _uiState.value = AiUiState.Error("Yapay zekâ boş bir yanıt döndürdü. Sorunuzu düzenleyip tekrar deneyin.")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _uiState.value = AiUiState.Error(AiFailureReason.Timeout().userMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI generation failed", e)
                _uiState.value = AiUiState.Error(sanitizeAiExceptionMessage(e))
            } finally {
                activeRequestJob = null
            }
        }
    }

    fun applyConfirmedDraft(
        messageId: String,
        draft: AiDraftAction,
        teamId: String,
        teamName: String,
        actorName: String,
        workspaceRepo: WorkspaceRepository,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result: Result<String> = when (draft.kind) {
                "task" -> workspaceRepo.baseRepo.addTeamTask(
                    teamId = teamId,
                    title = draft.title,
                    description = draft.description,
                    subTeam = draft.subTeam,
                    createdByName = actorName,
                    priority = draft.priority,
                    dueDateText = draft.dueDateText,
                    teamName = teamName
                )
                "calendar_event" -> workspaceRepo.saveCalendarEvent(
                    teamId = teamId,
                    event = TeamCalendarEvent(
                        teamId = teamId,
                        title = draft.title,
                        description = draft.description,
                        eventType = draft.eventType,
                        dateTimeMs = System.currentTimeMillis() + 86_400_000L,
                        location = draft.location,
                        subTeam = draft.subTeam,
                        createdByName = actorName
                    ),
                    notifyTeam = true,
                    teamName = teamName
                )
                "robot_project" -> workspaceRepo.saveRobotProject(
                    teamId = teamId,
                    project = RobotProject(
                        teamId = teamId,
                        name = draft.title,
                        description = draft.description,
                        category = draft.projectCategory,
                        status = RobotProjectStatus.PLANNING,
                        leadUserName = actorName
                    ),
                    actorName = actorName
                )
                else -> Result.failure(IllegalArgumentException("Bilinmeyen taslak türü."))
            }
            if (result.isSuccess) {
                _messages.value = _messages.value.map { msg ->
                    if (msg.id == messageId) msg.copy(draftApplied = true) else msg
                }
            }
            onResult(result)
        }
    }
}
