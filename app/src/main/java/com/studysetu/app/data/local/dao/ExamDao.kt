package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {
    @Query(
        """
        SELECT e.*, s.name AS subjectName, s.teacher AS teacherName
        FROM exams e
        INNER JOIN subjects s ON e.subjectId = s.id
        ORDER BY e.dateEpochDay ASC, e.type ASC
        """
    )
    fun observeAll(): Flow<List<ExamWithSubject>>

    @Query(
        """
        SELECT e.*, s.name AS subjectName, s.teacher AS teacherName
        FROM exams e
        INNER JOIN subjects s ON e.subjectId = s.id
        WHERE e.dateEpochDay >= :todayEpochDay
        ORDER BY e.dateEpochDay ASC, e.type ASC
        LIMIT 1
        """
    )
    fun observeNextExam(todayEpochDay: Long): Flow<ExamWithSubject?>

    @Query(
        """
        SELECT e.*, s.name AS subjectName, s.teacher AS teacherName
        FROM exams e
        INNER JOIN subjects s ON e.subjectId = s.id
        WHERE e.dateEpochDay >= :todayEpochDay
        ORDER BY e.dateEpochDay ASC, e.type ASC
        """
    )
    suspend fun getUpcomingWithSubject(todayEpochDay: Long): List<ExamWithSubject>

    @Query(
        """
        SELECT e.*, s.name AS subjectName, s.teacher AS teacherName
        FROM exams e
        INNER JOIN subjects s ON e.subjectId = s.id
        WHERE e.id = :id
        LIMIT 1
        """
    )
    suspend fun getByIdWithSubject(id: Long): ExamWithSubject?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exam: ExamEntity): Long

    @Update
    suspend fun update(exam: ExamEntity)

    @Delete
    suspend fun delete(exam: ExamEntity)
}
