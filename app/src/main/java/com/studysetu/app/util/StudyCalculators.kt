package com.studysetu.app.util

import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.model.TaskWithSubject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

enum class AttendanceStatus {
    NO_CLASSES,
    HEALTHY,
    WARNING,
    CRITICAL
}

data class GroupedTasks(
    val overdue: List<TaskWithSubject>,
    val today: List<TaskWithSubject>,
    val upcoming: List<TaskWithSubject>,
    val completed: List<TaskWithSubject>
)

data class GradeOption(
    val label: String,
    val points: Int,
    val description: String
)

data class SemesterGpaSummary(
    val semester: Int,
    val entries: List<GpaEntryEntity>,
    val totalCredits: Int,
    val sgpa: Float?
)

data class GpaOverallSummary(
    val semesters: List<SemesterGpaSummary>,
    val totalCredits: Int,
    val totalCourses: Int,
    val cgpa: Float?
)

object IndianGradeScale {
    val options: List<GradeOption> = listOf(
        GradeOption("O", 10, "Outstanding"),
        GradeOption("A+", 9, "Excellent"),
        GradeOption("A", 8, "Very Good"),
        GradeOption("B+", 7, "Good"),
        GradeOption("B", 6, "Above Average"),
        GradeOption("C", 5, "Average"),
        GradeOption("P", 4, "Pass"),
        GradeOption("F", 0, "Fail")
    )

    fun byLabel(label: String): GradeOption =
        options.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: options.first()
}

object StudyCalculators {
    const val TARGET_PERCENTAGE = 75

    fun attendancePercentage(present: Int, total: Int): Float? {
        if (total <= 0) return null
        return (present.coerceIn(0, total) * 100f) / total
    }

    fun attendanceStatus(
        percentage: Float?,
        targetPercent: Int = TARGET_PERCENTAGE
    ): AttendanceStatus {
        val target = targetPercent.coerceIn(1, 100).toFloat()
        return when {
            percentage == null -> AttendanceStatus.NO_CLASSES
            percentage >= target -> AttendanceStatus.HEALTHY
            percentage >= (target - 10f).coerceAtLeast(0f) -> AttendanceStatus.WARNING
            else -> AttendanceStatus.CRITICAL
        }
    }

    /**
     * Exact consecutive classes needed to reach >= targetPercent%:
     * (P + x) / (T + x) >= target / 100
     * => (100 - target) * x >= target * T - 100 * P
     * Returns null when target is 100% and at least one class was already missed.
     */
    fun classesNeededForTarget(
        present: Int,
        total: Int,
        targetPercent: Int = TARGET_PERCENTAGE
    ): Int? {
        if (total <= 0) return 0
        val target = targetPercent.coerceIn(1, 100)
        val safePresent = present.coerceIn(0, total)
        if (target == 100) {
            return if (safePresent == total) 0 else null
        }
        val numerator = target * total - 100 * safePresent
        if (numerator <= 0) return 0
        val denominator = 100 - target
        return (numerator + denominator - 1) / denominator
    }

    /**
     * Exact consecutive classes that can be skipped while staying >= targetPercent%:
     * P / (T + x) >= target / 100
     * => x <= floor((100 * P - target * T) / target)
     */
    fun classesCanMissForTarget(
        present: Int,
        total: Int,
        targetPercent: Int = TARGET_PERCENTAGE
    ): Int {
        if (total <= 0) return 0
        val target = targetPercent.coerceIn(1, 100)
        val safePresent = present.coerceIn(0, total)
        val numerator = 100 * safePresent - target * total
        return if (numerator < 0) 0 else numerator / target
    }

    // Backwards-compatible helpers for the default 75% rule
    fun classesNeededFor75(present: Int, total: Int): Int =
        classesNeededForTarget(present, total, TARGET_PERCENTAGE) ?: 0

    fun classesCanMissAbove75(present: Int, total: Int): Int =
        classesCanMissForTarget(present, total, TARGET_PERCENTAGE)

    fun attendanceAdvice(
        present: Int,
        total: Int,
        targetPercent: Int = TARGET_PERCENTAGE
    ): String {
        val target = targetPercent.coerceIn(1, 100)
        if (total <= 0) return "No classes recorded yet (target $target%)"
        val needed = classesNeededForTarget(present, total, target)
            ?: return "Cannot reach 100% — at least 1 class missed"
        return if (needed > 0) {
            "Attend next $needed ${if (needed == 1) "class" else "classes"} to reach $target%"
        } else {
            val canSkip = classesCanMissForTarget(present, total, target)
            if (canSkip == 0) {
                "At $target% target — don't skip next class"
            } else {
                "Can skip $canSkip ${if (canSkip == 1) "class" else "classes"} (≥ $target%)"
            }
        }
    }

