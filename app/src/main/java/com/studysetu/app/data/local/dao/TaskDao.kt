package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.model.TaskWithSubject
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query(
        """
        SELECT t.*, s.name AS subjectName
        FROM tasks t
        LEFT JOIN subjects s ON t.subjectId = s.id
        ORDER BY t.isDone ASC, t.dueDateEpochDay ASC, t.createdAtMillis DESC
        """
    )
    fun observeAll(): Flow<List<TaskWithSubject>>

    @Query(
        """
        SELECT t.*, s.name AS subjectName
        FROM tasks t
        LEFT JOIN subjects s ON t.subjectId = s.id
        WHERE t.isDone = 0 AND t.dueDateEpochDay >= :todayEpochDay
        ORDER BY t.dueDateEpochDay ASC
        """
    )
    suspend fun getPendingWithSubject(todayEpochDay: Long): List<TaskWithSubject>

    @Query(
        """
        SELECT t.*, s.name AS subjectName
        FROM tasks t
        LEFT JOIN subjects s ON t.subjectId = s.id
        WHERE t.id = :id
        LIMIT 1
        """
    )
    suspend fun getByIdWithSubject(id: Long): TaskWithSubject?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("UPDATE tasks SET isDone = :isDone WHERE id = :taskId")
    suspend fun setDone(taskId: Long, isDone: Boolean)
}
