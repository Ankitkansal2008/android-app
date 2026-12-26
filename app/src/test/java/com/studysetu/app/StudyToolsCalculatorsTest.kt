package com.studysetu.app

import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.util.PomodoroMode
import com.studysetu.app.util.StudyToolsCalculators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyToolsCalculatorsTest {

    @Test
    fun calculateStreakDays_handlesEmptyTodayYesterdayAndGaps() {
        val today = LocalDate.of(2026, 1, 15)
        val t = today.toEpochDay()

        assertEquals(0, StudyToolsCalculators.calculateStreakDays(emptyList(), today))
        assertEquals(1, StudyToolsCalculators.calculateStreakDays(listOf(t), today))
        // Multiple sessions on the same day count as 1 day
        assertEquals(3, StudyToolsCalculators.calculateStreakDays(listOf(t, t, t - 1, t - 2), today))
        // Yesterday studied but today not yet => streak stays alive!
        assertEquals(2, StudyToolsCalculators.calculateStreakDays(listOf(t - 1, t - 2), today))
        // Gap breaks streak
        assertEquals(1, StudyToolsCalculators.calculateStreakDays(listOf(t, t - 2, t - 3), today))
        // Last studied 2 days ago => streak broken (0)
        assertEquals(0, StudyToolsCalculators.calculateStreakDays(listOf(t - 2, t - 3), today))
    }

    @Test
    fun summarizeStreak_computesTodayTotalsAndFlags() {
        val today = LocalDate.of(2026, 1, 15)
        val t = today.toEpochDay()
        val sessions = listOf(
            StudySessionEntity(id = 1, subjectId = 1, subjectName = "DSA", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = t),
            StudySessionEntity(id = 2, subjectId = 2, subjectName = "DBMS", modeLabel = "50/10", durationMinutes = 50, dateEpochDay = t),
            StudySessionEntity(id = 3, subjectId = 1, subjectName = "DSA", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = t - 1)
        )

        val summary = StudyToolsCalculators.summarizeStreak(sessions, today)
        assertEquals(2, summary.currentStreakDays)
        assertTrue(summary.studiedToday)
        assertEquals(75, summary.todayMinutes)
        assertEquals(2, summary.todaySessionsCount)

        val withoutToday = StudyToolsCalculators.summarizeStreak(sessions.filter { it.dateEpochDay != t }, today)
        assertEquals(1, withoutToday.currentStreakDays)
        assertFalse(withoutToday.studiedToday)
        assertEquals(0, withoutToday.todayMinutes)
    }

    @Test
    fun summarizeSyllabus_computesSubjectAndOverallPercentages() {
        val dsa = SubjectEntity(id = 1, name = "DSA", teacher = "Dr. A", credits = 4)
        val os = SubjectEntity(id = 2, name = "OS", teacher = "Dr. B", credits = 3)
        val chapters = listOf(
            SyllabusChapterEntity(id = 1, subjectId = 1, title = "Arrays", isDone = true),
            SyllabusChapterEntity(id = 2, subjectId = 1, title = "Trees", isDone = true),
            SyllabusChapterEntity(id = 3, subjectId = 1, title = "Graphs", isDone = false),
            SyllabusChapterEntity(id = 4, subjectId = 1, title = "DP", isDone = false)
        )

        val (perSubject, overall) = StudyToolsCalculators.summarizeSyllabus(listOf(dsa, os), chapters)
        assertEquals(2, perSubject.size)
        assertEquals(50f, perSubject[0].percentage!!, 0.01f)
        assertEquals(2, perSubject[0].doneCount)
        assertEquals(4, perSubject[0].totalCount)
        assertNull(perSubject[1].percentage)
        assertEquals(2, overall.doneCount)
        assertEquals(4, overall.totalCount)
        assertEquals(50f, overall.percentage!!, 0.01f)
    }

    @Test
    fun pomodoroHelpers_modesAndFormatting() {
        assertEquals("25/5", PomodoroMode.CLASSIC.label)
        assertEquals(25, PomodoroMode.CLASSIC.focusMinutes)
        assertEquals(5, PomodoroMode.CLASSIC.breakMinutes)
        assertEquals("50/10", PomodoroMode.DEEP.label)
        assertEquals(50, PomodoroMode.DEEP.focusMinutes)
        assertEquals(10, PomodoroMode.DEEP.breakMinutes)

        assertEquals("25:00", StudyToolsCalculators.formatTimerMmSs(25 * 60))
        assertEquals("00:05", StudyToolsCalculators.formatTimerMmSs(5))
        assertEquals("00:00", StudyToolsCalculators.formatTimerMmSs(-3))
        assertEquals(1, StudyToolsCalculators.remainingSecondsFromEnd(1_500L, 1_000L))
        assertEquals(0, StudyToolsCalculators.remainingSecondsFromEnd(1_000L, 2_000L))
        assertEquals("1h 15m", StudyToolsCalculators.formatFocusTotal(75))
        assertEquals("50m", StudyToolsCalculators.formatFocusTotal(50))
        assertEquals("2h", StudyToolsCalculators.formatFocusTotal(120))
    }
}
