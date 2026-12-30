package com.studysetu.app.ui.screens.subjects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.repository.StudyRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubjectsUiState(
    val subjects: List<SubjectEntity> = emptyList(),
    val totalCredits: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class SubjectsViewModel(private val repository: StudyRepository) : ViewModel() {

    val uiState: StateFlow<SubjectsUiState> = repository.observeSubjects()
        .map { list ->
            SubjectsUiState(
                subjects = list,
                totalCredits = list.sumOf { it.credits },
                isLoading = false,
                errorMessage = null
            )
        }
        .catch { err ->
            emit(
                SubjectsUiState(
                    isLoading = false,
                    errorMessage = err.message ?: "Could not load subjects."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SubjectsUiState(isLoading = true)
        )

    fun saveSubject(editing: SubjectEntity?, name: String, teacher: String, credits: Int) {
        viewModelScope.launch {
            if (editing == null) {
                repository.addSubject(name, teacher, credits)
            } else {
                repository.updateSubject(
                    editing.copy(
                        name = name,
                        teacher = teacher,
                        credits = credits
                    )
                )
            }
        }
    }

    fun deleteSubject(subject: SubjectEntity) {
        viewModelScope.launch {
            repository.deleteSubject(subject)
        }
    }

    fun loadSampleSemester() {
        viewModelScope.launch {
            repository.loadSampleSemester()
        }
    }
}
