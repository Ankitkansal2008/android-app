package com.studysetu.app.ui.screens.marks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.InternalMarkEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.MarksCalculator
import com.studysetu.app.util.SubjectMarkSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubjectMarksItem(
    val subject: SubjectEntity,
    val mark: InternalMarkEntity?,
    val summary: SubjectMarkSummary?
)

data class MarksUiState(
    val items: List<SubjectMarksItem> = emptyList(),
    val overallAveragePercent: Float? = null,
    val gradedSubjectsCount: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class MarksViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    val uiState: StateFlow<MarksUiState> = combine(
        repository.observeSubjects(),
        repository.observeInternalMarks()
    ) { subjects, marks ->
        val marksBySubject = marks.associateBy { it.subjectId }
        val items = subjects.map { subject ->
            val mark = marksBySubject[subject.id]
            SubjectMarksItem(
                subject = subject,
                mark = mark,
                summary = MarksCalculator.summarizeSubjectMark(mark)
            )
        }
        val activeMarks = subjects.mapNotNull { marksBySubject[it.id] }
        MarksUiState(
            items = items,
            overallAveragePercent = MarksCalculator.overallAveragePercent(activeMarks),
            gradedSubjectsCount = items.count { it.summary != null },
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            MarksUiState(
                isLoading = false,
                errorMessage = err.message ?: "Could not load internal marks."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MarksUiState(isLoading = true)
    )

    fun saveMarks(
        subjectId: Long,
        test1: Double?,
        test1Max: Double,
        test2: Double?,
        test2Max: Double,
        assignment: Double?,
        assignmentMax: Double
    ) {
        viewModelScope.launch {
            repository.upsertInternalMark(
                subjectId = subjectId,
                test1 = test1,
                test1Max = test1Max,
                test2 = test2,
                test2Max = test2Max,
                assignment = assignment,
                assignmentMax = assignmentMax
            )
        }
    }

    fun clearMarks(mark: InternalMarkEntity) {
        viewModelScope.launch {
            repository.deleteInternalMark(mark)
        }
    }
}