    fun calculateGpa(entries: List<GpaEntryEntity>): Float? {
        val totalCredits = entries.sumOf { it.credits.coerceAtLeast(0) }
        if (totalCredits <= 0) return null
        val weightedSum = entries.sumOf { it.credits.coerceAtLeast(0) * it.gradePoint }
        return weightedSum.toFloat() / totalCredits.toFloat()
    }

    fun summarizeGpa(entries: List<GpaEntryEntity>): GpaOverallSummary {
        val semesters = entries
            .groupBy { it.semester }
            .toSortedMap()
            .map { (sem, list) ->
                SemesterGpaSummary(
                    semester = sem,
                    entries = list,
                    totalCredits = list.sumOf { it.credits.coerceAtLeast(0) },
                    sgpa = calculateGpa(list)
                )
            }
        return GpaOverallSummary(
            semesters = semesters,
            totalCredits = entries.sumOf { it.credits.coerceAtLeast(0) },
            totalCourses = entries.size,
            cgpa = calculateGpa(entries)
        )
    }

    /**
     * Compute the next epoch millis when a weekly class reminder should fire.
     */
    fun nextClassReminderTriggerMillis(
        dayOfWeek: Int,
        startMinutes: Int,
        leadMinutes: Int,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val targetDay = DayOfWeek.of(dayOfWeek.coerceIn(1, 7))
        val clampedStart = startMinutes.coerceIn(0, 23 * 60 + 59)
        val classStartTime = LocalTime.of(clampedStart / 60, clampedStart % 60)

        var daysAhead = (targetDay.value - now.dayOfWeek.value + 7) % 7
        var candidateClassDateTime = LocalDateTime.of(now.toLocalDate().plusDays(daysAhead.toLong()), classStartTime)
        var triggerDateTime = candidateClassDateTime.minusMinutes(leadMinutes.coerceAtLeast(0).toLong())

        if (!triggerDateTime.isAfter(now)) {
            daysAhead += 7
            candidateClassDateTime = LocalDateTime.of(now.toLocalDate().plusDays(daysAhead.toLong()), classStartTime)
            triggerDateTime = candidateClassDateTime.minusMinutes(leadMinutes.coerceAtLeast(0).toLong())
        }

        return triggerDateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Compute epoch millis for 1 day before an exam at the configured hour:minute.
     * Returns null if that reminder time has already passed.
     */
    fun examReminderTriggerMillis(
        examDateEpochDay: Long,
        reminderHour: Int,
        reminderMinute: Int,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val reminderDate = LocalDate.ofEpochDay(examDateEpochDay).minusDays(1)
        val triggerDateTime = LocalDateTime.of(
            reminderDate,
            LocalTime.of(reminderHour.coerceIn(0, 23), reminderMinute.coerceIn(0, 59))
        )
        return if (triggerDateTime.isAfter(now)) {
            triggerDateTime.atZone(zoneId).toInstant().toEpochMilli()
        } else {
            null
        }
    }

    /**
     * Compute epoch millis for a task's due date at the configured hour:minute.
     * Returns null if that reminder time has already passed.
     */
    fun taskReminderTriggerMillis(
        dueDateEpochDay: Long,
        reminderHour: Int,
        reminderMinute: Int,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val dueDate = LocalDate.ofEpochDay(dueDateEpochDay)
        val triggerDateTime = LocalDateTime.of(
            dueDate,
            LocalTime.of(reminderHour.coerceIn(0, 23), reminderMinute.coerceIn(0, 59))
        )
        return if (triggerDateTime.isAfter(now)) {
            triggerDateTime.atZone(zoneId).toInstant().toEpochMilli()
        } else {
            null
        }
    }

    fun daysUntil(targetEpochDay: Long, today: LocalDate = LocalDate.now()): Long {
        return ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(targetEpochDay))
    }

