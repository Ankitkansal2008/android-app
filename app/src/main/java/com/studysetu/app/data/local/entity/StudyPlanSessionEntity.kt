package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "study_plan_sessions",
    indices = [Index("dateEpochDay")]
)
data class StudyPlanSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    /** LocalDate.toEpochDay() */
    val dateEpochDay: Long,
    val subjectName: String,
    val topic: String,
    val minutes: Int,
    val isDone: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
