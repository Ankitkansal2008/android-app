package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.TimetableWithSubject
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableDao {
    @Query(
        """
        SELECT t.*, s.name AS subjectName, s.teacher AS teacherName
        FROM timetable_entries t
        INNER JOIN subjects s ON t.subjectId = s.id
        WHERE t.dayOfWeek = :dayOfWeek
        ORDER BY t.startMinutes ASC, t.endMinutes ASC
        """
    )
    fun observeByDay(dayOfWeek: Int): Flow<List<TimetableWithSubject>>

    @Query(
        """
        SELECT t.*, s.name AS subjectName, s.teacher AS teacherName
        FROM timetable_entries t
        INNER JOIN subjects s ON t.subjectId = s.id
        WHERE t.dayOfWeek = :dayOfWeek
        ORDER BY t.startMinutes ASC, t.endMinutes ASC
        """
    )
    suspend fun getByDayWithSubject(dayOfWeek: Int): List<TimetableWithSubject>

    @Query(
        """
        SELECT t.*, s.name AS subjectName, s.teacher AS teacherName
        FROM timetable_entries t
        INNER JOIN subjects s ON t.subjectId = s.id
        ORDER BY t.dayOfWeek ASC, t.startMinutes ASC
        """
    )
    fun observeAll(): Flow<List<TimetableWithSubject>>

    @Query(
        """
        SELECT t.*, s.name AS subjectName, s.teacher AS teacherName
        FROM timetable_entries t
        INNER JOIN subjects s ON t.subjectId = s.id
        ORDER BY t.dayOfWeek ASC, t.startMinutes ASC
        """
    )
    suspend fun getAllWithSubject(): List<TimetableWithSubject>

    @Query(
        """
        SELECT t.*, s.name AS subjectName, s.teacher AS teacherName
        FROM timetable_entries t
        INNER JOIN subjects s ON t.subjectId = s.id
        WHERE t.id = :id
        LIMIT 1
        """
    )
    suspend fun getByIdWithSubject(id: Long): TimetableWithSubject?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TimetableEntryEntity): Long

    @Update
    suspend fun update(entry: TimetableEntryEntity)

    @Delete
    suspend fun delete(entry: TimetableEntryEntity)
}
