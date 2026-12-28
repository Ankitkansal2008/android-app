package com.studysetu.app.util

import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import java.time.LocalDate
import java.util.Locale

enum class PomodoroMode(
    val label: String,
    val focusMinutes: Int,
    val breakMinutes: Int
) {
    CLASSIC("25/5", 25, 5),
    DEEP("50/10", 50, 10),
    CUSTOM("Custom", 40, 10)
}

data class CustomPomodoroConfig(
    val focusMinutes: Int = DEFAULT_FOCUS_MINUTES,
    val breakMinutes: Int = DEFAULT_BREAK_MINUTES
) {
    val label: String get() = "$focusMinutes/$breakMinutes"

    companion object {
        const val DEFAULT_FOCUS_MINUTES = 40
        const val DEFAULT_BREAK_MINUTES = 10
        const val MIN_FOCUS_MINUTES = 1
        const val MAX_FOCUS_MINUTES = 180
        const val MIN_BREAK_MINUTES = 1
        const val MAX_BREAK_MINUTES = 60

        fun validated(focusMinutes: Int, breakMinutes: Int): CustomPomodoroConfig =
            CustomPomodoroConfig(
                focusMinutes = focusMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES),
                breakMinutes = breakMinutes.coerceIn(MIN_BREAK_MINUTES, MAX_BREAK_MINUTES)
            )
    }
}

enum class PomodoroPhase(val label: String) {
    FOCUS("Focus"),
    BREAK("Break")
}

data class StudyStreakSummary(
    val currentStreakDays: Int,
    val studiedToday: Boolean,
    val todayMinutes: Int,
    val todaySessionsCount: Int
)

data class SubjectSyllabusProgress(
    val subject: SubjectEntity,
    val chapters: List<SyllabusChapterEntity>
) {
    val totalCount: Int get() = chapters.size
    val doneCount: Int get() = chapters.count { it.isDone }
    val percentage: Float? get() = if (totalCount == 0) null else (doneCount * 100f) / totalCount
}

data class OverallSyllabusProgress(
    val doneCount: Int,
    val totalCount: Int
) {
    val percentage: Float? get() = if (totalCount == 0) null else (doneCount * 100f) / totalCount
}

object StudyToolsCalculators {

    /**
     * Counts consecutive calendar days ending at today (if studied today) or
     * yesterday (so an active streak stays alive until today ends).
     */
    fun calculateStreakDays(
        sessionEpochDays: Collection<Long>,
        today: LocalDate = LocalDate.now()
    ): Int {
        if (sessionEpochDays.isEmpty()) return 0
        val daySet = sessionEpochDays.toSet()
        val todayEpoch = today.toEpochDay()
        val yesterdayEpoch = todayEpoch - 1L

        var cursor = when {
            todayEpoch in daySet -> todayEpoch
            yesterdayEpoch in daySet -> yesterdayEpoch
            else -> return 0
        }

        var streak = 0
        while (cursor in daySet) {
            streak++
            cursor--
        }
        return streak
    }

    fun summarizeStreak(
        sessions: List<StudySessionEntity>,
        today: LocalDate = LocalDate.now()
    ): StudyStreakSummary {
        val todayEpoch = today.toEpochDay()
        val todaySessions = sessions.filter { it.dateEpochDay == todayEpoch }
        val streakDays = calculateStreakDays(sessions.map { it.dateEpochDay }, today)
        return StudyStreakSummary(
            currentStreakDays = streakDays,
            studiedToday = todaySessions.isNotEmpty(),
            todayMinutes = todaySessions.sumOf { it.durationMinutes },
            todaySessionsCount = todaySessions.size
        )
    }

    fun summarizeSyllabus(
        subjects: List<SubjectEntity>,
        chapters: List<SyllabusChapterEntity>
    ): Pair<List<SubjectSyllabusProgress>, OverallSyllabusProgress> {
        val grouped = chapters.groupBy { it.subjectId }
        val perSubject = subjects.map { subject ->
            SubjectSyllabusProgress(
                subject = subject,
                chapters = grouped[subject.id].orEmpty()
            )
        }
        val overall = OverallSyllabusProgress(
            doneCount = chapters.count { it.isDone },
            totalCount = chapters.size
        )
        return perSubject to overall
    }

    fun formatTimerMmSs(remainingSeconds: Int): String {
        val safe = remainingSeconds.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return String.format(Locale.ENGLISH, "%02d:%02d", minutes, seconds)
    }

    fun remainingSecondsFromEnd(endElapsedMillis: Long, nowElapsedMillis: Long): Int {
        val diffMs = (endElapsedMillis - nowElapsedMillis).coerceAtLeast(0L)
        return ((diffMs + 999L) / 1000L).toInt()
    }

    fun formatFocusTotal(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hrs = safe / 60
        val mins = safe % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }
}
