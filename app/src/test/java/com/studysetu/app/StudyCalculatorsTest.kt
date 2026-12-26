package com.studysetu.app

import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.util.AttendanceStatus
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class StudyCalculatorsTest {

    @Test
    fun attendancePercentage_handlesZeroAndNormalValues() {
        assertNull(StudyCalculators.attendancePercentage(0, 0))
        assertEquals(75f, StudyCalculators.attendancePercentage(3, 4)!!, 0.01f)
        assertEquals(66.67f, StudyCalculators.attendancePercentage(6, 9)!!, 0.01f)
    }

    @Test
    fun attendanceStatus_matchesDefaultAndCustomThresholds() {
        assertEquals(AttendanceStatus.NO_CLASSES, StudyCalculators.attendanceStatus(null))
        assertEquals(AttendanceStatus.HEALTHY, StudyCalculators.attendanceStatus(75f))
        assertEquals(AttendanceStatus.WARNING, StudyCalculators.attendanceStatus(74.9f))
        assertEquals(AttendanceStatus.WARNING, StudyCalculators.attendanceStatus(65f))
        assertEquals(AttendanceStatus.CRITICAL, StudyCalculators.attendanceStatus(64.9f))

        // Custom 85% target
        assertEquals(AttendanceStatus.HEALTHY, StudyCalculators.attendanceStatus(85f, targetPercent = 85))
        assertEquals(AttendanceStatus.WARNING, StudyCalculators.attendanceStatus(78f, targetPercent = 85))
        assertEquals(AttendanceStatus.CRITICAL, StudyCalculators.attendanceStatus(74f, targetPercent = 85))
    }

    @Test
    fun classesNeededFor75_isExact() {
        assertEquals(0, StudyCalculators.classesNeededFor75(0, 0))
        assertEquals(0, StudyCalculators.classesNeededFor75(3, 4))
        assertEquals(3, StudyCalculators.classesNeededFor75(6, 9))
        assertEquals(10, StudyCalculators.classesNeededFor75(5, 10))
    }

    @Test
    fun classesNeededForCustomTarget_isExactAndHandles100Percent() {
        // Target 80%: 6 / 10 (60%). Need (6+x)/(10+x) >= 0.8 => 0.2x >= 2 => x = 10
        assertEquals(10, StudyCalculators.classesNeededForTarget(6, 10, targetPercent = 80))
        // Target 80%: 7 / 10 (70%). Need (7+x)/(10+x) >= 0.8 => 0.2x >= 1 => x = 5
        assertEquals(5, StudyCalculators.classesNeededForTarget(7, 10, targetPercent = 80))
        // Target 65%: 6 / 10 (60%). Need (6+x)/(10+x) >= 0.65 => 0.35x >= 0.5 => ceil(1.428) = 2
        assertEquals(2, StudyCalculators.classesNeededForTarget(6, 10, targetPercent = 65))
        // Target 100%: impossible if any class missed
        assertNull(StudyCalculators.classesNeededForTarget(9, 10, targetPercent = 100))
        assertEquals(0, StudyCalculators.classesNeededForTarget(10, 10, targetPercent = 100))
    }

    @Test
    fun classesCanMissAboveTarget_isExact() {
        assertEquals(0, StudyCalculators.classesCanMissAbove75(3, 4))
        assertEquals(0, StudyCalculators.classesCanMissAbove75(6, 9))
        assertEquals(1, StudyCalculators.classesCanMissAbove75(10, 12))
        assertEquals(2, StudyCalculators.classesCanMissAbove75(9, 10))

        // Target 80%: 10 / 10 => can miss 2 (10/12 = 83.3%, 10/13 = 76.9%)
        assertEquals(2, StudyCalculators.classesCanMissForTarget(10, 10, targetPercent = 80))
        // Target 60%: 9 / 10 => can miss 5 (9/15 = 60%)
        assertEquals(5, StudyCalculators.classesCanMissForTarget(9, 10, targetPercent = 60))
        // Target 100%: can never skip
        assertEquals(0, StudyCalculators.classesCanMissForTarget(10, 10, targetPercent = 100))
    }

    @Test
    fun attendanceAdvice_handlesAllStates() {
        assertTrue(StudyCalculators.attendanceAdvice(0, 0, 80).contains("80%"))
        assertTrue(StudyCalculators.attendanceAdvice(9, 10, 100).contains("Cannot reach 100%"))
        assertTrue(StudyCalculators.attendanceAdvice(10, 12, 75).contains("Can skip 1 class"))
        assertTrue(StudyCalculators.attendanceAdvice(6, 9, 75).contains("Attend next 3 classes"))
    }

    @Test
    fun gpaCalculator_computesWeightedSgpaAndCgpa() {
        val entries = listOf(
            // Sem 1: (4*10 + 3*8) / 7 = 64 / 7 = 9.1428...
            GpaEntryEntity(id = 1, semester = 1, subjectName = "C", credits = 4, gradePoint = 10, gradeLabel = "O"),
            GpaEntryEntity(id = 2, semester = 1, subjectName = "Physics", credits = 3, gradePoint = 8, gradeLabel = "A"),
            // Sem 2: (4*9 + 2*0) / 6 = 36 / 6 = 6.00 (includes F grade)
            GpaEntryEntity(id = 3, semester = 2, subjectName = "DSA", credits = 4, gradePoint = 9, gradeLabel = "A+"),
            GpaEntryEntity(id = 4, semester = 2, subjectName = "Lab", credits = 2, gradePoint = 0, gradeLabel = "F")
        )

        val summary = StudyCalculators.summarizeGpa(entries)
        assertEquals(2, summary.semesters.size)
        assertEquals(13, summary.totalCredits)
        assertEquals(9.14f, summary.semesters[0].sgpa!!, 0.01f)
        assertEquals(6.00f, summary.semesters[1].sgpa!!, 0.01f)
        // Overall CGPA: (64 + 36) / 13 = 100 / 13 = 7.6923...
        assertEquals(7.69f, summary.cgpa!!, 0.01f)
        assertEquals("7.69", Formatters.formatGpa(summary.cgpa))
        assertEquals("—", Formatters.formatGpa(null))
    }

    @Test
    fun reminderTriggers_scheduleFutureAndRollOverPast() {
        val zone = ZoneOffset.UTC
        // Monday 2026-01-19 08:30 UTC
        val now = LocalDateTime.of(2026, 1, 19, 8, 30)

        // Same day Monday 09:00 with 15-min lead => fires today at 08:45
        val soonMillis = StudyCalculators.nextClassReminderTriggerMillis(
            dayOfWeek = DayOfWeek.MONDAY.value,
            startMinutes = 9 * 60,
            leadMinutes = 15,
            now = now,
            zoneId = zone
        )
        assertEquals(
            LocalDateTime.of(2026, 1, 19, 8, 45),
            Instant.ofEpochMilli(soonMillis).atZone(zone).toLocalDateTime()
        )

        // Same day Monday 08:40 with 15-min lead => 08:25 passed => next Monday 2026-01-26 08:25
        val nextWeekMillis = StudyCalculators.nextClassReminderTriggerMillis(
            dayOfWeek = DayOfWeek.MONDAY.value,
            startMinutes = 8 * 60 + 40,
            leadMinutes = 15,
            now = now,
            zoneId = zone
        )
        assertEquals(
            LocalDateTime.of(2026, 1, 26, 8, 25),
            Instant.ofEpochMilli(nextWeekMillis).atZone(zone).toLocalDateTime()
        )

        // Exam on 2026-01-21 => reminder 1 day prior at 09:00 = 2026-01-20 09:00
        val examTrigger = StudyCalculators.examReminderTriggerMillis(
            examDateEpochDay = LocalDate.of(2026, 1, 21).toEpochDay(),
            reminderHour = 9,
            reminderMinute = 0,
            now = now,
            zoneId = zone
        )
        assertNotNull(examTrigger)
        assertEquals(
            LocalDateTime.of(2026, 1, 20, 9, 0),
            Instant.ofEpochMilli(examTrigger!!).atZone(zone).toLocalDateTime()
        )

        // Exam today => 1-day-prior already passed => null
        assertNull(
            StudyCalculators.examReminderTriggerMillis(
                examDateEpochDay = LocalDate.of(2026, 1, 19).toEpochDay(),
                reminderHour = 9,
                reminderMinute = 0,
                now = now,
                zoneId = zone
            )
        )

        // Task due today at 08:00 when it's already 08:30 => null
        assertNull(
            StudyCalculators.taskReminderTriggerMillis(
                dueDateEpochDay = LocalDate.of(2026, 1, 19).toEpochDay(),
                reminderHour = 8,
                reminderMinute = 0,
                now = now,
                zoneId = zone
            )
        )

        // Task due tomorrow at 08:00 => valid
        val taskTrigger = StudyCalculators.taskReminderTriggerMillis(
            dueDateEpochDay = LocalDate.of(2026, 1, 20).toEpochDay(),
            reminderHour = 8,
            reminderMinute = 0,
            now = now,
            zoneId = zone
        )
        assertNotNull(taskTrigger)
        assertEquals(
            LocalDateTime.of(2026, 1, 20, 8, 0),
            Instant.ofEpochMilli(taskTrigger!!).atZone(zone).toLocalDateTime()
        )
    }

    @Test
    fun groupTasks_bucketsCorrectly() {
        val today = LocalDate.of(2026, 1, 17)
        val tasks = listOf(
            TaskWithSubject(
                task = TaskEntity(id = 1, title = "Overdue", subjectId = 1, dueDateEpochDay = today.minusDays(2).toEpochDay(), isDone = false),
                subjectName = "DSA"
            ),
            TaskWithSubject(
                task = TaskEntity(id = 2, title = "Today", subjectId = null, dueDateEpochDay = today.toEpochDay(), isDone = false),
                subjectName = null
            ),
            TaskWithSubject(
                task = TaskEntity(id = 3, title = "Upcoming", subjectId = 2, dueDateEpochDay = today.plusDays(4).toEpochDay(), isDone = false),
                subjectName = "DBMS"
            ),
            TaskWithSubject(
                task = TaskEntity(id = 4, title = "Completed", subjectId = 1, dueDateEpochDay = today.minusDays(3).toEpochDay(), isDone = true),
                subjectName = "DSA"
            )
        )

        val grouped = StudyCalculators.groupTasks(tasks, today)
        assertEquals(listOf(1L), grouped.overdue.map { it.task.id })
        assertEquals(listOf(2L), grouped.today.map { it.task.id })
        assertEquals(listOf(3L), grouped.upcoming.map { it.task.id })
        assertEquals(listOf(4L), grouped.completed.map { it.task.id })
    }

    @Test
    fun formatters_countdownAndDefaultDay() {
        val sunday = LocalDate.of(2026, 1, 18)
        val wednesday = LocalDate.of(2026, 1, 21)
        assertEquals(1, Formatters.defaultTimetableDay(sunday))
        assertEquals(3, Formatters.defaultTimetableDay(wednesday))
        assertEquals("Today", Formatters.formatCountdown(0))
        assertEquals("Tomorrow", Formatters.formatCountdown(1))
        assertEquals("5 days", Formatters.formatCountdown(5))
        assertEquals("8 AM", Formatters.formatHourCompact(8))
        assertEquals("12 PM", Formatters.formatHourCompact(12))
        assertEquals("2 PM", Formatters.formatHourCompact(14))
    }
}
