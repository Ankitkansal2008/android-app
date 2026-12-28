package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteAttachmentDao {
    @Query("SELECT * FROM note_attachments ORDER BY createdAtMillis ASC, id ASC")
    fun observeAll(): Flow<List<NoteAttachmentEntity>>

    @Query("SELECT * FROM note_attachments WHERE noteId = :noteId ORDER BY createdAtMillis ASC, id ASC")
    fun observeByNote(noteId: Long): Flow<List<NoteAttachmentEntity>>

    @Query("SELECT * FROM note_attachments WHERE noteId = :noteId ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getByNote(noteId: Long): List<NoteAttachmentEntity>

    @Query("SELECT * FROM note_attachments ORDER BY createdAtMillis ASC, id ASC")
    suspend fun getAll(): List<NoteAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attachment: NoteAttachmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attachments: List<NoteAttachmentEntity>)

    @Delete
    suspend fun delete(attachment: NoteAttachmentEntity)

    @Query("DELETE FROM note_attachments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM note_attachments")
    suspend fun clearAll()
}
