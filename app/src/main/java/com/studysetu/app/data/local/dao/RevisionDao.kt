package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.studysetu.app.data.local.entity.RevisionItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RevisionDao {
    @Query("SELECT * FROM revision_items ORDER BY dueDateEpochDay ASC, intervalDays ASC, id ASC")
    fun observeAll(): Flow<List<RevisionItemEntity>>

    @Query("SELECT intervalDays FROM revision_items WHERE chapterId = :chapterId")
    suspend fun getExistingIntervalsForChapter(chapterId: Long): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<RevisionItemEntity>)

    @Query(
        "UPDATE revision_items SET isDone = :isDone, completedAtMillis = :completedAt WHERE id = :id"
    )
    suspend fun setDone(id: Long, isDone: Boolean, completedAt: Long?)

    @Query("UPDATE revision_items SET dueDateEpochDay = :newEpochDay WHERE id = :id")
    suspend fun reschedule(id: Long, newEpochDay: Long)

    @Delete
    suspend fun delete(item: RevisionItemEntity)
}
