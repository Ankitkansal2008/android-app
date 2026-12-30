package com.studysetu.app.ui.screens.notes

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notes.NoteAttachmentStorage
import com.studysetu.app.notes.NoteTextExtractor
import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.practice.PracticeResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NoteWithSubject(
    val note: SubjectNoteEntity,
    val subjectName: String,
    val attachments: List<NoteAttachmentEntity> = emptyList()
)

data class NoteAiMessage(
    val title: String,
    val body: String,
    val showSettingsAction: Boolean = false
)

data class NotesUiState(
    val subjects: List<SubjectEntity> = emptyList(),
    val allNotesCount: Int = 0,
    val notes: List<NoteWithSubject> = emptyList(),
    val selectedSubjectId: Long? = null,
    val searchQuery: String = "",
    val isBusyAttachment: Boolean = false,
    val isGeneratingQuiz: Boolean = false,
    val isGeneratingFlashcards: Boolean = false,
    val aiError: NoteAiMessage? = null,
    val statusMessage: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class NotesViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    private val selectedSubjectId = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isBusyAttachment = MutableStateFlow(false)
    private val isGeneratingQuiz = MutableStateFlow(false)
    private val isGeneratingFlashcards = MutableStateFlow(false)
    private val aiError = MutableStateFlow<NoteAiMessage?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val dataFlow = combine(
        repository.observeSubjects(),
        repository.observeSubjectNotes(),
        repository.observeAllNoteAttachments()
    ) { subjects, notes, attachments ->
        Triple(subjects, notes, attachments)
    }

    private val uiFlags = combine(
        isBusyAttachment,
        isGeneratingQuiz,
        isGeneratingFlashcards,
        aiError,
        statusMessage
    ) { busy, genQuiz, genCards, err, msg ->
        Flags(busy, genQuiz, genCards, err, msg)
    }

    private data class Flags(
        val busyAttachment: Boolean,
        val generatingQuiz: Boolean,
        val generatingFlashcards: Boolean,
        val aiError: NoteAiMessage?,
        val statusMessage: String?
    )

    val uiState: StateFlow<NotesUiState> = combine(
        dataFlow,
        selectedSubjectId,
        searchQuery,
        uiFlags
    ) { (subjects, notes, attachments), subjectFilter, query, flags ->
        val subjectMap = subjects.associateBy { it.id }
        val attachmentsByNote = attachments.groupBy { it.noteId }
        val activeFilter = if (subjectFilter != null && subjectFilter in subjectMap) {
            subjectFilter
        } else {
            null
        }
        val needle = query.trim()

        val filtered = notes
            .filter { activeFilter == null || it.subjectId == activeFilter }
            .map { note ->
                NoteWithSubject(
                    note = note,
                    subjectName = subjectMap[note.subjectId]?.name ?: "Subject",
                    attachments = attachmentsByNote[note.id].orEmpty()
                )
            }
            .filter { item ->
                if (needle.isEmpty()) {
                    true
                } else {
                    item.note.title.contains(needle, ignoreCase = true) ||
                        item.note.content.contains(needle, ignoreCase = true) ||
                        item.note.extractedText.contains(needle, ignoreCase = true) ||
                        item.subjectName.contains(needle, ignoreCase = true) ||
                        item.attachments.any {
                            it.displayName.contains(needle, ignoreCase = true) ||
                                it.extractedText.contains(needle, ignoreCase = true)
                        }
                }
            }

        NotesUiState(
            subjects = subjects,
            allNotesCount = notes.size,
            notes = filtered,
            selectedSubjectId = activeFilter,
            searchQuery = query,
            isBusyAttachment = flags.busyAttachment,
            isGeneratingQuiz = flags.generatingQuiz,
            isGeneratingFlashcards = flags.generatingFlashcards,
            aiError = flags.aiError,
            statusMessage = flags.statusMessage,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            NotesUiState(
                isLoading = false,
                errorMessage = err.message ?: "Could not load notes."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState(isLoading = true)
    )

    fun selectSubjectFilter(subjectId: Long?) {
        selectedSubjectId.value = subjectId
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun clearAiError() {
        aiError.value = null
    }

    fun addNote(subjectId: Long, title: String, content: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.addSubjectNote(subjectId, cleanTitle, content)
        }
    }

    fun updateNote(note: SubjectNoteEntity, subjectId: Long, title: String, content: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.updateSubjectNote(
                note.copy(
                    subjectId = subjectId,
                    title = cleanTitle,
                    content = content
                )
            )
        }
    }

    fun deleteNote(note: SubjectNoteEntity) {
        viewModelScope.launch {
            repository.deleteSubjectNote(note)
        }
    }

    fun uploadNewNoteFromFile(
        context: Context,
        subjectId: Long,
        title: String,
        uri: Uri,
        onCreated: (Long) -> Unit = {}
    ) {
        if (isBusyAttachment.value) return
        val appContext = context.applicationContext
        isBusyAttachment.value = true
        viewModelScope.launch {
            try {
                val stored = NoteAttachmentStorage.copyUriToAppStorage(appContext, uri)
                stored.onSuccess { file ->
                    val outcome = NoteTextExtractor.extractFromStoredFile(
                        context = appContext,
                        localPath = file.localPath,
                        mimeType = file.mimeType,
                        displayName = file.displayName
                    )
                    val noteTitle = title.trim()
                        .ifBlank { file.displayName.substringBeforeLast('.').ifBlank { file.displayName } }
                    val noteId = repository.addSubjectNote(
                        subjectId = subjectId,
                        title = noteTitle,
                        content = "",
                        extractedText = outcome.text
                    )
                    repository.addNoteAttachment(
                        noteId = noteId,
                        displayName = file.displayName,
                        mimeType = file.mimeType,
                        localPath = file.localPath,
                        sizeBytes = file.sizeBytes,
                        extractedText = outcome.text
                    )
                    val charCount = outcome.text.length
                    statusMessage.value = if (charCount > 0) {
                        "Saved ${file.displayName} ($charCount chars extracted)"
                    } else if (NoteAttachmentStorage.isImageMime(file.mimeType) || NoteAttachmentStorage.isPdfMime(file.mimeType)) {
                        "Saved ${file.displayName} (pages will be read by AI)"
                    } else {
                        "Saved ${file.displayName} (no embedded text found)"
                    }
                    onCreated(noteId)
                }.onFailure { err ->
                    statusMessage.value = err.message ?: "Could not upload file."
                }
            } finally {
                isBusyAttachment.value = false
            }
        }
    }

    fun attachFileToNote(context: Context, noteId: Long, uri: Uri) {
        if (isBusyAttachment.value) return
        val appContext = context.applicationContext
        isBusyAttachment.value = true
        viewModelScope.launch {
            try {
                val stored = NoteAttachmentStorage.copyUriToAppStorage(appContext, uri)
                stored.onSuccess { file ->
                    val outcome = NoteTextExtractor.extractFromStoredFile(
                        context = appContext,
                        localPath = file.localPath,
                        mimeType = file.mimeType,
                        displayName = file.displayName
                    )
                    repository.addNoteAttachment(
                        noteId = noteId,
                        displayName = file.displayName,
                        mimeType = file.mimeType,
                        localPath = file.localPath,
                        sizeBytes = file.sizeBytes,
                        extractedText = outcome.text
                    )
                    statusMessage.value = if (outcome.text.isNotBlank()) {
                        "Attached ${file.displayName} (${outcome.text.length} chars extracted)"
                    } else {
                        "Attached ${file.displayName}"
                    }
                }.onFailure { err ->
                    statusMessage.value = err.message ?: "Could not attach file."
                }
            } finally {
                isBusyAttachment.value = false
            }
        }
    }

    fun deleteAttachment(attachment: NoteAttachmentEntity) {
        viewModelScope.launch {
            repository.deleteNoteAttachment(attachment)
            statusMessage.value = "Removed ${attachment.displayName}"
        }
    }

    private fun combinedNoteText(note: SubjectNoteEntity): String = buildString {
        if (note.content.isNotBlank()) append(note.content.trim())
        if (note.extractedText.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(note.extractedText.trim())
        }
    }

    fun generateQuizFromNote(
        context: Context,
        item: NoteWithSubject,
        onCreated: (Long) -> Unit
    ) {
        if (isGeneratingQuiz.value || isGeneratingFlashcards.value) return
        val sourceText = combinedNoteText(item.note)
        if (sourceText.isBlank() && item.attachments.isEmpty()) {
            aiError.value = NoteAiMessage(
                title = "Nothing to generate from",
                body = "Upload a note file or add some text first."
            )
            return
        }

        val appContext = context.applicationContext
        aiError.value = null
        isGeneratingQuiz.value = true
        viewModelScope.launch {
            try {
                val images = NoteAttachmentStorage.loadImagesForGemini(item.attachments)
                if (sourceText.isBlank() && images.isEmpty()) {
                    aiError.value = NoteAiMessage(
                        title = "Could not read attachment",
                        body = "Try uploading a clearer PDF, image, DOCX, or PPTX, or add text to the note."
                    )
                    return@launch
                }
                val result = GeminiPracticeGenerator.generateQuiz(
                    context = appContext,
                    subjectName = item.subjectName,
                    chapterName = item.note.title,
                    target = repository.resolveAiTarget(),
                    notesText = sourceText,
                    images = images
                )
                when (result) {
                    is PracticeResult.Success -> {
                        val quizId = repository.saveGeneratedQuiz(
                            subjectName = item.subjectName,
                            chapterName = item.note.title,
                            drafts = result.data
                        )
                        onCreated(quizId)
                    }
                    PracticeResult.MissingApiKey -> aiError.value = NoteAiMessage(
                        title = "API key needed",
                        body = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.DailyLimit -> aiError.value = NoteAiMessage(
                        title = "Daily free limit reached",
                        body = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.NoInternet -> aiError.value = NoteAiMessage(
                        title = "No internet connection",
                        body = "Connect to the internet to generate a quiz with Gemini."
                    )
                    is PracticeResult.ApiError -> aiError.value = NoteAiMessage(
                        title = "Gemini error",
                        body = result.message
                    )
                    is PracticeResult.ParseError -> aiError.value = NoteAiMessage(
                        title = "Could not parse quiz",
                        body = result.message
                    )
                }
            } finally {
                isGeneratingQuiz.value = false
            }
        }
    }

    fun generateFlashcardsFromNote(
        context: Context,
        item: NoteWithSubject,
        onCreated: (Long) -> Unit
    ) {
        if (isGeneratingQuiz.value || isGeneratingFlashcards.value) return
        val sourceText = combinedNoteText(item.note)
        if (sourceText.isBlank() && item.attachments.isEmpty()) {
            aiError.value = NoteAiMessage(
                title = "Nothing to generate from",
                body = "Upload a note file or add some text first."
            )
            return
        }

        val appContext = context.applicationContext
        aiError.value = null
        isGeneratingFlashcards.value = true
        viewModelScope.launch {
            try {
                val images = NoteAttachmentStorage.loadImagesForGemini(item.attachments)
                if (sourceText.isBlank() && images.isEmpty()) {
                    aiError.value = NoteAiMessage(
                        title = "Could not read attachment",
                        body = "Try uploading a clearer PDF, image, DOCX, or PPTX, or add text to the note."
                    )
                    return@launch
                }
                val combinedText = buildString {
                    append(item.note.title)
                    if (sourceText.isNotBlank()) {
                        append("\n\n")
                        append(sourceText)
                    }
                }
                val result = GeminiPracticeGenerator.generateFlashcards(
                    context = appContext,
                    subjectName = item.subjectName,
                    topicOrNotes = combinedText,
                    target = repository.resolveAiTarget(),
                    images = images
                )
                when (result) {
                    is PracticeResult.Success -> {
                        val deckId = repository.saveGeneratedFlashcardDeck(
                            subjectName = item.subjectName,
                            sourceLabel = item.note.title,
                            drafts = result.data
                        )
                        onCreated(deckId)
                    }
                    PracticeResult.MissingApiKey -> aiError.value = NoteAiMessage(
                        title = "API key needed",
                        body = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.DailyLimit -> aiError.value = NoteAiMessage(
                        title = "Daily free limit reached",
                        body = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                        showSettingsAction = true
                    )
                    PracticeResult.NoInternet -> aiError.value = NoteAiMessage(
                        title = "No internet connection",
                        body = "Connect to the internet to generate flashcards with Gemini."
                    )
                    is PracticeResult.ApiError -> aiError.value = NoteAiMessage(
                        title = "Gemini error",
                        body = result.message
                    )
                    is PracticeResult.ParseError -> aiError.value = NoteAiMessage(
                        title = "Could not parse flashcards",
                        body = result.message
                    )
                }
            } finally {
                isGeneratingFlashcards.value = false
            }
        }
    }
}
