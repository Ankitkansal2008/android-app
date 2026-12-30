package com.studysetu.app.util

import java.time.LocalDate

data class AchievementBadge(
    val id: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val xpReward: Int
)

data class StreakFreezeResult(
    val streakDays: Int,
    val freezeConsumedToday: Boolean,
    val freezeUsedEpochDay: Long?
)

data class GamificationSummary(
    val xp: Int,
    val level: Int,
    val xpIntoLevel: Int,
    val xpForNextLevel: Int,
    val streakDays: Int,
    val freezeAvailable: Boolean,
    val freezeActiveForStreak: Boolean,
    val badges: List<AchievementBadge>
) {
    val unlockedCount: Int get() = badges.count { it.unlocked }
    val levelProgress: Float get() = if (xpForNextLevel <= 0) 0f else (xpIntoLevel.toFloat() / xpForNextLevel).coerceIn(0f, 1f)
}

object GamificationCalculator {
    const val XP_PER_LEVEL = 100
    const val XP_PER_SESSION = 10
    const val XP_PER_5_FOCUS_MIN = 1
    const val XP_PER_DONE_TASK = 15
    const val XP_PER_DONE_CHAPTER = 25
    const val XP_PER_QUIZ_ATTEMPT = 20
    const val XP_PER_NOTE = 10
    const val XP_PER_ATTENDANCE_MARK = 2

    /**
     * Computes consecutive study days allowing ONE missed day if a streak freeze
     * is available (or was already applied to that single missed day).
     */
    fun calculateStreakWithFreeze(
        sessionEpochDays: Collection<Long>,
        today: LocalDate = LocalDate.now(),
        freezeAvailable: Boolean,
        freezeUsedEpochDay: Long? = null
    ): StreakFreezeResult {
        if (sessionEpochDays.isEmpty()) {
            return StreakFreezeResult(0, freezeConsumedToday = false, freezeUsedEpochDay = freezeUsedEpochDay)
        }
        val daySet = sessionEpochDays.toSet()
        val todayEpoch = today.toEpochDay()
        val yesterdayEpoch = todayEpoch - 1L
        val twoDaysAgoEpoch = todayEpoch - 2L

        var usedFreezeDay: Long? = freezeUsedEpochDay
        var consumedNow = false
        var allowOneGap = freezeAvailable

        var cursor = when {
            todayEpoch in daySet -> todayEpoch
            yesterdayEpoch in daySet -> yesterdayEpoch
            twoDaysAgoEpoch in daySet && (freezeUsedEpochDay == yesterdayEpoch || allowOneGap) -> {
                if (freezeUsedEpochDay != yesterdayEpoch) {
                    usedFreezeDay = yesterdayEpoch
                    consumedNow = true
                    allowOneGap = false
                }
                yesterdayEpoch
            }
            else -> return StreakFreezeResult(0, false, freezeUsedEpochDay)
        }

        var streak = 0
        while (true) {
            if (cursor in daySet) {
                streak++
                cursor--
            } else if (usedFreezeDay == cursor) {
                // Keep streak bridged across the already-frozen missed day without double-counting it
                cursor--
                if (cursor !in daySet) break
            } else if (allowOneGap && (cursor - 1L) in daySet) {
                allowOneGap = false
                usedFreezeDay = cursor
                consumedNow = true
                cursor--
            } else {
                break
            }
        }
        return StreakFreezeResult(
            streakDays = streak,
            freezeConsumedToday = consumedNow,
            freezeUsedEpochDay = usedFreezeDay
        )
    }

    fun summarize(
        sessionCount: Int,
        totalFocusMinutes: Int,
        completedTasksCount: Int,
        completedChaptersCount: Int,
        quizAttemptsCount: Int,
        notesCount: Int,
        attendanceMarksCount: Int,
        overallAttendancePercent: Float?,
        streakDays: Int,
        freezeAvailable: Boolean,
        freezeActiveForStreak: Boolean
    ): GamificationSummary {
        val baseXp = sessionCount * XP_PER_SESSION +
            (totalFocusMinutes / 5) * XP_PER_5_FOCUS_MIN +
            completedTasksCount * XP_PER_DONE_TASK +
            completedChaptersCount * XP_PER_DONE_CHAPTER +
            quizAttemptsCount * XP_PER_QUIZ_ATTEMPT +
            notesCount * XP_PER_NOTE +
            attendanceMarksCount * XP_PER_ATTENDANCE_MARK

        val badges = listOf(
            AchievementBadge(
                id = "first_step",
                title = "First Step",
                description = "Complete your first Pomodoro session or task",
                unlocked = sessionCount > 0 || completedTasksCount > 0,
                xpReward = 20
            ),
            AchievementBadge(
                id = "streak_3",
                title = "Streak Starter",
                description = "Hold a 3-day study streak",
                unlocked = streakDays >= 3,
                xpReward = 40
            ),
            AchievementBadge(
                id = "streak_7",
                title = "Week Warrior",
                description = "Hold a 7-day study streak",
                unlocked = streakDays >= 7,
                xpReward = 80
            ),
            AchievementBadge(
                id = "focus_10h",
                title = "Focus Master",
                description = "Log 10 hours (600 min) of focus sessions",
                unlocked = totalFocusMinutes >= 600,
                xpReward = 100
            ),
            AchievementBadge(
                id = "task_10",
                title = "Task Crusher",
                description = "Complete 10 assignments or tasks",
                unlocked = completedTasksCount >= 10,
                xpReward = 60
            ),
            AchievementBadge(
                id = "notes_5",
                title = "Note Taker",
                description = "Create or upload 5 subject notes",
                unlocked = notesCount >= 5,
                xpReward = 50
            ),
            AchievementBadge(
                id = "quiz_3",
                title = "Quiz Whiz",
                description = "Attempt 3 AI practice quizzes",
                unlocked = quizAttemptsCount >= 3,
                xpReward = 50
            ),
            AchievementBadge(
                id = "attendance_85",
                title = "Attendance Ace",
                description = "Keep overall attendance at 85% or higher (10+ classes)",
                unlocked = attendanceMarksCount >= 10 && (overallAttendancePercent ?: 0f) >= 85f,
                xpReward = 75
            )
        )

        val bonusXp = badges.filter { it.unlocked }.sumOf { it.xpReward }
        val totalXp = baseXp + bonusXp
        val level = 1 + (totalXp / XP_PER_LEVEL)
        val xpIntoLevel = totalXp % XP_PER_LEVEL

        return GamificationSummary(
            xp = totalXp,
            level = level,
            xpIntoLevel = xpIntoLevel,
            xpForNextLevel = XP_PER_LEVEL,
            streakDays = streakDays,
            freezeAvailable = freezeAvailable,
            freezeActiveForStreak = freezeActiveForStreak,
            badges = badges
        )
    }
}
