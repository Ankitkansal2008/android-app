package com.studysetu.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

object ChatRole {
    const val USER = "user"
    const val MODEL = "model"
}

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val role: String,
    val content: String,
    val subjectTag: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
