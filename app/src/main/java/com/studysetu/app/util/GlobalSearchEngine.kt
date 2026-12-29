package com.studysetu.app.util

import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject

enum class GlobalSearchFilter(val label: String) {
    ALL("All"),
    SUBJECTS("Subjects"),
    TASKS("Tasks"),
    NOTES("Notes"),
    EXAMS("Exams")
}

data class SearchNoteHit(
    val note: SubjectNoteEntity,
    val subjectName: String,
    val attachments: List<NoteAttachmentEntity>,
    val snippet: String
)

data class GlobalSearchResults(
    val subjects: List<SubjectEntity> = emptyList(),
    val tasks: List<TaskWithSubject> = emptyList(),
    val notes: List<SearchNoteHit> = emptyList(),
    val exams: List<ExamWithSubject> = emptyList()
) {
    val totalCount: Int
        get() = subjects.size + tasks.size + notes.size + exams.size

    val isEmpty: Boolean
        get() = totalCount == 0
}

/**
 * Case-insensitive cross-entity search over subjects, tasks, notes
 * (including extracted file text and attachment filenames), and exams.
 */
object GlobalSearchEngine {

    fun search(
        query: String,
        subjects: List<SubjectEntity>,
        tasks: List<TaskWithSubject>,
        notes: List<SubjectNoteEntity>,
        attachments: List<NoteAttachmentEntity>,
        exams: List<ExamWithSubject>
    ): GlobalSearchResults {
        val needle = query.trim()
        if (needle.isEmpty()) return GlobalSearchResults()

        val subjectMap = subjects.associateBy { it.id }
        val attachmentsByNote = attachments.groupBy { it.noteId }

        val matchedSubjects = subjects.filter { s ->
            s.name.contains(needle, ignoreCase = true) ||
                s.teacher.contains(needle, ignoreCase = true)
        }

        val matchedTasks = tasks.filter { t ->
            t.task.title.contains(needle, ignoreCase = true) ||
                t.subjectName.orEmpty().contains(needle, ignoreCase = true)
        }

        val matchedNotes = notes.mapNotNull { note ->
            val subjectName = subjectMap[note.subjectId]?.name ?: "Subject"
            val noteAttachments = attachmentsByNote[note.id].orEmpty()
            val titleMatch = note.title.contains(needle, ignoreCase = true)
            val contentMatch = note.content.contains(needle, ignoreCase = true)
            val extractedMatch = note.extractedText.contains(needle, ignoreCase = true)
            val subjectMatch = subjectName.contains(needle, ignoreCase = true)
            val attachmentMatch = noteAttachments.firstOrNull {
                it.displayName.contains(needle, ignoreCase = true) ||
                    it.extractedText.contains(needle, ignoreCase = true)
            }
            if (titleMatch || contentMatch || extractedMatch || subjectMatch || attachmentMatch != null) {
                val snippetSource = when {
                    contentMatch -> note.content
                    extractedMatch -> note.extractedText
                    attachmentMatch != null && attachmentMatch.extractedText.contains(needle, ignoreCase = true) ->
                        attachmentMatch.extractedText
                    attachmentMatch != null -> "File: ${attachmentMatch.displayName}"
                    else -> note.content.ifBlank { note.extractedText }
                }
                SearchNoteHit(
                    note = note,
                    subjectName = subjectName,
                    attachments = noteAttachments,
                    snippet = buildSnippet(snippetSource, needle)
                )
            } else {
                null
            }
        }

        val matchedExams = exams.filter { e ->
            e.subjectName.contains(needle, ignoreCase = true) ||
                e.teacherName.contains(needle, ignoreCase = true) ||
                e.exam.type.label.contains(needle, ignoreCase = true) ||
                Formatters.formatDate(e.exam.dateEpochDay).contains(needle, ignoreCase = true)
        }

        return GlobalSearchResults(
            subjects = matchedSubjects,
            tasks = matchedTasks,
            notes = matchedNotes,
            exams = matchedExams
        )
    }

    internal fun buildSnippet(text: String, needle: String, maxLen: Int = 110): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return ""
        val matchIdx = normalized.indexOf(needle, ignoreCase = true)
        if (matchIdx < 0 || normalized.length <= maxLen) {
            return normalized.take(maxLen)
        }
        val start = (matchIdx - 28).coerceAtLeast(0)
        val end = (start + maxLen).coerceAtMost(normalized.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < normalized.length) "…" else ""
        return "$prefix${normalized.substring(start, end).trim()}$suffix"
    }
}
