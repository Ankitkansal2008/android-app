package com.studysetu.app.ui.screens.revisions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.GroupedRevisions
import com.studysetu.app.util.V7Calculators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class RevisionsUiState(
    val today: LocalDate = LocalDate.now(),
    val grouped: GroupedRevisions = GroupedRevisions(emptyList(), emptyList(), emptyList(), emptyList())
) {
    val hasAnyItems: Boolean
        get() = grouped.missed.isNotEmpty() ||
            grouped.dueToday.isNotEmpty() ||
            grouped.upcoming.isNotEmpty() ||
            grouped.done.isNotEmpty()
}

class RevisionsViewModel(private val repository: StudyRepository) : ViewModel() {
    private val today = LocalDate.now()

    val uiState: StateFlow<RevisionsUiState> = repository.observeRevisions()
        .map { list ->
            RevisionsUiState(
                today = today,
                grouped = V7Calculators.groupRevisions(list, today)
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RevisionsUiState(today = today)
        )

    fun setDone(id: Long, isDone: Boolean) {
        viewModelScope.launch {
            repository.setRevisionDone(id, isDone)
        }
    }

    fun rescheduleToToday(id: Long) {
        viewModelScope.launch {
            repository.rescheduleRevisionToToday(id, LocalDate.now())
        }
    }

    fun deleteItem(item: RevisionItemEntity) {
        viewModelScope.launch {
            repository.deleteRevision(item)
        }
    }
}
