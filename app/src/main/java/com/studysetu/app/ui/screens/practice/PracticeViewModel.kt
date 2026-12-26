package com.studysetu.app.ui.screens.practice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.dao.FlashcardDeckWithCards
import com.studysetu.app.data.local.dao.QuizWithQuestions
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.practice.PracticeResult
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PracticeTab(val label: String) {
    QUIZZES("Quizzes"),
    FLASHCARDS("Flashcards")
}

data class PracticeUiState(
    val isApiKeyConfigured: Boolean = false,
    val subjects: List<SubjectEntity> = emptyList(),
    val chapters: List<SyllabusChapterEntity> = emptyList(),
    val quizzes: List<QuizWithQuestions> = emptyList(),
    val decks: List<FlashcardDeckWithCards> = emptyList(),
    val isGeneratingQuiz: Boolean = false,
    val isGeneratingFlashcards: Boolean = false,
    val errorTitle: String? = null,
    val errorMessage: String? = null,
    val showSettingsAction: Boolean = false
) {
    fun chaptersForSubject(subjectName: String): List<SyllabusChapterEntity> {
        val subject = subjects.firstOrNull { it.name.equals(subjectName.trim(), ignoreCase = true) }
            ?: return emptyList()
        return chapters.filter { it.subjectId == subject.id }
    }
}

class PracticeViewModel(private val repository: StudyRepository) : ViewModel() {

    private val isGeneratingQuiz = MutableStateFlow(false)
    private val isGeneratingFlashcards = MutableStateFlow(false)
    private val errorState = MutableStateFlow<Triple<String, String, Boolean>?>(null)

    private val dataFlow = combine(
        repository.observeSubjects(),
        repository.observeSyllabusChapters(),
        repository.observeQuizzes(),
        repository.observeFlashcardDecks()
    ) { subjects, chapters, quizzes, decks ->
        PracticeData(subjects, chapters, quizzes, decks)
    }

