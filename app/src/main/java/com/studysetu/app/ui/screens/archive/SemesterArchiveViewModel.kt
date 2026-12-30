package com.studysetu.app.ui.screens.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.ArchivedSemesterEntity
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.ArchivedSubjectSnapshot
import com.studysetu.app.util.MarksCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ArchivedSemesterUiItem(
    val entity: ArchivedSemesterEntity,
    val subjects: List<ArchivedSubjectSnapshot>,
    val gpaEntries: List<GpaEntryEntity>
)

data class SemesterArchiveUiState(
    val archives: List<ArchivedSemesterUiItem> = emptyList(),
    val currentSubjectCount: Int = 0,
    val isArchiving: Boolean = false,
    val statusMessage: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class SemesterArchiveViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    private val isArchiving = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SemesterArchiveUiState> = combine(
        repository.observeArchivedSemesters(),
        repository.observeSubjects(),
        isArchiving,
        statusMessage
    ) { archives, subjects, busy, message ->
        SemesterArchiveUiState(
            archives = archives.map { entity ->
                ArchivedSemesterUiItem(
                    entity = entity,
                    subjects = MarksCalculator.decodeArchivedSubjects(entity.subjectsJson),
                    gpaEntries = MarksCalculator.decodeGpaEntries(entity.gpaEntriesJson)
                )
            },
            currentSubjectCount = subjects.size,
            isArchiving = busy,
            statusMessage = message,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            SemesterArchiveUiState(
                isLoading = false,
                errorMessage = err.message ?: "Could not load archived semesters."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SemesterArchiveUiState(isLoading = true)
    )

    fun archiveAndStartNew(
        archiveName: String,
        semesterNumber: Int,
        keepGpaHistory: Boolean
    ) {
        if (isArchiving.value) return
        isArchiving.value = true
        viewModelScope.launch {
            try {
                repository.archiveCurrentSemesterAndStartNew(
                    archiveName = archiveName,
                    semesterNumber = semesterNumber,
                    keepGpaHistory = keepGpaHistory
                )
                statusMessage.value = "Archived '$archiveName' and started a fresh semester."
            } catch (e: Exception) {
                statusMessage.value = e.message ?: "Could not archive semester."
            } finally {
                isArchiving.value = false
            }
        }
    }

    fun deleteArchive(entity: ArchivedSemesterEntity) {
        viewModelScope.launch {
            repository.deleteArchivedSemester(entity)
            statusMessage.value = "Deleted archive '${entity.name}'."
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }
}
