package com.studysetu.app.importer

data class ImportedClassDraft(
    val draftId: Long,
    val dayOfWeek: Int,
    val subjectName: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val room: String,
    val teacher: String = "",
    val teacherCode: String = "",
    val selected: Boolean = true
) {
    val isValid: Boolean
        get() = subjectName.isNotBlank() &&
            dayOfWeek in 1..6 &&
            startMinutes in 0 until 24 * 60 &&
            endMinutes in (startMinutes + 1) until 24 * 60
}

data class ImportSaveSummary(
    val savedClassesCount: Int,
    val createdSubjectsCount: Int
)
