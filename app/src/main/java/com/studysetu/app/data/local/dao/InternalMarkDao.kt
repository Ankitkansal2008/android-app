package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.InternalMarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InternalMarkDao {
    @Query("SELECT * FROM internal_marks ORDER BY subjectId ASC")
    fun observeAll(): Flow<List<InternalMarkEntity>>

    @Query("SELECT * FROM internal_marks ORDER BY subjectId ASC")
    suspend fun getAll(): List<InternalMarkEntity>

    @Query("SELECT * FROM internal_marks WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getBySubjectId(subjectId: Long): InternalMarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(mark: InternalMarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(marks: List<InternalMarkEntity>)

    @Update
    suspend fun update(mark: InternalMarkEntity)

    @Delete
    suspend fun delete(mark: InternalMarkEntity)

    @Query("DELETE FROM internal_marks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM internal_marks")
    suspend fun clearAll()
}
