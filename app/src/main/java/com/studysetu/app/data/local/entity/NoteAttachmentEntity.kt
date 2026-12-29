package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "note_attachments",
    foreignKeys = [
        ForeignKey(
            entity = SubjectNoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["noteId"])
    ]
)
data class NoteAttachmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val noteId: Long,
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long = 0L,
    val extractedText: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
