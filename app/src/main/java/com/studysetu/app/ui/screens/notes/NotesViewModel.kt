package com.studysetu.app.ui.screens.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.repository.StudyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NoteWithSubject(
    val note: SubjectNoteEntity,
    val subjectName: String
)

data class NotesUiState(
    val subjects: List<SubjectEntity> = emptyList(),
    val allNotesCount: Int = 0,
    val notes: List<NoteWithSubject> = emptyList(),
    val selectedSubjectId: Long? = null,
    val searchQuery: String = ""
)

class NotesViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    private val selectedSubjectId = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<NotesUiState> = combine(
        repository.observeSubjects(),
        repository.observeSubjectNotes(),
        selectedSubjectId,
        searchQuery
    ) { subjects, notes, subjectFilter, query ->
        val subjectMap = subjects.associateBy { it.id }
        val activeFilter = if (subjectFilter != null && subjectFilter in subjectMap) {
            subjectFilter
        } else {
            null
        }
        val needle = query.trim()

        val filtered = notes
            .filter { activeFilter == null || it.subjectId == activeFilter }
            .map { note ->
                NoteWithSubject(
                    note = note,
                    subjectName = subjectMap[note.subjectId]?.name ?: "Subject"
                )
            }
            .filter { item ->
                if (needle.isEmpty()) {
                    true
                } else {
                    item.note.title.contains(needle, ignoreCase = true) ||
                        item.note.content.contains(needle, ignoreCase = true) ||
                        item.subjectName.contains(needle, ignoreCase = true)
                }
            }

        NotesUiState(
            subjects = subjects,
            allNotesCount = notes.size,
            notes = filtered,
            selectedSubjectId = activeFilter,
            searchQuery = query
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState()
    )

    fun selectSubjectFilter(subjectId: Long?) {
        selectedSubjectId.value = subjectId
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun addNote(subjectId: Long, title: String, content: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.addSubjectNote(subjectId, cleanTitle, content)
        }
    }

    fun updateNote(note: SubjectNoteEntity, subjectId: Long, title: String, content: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.updateSubjectNote(
                note.copy(
                    subjectId = subjectId,
                    title = cleanTitle,
                    content = content
                )
            )
        }
    }

    fun deleteNote(note: SubjectNoteEntity) {
        viewModelScope.launch {
            repository.deleteSubjectNote(note)
        }
    }
}
