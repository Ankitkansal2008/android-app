package com.studysetu.app.ui.screens.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.model.OverallAttendanceSummary
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.data.repository.StudyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class AttendanceUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val overallTargetPercent: Int = 75,
    val overall: OverallAttendanceSummary = OverallAttendanceSummary(0, 0),
    val subjects: List<SubjectAttendanceSummary> = emptyList(),
    val markedBySubjectId: Map<Long, AttendanceRecordEntity> = emptyMap(),
    val historySubject: SubjectAttendanceSummary? = null,
    val historyRecords: List<AttendanceRecordEntity> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class AttendanceViewModel(private val repository: StudyRepository) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val activeHistorySubjectId = MutableStateFlow<Long?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val historyRecords = activeHistorySubjectId.flatMapLatest { subjectId ->
        if (subjectId == null) flowOf(emptyList())
        else repository.observeAttendanceForSubject(subjectId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val markedForDate = selectedDate.flatMapLatest { date ->
        repository.observeAttendanceForDate(date)
    }

    private val coreData = combine(
        selectedDate,
        repository.overallTargetPercent,
        repository.observeSubjectAttendanceSummaries(),
        markedForDate
    ) { date, overallTarget, summaries, marked ->
        CoreAttendanceData(date, overallTarget, summaries, marked.associateBy { it.subjectId })
    }

    val uiState: StateFlow<AttendanceUiState> = combine(
        coreData,
        activeHistorySubjectId,
        historyRecords
    ) { core, historyId, records ->
        val overall = OverallAttendanceSummary(
            presentCount = core.summaries.sumOf { it.presentCount },
            totalCount = core.summaries.sumOf { it.totalCount }
        )
        AttendanceUiState(
            selectedDate = core.date,
            overallTargetPercent = core.overallTarget,
            overall = overall,
            subjects = core.summaries,
            markedBySubjectId = core.markedBySubjectId,
            historySubject = core.summaries.firstOrNull { it.subjectId == historyId },
            historyRecords = records,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            AttendanceUiState(
                overallTargetPercent = repository.overallTargetPercent.value,
                isLoading = false,
                errorMessage = err.message ?: "Could not load attendance."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AttendanceUiState(
            overallTargetPercent = repository.overallTargetPercent.value,
            isLoading = true
        )
    )

    private data class CoreAttendanceData(
        val date: LocalDate,
        val overallTarget: Int,
        val summaries: List<SubjectAttendanceSummary>,
        val markedBySubjectId: Map<Long, AttendanceRecordEntity>
    )

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        selectedDate.value = if (date.isAfter(today)) today else date
    }

    fun setOverallTarget(targetPercent: Int) {
        repository.setOverallTargetPercent(targetPercent)
    }

    fun setSubjectTarget(subjectId: Long, targetPercent: Int) {
        viewModelScope.launch {
            repository.updateSubjectTargetPercentage(subjectId, targetPercent)
        }
    }

    fun markAttendance(
        subjectId: Long,
        isPresent: Boolean,
        onError: (String) -> Unit = {},
        onComplete: (StudyRepository.AttendanceMarkResult) -> Unit = {}
    ) {
        val date = selectedDate.value
        val today = LocalDate.now()
        if (date.isAfter(today)) {
            onError("Cannot mark attendance for a future date.")
            return
        }
        viewModelScope.launch {
            try {
                val result = repository.markAttendance(subjectId, date, isPresent, today)
                onComplete(result)
            } catch (e: IllegalArgumentException) {
                onError(e.message ?: "Cannot mark attendance for a future date.")
            }
        }
    }

    fun undoAttendance(result: StudyRepository.AttendanceMarkResult) {
        viewModelScope.launch {
            repository.restoreAttendanceMark(result)
        }
    }

    fun openHistory(subjectId: Long) {
        activeHistorySubjectId.value = subjectId
    }

    fun closeHistory() {
        activeHistorySubjectId.value = null
    }

    fun toggleRecord(record: AttendanceRecordEntity) {
        viewModelScope.launch {
            repository.updateAttendanceRecord(record.copy(isPresent = !record.isPresent))
        }
    }

    fun deleteRecord(record: AttendanceRecordEntity) {
        viewModelScope.launch {
            repository.deleteAttendanceRecord(record)
        }
    }
}