    val uiState: StateFlow<PracticeUiState> = combine(
        dataFlow,
        repository.customGeminiApiKey,
        isGeneratingQuiz,
        isGeneratingFlashcards,
        errorState
    ) { data, savedKey, genQuiz, genCards, err ->
        PracticeUiState(
            isApiKeyConfigured = GeminiApiKeyHelper.resolveAiTarget(savedKey) !is AiTarget.None,
            subjects = data.subjects,
            chapters = data.chapters,
            quizzes = data.quizzes,
            decks = data.decks,
            isGeneratingQuiz = genQuiz,
            isGeneratingFlashcards = genCards,
            errorTitle = err?.first,
            errorMessage = err?.second,
            showSettingsAction = err?.third ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PracticeUiState(
            isApiKeyConfigured = repository.isGeminiApiKeyConfigured()
        )
    )

    private data class PracticeData(
        val subjects: List<SubjectEntity>,
        val chapters: List<SyllabusChapterEntity>,
        val quizzes: List<QuizWithQuestions>,
        val decks: List<FlashcardDeckWithCards>
    )

    fun observeQuiz(quizId: Long): Flow<QuizWithQuestions?> =
        repository.observeQuiz(quizId)

    fun observeDeck(deckId: Long): Flow<FlashcardDeckWithCards?> =
        repository.observeFlashcardDeck(deckId)

    fun generateQuiz(
        context: Context,
        subjectName: String,
        chapterName: String,
        onCreated: (Long) -> Unit
    ) {
        val cleanSubject = subjectName.trim()
        val cleanChapter = chapterName.trim()
        if (cleanSubject.isEmpty() && cleanChapter.isEmpty()) {
            errorState.value = Triple(
                "Enter a subject or chapter",
                "Choose a subject or enter a topic/chapter to generate 5 MCQs.",
                false
            )
            return
        }

        errorState.value = null
        val target = repository.resolveAiTarget()
        if (target is AiTarget.None) {
            errorState.value = Triple(
                GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                "Open Settings to add a free Gemini API key to generate quizzes. Saved quizzes still work offline.",
                true
            )
            return
        }

        isGeneratingQuiz.value = true
        viewModelScope.launch {
            try {
                val effectiveSubject = cleanSubject.ifEmpty { cleanChapter }
                when (
                    val result = GeminiPracticeGenerator.generateQuiz(
                        context = context.applicationContext,
                        subjectName = effectiveSubject,
                        chapterName = cleanChapter,
                        target = target
                    )
                ) {
                    is PracticeResult.Success -> {
                        val quizId = repository.saveGeneratedQuiz(
                            subjectName = effectiveSubject,
                            chapterName = cleanChapter,
                            drafts = result.data
                        )
                        onCreated(quizId)
                    }

                    PracticeResult.MissingApiKey -> {
                        errorState.value = Triple(
                            GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                            "Open Settings to add a free Gemini API key to generate quizzes.",
                            true
                        )
                    }

                    PracticeResult.DailyLimit -> {
                        errorState.value = Triple(
                            "Free daily limit reached",
                            GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                            true
                        )
                    }

                    PracticeResult.NoInternet -> {
                        errorState.value = Triple(
                            "No internet connection",
                            "Generating a new quiz requires internet. Your saved quizzes are still available offline below.",
                            false
                        )
                    }

                    is PracticeResult.ApiError -> {
                        errorState.value = Triple("Could not generate quiz", result.message, false)
                    }

                    is PracticeResult.ParseError -> {
                        errorState.value = Triple("Unexpected AI response", result.message, false)
                    }
                }
            } finally {
                isGeneratingQuiz.value = false
            }
        }
    }

    fun generateFlashcards(
        context: Context,
        subjectName: String,
        topicOrNotes: String,
        onCreated: (Long) -> Unit
    ) {
        val cleanNotes = topicOrNotes.trim()
        if (cleanNotes.isEmpty()) {
            errorState.value = Triple(
                "Enter a topic or notes",
                "Type a topic name or paste your lecture notes to generate 10 flashcards.",
                false
            )
            return
        }

        errorState.value = null
        val target = repository.resolveAiTarget()
        if (target is AiTarget.None) {
            errorState.value = Triple(
                GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                "Open Settings to add a free Gemini API key to generate flashcards. Saved decks still work offline.",
                true
            )
            return
        }

        isGeneratingFlashcards.value = true
        viewModelScope.launch {
            try {
                when (
                    val result = GeminiPracticeGenerator.generateFlashcards(
                        context = context.applicationContext,
                        subjectName = subjectName.trim(),
                        topicOrNotes = cleanNotes,
                        target = target
                    )
                ) {
                    is PracticeResult.Success -> {
                        val firstLine = cleanNotes.lineSequence().firstOrNull().orEmpty().trim()
                        val deckId = repository.saveGeneratedFlashcardDeck(
                            subjectName = subjectName.trim().ifEmpty { "General" },
                            sourceLabel = firstLine,
                            drafts = result.data
                        )
                        onCreated(deckId)
                    }

                    PracticeResult.MissingApiKey -> {
                        errorState.value = Triple(
                            GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                            "Open Settings to add a free Gemini API key to generate flashcards.",
                            true
                        )
                    }

                    PracticeResult.DailyLimit -> {
                        errorState.value = Triple(
                            "Free daily limit reached",
                            GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                            true
                        )
                    }

                    PracticeResult.NoInternet -> {
                        errorState.value = Triple(
                            "No internet connection",
                            "Generating flashcards requires internet. Your saved flashcard decks are still available offline below.",
                            false
                        )
                    }

                    is PracticeResult.ApiError -> {
                        errorState.value = Triple("Could not generate flashcards", result.message, false)
                    }

                    is PracticeResult.ParseError -> {
                        errorState.value = Triple("Unexpected AI response", result.message, false)
                    }
                }
            } finally {
                isGeneratingFlashcards.value = false
            }
        }
    }

    fun saveQuizAttempt(
        quizId: Long,
        questions: List<QuizQuestionEntity>,
        selections: Map<Long, Int>
    ) {
        viewModelScope.launch {
            repository.saveQuizAttempt(quizId, questions, selections)
        }
    }

    fun deleteQuiz(quiz: QuizEntity) {
        viewModelScope.launch {
            repository.deleteQuiz(quiz)
        }
    }

    fun setFlashcardStatus(cardId: Long, status: String) {
        viewModelScope.launch {
            repository.setFlashcardStatus(cardId, status)
        }
    }

    fun resetFlashcardDeck(deckId: Long) {
        viewModelScope.launch {
            repository.resetFlashcardDeck(deckId)
        }
    }

    fun deleteFlashcardDeck(deck: FlashcardDeckEntity) {
        viewModelScope.launch {
            repository.deleteFlashcardDeck(deck)
        }
    }

    fun dismissError() {
        errorState.value = null
    }
}
