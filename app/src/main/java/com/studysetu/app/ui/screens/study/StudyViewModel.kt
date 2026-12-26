package com.studysetu.app.ui.screens.study

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.OverallSyllabusProgress
import com.studysetu.app.util.PomodoroMode
import com.studysetu.app.util.PomodoroPhase
import com.studysetu.app.util.StudyStreakSummary
import com.studysetu.app.util.StudyToolsCalculators
import com.studysetu.app.util.SubjectSyllabusProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class StudyTabMode(val label: String) {
    TIMER("Timer"),
    SYLLABUS("Syllabus")
}

data class TimerUiState(
    val mode: PomodoroMode = PomodoroMode.CLASSIC,
    val phase: PomodoroPhase = PomodoroPhase.FOCUS,
    val totalSeconds: Int = PomodoroMode.CLASSIC.focusMinutes * 60,
    val remainingSeconds: Int = PomodoroMode.CLASSIC.focusMinutes * 60,
    val isRunning: Boolean = false,
    val selectedSubjectId: Long? = null,
    val lastMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalSeconds <= 0) 0f
        else ((totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

data class StudyUiState(
    val tabMode: StudyTabMode = StudyTabMode.TIMER,
    val subjects: List<SubjectEntity> = emptyList(),
    val timer: TimerUiState = TimerUiState(),
    val streak: StudyStreakSummary = StudyStreakSummary(0, false, 0, 0),
    val recentSessions: List<StudySessionEntity> = emptyList(),
    val syllabusBySubject: List<SubjectSyllabusProgress> = emptyList(),
    val overallSyllabus: OverallSyllabusProgress = OverallSyllabusProgress(0, 0)
)

class StudyViewModel(private val repository: StudyRepository) : ViewModel() {

    private val tabMode = MutableStateFlow(StudyTabMode.TIMER)
    private val timerState = MutableStateFlow(TimerUiState())
    private var tickJob: Job? = null
    private var endElapsedMillis: Long = 0L

    private val dataFlow = combine(
        repository.observeSubjects(),
        repository.observeStudySessions(),
        repository.observeSyllabusChapters()
    ) { subjects, sessions, chapters ->
        Triple(subjects, sessions, chapters)
    }

    val uiState: StateFlow<StudyUiState> = combine(
        tabMode,
        timerState,
        dataFlow
    ) { tab, timer, (subjects, sessions, chapters) ->
        val today = LocalDate.now()
        val (perSubject, overall) = StudyToolsCalculators.summarizeSyllabus(subjects, chapters)
        val validSelectedSubjectId = if (
            timer.selectedSubjectId != null && subjects.any { it.id == timer.selectedSubjectId }
        ) {
            timer.selectedSubjectId
        } else {
            subjects.firstOrNull()?.id
        }

        StudyUiState(
            tabMode = tab,
            subjects = subjects,
            timer = timer.copy(selectedSubjectId = validSelectedSubjectId),
            streak = StudyToolsCalculators.summarizeStreak(sessions, today),
            recentSessions = sessions.take(20),
            syllabusBySubject = perSubject,
            overallSyllabus = overall
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StudyUiState()
    )

    fun setTabMode(mode: StudyTabMode) {
        tabMode.value = mode
    }

    fun selectMode(mode: PomodoroMode) {
        pauseTimer()
        val total = mode.focusMinutes * 60
        timerState.value = timerState.value.copy(
            mode = mode,
            phase = PomodoroPhase.FOCUS,
            totalSeconds = total,
            remainingSeconds = total,
            isRunning = false
        )
    }

    fun selectSubject(subjectId: Long?) {
        timerState.value = timerState.value.copy(selectedSubjectId = subjectId)
    }

    fun toggleStartPause() {
        if (timerState.value.isRunning) {
            pauseTimer()
        } else {
            startTimer()
        }
    }

    private fun startTimer() {
        val current = timerState.value
        val remaining = if (current.remainingSeconds <= 0) current.totalSeconds else current.remainingSeconds
        endElapsedMillis = SystemClock.elapsedRealtime() + remaining * 1000L
        timerState.value = current.copy(remainingSeconds = remaining, isRunning = true)

        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val left = StudyToolsCalculators.remainingSecondsFromEnd(endElapsedMillis, now)
                if (left <= 0) {
                    onPhaseCompleted()
                    break
                }
                if (left != timerState.value.remainingSeconds) {
                    timerState.value = timerState.value.copy(remainingSeconds = left)
                }
                delay(250L)
            }
        }
    }

    private fun pauseTimer() {
        tickJob?.cancel()
        tickJob = null
        val current = timerState.value
        if (current.isRunning) {
            val left = StudyToolsCalculators.remainingSecondsFromEnd(
                endElapsedMillis,
                SystemClock.elapsedRealtime()
            )
            timerState.value = current.copy(
                remainingSeconds = left,
                isRunning = false
            )
        }
    }

    fun resetTimer() {
        tickJob?.cancel()
        tickJob = null
        val current = timerState.value
        val total = phaseDurationSeconds(current.mode, current.phase)
        timerState.value = current.copy(
            totalSeconds = total,
            remainingSeconds = total,
            isRunning = false
        )
    }

    fun skipPhase() {
        tickJob?.cancel()
        tickJob = null
        val current = timerState.value
        val nextPhase = if (current.phase == PomodoroPhase.FOCUS) PomodoroPhase.BREAK else PomodoroPhase.FOCUS
        val total = phaseDurationSeconds(current.mode, nextPhase)
        timerState.value = current.copy(
            phase = nextPhase,
            totalSeconds = total,
            remainingSeconds = total,
            isRunning = false
        )
    }

    private fun onPhaseCompleted() {
        tickJob = null
        val current = uiState.value.timer
        val subjects = uiState.value.subjects

        if (current.phase == PomodoroPhase.FOCUS) {
            val linkedSubject = subjects.firstOrNull { it.id == current.selectedSubjectId }
            val subjectName = linkedSubject?.name ?: "General"
            val durationMin = current.mode.focusMinutes

            viewModelScope.launch {
                repository.logCompletedStudySession(
                    subjectId = linkedSubject?.id,
                    subjectName = subjectName,
                    modeLabel = current.mode.label,
                    durationMinutes = durationMin,
                    date = LocalDate.now()
                )
            }

            val breakTotal = current.mode.breakMinutes * 60
            timerState.value = current.copy(
                phase = PomodoroPhase.BREAK,
                totalSeconds = breakTotal,
                remainingSeconds = breakTotal,
                isRunning = false,
                lastMessage = "Saved ${durationMin}m focus session ($subjectName). Time for a ${current.mode.breakMinutes}m break!"
            )
        } else {
            val focusTotal = current.mode.focusMinutes * 60
            timerState.value = current.copy(
                phase = PomodoroPhase.FOCUS,
                totalSeconds = focusTotal,
                remainingSeconds = focusTotal,
                isRunning = false,
                lastMessage = "Break complete — ready for your next focus session!"
            )
        }
    }

    fun consumeTimerMessage() {
        timerState.value = timerState.value.copy(lastMessage = null)
    }

    fun deleteSession(session: StudySessionEntity) {
        viewModelScope.launch {
            repository.deleteStudySession(session)
        }
    }

    // Syllabus operations
    fun addChapters(subjectId: Long, rawInput: String) {
        val titles = rawInput
            .split('\n', ',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (titles.isEmpty()) return
        viewModelScope.launch {
            repository.addSyllabusChaptersBulk(subjectId, titles)
        }
    }

    fun toggleChapterDone(chapterId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.setSyllabusChapterDone(chapterId, isDone)
        }
    }

    fun updateChapterTitle(chapter: SyllabusChapterEntity, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.updateSyllabusChapter(chapter.copy(title = cleaned))
        }
    }

    fun deleteChapter(chapter: SyllabusChapterEntity) {
        viewModelScope.launch {
            repository.deleteSyllabusChapter(chapter)
        }
    }

    private fun phaseDurationSeconds(mode: PomodoroMode, phase: PomodoroPhase): Int =
        (if (phase == PomodoroPhase.FOCUS) mode.focusMinutes else mode.breakMinutes) * 60

    override fun onCleared() {
        tickJob?.cancel()
        super.onCleared()
    }
}
