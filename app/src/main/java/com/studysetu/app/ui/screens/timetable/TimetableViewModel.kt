package com.studysetu.app.ui.screens.timetable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TimetableViewMode(val label: String) {
    DAY("Day"),
    WEEK("Week")
}

data class TimetableUiState(
    val viewMode: TimetableViewMode = TimetableViewMode.DAY,
    val selectedDay: Int = Formatters.defaultTimetableDay(),
    val subjects: List<SubjectEntity> = emptyList(),
    val allEntries: List<TimetableWithSubject> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val classesForSelectedDay: List<TimetableWithSubject>
        get() = allEntries.filter { it.entry.dayOfWeek == selectedDay }
            .sortedWith(compareBy({ it.entry.startMinutes }, { it.entry.endMinutes }))

    val entriesByDay: Map<Int, List<TimetableWithSubject>>
        get() = (1..6).associateWith { day ->
            allEntries.filter { it.entry.dayOfWeek == day }
                .sortedWith(compareBy({ it.entry.startMinutes }, { it.entry.endMinutes }))
        }
}

class TimetableViewModel(private val repository: StudyRepository) : ViewModel() {
    private val selectedDay = MutableStateFlow(Formatters.defaultTimetableDay())
    private val viewMode = MutableStateFlow(TimetableViewMode.DAY)

    val uiState: StateFlow<TimetableUiState> = combine(
        viewMode,
        selectedDay,
        repository.observeSubjects(),
        repository.observeAllTimetable()
    ) { mode, day, subjects, entries ->
        TimetableUiState(
            viewMode = mode,
            selectedDay = day,
            subjects = subjects,
            allEntries = entries,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            TimetableUiState(
                isLoading = false,
                errorMessage = err.message ?: "Could not load timetable."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TimetableUiState(isLoading = true)
    )

    fun setViewMode(mode: TimetableViewMode) {
        viewMode.value = mode
    }

    fun selectDay(dayOfWeek: Int) {
        selectedDay.value = dayOfWeek.coerceIn(1, 6)
    }

    fun saveEntry(
        editing: TimetableEntryEntity?,
        subjectId: Long,
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        room: String
    ) {
        viewModelScope.launch {
            if (editing == null) {
                repository.addTimetableEntry(subjectId, dayOfWeek, startMinutes, endMinutes, room)
            } else {
                repository.updateTimetableEntry(
                    editing.copy(
                        subjectId = subjectId,
                        dayOfWeek = dayOfWeek,
                        startMinutes = startMinutes,
                        endMinutes = endMinutes,
                        room = room
                    )
                )
            }
            selectedDay.value = dayOfWeek
        }
    }

    fun deleteEntry(entry: TimetableEntryEntity) {
        viewModelScope.launch {
            repository.deleteTimetableEntry(entry)
        }
    }

    fun bulkAddEntries(
        subjectId: Long,
        days: Collection<Int>,
        startMinutes: Int,
        endMinutes: Int,
        room: String,
        onComplete: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            val count = repository.bulkAddTimetableEntries(subjectId, days, startMinutes, endMinutes, room)
            onComplete(count)
        }
    }

    fun copyPreviousSemesterTimetable(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val copied = repository.copyPreviousSemesterTimetable()
            onComplete(copied)
        }
    }
}
