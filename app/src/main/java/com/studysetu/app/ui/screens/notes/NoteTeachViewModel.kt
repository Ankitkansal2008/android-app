package com.studysetu.app.ui.screens.notes

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.chat.ChatApiResult
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notes.GeminiNoteTutorClient
import com.studysetu.app.notes.NoteAttachmentStorage
import com.studysetu.app.notes.NoteTeachTurn
import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.practice.PracticeResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class NoteTeachUiState(
    val note: SubjectNoteEntity? = null,
    val subjectName: String = "Subject",
    val attachments: List<NoteAttachmentEntity> = emptyList(),
    val messages: List<NoteTeachTurn> = emptyList(),
    val isSending: Boolean = false,
    val isGeneratingQuiz: Boolean = false,
    val isGeneratingFlashcards: Boolean = false,
    val error: NoteAiMessage? = null
) {
    val combinedSourceText: String
        get() {
            val n = note ?: return ""
            return buildString {
                if (n.content.isNotBlank()) {
                    append(n.content.trim())
                }
                if (n.extractedText.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(n.extractedText.trim())
                }
            }
        }
}

class NoteTeachViewModel(
    private val noteId: Long,
    private val repository: StudyRepository
) : ViewModel() {

    private val nextId = AtomicLong(1L)
    private val messages = MutableStateFlow<List<NoteTeachTurn>>(emptyList())
    private val isSending = MutableStateFlow(false)
    private val isGeneratingQuiz = MutableStateFlow(false)
    private val isGeneratingFlashcards = MutableStateFlow(false)
    private val errorState = MutableStateFlow<NoteAiMessage?>(null)

    private val noteData = combine(
        repository.observeSubjectNotes(),
        repository.observeSubjects(),
        repository.observeAttachmentsForNote(noteId)
    ) { notes, subjects, attachments ->
        val note = notes.firstOrNull { it.id == noteId }
        val subjectName = note?.let { n ->
            subjects.firstOrNull { it.id == n.subjectId }?.name
        } ?: "Subject"
        Triple(note, subjectName, attachments)
    }

    private val flags = combine(
        messages,
        isSending,
        isGeneratingQuiz,
        isGeneratingFlashcards,
        errorState
    ) { msgs, sending, genQuiz, genCards, err ->
        UiFlags(msgs, sending, genQuiz, genCards, err)
    }

    private data class UiFlags(
        val msgs: List<NoteTeachTurn>,
        val sending: Boolean,
        val genQuiz: Boolean,
        val genCards: Boolean,
        val err: NoteAiMessage?
    )

    val uiState: StateFlow<NoteTeachUiState> = combine(
        noteData,
        flags
    ) { (note, subjectName, attachments), f ->
        NoteTeachUiState(
            note = note,
            subjectName = subjectName,
            attachments = attachments,
            messages = f.msgs,
            isSending = f.sending,
            isGeneratingQuiz = f.genQuiz,
            isGeneratingFlashcards = f.genCards,
            error = f.err
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NoteTeachUiState()
    )

    fun clearError() {
        errorState.value = null
    }

    fun clearConversation() {
        messages.value = emptyList()
        errorState.value = null
    }

    fun explainNote(context: Context) {
        sendPrompt(
            context,
            "Explain this note step by step in simple language with examples from the note."
        )
    }

    fun summariseNote(context: Context) {
        sendPrompt(
            context,
            "Summarise this note into concise, exam-ready numbered key points."
        )
    }

    fun sendPrompt(context: Context, rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || isSending.value) return
        val current = uiState.value
        val note = current.note ?: return

        val sourceText = current.combinedSourceText
        if (sourceText.isBlank() && current.attachments.isEmpty()) {
            errorState.value = NoteAiMessage(
                title = "Empty note",
                body = "Add text or attach a PDF, image, PPTX, or DOCX file to teach from."
            )
            return
        }

        val appContext = context.applicationContext
        val userTurn = NoteTeachTurn(id = nextId.getAndIncrement(), isUser = true, text = prompt)
        val updatedHistory = messages.value + userTurn
        messages.value = updatedHistory
        errorState.value = null
        isSending.value = true

        viewModelScope.launch {
            try {
                val images = NoteAttachmentStorage.loadImagesForGemini(current.attachments)
                if (sourceText.isBlank() && images.isEmpty()) {
                    messages.value = messages.value.dropLast(1)
                    errorState.value = NoteAiMessage(
                        title = "No readable content",
                        body = "Could not read text or pages from this attachment. Try uploading a PDF, image, DOCX, or PPTX file."
                    )
                    return@launch
                }
                when (
                    val res = GeminiNoteTutorClient.teachFromNote(
                        context = appContext,
                        subjectName = current.subjectName,
                        noteTitle = note.title,
                        noteSourceText = sourceText,
                        images = images,
                        history = updatedHistory,
                        target = repository.resolveAiTarget()
                    )
                ) {
                    is ChatApiResult.Success -> {
                        messages.value = messages.value + NoteTeachTurn(
                            id = nextId.getAndIncrement(),
                            isUser = false,
                            text = res.reply
                        )
                    }
                    ChatApiResult.MissingApiKey -> {
                        messages.value = messages.value.dropLast(1)
                        errorState.value = NoteAiMessage(
                            title = "API key needed",
                            body = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                            showSettingsAction = true
                        )
                    }
                    ChatApiResult.DailyLimit -> {
                        messages.value = messages.value.dropLast(1)
                        errorState.value = NoteAiMessage(
                            title = "Daily free limit reached",
                            body = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                            showSettingsAction = true
                        )
                    }
                    ChatApiResult.NoInternet -> {
                        messages.value = messages.value.dropLast(1)
                        errorState.value = NoteAiMessage(
                            title = "No internet connection",
                            body = "Connect to the internet to ask Gemini about this note."
                        )
                    }
                    is ChatApiResult.ApiError -> {
                        messages.value = messages.value.dropLast(1)
                        errorState.value = NoteAiMessage(
                            title = "Gemini error",
                            body = res.message
                        )
                    }
                }
            } finally {
                isSending.value = false
            }
        }
    }

    fun makeQuiz(context: Context, onCreated: (Long) -> Unit) {
        if (isGeneratingQuiz.value || isGeneratingFlashcards.value) return
        val current = uiState.value
        val note = current.note ?: return
        val sourceText = current.combinedSourceText
        if (sourceText.isBlank() && current.attachments.isEmpty()) {
            errorState.value = NoteAiMessage(
                title = "Empty note",
                body = "Add text or attach a file before generating a quiz."
            )
            return
        }

        val appContext = context.applicationContext
        errorState.value = null
        isGeneratingQuiz.value = true
        viewModelScope.launch {
            try {
                val images = NoteAttachmentStorage.loadImagesForGemini(current.attachments)
                if (sourceText.isBlank() && images.isEmpty()) {
                    errorState.value = NoteAiMessage(
                        title = "No readable content",
                        body = "Could not extract text or pages from this note."
                    )
                    return@launch
                }
                when (
                    val result = GeminiPracticeGenerator.generateQuiz(
                        context = appContext,
                        subjectName = current.subjectName,
                        chapterName = note.title,
                        target = repository.resolveAiTarget(),
                        notesText = sourceText,
                        images = images
                    )
                ) {
                    is PracticeResult.Success -> {
                        val quizId = repository.saveGeneratedQuiz(
                            subjectName = current.subjectName,
                            chapterName = note.title,
                            drafts = result.data
                        )
                        onCreated(quizId)
                    }
                    PracticeResult.MissingApiKey -> errorState.value = NoteAiMessage(
                        title = "API key needed",
                        body = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.DailyLimit -> errorState.value = NoteAiMessage(
                        title = "Daily free limit reached",
                        body = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.NoInternet -> errorState.value = NoteAiMessage(
                        title = "No internet connection",
                        body = "Connect to the internet to generate a quiz."
                    )
                    is PracticeResult.ApiError -> errorState.value = NoteAiMessage("Gemini error", result.message)
                    is PracticeResult.ParseError -> errorState.value = NoteAiMessage("Parse error", result.message)
                }
            } finally {
                isGeneratingQuiz.value = false
            }
        }
    }

    fun makeFlashcards(context: Context, onCreated: (Long) -> Unit) {
        if (isGeneratingQuiz.value || isGeneratingFlashcards.value) return
        val current = uiState.value
        val note = current.note ?: return
        val sourceText = current.combinedSourceText
        if (sourceText.isBlank() && current.attachments.isEmpty()) {
            errorState.value = NoteAiMessage(
                title = "Empty note",
                body = "Add text or attach a file before generating flashcards."
            )
            return
        }

        val appContext = context.applicationContext
        errorState.value = null
        isGeneratingFlashcards.value = true
        viewModelScope.launch {
            try {
                val images = NoteAttachmentStorage.loadImagesForGemini(current.attachments)
                if (sourceText.isBlank() && images.isEmpty()) {
                    errorState.value = NoteAiMessage(
                        title = "No readable content",
                        body = "Could not extract text or pages from this note."
                    )
                    return@launch
                }
                val combined = buildString {
                    append(note.title)
                    if (sourceText.isNotBlank()) append("\n\n").append(sourceText)
                }
                when (
                    val result = GeminiPracticeGenerator.generateFlashcards(
                        context = appContext,
                        subjectName = current.subjectName,
                        topicOrNotes = combined,
                        target = repository.resolveAiTarget(),
                        images = images
                    )
                ) {
                    is PracticeResult.Success -> {
                        val deckId = repository.saveGeneratedFlashcardDeck(
                            subjectName = current.subjectName,
                            sourceLabel = note.title,
                            drafts = result.data
                        )
                        onCreated(deckId)
                    }
                    PracticeResult.MissingApiKey -> errorState.value = NoteAiMessage(
                        title = "API key needed",
                        body = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.DailyLimit -> errorState.value = NoteAiMessage(
                        title = "Daily free limit reached",
                        body = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.NoInternet -> errorState.value = NoteAiMessage(
                        title = "No internet connection",
                        body = "Connect to the internet to generate flashcards."
                    )
                    is PracticeResult.ApiError -> errorState.value = NoteAiMessage("Gemini error", result.message)
                    is PracticeResult.ParseError -> errorState.value = NoteAiMessage("Parse error", result.message)
                }
            } finally {
                isGeneratingFlashcards.value = false
            }
        }
    }
}