    fun groupTasks(
        tasks: List<TaskWithSubject>,
        today: LocalDate = LocalDate.now()
    ): GroupedTasks {
        val todayEpoch = today.toEpochDay()
        val overdue = mutableListOf<TaskWithSubject>()
        val dueToday = mutableListOf<TaskWithSubject>()
        val upcoming = mutableListOf<TaskWithSubject>()
        val completed = mutableListOf<TaskWithSubject>()

        tasks.forEach { item ->
            when {
                item.task.isDone -> completed.add(item)
                item.task.dueDateEpochDay < todayEpoch -> overdue.add(item)
                item.task.dueDateEpochDay == todayEpoch -> dueToday.add(item)
                else -> upcoming.add(item)
            }
        }

        return GroupedTasks(
            overdue = overdue.sortedBy { it.task.dueDateEpochDay },
            today = dueToday.sortedByDescending { it.task.createdAtMillis },
            upcoming = upcoming.sortedBy { it.task.dueDateEpochDay },
            completed = completed.sortedByDescending { it.task.dueDateEpochDay }
        )
    }
}

object Formatters {
    private val fullDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayHeaderFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
    private val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)

    fun formatPercent(value: Float?): String {
        if (value == null) return "—"
        return if (value % 1f == 0f) {
            "${value.toInt()}%"
        } else {
            String.format(Locale.ENGLISH, "%.1f%%", value)
        }
    }

    fun formatGpa(value: Float?): String {
        if (value == null) return "—"
        return String.format(Locale.ENGLISH, "%.2f", value)
    }

    fun formatDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(fullDateFormatter)

    fun formatShortDate(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(shortDateFormatter)

    fun formatShortDate(date: LocalDate): String =
        date.format(shortDateFormatter)

    fun formatTodayHeader(date: LocalDate = LocalDate.now()): String =
        date.format(dayHeaderFormatter)

    fun formatRelativeDate(epochDay: Long, today: LocalDate = LocalDate.now()): String {
        val diff = ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(epochDay))
        return when (diff) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            in 2L..30L -> "In $diff days"
            in -30L..-2L -> "${abs(diff)} days ago"
            else -> formatShortDate(epochDay)
        }
    }

    fun formatCountdown(days: Long): String = when {
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        days > 1L -> "$days days"
        days == -1L -> "1 day ago"
        else -> "${abs(days)} days ago"
    }

    fun formatCountdownUnit(days: Long): Pair<String, String> = when {
        days == 0L -> "Today" to "Exam day"
        days == 1L -> "1" to "day left"
        days > 1L -> "$days" to "days left"
        else -> "Done" to formatCountdown(days)
    }

    fun formatMinutes(minutesFromMidnight: Int): String {
        val clamped = minutesFromMidnight.coerceIn(0, 23 * 60 + 59)
        return LocalTime.of(clamped / 60, clamped % 60).format(timeFormatter)
    }

    fun formatHourCompact(hour: Int): String {
        val h = hour.coerceIn(0, 23)
        return when {
            h == 0 -> "12 AM"
            h < 12 -> "$h AM"
            h == 12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }

    fun formatTimeRange(startMinutes: Int, endMinutes: Int): String =
        "${formatMinutes(startMinutes)} – ${formatMinutes(endMinutes)}"

    fun dayShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        DayOfWeek.MONDAY.value -> "Mon"
        DayOfWeek.TUESDAY.value -> "Tue"
        DayOfWeek.WEDNESDAY.value -> "Wed"
        DayOfWeek.THURSDAY.value -> "Thu"
        DayOfWeek.FRIDAY.value -> "Fri"
        DayOfWeek.SATURDAY.value -> "Sat"
        else -> "Sun"
    }

    fun dayFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        DayOfWeek.MONDAY.value -> "Monday"
        DayOfWeek.TUESDAY.value -> "Tuesday"
        DayOfWeek.WEDNESDAY.value -> "Wednesday"
        DayOfWeek.THURSDAY.value -> "Thursday"
        DayOfWeek.FRIDAY.value -> "Friday"
        DayOfWeek.SATURDAY.value -> "Saturday"
        else -> "Sunday"
    }

    fun defaultTimetableDay(today: LocalDate = LocalDate.now()): Int {
        val value = today.dayOfWeek.value
        return if (value in 1..6) value else DayOfWeek.MONDAY.value
    }

    fun formatDurationMinutes(startMinutes: Int, endMinutes: Int): String {
        val diff = (endMinutes - startMinutes).coerceAtLeast(0)
        val hrs = diff / 60
        val mins = diff % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }
}
