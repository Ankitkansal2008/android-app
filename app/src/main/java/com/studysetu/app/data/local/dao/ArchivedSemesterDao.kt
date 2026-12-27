package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.studysetu.app.data.local.entity.ArchivedSemesterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchivedSemesterDao {
    @Query("SELECT * FROM archived_semesters ORDER BY archivedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<ArchivedSemesterEntity>>

    @Query("SELECT * FROM archived_semesters ORDER BY archivedAtMillis DESC, id DESC")
    suspend fun getAll(): List<ArchivedSemesterEntity>

    @Query("SELECT * FROM archived_semesters WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ArchivedSemesterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(archive: ArchivedSemesterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(archives: List<ArchivedSemesterEntity>)

    @Delete
    suspend fun delete(archive: ArchivedSemesterEntity)

    @Query("DELETE FROM archived_semesters WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM archived_semesters")
    suspend fun clearAll()
}
