package com.studysetu.app.ui.screens.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.GroupedTasks
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TasksUiState(
    val today: LocalDate = LocalDate.now(),
    val subjects: List<SubjectEntity> = emptyList(),
    val grouped: GroupedTasks = GroupedTasks(emptyList(), emptyList(), emptyList(), emptyList()),
    val allTasks: List<TaskWithSubject> = emptyList(),
    val allExams: List<ExamWithSubject> = emptyList()
) {
    val hasAnyTasks: Boolean
        get() = grouped.overdue.isNotEmpty() ||
            grouped.today.isNotEmpty() ||
            grouped.upcoming.isNotEmpty() ||
            grouped.completed.isNotEmpty()
}

class TasksViewModel(private val repository: StudyRepository) : ViewModel() {
    private val today = LocalDate.now()

    val uiState: StateFlow<TasksUiState> = combine(
        repository.observeSubjects(),
        repository.observeTasks(),
        repository.observeExams()
    ) { subjects, tasks, exams ->
        TasksUiState(
            today = today,
            subjects = subjects,
            grouped = StudyCalculators.groupTasks(tasks, today),
            allTasks = tasks,
            allExams = exams
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState(today = today)
    )

    fun saveTask(editing: TaskEntity?, title: String, subjectId: Long?, dueDate: LocalDate) {
        viewModelScope.launch {
            if (editing == null) {
                repository.addTask(title, subjectId, dueDate)
            } else {
                repository.updateTask(
                    editing.copy(
                        title = title,
                        subjectId = subjectId,
                        dueDateEpochDay = dueDate.toEpochDay()
                    )
                )
            }
        }
    }

    fun setTaskDone(taskId: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.setTaskDone(taskId, isDone)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            repository.deleteTask(task)
        }
    }
}
