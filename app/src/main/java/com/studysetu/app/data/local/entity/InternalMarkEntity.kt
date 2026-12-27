package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "internal_marks",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["subjectId"], unique = true)
    ]
)
data class InternalMarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subjectId: Long,
    val test1: Double? = null,
    val test1Max: Double = 20.0,
    val test2: Double? = null,
    val test2Max: Double = 20.0,
    val assignment: Double? = null,
    val assignmentMax: Double = 10.0,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
