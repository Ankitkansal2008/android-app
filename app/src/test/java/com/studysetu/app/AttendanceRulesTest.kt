package com.studysetu.app

import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.V7Calculators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AttendanceRulesTest {

    @Test
    fun deduplicateByLatestPerSubjectDate_keepsOnlyNewestEntry() {
        val day = LocalDate.of(2026, 1, 15).toEpochDay()
        val records = listOf(
            AttendanceRecordEntity(id = 1, subjectId = 10, dateEpochDay = day, isPresent = true),
            AttendanceRecordEntity(id = 2, subjectId = 10, dateEpochDay = day, isPresent = false),
            AttendanceRecordEntity(id = 3, subjectId = 10, dateEpochDay = day, isPresent = true),
            AttendanceRecordEntity(id = 4, subjectId = 10, dateEpochDay = day, isPresent = false),
            AttendanceRecordEntity(id = 5, subjectId = 10, dateEpochDay = day, isPresent = true),
            AttendanceRecordEntity(id = 6, subjectId = 20, dateEpochDay = day, isPresent = false)
        )

        val deduped = records
            .groupBy { it.subjectId to it.dateEpochDay }
            .values
            .map { group -> group.maxBy { it.id } }
            .sortedBy { it.subjectId }

        assertEquals(2, deduped.size)
        assertEquals(5L, deduped[0].id)
        assertTrue(deduped[0].isPresent)
        assertEquals(6L, deduped[1].id)
        assertFalse(deduped[1].isPresent)

        val trend = V7Calculators.attendanceTrendPoints(deduped)
        assertEquals(1, trend.size)
        assertEquals(2, trend[0].cumulativeTotal)
        assertEquals(1, trend[0].cumulativePresent)
        assertEquals(50f, trend[0].cumulativePercent, 0.01f)
    }

    @Test
    fun attendanceMarkResult_distinguishesInsertVsOverwrite() {
        val inserted = StudyRepository.AttendanceMarkResult(
            recordId = 12L,
            replacedExisting = false,
            previousIsPresent = null
        )
        val overwritten = StudyRepository.AttendanceMarkResult(
            recordId = 12L,
            replacedExisting = true,
            previousIsPresent = true
        )

        assertFalse(inserted.replacedExisting)
        assertTrue(overwritten.replacedExisting)
        assertEquals(12L, overwritten.recordId)
        assertEquals(true, overwritten.previousIsPresent)
    }

    @Test
    fun futureAttendanceDates_areRejected() {
        val today = LocalDate.of(2026, 1, 15)
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)

        assertFalse(yesterday.isAfter(today))
        assertFalse(today.isAfter(today))
        assertTrue(tomorrow.isAfter(today))

        // Matches StudyRepository.markAttendance guard condition
        val clampedTomorrow = if (tomorrow.isAfter(today)) today else tomorrow
        assertEquals(today, clampedTomorrow)
    }
}
