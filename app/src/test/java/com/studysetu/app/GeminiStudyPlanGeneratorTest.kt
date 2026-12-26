package com.studysetu.app

import com.studysetu.app.studyplan.GeminiStudyPlanGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class GeminiStudyPlanGeneratorTest {

    @Test
    fun parseStudyPlanJson_parsesStrictArrayAndSortsByDate() {
        val raw = """
            [
              {"date":"2026-01-17","subject":"Operating Systems","topic":"CPU Scheduling","minutes":90},
              {"date":"2026-01-15","subject":"DSA","topic":"Binary Trees","minutes":60},
              {"date":"2026-01-15","subject":"DBMS","topic":"Normalization","minutes":75}
            ]
        """.trimIndent()

        val sessions = GeminiStudyPlanGenerator.parseStudyPlanJson(raw, LocalDate.of(2026, 1, 15))
        assertEquals(3, sessions.size)

        assertEquals(LocalDate.of(2026, 1, 15).toEpochDay(), sessions[0].dateEpochDay)
        assertEquals("DSA", sessions[0].subjectName)
        assertEquals("Binary Trees", sessions[0].topic)
        assertEquals(60, sessions[0].minutes)
        assertFalse(sessions[0].isDone)

        assertEquals(LocalDate.of(2026, 1, 15).toEpochDay(), sessions[1].dateEpochDay)
        assertEquals("DBMS", sessions[1].subjectName)
        assertEquals(75, sessions[1].minutes)

        assertEquals(LocalDate.of(2026, 1, 17).toEpochDay(), sessions[2].dateEpochDay)
        assertEquals("Operating Systems", sessions[2].subjectName)
        assertEquals(90, sessions[2].minutes)
    }

    @Test
    fun parseStudyPlanJson_stripsCodeFencesAndClampsMinutes() {
        val raw = """
            ```json
            [
              {"date":"Day 2","subject":"Networks","topic":"OSI Model","minutes":999},
              {"date":"2026-01-15T09:00:00Z","subject":"Maths","topic":"Graphs","minutes":2},
              {"date":"bad-date","subject":"Skip","topic":"Invalid","minutes":60},
              {"date":"2026-01-15","subject":"","topic":"Missing subject","minutes":45}
            ]
            ```
        """.trimIndent()

        val start = LocalDate.of(2026, 1, 15)
        val sessions = GeminiStudyPlanGenerator.parseStudyPlanJson(raw, start)
        assertEquals(2, sessions.size)

        // Clamped min 10 on 2026-01-15
        assertEquals(start.toEpochDay(), sessions[0].dateEpochDay)
        assertEquals("Maths", sessions[0].subjectName)
        assertEquals(10, sessions[0].minutes)

        // "Day 2" resolves to start + 1, clamped max 480
        assertEquals(start.plusDays(1).toEpochDay(), sessions[1].dateEpochDay)
        assertEquals("Networks", sessions[1].subjectName)
        assertEquals(480, sessions[1].minutes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseStudyPlanJson_throwsWhenNoArrayFound() {
        GeminiStudyPlanGenerator.parseStudyPlanJson("Here is your plan in plain text.")
    }

    @Test
    fun parsePlanDateAndFormatters_handleEdgeCases() {
        val start = LocalDate.of(2026, 1, 15)
        assertEquals(start, GeminiStudyPlanGenerator.parsePlanDate("2026-01-15", start, 0))
        assertEquals(start.plusDays(2), GeminiStudyPlanGenerator.parsePlanDate("Day 3", start, 0))
        assertNull(GeminiStudyPlanGenerator.parsePlanDate("tomorrow", start, 0))

        assertEquals("45m", GeminiStudyPlanGenerator.formatMinutesCompact(45))
        assertEquals("2h", GeminiStudyPlanGenerator.formatMinutesCompact(120))
        assertEquals("1h 30m", GeminiStudyPlanGenerator.formatMinutesCompact(90))
        assertEquals("3 hr/day", GeminiStudyPlanGenerator.formatHoursSliderLabel(3.0f))
        assertEquals("2.5 hr/day", GeminiStudyPlanGenerator.formatHoursSliderLabel(2.5f))
    }
}
