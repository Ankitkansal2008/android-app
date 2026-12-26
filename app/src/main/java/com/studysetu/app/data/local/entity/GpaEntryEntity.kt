package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "gpa_entries",
    indices = [Index("semester")]
)
data class GpaEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val semester: Int,
    val subjectName: String,
    val credits: Int,
    val gradePoint: Int,
    val gradeLabel: String
)
