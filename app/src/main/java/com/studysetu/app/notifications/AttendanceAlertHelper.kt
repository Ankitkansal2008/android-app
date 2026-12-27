package com.studysetu.app.notifications

import android.content.Context
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

object AttendanceAlertHelper {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Pure gate deciding whether to notify for a subject today.
     * Fires at most once per calendar day per subject, strictly when attendance < target.
     */
    fun shouldSendAlert(
        summary: SubjectAttendanceSummary,
        alertEnabled: Boolean,
        lastAlertEpochDay: Long?,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (!alertEnabled) return false
        if (summary.totalCount <= 0) return false
        val pct = StudyCalculators.attendancePercentage(summary.presentCount, summary.totalCount)
            ?: return false
        if (pct >= summary.targetPercentage) return false
        return lastAlertEpochDay != today.toEpochDay()
    }

    fun notificationIdForSubject(subjectId: Long): Int =
        400_000 + (subjectId % 99_999L).toInt()

    fun checkAndNotifyAsync(
        context: Context,
        db: StudySetuDatabase,
        preferences: StudyPreferences,
        subjectIdFilter: Long? = null
    ) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                checkAndNotify(
                    context = appContext,
                    db = db,
                    preferences = preferences,
                    subjectIdFilter = subjectIdFilter
                )
            }
        }
    }

    suspend fun checkAndNotify(
        context: Context,
        db: StudySetuDatabase,
        preferences: StudyPreferences,
        today: LocalDate = LocalDate.now(),
        subjectIdFilter: Long? = null
    ): Int {
        val alertEnabled = preferences.reminderSettings.value.attendanceAlertEnabled
        if (!alertEnabled) return 0
        if (!ReminderNotificationHelper.hasNotificationPermission(context)) return 0

        val todayEpoch = today.toEpochDay()
        val summaries = db.attendanceDao().getSubjectSummariesOnce()
        val targets = if (subjectIdFilter != null) {
            summaries.filter { it.subjectId == subjectIdFilter }
        } else {
            summaries
        }

        var sentCount = 0
        targets.forEach { summary ->
            val lastDay = preferences.getLastAttendanceAlertDay(summary.subjectId)
            if (shouldSendAlert(summary, alertEnabled, lastDay, today)) {
                ReminderNotificationHelper.showAttendanceAlert(
                    context = context,
                    subjectId = summary.subjectId,
                    subjectName = summary.subjectName,
                    presentCount = summary.presentCount,
                    totalCount = summary.totalCount,
                    targetPercent = summary.targetPercentage,
                    dateEpochDay = todayEpoch
                )
                preferences.markAttendanceAlertSent(summary.subjectId, todayEpoch)
                sentCount++
            }
        }
        return sentCount
    }
}
