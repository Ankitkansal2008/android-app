package com.studysetu.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.GlobalSearchEngine
import com.studysetu.app.util.GlobalSearchFilter
import com.studysetu.app.util.GlobalSearchResults
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class GlobalSearchUiState(
    val query: String = "",
    val filter: GlobalSearchFilter = GlobalSearchFilter.ALL,
    val today: LocalDate = LocalDate.now(),
    val subjectTotal: Int = 0,
    val taskTotal: Int = 0,
    val noteTotal: Int = 0,
    val examTotal: Int = 0,
    val results: GlobalSearchResults = GlobalSearchResults(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val hasQuery: Boolean get() = query.trim().isNotEmpty()
    val filteredCount: Int
        get() = when (filter) {
            GlobalSearchFilter.ALL -> results.totalCount
            GlobalSearchFilter.SUBJECTS -> results.subjects.size
            GlobalSearchFilter.TASKS -> results.tasks.size
            GlobalSearchFilter.NOTES -> results.notes.size
            GlobalSearchFilter.EXAMS -> results.exams.size
        }
}

class GlobalSearchViewModel(repository: StudyRepository) : ViewModel() {
    private val today = LocalDate.now()
    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(GlobalSearchFilter.ALL)

    private val dataFlow = combine(
        repository.observeSubjects(),
        repository.observeTasks(),
        repository.observeSubjectNotes(),
        repository.observeAllNoteAttachments(),
        repository.observeExams()
    ) { subjects, tasks, notes, attachments, exams ->
        SearchCorpus(subjects, tasks, notes, attachments, exams)
    }

    private data class SearchCorpus(
        val subjects: List<com.studysetu.app.data.local.entity.SubjectEntity>,
        val tasks: List<com.studysetu.app.data.local.model.TaskWithSubject>,
        val notes: List<com.studysetu.app.data.local.entity.SubjectNoteEntity>,
        val attachments: List<com.studysetu.app.data.local.entity.NoteAttachmentEntity>,
        val exams: List<com.studysetu.app.data.local.model.ExamWithSubject>
    )

    val uiState: StateFlow<GlobalSearchUiState> = combine(
        dataFlow,
        queryFlow,
        filterFlow
    ) { corpus, query, filter ->
        val results = GlobalSearchEngine.search(
            query = query,
            subjects = corpus.subjects,
            tasks = corpus.tasks,
            notes = corpus.notes,
            attachments = corpus.attachments,
            exams = corpus.exams
        )
        GlobalSearchUiState(
            query = query,
            filter = filter,
            today = today,
            subjectTotal = corpus.subjects.size,
            taskTotal = corpus.tasks.size,
            noteTotal = corpus.notes.size,
            examTotal = corpus.exams.size,
            results = results,
            isLoading = false,
            errorMessage = null
        )
    }.catch { err ->
        emit(
            GlobalSearchUiState(
                today = today,
                isLoading = false,
                errorMessage = err.message ?: "Could not load search index."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GlobalSearchUiState(today = today, isLoading = true)
    )

    fun updateQuery(query: String) {
        queryFlow.value = query
    }

    fun selectFilter(filter: GlobalSearchFilter) {
        filterFlow.value = filter
    }

    fun clearQuery() {
        queryFlow.value = ""
        filterFlow.value = GlobalSearchFilter.ALL
    }
}
