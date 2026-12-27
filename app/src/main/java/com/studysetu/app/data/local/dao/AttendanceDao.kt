package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query(
        """
        SELECT
            s.id AS subjectId,
            s.name AS subjectName,
            s.teacher AS teacher,
            s.credits AS credits,
            s.targetPercentage AS targetPercentage,
            COALESCE(SUM(CASE WHEN a.isPresent = 1 THEN 1 ELSE 0 END), 0) AS presentCount,
            COUNT(a.id) AS totalCount
        FROM subjects s
        LEFT JOIN attendance_records a ON s.id = a.subjectId
        GROUP BY s.id
        ORDER BY s.name COLLATE NOCASE ASC
        """
    )
    fun observeSubjectSummaries(): Flow<List<SubjectAttendanceSummary>>

    @Query(
        """
        SELECT
            s.id AS subjectId,
            s.name AS subjectName,
            s.teacher AS teacher,
            s.credits AS credits,
            s.targetPercentage AS targetPercentage,
            COALESCE(SUM(CASE WHEN a.isPresent = 1 THEN 1 ELSE 0 END), 0) AS presentCount,
            COUNT(a.id) AS totalCount
        FROM subjects s
        LEFT JOIN attendance_records a ON s.id = a.subjectId
        GROUP BY s.id
        ORDER BY s.name COLLATE NOCASE ASC
        """
    )
    suspend fun getSubjectSummariesOnce(): List<SubjectAttendanceSummary>

    @Query(
        """
        SELECT * FROM attendance_records
        WHERE subjectId = :subjectId
        ORDER BY dateEpochDay DESC, id DESC
        """
    )
    fun observeBySubject(subjectId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records ORDER BY dateEpochDay DESC, id DESC")
    fun observeAll(): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE dateEpochDay = :dateEpochDay")
    fun observeByDate(dateEpochDay: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AttendanceRecordEntity?

    @Query(
        """
        SELECT * FROM attendance_records
        WHERE subjectId = :subjectId AND dateEpochDay = :dateEpochDay
        LIMIT 1
        """
    )
    suspend fun getBySubjectAndDate(subjectId: Long, dateEpochDay: Long): AttendanceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AttendanceRecordEntity): Long

    @Update
    suspend fun update(record: AttendanceRecordEntity)

    @Delete
    suspend fun delete(record: AttendanceRecordEntity)

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}
