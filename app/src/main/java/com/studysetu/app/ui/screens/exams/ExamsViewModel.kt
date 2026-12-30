package com.studysetu.app.ui.screens.exams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.repository.StudyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class ExamFilter(val label: String) {
    ALL("All"),
    INTERNAL("Internal"),
    END_SEM("End-Sem")
}

data class ExamsUiState(
    val today: LocalDate = LocalDate.now(),
    val filter: ExamFilter = ExamFilter.ALL,
    val subjects: List<SubjectEntity> = emptyList(),
    val upcomingExams: List<ExamWithSubject> = emptyList(),
    val pastExams: List<ExamWithSubject> = emptyList(),
    val allExams: List<ExamWithSubject> = emptyList(),
    val allTasks: List<TaskWithSubject> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class ExamsViewModel(private val repository: StudyRepository) : ViewModel() {
    private val today = LocalDate.now()
    private val selectedFilter = MutableStateFlow(ExamFilter.ALL)

    val uiState: StateFlow<ExamsUiState> = combine(
        selectedFilter,
        repository.observeSubjects(),
        repository.observeExams(),
        repository.observeTasks()
    ) { filter, subjects, exams, tasks ->
        val filtered = when (filter) {
            ExamFilter.ALL -> exams
            ExamFilter.INTERNAL -> exams.filter { it.exam.type == ExamType.INTERNAL }
            ExamFilter.END_SEM -> exams.filter { it.exam.type == ExamType.END_SEM }
        }
        val todayEpoch = today.toEpochDay()
        ExamsUiState(
            today = today,
            filter = filter,
            subjects = subjects,
            upcomingExams = filtered.filter { it.exam.dateEpochDay >= todayEpoch }
                .sortedBy { it.exam.dateEpochDay },
            pastExams = filtered.filter { it.exam.dateEpochDay < todayEpoch }
                .sortedByDescending { it.exam.dateEpochDay },
            allExams = exams,
            allTasks = tasks,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            ExamsUiState(
                today = today,
                isLoading = false,
                errorMessage = err.message ?: "Could not load exams."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExamsUiState(today = today, isLoading = true)
    )

    fun selectFilter(filter: ExamFilter) {
        selectedFilter.value = filter
    }

    fun saveExam(editing: ExamEntity?, subjectId: Long, date: LocalDate, type: ExamType) {
        viewModelScope.launch {
            if (editing == null) {
                repository.addExam(subjectId, date, type)
            } else {
                repository.updateExam(
                    editing.copy(
                        subjectId = subjectId,
                        dateEpochDay = date.toEpochDay(),
                        type = type
                    )
                )
            }
        }
    }

    fun deleteExam(exam: ExamEntity) {
        viewModelScope.launch {
            repository.deleteExam(exam)
        }
    }
}
