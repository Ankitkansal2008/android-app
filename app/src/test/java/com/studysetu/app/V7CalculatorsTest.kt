package com.studysetu.app

import com.studysetu.app.data.local.dao.QuizWithQuestions
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.util.V7Calculators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V7CalculatorsTest {

    @Test
    fun buildRevisionItemsForChapter_schedulesStandardIntervalsAndSkipsExisting() {
        val completed = LocalDate.of(2026, 12, 10)
        val created = V7Calculators.buildRevisionItemsForChapter(
            chapterId = 42L,
            subjectId = 7L,
            chapterTitle = "Deadlocks",
            subjectName = "OS",
            completedDate = completed,
            existingIntervals = setOf(1, 7)
        )

        assertEquals(listOf(3, 15), created.map { it.intervalDays })
        assertEquals(completed.plusDays(3).toEpochDay(), created[0].dueDateEpochDay)
        assertEquals(completed.plusDays(15).toEpochDay(), created[1].dueDateEpochDay)
        assertTrue(created.all { !it.isDone && it.completedAtMillis == null })
    }

    @Test
    fun groupRevisions_bucketsMissedDueTodayUpcomingAndDone() {
        val today = LocalDate.of(2026, 1, 15)
        val items = listOf(
            RevisionItemEntity(
                id = 1, chapterId = 1, subjectId = 1, chapterTitle = "A", subjectName = "OS",
                intervalDays = 3, dueDateEpochDay = today.minusDays(2).toEpochDay(), isDone = false, completedAtMillis = null
            ),
            RevisionItemEntity(
                id = 2, chapterId = 1, subjectId = 1, chapterTitle = "B", subjectName = "OS",
                intervalDays = 1, dueDateEpochDay = today.minusDays(1).toEpochDay(), isDone = false, completedAtMillis = null
            ),
            RevisionItemEntity(
                id = 3, chapterId = 1, subjectId = 1, chapterTitle = "C", subjectName = "DSA",
                intervalDays = 7, dueDateEpochDay = today.toEpochDay(), isDone = false, completedAtMillis = null
            ),
            RevisionItemEntity(
                id = 4, chapterId = 1, subjectId = 1, chapterTitle = "D", subjectName = "DBMS",
                intervalDays = 1, dueDateEpochDay = today.toEpochDay(), isDone = false, completedAtMillis = null
            ),
            RevisionItemEntity(
                id = 5, chapterId = 1, subjectId = 1, chapterTitle = "E", subjectName = "CN",
                intervalDays = 15, dueDateEpochDay = today.plusDays(5).toEpochDay(), isDone = false, completedAtMillis = null
            ),
            RevisionItemEntity(
                id = 6, chapterId = 1, subjectId = 1, chapterTitle = "F", subjectName = "OS",
                intervalDays = 1, dueDateEpochDay = today.minusDays(4).toEpochDay(), isDone = true, completedAtMillis = 100L
            ),
            RevisionItemEntity(
                id = 7, chapterId = 1, subjectId = 1, chapterTitle = "G", subjectName = "OS",
                intervalDays = 3, dueDateEpochDay = today.minusDays(1).toEpochDay(), isDone = true, completedAtMillis = 500L
            )
        )

        val grouped = V7Calculators.groupRevisions(items, today)

        assertEquals(listOf(1L, 2L), grouped.missed.map { it.id })
        assertEquals(listOf(4L, 3L), grouped.dueToday.map { it.id })
        assertEquals(listOf(5L), grouped.upcoming.map { it.id })
        assertEquals(listOf(7L, 6L), grouped.done.map { it.id })
    }

    @Test
    fun studyMinutesBySubject_aggregatesAndSortsDescending() {
        val sessions = listOf(
            StudySessionEntity(subjectId = 1, subjectName = "OS", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = 100),
            StudySessionEntity(subjectId = 2, subjectName = "DSA", modeLabel = "50/10", durationMinutes = 50, dateEpochDay = 100),
            StudySessionEntity(subjectId = 1, subjectName = "OS", modeLabel = "50/10", durationMinutes = 50, dateEpochDay = 101),
            StudySessionEntity(subjectId = null, subjectName = "   ", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = 101)
        )

        val bars = V7Calculators.studyMinutesBySubject(sessions)
        assertEquals(listOf("OS", "DSA", "General"), bars.map { it.subjectName })
        assertEquals(listOf(75, 50, 25), bars.map { it.totalMinutes })
    }

    @Test
    fun attendanceTrendPoints_computesCumulativePercentByDay() {
        val day1 = LocalDate.of(2026, 12, 1).toEpochDay()
        val day2 = LocalDate.of(2026, 12, 2).toEpochDay()
        val day3 = LocalDate.of(2026, 12, 3).toEpochDay()

        val records = listOf(
            AttendanceRecordEntity(subjectId = 1, dateEpochDay = day2, isPresent = false),
            AttendanceRecordEntity(subjectId = 1, dateEpochDay = day1, isPresent = true),
            AttendanceRecordEntity(subjectId = 2, dateEpochDay = day1, isPresent = true),
            AttendanceRecordEntity(subjectId = 1, dateEpochDay = day3, isPresent = true)
        )

        val points = V7Calculators.attendanceTrendPoints(records)
        assertEquals(3, points.size)
        assertEquals(100f, points[0].cumulativePercent, 0.01f)
        assertEquals(200f / 3f, points[1].cumulativePercent, 0.01f)
        assertEquals(75f, points[2].cumulativePercent, 0.01f)
    }

    @Test
    fun quizScoreBars_ignoresUnattemptedAndOrdersChronologically() {
        val dummyQuestion = QuizQuestionEntity(
            quizId = 1,
            question = "Q",
            optionA = "A",
            optionB = "B",
            optionC = "C",
            optionD = "D",
            correctIndex = 0,
            explanation = "Exp"
        )
        val quizzes = listOf(
            // Newest first (as emitted by DAO)
            QuizWithQuestions(
                quiz = QuizEntity(id = 3, title = "Latest", subjectName = "OS", chapterName = "Ch 1", totalQuestions = 5, lastScore = 5),
                questions = List(5) { dummyQuestion }
            ),
            QuizWithQuestions(
                quiz = QuizEntity(id = 2, title = "Unattempted", subjectName = "CN", chapterName = "Ch 2", totalQuestions = 5, lastScore = null),
                questions = List(5) { dummyQuestion }
            ),
            QuizWithQuestions(
                quiz = QuizEntity(id = 1, title = "Older", subjectName = "DSA", chapterName = "Ch 3", totalQuestions = 5, lastScore = 3),
                questions = List(5) { dummyQuestion }
            )
        )

        val bars = V7Calculators.quizScoreBars(quizzes)
        assertEquals(listOf(1L, 3L), bars.map { it.quizId })
        assertEquals(60f, bars[0].percent, 0.01f)
        assertEquals(100f, bars[1].percent, 0.01f)
        assertEquals(80f, V7Calculators.averageQuizPercent(bars) ?: 0f, 0.01f)
        assertNull(V7Calculators.averageQuizPercent(emptyList()))
    }

    @Test
    fun trimChatContext_capsLengthAndStartsEndsWithUser() {
        val history = listOf(
            ChatMessageEntity(id = 1, role = ChatRole.MODEL, content = "orphan reply"),
            ChatMessageEntity(id = 2, role = ChatRole.USER, content = "q1"),
            ChatMessageEntity(id = 3, role = ChatRole.MODEL, content = "a1"),
            ChatMessageEntity(id = 4, role = ChatRole.USER, content = "q2"),
            ChatMessageEntity(id = 5, role = ChatRole.MODEL, content = "a2"),
            ChatMessageEntity(id = 6, role = ChatRole.USER, content = "q3"),
            ChatMessageEntity(id = 7, role = ChatRole.MODEL, content = "trailing model")
        )

        val trimmed = V7Calculators.trimChatContext(history, maxMessages = 5)
        assertEquals(ChatRole.USER, trimmed.first().role)
        assertEquals(ChatRole.USER, trimmed.last().role)
        assertEquals(listOf(4L, 5L, 6L), trimmed.map { it.id })
    }
}
