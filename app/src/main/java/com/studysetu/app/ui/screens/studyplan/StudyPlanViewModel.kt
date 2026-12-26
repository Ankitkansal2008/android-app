package com.studysetu.app.ui.screens.studyplan

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.studyplan.GeminiStudyPlanGenerator
import com.studysetu.app.studyplan.StudyPlanRequest
import com.studysetu.app.studyplan.StudyPlanResult
import com.studysetu.app.studyplan.StudyPlanSubjectInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class StudyPlanDayGroup(
    val dateEpochDay: Long,
    val sessions: List<StudyPlanSessionEntity>
) {
    val totalMinutes: Int get() = sessions.sumOf { it.minutes }
    val doneCount: Int get() = sessions.count { it.isDone }
}

data class StudyPlanUiState(
    val today: LocalDate = LocalDate.now(),
    val isApiKeyConfigured: Boolean = false,
    val subjects: List<SubjectEntity> = emptyList(),
    val upcomingExams: List<ExamWithSubject> = emptyList(),
    val sessions: List<StudyPlanSessionEntity> = emptyList(),
    val isGenerating: Boolean = false,
    val errorTitle: String? = null,
    val errorMessage: String? = null,
    val showSettingsAction: Boolean = false,
    val successMessage: String? = null
) {
    val dayGroups: List<StudyPlanDayGroup>
        get() = sessions
            .groupBy { it.dateEpochDay }
            .toSortedMap()
            .map { (epoch, list) -> StudyPlanDayGroup(epoch, list) }

    val totalSessions: Int get() = sessions.size
    val doneSessions: Int get() = sessions.count { it.isDone }
    val totalMinutes: Int get() = sessions.sumOf { it.minutes }
    val doneMinutes: Int get() = sessions.filter { it.isDone }.sumOf { it.minutes }
}

class StudyPlanViewModel(private val repository: StudyRepository) : ViewModel() {
    private val today = LocalDate.now()
    private val isGenerating = MutableStateFlow(false)
    private val errorState = MutableStateFlow<Triple<String, String, Boolean>?>(null)
    private val successMessage = MutableStateFlow<String?>(null)

    private val dataFlow = combine(
        repository.observeSubjects(),
        repository.observeExams(),
        repository.observeStudyPlanSessions()
    ) { subjects, exams, sessions ->
        Triple(subjects, exams.filter { it.exam.dateEpochDay >= today.toEpochDay() }, sessions)
    }

    val uiState: StateFlow<StudyPlanUiState> = combine(
        dataFlow,
        repository.customGeminiApiKey,
        isGenerating,
        errorState,
        successMessage
    ) { (subjects, exams, sessions), savedKey, generating, err, ok ->
        StudyPlanUiState(
            today = today,
            isApiKeyConfigured = GeminiApiKeyHelper.resolveAiTarget(savedKey) !is AiTarget.None,
            subjects = subjects,
            upcomingExams = exams.sortedBy { it.exam.dateEpochDay },
            sessions = sessions,
            isGenerating = generating,
            errorTitle = err?.first,
            errorMessage = err?.second,
            showSettingsAction = err?.third ?: false,
            successMessage = ok
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyPlanUiState(
            today = today,
            isApiKeyConfigured = repository.isGeminiApiKeyConfigured()
        )
    )

    fun generatePlan(
        context: Context,
        selectedSubjectIds: Set<Long>,
        selectedExamIds: Set<Long>,
        chaptersBySubjectId: Map<Long, String>,
        dailyHours: Float,
        daysAvailable: Int,
        onGenerated: () -> Unit
    ) {
        val current = uiState.value
        val selectedSubjects = current.subjects.filter { it.id in selectedSubjectIds }
        if (selectedSubjects.isEmpty()) {
            errorState.value = Triple(
                "No subjects selected",
                "Pick at least one exam or subject to build your study plan.",
                false
            )
            return
        }

        errorState.value = null
        successMessage.value = null

        val target = repository.resolveAiTarget()
        if (target is AiTarget.None) {
            errorState.value = Triple(
                GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                "Open Settings to add a free Gemini API key to generate an AI study plan.",
                true
            )
            return
        }

        val selectedExams = current.upcomingExams.filter { it.exam.id in selectedExamIds }
        val subjectInputs = selectedSubjects.map { subject ->
            val earliestExam = selectedExams
                .filter { it.exam.subjectId == subject.id }
                .minByOrNull { it.exam.dateEpochDay }
            StudyPlanSubjectInput(
                name = subject.name,
                examDate = earliestExam?.let { LocalDate.ofEpochDay(it.exam.dateEpochDay) },
                examTypeLabel = earliestExam?.exam?.type?.label,
                chapters = chaptersBySubjectId[subject.id].orEmpty()
            )
        }

        val request = StudyPlanRequest(
            startDate = LocalDate.now(),
            daysAvailable = daysAvailable.coerceIn(1, 60),
            dailyHours = dailyHours.coerceIn(0.5f, 12f),
            subjects = subjectInputs
        )

        isGenerating.value = true
        viewModelScope.launch {
            try {
                when (
                    val result = GeminiStudyPlanGenerator.generatePlan(
                        context = context.applicationContext,
                        request = request,
                        target = target
                    )
                ) {
                    is StudyPlanResult.Success -> {
                        repository.replaceStudyPlan(result.sessions)
                        successMessage.value = "Study plan saved offline (${result.sessions.size} sessions)"
                        onGenerated()
                    }

                    StudyPlanResult.MissingApiKey -> {
                        errorState.value = Triple(
                            GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                            "Open Settings to add a free Gemini API key to generate an AI study plan.",
                            true
                        )
                    }

                    StudyPlanResult.DailyLimit -> {
                        errorState.value = Triple(
                            "Free daily limit reached",
                            GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                            true
                        )
                    }

                    StudyPlanResult.NoInternet -> {
                        errorState.value = Triple(
                            "No internet connection",
                            "Generating a new study plan requires internet. Your previously saved plan (if any) stays available offline.",
                            false
                        )
                    }

                    is StudyPlanResult.ApiError -> {
                        errorState.value = Triple("Could not generate plan", result.message, false)
                    }

                    is StudyPlanResult.ParseError -> {
                        errorState.value = Triple("Unexpected AI response", result.message, false)
                    }
                }
            } finally {
                isGenerating.value = false
            }
        }
    }

    fun toggleSessionDone(sessionId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.setStudyPlanSessionDone(sessionId, isDone)
        }
    }

    fun deleteSession(session: StudyPlanSessionEntity) {
        viewModelScope.launch {
            repository.deleteStudyPlanSession(session)
        }
    }

    fun clearPlan() {
        viewModelScope.launch {
            repository.clearStudyPlan()
            successMessage.value = "Study plan cleared"
        }
    }

    fun consumeSuccessMessage() {
        successMessage.value = null
    }

    fun dismissError() {
        errorState.value = null
    }
}
