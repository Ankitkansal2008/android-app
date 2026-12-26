package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.GpaEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GpaDao {
    @Query("SELECT * FROM gpa_entries ORDER BY semester ASC, id ASC")
    fun observeAll(): Flow<List<GpaEntryEntity>>

    @Query("SELECT * FROM gpa_entries WHERE semester = :semester ORDER BY id ASC")
    fun observeBySemester(semester: Int): Flow<List<GpaEntryEntity>>

    @Query("SELECT COUNT(*) FROM gpa_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: GpaEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<GpaEntryEntity>)

    @Update
    suspend fun update(entry: GpaEntryEntity)

    @Delete
    suspend fun delete(entry: GpaEntryEntity)
}
