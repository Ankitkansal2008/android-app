package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "study_sessions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("subjectId"), Index("dateEpochDay")]
)
data class StudySessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subjectId: Long?,
    /** Snapshot of the subject name at completion time so history stays readable if deleted. */
    val subjectName: String,
    /** Pomodoro mode label, e.g. "25/5" or "50/10" */
    val modeLabel: String,
    val durationMinutes: Int,
    /** LocalDate.toEpochDay() */
    val dateEpochDay: Long,
    val completedAtMillis: Long = System.currentTimeMillis()
)
