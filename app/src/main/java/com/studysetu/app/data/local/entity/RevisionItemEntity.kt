package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "revision_items",
    foreignKeys = [
        ForeignKey(
            entity = SyllabusChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("chapterId"),
        Index("subjectId"),
        Index("dueDateEpochDay")
    ]
)
data class RevisionItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val chapterId: Long,
    val subjectId: Long,
    val chapterTitle: String,
    val subjectName: String,
    /** One of 1, 3, 7, 15 days after chapter completion */
    val intervalDays: Int,
    /** LocalDate.toEpochDay() */
    val dueDateEpochDay: Long,
    val isDone: Boolean = false,
    val completedAtMillis: Long? = null
)
