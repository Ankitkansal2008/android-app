package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectNoteDao {
    @Query("SELECT * FROM subject_notes ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<SubjectNoteEntity>>

    @Query("SELECT * FROM subject_notes WHERE subjectId = :subjectId ORDER BY updatedAtMillis DESC, id DESC")
    fun observeBySubject(subjectId: Long): Flow<List<SubjectNoteEntity>>

    @Query("SELECT * FROM subject_notes ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getAll(): List<SubjectNoteEntity>

    @Query("SELECT * FROM subject_notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SubjectNoteEntity?

    @Query("UPDATE subject_notes SET extractedText = :extractedText, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateExtractedText(id: Long, extractedText: String, updatedAtMillis: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: SubjectNoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<SubjectNoteEntity>)

    @Update
    suspend fun update(note: SubjectNoteEntity)

    @Delete
    suspend fun delete(note: SubjectNoteEntity)

    @Query("DELETE FROM subject_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM subject_notes")
    suspend fun clearAll()
}
