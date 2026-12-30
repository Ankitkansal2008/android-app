package com.studysetu.app.notifications

import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import com.studysetu.app.util.StudyToolsCalculators
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class WeeklyReportSummary(
    val totalFocusMinutes: Int,
    val sessionCount: Int,
    val attendancePresent: Int,
    val attendanceTotal: Int,
    val attendancePercent: Float?
) {
    fun formatBody(): String {
        val studyPart = if (totalFocusMinutes > 0) {
            "${StudyToolsCalculators.formatFocusTotal(totalFocusMinutes)} studied ($sessionCount ${if (sessionCount == 1) "session" else "sessions"})"
        } else {
            "No study sessions logged this week"
        }
        val attendancePart = if (attendanceTotal > 0) {
            "${Formatters.formatPercent(attendancePercent)} attendance ($attendancePresent/$attendanceTotal)"
        } else {
            "No attendance logged this week"
        }
        return "$studyPart · $attendancePart"
    }
}

object WeeklyReportHelper {
    const val NOTIFICATION_ID = 990_200
    const val ALARM_REQUEST_CODE = 400_001

    fun buildSummary(
        sessions: List<StudySessionEntity>,
        attendanceRecords: List<AttendanceRecordEntity>,
        today: LocalDate = LocalDate.now()
    ): WeeklyReportSummary {
        val endEpoch = today.toEpochDay()
        val startEpoch = endEpoch - 6L
        val weekSessions = sessions.filter { it.dateEpochDay in startEpoch..endEpoch }
        val weekAttendance = attendanceRecords.filter { it.dateEpochDay in startEpoch..endEpoch }
        val present = weekAttendance.count { it.isPresent }
        val total = weekAttendance.size
        return WeeklyReportSummary(
            totalFocusMinutes = weekSessions.sumOf { it.durationMinutes },
            sessionCount = weekSessions.size,
            attendancePresent = present,
            attendanceTotal = total,
            attendancePercent = StudyCalculators.attendancePercentage(present, total)
        )
    }

    fun nextSundayEveningTriggerMillis(
        now: LocalDateTime = LocalDateTime.now(),
        hour: Int = 19,
        minute: Int = 0
    ): Long {
        var target = now.toLocalDate()
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            .atTime(LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
        if (!target.isAfter(now)) {
            target = target.plusWeeks(1)
        }
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
