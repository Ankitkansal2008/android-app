package com.studysetu.app.ui.screens.gpa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.GpaOverallSummary
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GpaUiState(
    val summary: GpaOverallSummary = GpaOverallSummary(emptyList(), 0, 0, null),
    val subjects: List<SubjectEntity> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val defaultNextSemester: Int
        get() = (summary.semesters.maxOfOrNull { it.semester } ?: 0) + 1
}

class GpaViewModel(private val repository: StudyRepository) : ViewModel() {

    val uiState: StateFlow<GpaUiState> = combine(
        repository.observeGpaEntries(),
        repository.observeSubjects()
    ) { entries, subjects ->
        GpaUiState(
            summary = StudyCalculators.summarizeGpa(entries),
            subjects = subjects,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            GpaUiState(
                isLoading = false,
                errorMessage = err.message ?: "Could not load grades."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GpaUiState(isLoading = true)
    )

    fun saveEntry(
        editing: GpaEntryEntity?,
        semester: Int,
        subjectName: String,
        credits: Int,
        gradeLabel: String,
        gradePoint: Int
    ) {
        viewModelScope.launch {
            if (editing == null) {
                repository.addGpaEntry(semester, subjectName, credits, gradeLabel, gradePoint)
            } else {
                repository.updateGpaEntry(
                    editing.copy(
                        semester = semester,
                        subjectName = subjectName,
                        credits = credits,
                        gradeLabel = gradeLabel,
                        gradePoint = gradePoint
                    )
                )
            }
        }
    }

    fun deleteEntry(entry: GpaEntryEntity) {
        viewModelScope.launch {
            repository.deleteGpaEntry(entry)
        }
    }

    fun importSubjectsToSemester(semester: Int, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val count = repository.importSubjectsToSemester(semester)
            onDone(count)
        }
    }
}
