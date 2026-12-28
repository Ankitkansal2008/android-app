package com.studysetu.app.util

import com.studysetu.app.data.local.dao.QuizWithQuestions
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import java.time.LocalDate

data class GroupedRevisions(
    val missed: List<RevisionItemEntity>,
    val dueToday: List<RevisionItemEntity>,
    val upcoming: List<RevisionItemEntity>,
    val done: List<RevisionItemEntity>
)

data class SubjectStudyBar(
    val subjectName: String,
    val totalMinutes: Int
)

data class AttendanceTrendPoint(
    val dateEpochDay: Long,
    val cumulativePercent: Float,
    val cumulativePresent: Int,
    val cumulativeTotal: Int
)

data class QuizScoreBar(
    val quizId: Long,
    val label: String,
    val score: Int,
    val total: Int
) {
    val percent: Float get() = if (total <= 0) 0f else (score * 100f) / total
}

object V7Calculators {
    val SPACED_REPETITION_INTERVALS = listOf(1, 3, 7, 15)
    const val MIN_REVISION_INTERVAL_DAYS = 1
    const val MAX_REVISION_INTERVAL_DAYS = 365
    const val MAX_REVISION_INTERVAL_COUNT = 8

    /**
     * Parses a comma/space-separated list of positive day intervals into a sorted,
     * deduplicated list (1..8 entries, each 1..365 days). Returns null if invalid.
     */
    fun parseRevisionIntervals(raw: String): List<Int>? {
        val tokens = raw.split(',', ' ', ';', '/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val values = mutableListOf<Int>()
        for (tok in tokens) {
            val num = tok.toIntOrNull() ?: return null
            if (num !in MIN_REVISION_INTERVAL_DAYS..MAX_REVISION_INTERVAL_DAYS) return null
            values.add(num)
        }
        val sorted = values.distinct().sorted()
        return if (sorted.size in 1..MAX_REVISION_INTERVAL_COUNT) sorted else null
    }

    fun formatRevisionIntervals(intervals: List<Int>): String =
        intervals.ifEmpty { SPACED_REPETITION_INTERVALS }
            .joinToString(" / ") + " days"

    fun buildRevisionItemsForChapter(
        chapterId: Long,
        subjectId: Long,
        chapterTitle: String,
        subjectName: String,
        completedDate: LocalDate,
        existingIntervals: Set<Int>,
        intervals: List<Int> = SPACED_REPETITION_INTERVALS
    ): List<RevisionItemEntity> {
        val schedule = intervals
            .filter { it in MIN_REVISION_INTERVAL_DAYS..MAX_REVISION_INTERVAL_DAYS }
            .distinct()
            .sorted()
            .ifEmpty { SPACED_REPETITION_INTERVALS }
        return schedule
            .filter { it !in existingIntervals }
            .map { interval ->
                RevisionItemEntity(
                    chapterId = chapterId,
                    subjectId = subjectId,
                    chapterTitle = chapterTitle,
                    subjectName = subjectName,
                    intervalDays = interval,
                    dueDateEpochDay = completedDate.plusDays(interval.toLong()).toEpochDay(),
                    isDone = false,
                    completedAtMillis = null
                )
            }
    }

    fun groupRevisions(
        items: List<RevisionItemEntity>,
        today: LocalDate = LocalDate.now()
    ): GroupedRevisions {
        val todayEpoch = today.toEpochDay()
        val missed = mutableListOf<RevisionItemEntity>()
        val dueToday = mutableListOf<RevisionItemEntity>()
        val upcoming = mutableListOf<RevisionItemEntity>()
        val done = mutableListOf<RevisionItemEntity>()

        items.forEach { item ->
            when {
                item.isDone -> done.add(item)
                item.dueDateEpochDay < todayEpoch -> missed.add(item)
                item.dueDateEpochDay == todayEpoch -> dueToday.add(item)
                else -> upcoming.add(item)
            }
        }

        return GroupedRevisions(
            missed = missed.sortedWith(compareBy({ it.dueDateEpochDay }, { it.intervalDays })),
            dueToday = dueToday.sortedWith(compareBy({ it.intervalDays }, { it.subjectName })),
            upcoming = upcoming.sortedWith(compareBy({ it.dueDateEpochDay }, { it.intervalDays })),
            done = done.sortedByDescending { it.completedAtMillis ?: 0L }
        )
    }

    fun studyMinutesBySubject(sessions: List<StudySessionEntity>): List<SubjectStudyBar> {
        if (sessions.isEmpty()) return emptyList()
        return sessions
            .groupBy { it.subjectName.trim().ifEmpty { "General" } }
            .map { (name, list) ->
                SubjectStudyBar(
                    subjectName = name,
                    totalMinutes = list.sumOf { it.durationMinutes }
                )
            }
            .sortedByDescending { it.totalMinutes }
    }

    /**
     * Computes chronological cumulative attendance % points grouped by day.
     */
    fun attendanceTrendPoints(
        records: List<AttendanceRecordEntity>,
        maxPoints: Int = 14
    ): List<AttendanceTrendPoint> {
        if (records.isEmpty()) return emptyList()
        val byDay = records.groupBy { it.dateEpochDay }.toSortedMap()

        var cumPresent = 0
        var cumTotal = 0
        val points = mutableListOf<AttendanceTrendPoint>()

        byDay.forEach { (epochDay, dayRecords) ->
            cumPresent += dayRecords.count { it.isPresent }
            cumTotal += dayRecords.size
            val pct = (cumPresent * 100f) / cumTotal.toFloat()
            points.add(
                AttendanceTrendPoint(
                    dateEpochDay = epochDay,
                    cumulativePercent = pct,
                    cumulativePresent = cumPresent,
                    cumulativeTotal = cumTotal
                )
            )
        }

        return if (points.size <= maxPoints) points else points.takeLast(maxPoints)
    }

    fun quizScoreBars(
        quizzes: List<QuizWithQuestions>,
        maxBars: Int = 8
    ): List<QuizScoreBar> {
        return quizzes
            .mapNotNull { item ->
                val score = item.quiz.lastScore ?: return@mapNotNull null
                val total = item.questions.size.coerceAtLeast(item.quiz.totalQuestions)
                if (total <= 0) return@mapNotNull null
                QuizScoreBar(
                    quizId = item.quiz.id,
                    label = item.quiz.title,
                    score = score.coerceIn(0, total),
                    total = total
                )
            }
            .take(maxBars)
            .reversed()
    }

    fun averageQuizPercent(bars: List<QuizScoreBar>): Float? {
        if (bars.isEmpty()) return null
        return bars.map { it.percent }.average().toFloat()
    }

    /**
     * Builds the multi-turn window sent to Gemini: caps message count and ensures
     * the conversation strictly starts and ends with a user turn.
     */
    fun trimChatContext(
        history: List<ChatMessageEntity>,
        maxMessages: Int = 12
    ): List<ChatMessageEntity> {
        if (history.isEmpty()) return emptyList()
        var window = history.takeLast(maxMessages)
        while (window.isNotEmpty() && window.first().role != ChatRole.USER) {
            window = window.drop(1)
        }
        while (window.isNotEmpty() && window.last().role != ChatRole.USER) {
            window = window.dropLast(1)
        }
        return window
    }
}
