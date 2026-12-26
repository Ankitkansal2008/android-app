package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyllabusDao {
    @Query("SELECT * FROM syllabus_chapters ORDER BY subjectId ASC, createdAtMillis ASC, id ASC")
    fun observeAll(): Flow<List<SyllabusChapterEntity>>

    @Query("SELECT COUNT(*) FROM syllabus_chapters")
    suspend fun count(): Int

    @Query("SELECT * FROM syllabus_chapters WHERE id = :chapterId LIMIT 1")
    suspend fun getById(chapterId: Long): SyllabusChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(chapter: SyllabusChapterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(chapters: List<SyllabusChapterEntity>)

    @Update
    suspend fun update(chapter: SyllabusChapterEntity)

    @Query("UPDATE syllabus_chapters SET isDone = :isDone WHERE id = :chapterId")
    suspend fun setDone(chapterId: Long, isDone: Boolean)

    @Delete
    suspend fun delete(chapter: SyllabusChapterEntity)
}
