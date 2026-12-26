package com.studysetu.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val teacher: String,
    val credits: Int,
    @ColumnInfo(defaultValue = "75")
    val targetPercentage: Int = 75
)
