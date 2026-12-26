package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyPlanDao {
    @Query("SELECT * FROM study_plan_sessions ORDER BY dateEpochDay ASC, id ASC")
    fun observeAll(): Flow<List<StudyPlanSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<StudyPlanSessionEntity>)

    @Query("UPDATE study_plan_sessions SET isDone = :isDone WHERE id = :sessionId")
    suspend fun setDone(sessionId: Long, isDone: Boolean)

    @Delete
    suspend fun delete(session: StudyPlanSessionEntity)

    @Query("DELETE FROM study_plan_sessions")
    suspend fun clearAll()
}
