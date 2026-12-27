package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "archived_semesters")
data class ArchivedSemesterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val semesterNumber: Int,
    val archivedAtMillis: Long = System.currentTimeMillis(),
    val sgpa: Float? = null,
    val cgpa: Float? = null,
    val overallAttendancePercent: Float? = null,
    val overallMarksPercent: Float? = null,
    /** JSON array snapshot of subjects with attendance and internal marks */
    val subjectsJson: String = "[]",
    /** JSON array snapshot of GPA entries at archive time */
    val gpaEntriesJson: String = "[]"
)
