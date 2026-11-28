package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WorkspaceRepository
import com.example.model.AiDraftAction
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.TeamCalendarEvent
import kotlinx.coroutines.CancellationException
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

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val draft: AiDraftAction? = null,
    val draftApplied: Boolean = false
)

class AiAssistantViewModel(
    private val aiRepository: RoboticsAiRepository = RoboticsAiRepository()
) : ViewModel() {

    companion object {
        private const val TAG = "AiAssistantViewModel"
    }

    private var boundTeamId: String = ""

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    /**
     * Strictly resets AI conversation memory when switching between teams so context from one
     * team never bleeds into another team's assistant window.
     */
    fun bindTeam(teamId: String) {
        val clean = teamId.trim()
        if (clean != boundTeamId) {
            boundTeamId = clean
            _messages.value = emptyList()
            _uiState.value = AiUiState.Idle
        }
    }

    fun clearError() {
        if (_uiState.value is AiUiState.Error) {
            _uiState.value = AiUiState.Idle
        }
    }

    fun askAssistant(
        prompt: String,
        teamContext: String,
        generateDraft: Boolean = false
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        if (_uiState.value is AiUiState.Loading || _uiState.value is AiUiState.Streaming) return

        val historyPairs = _messages.value.map { it.isUser to it.text }
        val userMsg = AiChatMessage(
            id = "u_${System.nanoTime()}",
            isUser = true,
            text = cleanPrompt
        )
        _messages.value = _messages.value + userMsg
        _uiState.value = AiUiState.Loading

        viewModelScope.launch {
            try {
                if (generateDraft) {
                    val draft = aiRepository.generateStructuredDraft(
                        teamContext = teamContext,
                        userRequest = cleanPrompt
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
                    _uiState.value = AiUiState.Success(summaryText)
                } else {
                    val accumulated = StringBuilder()
                    aiRepository.streamReply(
                        teamContext = teamContext,
                        history = historyPairs,
                        userMessage = cleanPrompt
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
                        _uiState.value = AiUiState.Success(finalReply)
                    } else {
                        _uiState.value = AiUiState.Error("Yapay zekâ boş bir yanıt döndürdü.")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _uiState.value = AiUiState.Error("Yanıt 60 saniye içinde tamamlanamadı. Bağlantınızı kontrol edip tekrar deneyin.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI generation failed", e)
                val friendly = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Yapay zekâ yanıtı alınırken bir hata oluştu."
                _uiState.value = AiUiState.Error(friendly)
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
