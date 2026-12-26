package com.studysetu.app.ui.screens.chat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.chat.ChatApiResult
import com.studysetu.app.chat.GeminiDoubtChatClient
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DoubtChatUiState(
    val messages: List<ChatMessageEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val selectedSubjectTag: String = "",
    val isApiKeyConfigured: Boolean = false,
    val isSending: Boolean = false,
    val errorTitle: String? = null,
    val errorMessage: String? = null,
    val showSettingsAction: Boolean = false
)

class DoubtChatViewModel(private val repository: StudyRepository) : ViewModel() {

    private val selectedSubjectTag = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val errorState = MutableStateFlow<Triple<String, String, Boolean>?>(null)

    private val dataFlow = combine(
        repository.observeChatMessages(),
        repository.observeSubjects(),
        repository.customGeminiApiKey
    ) { messages, subjects, savedKey ->
        Triple(messages, subjects, GeminiApiKeyHelper.resolveAiTarget(savedKey) !is AiTarget.None)
    }

    val uiState: StateFlow<DoubtChatUiState> = combine(
        dataFlow,
        selectedSubjectTag,
        isSending,
        errorState
    ) { (messages, subjects, keyConfigured), tag, sending, err ->
        DoubtChatUiState(
            messages = messages,
            subjects = subjects,
            selectedSubjectTag = tag,
            isApiKeyConfigured = keyConfigured,
            isSending = sending,
            errorTitle = err?.first,
            errorMessage = err?.second,
            showSettingsAction = err?.third ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DoubtChatUiState(isApiKeyConfigured = repository.isGeminiApiKeyConfigured())
    )

    fun selectSubjectTag(name: String) {
        selectedSubjectTag.value = if (selectedSubjectTag.value == name) "" else name
    }

    fun dismissError() {
        errorState.value = null
    }

    fun sendMessage(context: Context, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || isSending.value) return

        val appContext = context.applicationContext
        val tag = selectedSubjectTag.value
        val previousHistory = uiState.value.messages
        val pendingUserMsg = ChatMessageEntity(
            role = ChatRole.USER,
            content = text,
            subjectTag = tag
        )

        errorState.value = null
        isSending.value = true

        viewModelScope.launch {
            try {
                // Save user message locally immediately so the doubt is never lost offline
                repository.addChatMessage(
                    role = ChatRole.USER,
                    content = text,
                    subjectTag = tag
                )

                val target = repository.resolveAiTarget()
                if (target is AiTarget.None) {
                    errorState.value = Triple(
                        GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                        "Open Settings to add a free Gemini API key. Your saved chat history stays available offline.",
                        true
                    )
                    return@launch
                }

                when (
                    val result = GeminiDoubtChatClient.askDoubt(
                        context = appContext,
                        conversationHistory = previousHistory + pendingUserMsg,
                        subjectTag = tag,
                        target = target
                    )
                ) {
                    is ChatApiResult.Success -> {
                        repository.addChatMessage(
                            role = ChatRole.MODEL,
                            content = result.reply,
                            subjectTag = tag
                        )
                    }

                    ChatApiResult.MissingApiKey -> {
                        errorState.value = Triple(
                            GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                            "Open Settings to add a free Gemini API key. Your saved chat history stays available offline.",
                            true
                        )
                    }

                    ChatApiResult.DailyLimit -> {
                        errorState.value = Triple(
                            "Free daily limit reached",
                            GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                            true
                        )
                    }

                    ChatApiResult.NoInternet -> {
                        errorState.value = Triple(
                            "No internet connection",
                            "Your question is saved locally. Connect to the internet and ask again when online.",
                            false
                        )
                    }

                    is ChatApiResult.ApiError -> {
                        errorState.value = Triple("Could not get an answer", result.message, false)
                    }
                }
            } finally {
                isSending.value = false
            }
        }
    }

    fun clearChat() {
        errorState.value = null
        viewModelScope.launch {
            repository.clearChatMessages()
        }
    }
}
