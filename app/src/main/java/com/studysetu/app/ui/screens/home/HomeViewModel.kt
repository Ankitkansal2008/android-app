package com.studysetu.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.OverallAttendanceSummary
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.StudyCalculators
import com.studysetu.app.util.StudyStreakSummary
import com.studysetu.app.util.StudyToolsCalculators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

data class HomeUiState(
    val today: LocalDate = LocalDate.now(),
    val isSunday: Boolean = LocalDate.now().dayOfWeek == DayOfWeek.SUNDAY,
    val hasSubjects: Boolean = false,
    val subjectCount: Int = 0,
    val overallTargetPercent: Int = 75,
    val todayClasses: List<TimetableWithSubject> = emptyList(),
    val overallAttendance: OverallAttendanceSummary = OverallAttendanceSummary(0, 0),
    val nextExam: ExamWithSubject? = null,
    val overdueTasks: List<TaskWithSubject> = emptyList(),
    val todayTasks: List<TaskWithSubject> = emptyList(),
    val upcomingTasksCount: Int = 0,
    val studyPlanDoneCount: Int = 0,
    val studyPlanTotalCount: Int = 0,
    val revisionsDueCount: Int = 0,
    val streak: StudyStreakSummary = StudyStreakSummary(0, false, 0, 0),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class HomeViewModel(
    private val repository: StudyRepository,
    private val today: LocalDate = LocalDate.now()
) : ViewModel() {

    private val coreSummary = combine(
        repository.observeSubjects(),
        repository.observeTimetableForDay(today.dayOfWeek.value),
        repository.observeOverallAttendanceSummary(),
        repository.overallTargetPercent
    ) { subjects, classes, attendance, target ->
        CoreHomeData(subjects.size, classes, attendance, target)
    }

    private val studyExtras = combine(
        repository.observeStudyPlanSessions(),
        repository.observeStudySessions(),
        repository.observeRevisions()
    ) { planSessions, studySessions, revisions ->
        val todayEpoch = today.toEpochDay()
        val dueRevisions = revisions.count { !it.isDone && it.dueDateEpochDay <= todayEpoch }
        StudyExtras(
            planDoneCount = planSessions.count { it.isDone },
            planTotalCount = planSessions.size,
            revisionsDueCount = dueRevisions,
            streak = StudyToolsCalculators.summarizeStreak(studySessions, today)
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        coreSummary,
        repository.observeNextExam(today),
        repository.observeTasks(),
        studyExtras
    ) { core, nextExam, tasks, extras ->
        val grouped = StudyCalculators.groupTasks(tasks, today)
        HomeUiState(
            today = today,
            isSunday = today.dayOfWeek == DayOfWeek.SUNDAY,
            hasSubjects = core.subjectCount > 0,
            subjectCount = core.subjectCount,
            overallTargetPercent = core.overallTargetPercent,
            todayClasses = core.todayClasses,
            overallAttendance = core.attendance,
            nextExam = nextExam,
            overdueTasks = grouped.overdue,
            todayTasks = grouped.today,
            upcomingTasksCount = grouped.upcoming.size,
            studyPlanDoneCount = extras.planDoneCount,
            studyPlanTotalCount = extras.planTotalCount,
            revisionsDueCount = extras.revisionsDueCount,
            streak = extras.streak,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            HomeUiState(
                today = today,
                isSunday = today.dayOfWeek == DayOfWeek.SUNDAY,
                overallTargetPercent = repository.overallTargetPercent.value,
                isLoading = false,
                errorMessage = err.message ?: "Could not load dashboard."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(
            today = today,
            isSunday = today.dayOfWeek == DayOfWeek.SUNDAY,
            overallTargetPercent = repository.overallTargetPercent.value,
            isLoading = true
        )
    )

    private data class CoreHomeData(
        val subjectCount: Int,
        val todayClasses: List<TimetableWithSubject>,
        val attendance: OverallAttendanceSummary,
        val overallTargetPercent: Int
    )

    private data class StudyExtras(
        val planDoneCount: Int,
        val planTotalCount: Int,
        val revisionsDueCount: Int,
        val streak: StudyStreakSummary
    )

    fun toggleTaskDone(taskId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.setTaskDone(taskId, isDone)
        }
    }

    fun loadSampleSemester() {
        viewModelScope.launch {
            repository.loadSampleSemester()
        }
    }
}
