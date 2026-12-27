package com.studysetu.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.studysetu.app.StudySetuApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class AttendanceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val isPresent = when (intent.action) {
            ACTION_MARK_PRESENT -> true
            ACTION_MARK_ABSENT -> false
            else -> return
        }
        val subjectId = intent.getLongExtra(EXTRA_SUBJECT_ID, -1L)
        if (subjectId <= 0L) return
        val today = LocalDate.now()
        val rawDateEpoch = intent.getLongExtra(EXTRA_DATE_EPOCH_DAY, today.toEpochDay())
        val requestedDate = LocalDate.ofEpochDay(rawDateEpoch)
        val targetDate = if (requestedDate.isAfter(today)) today else requestedDate
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            AttendanceAlertHelper.notificationIdForSubject(subjectId)
        )

        val app = context.applicationContext as StudySetuApp
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Mark attendance without re-firing the same low-attendance alert.
                app.repository.markAttendance(
                    subjectId = subjectId,
                    date = targetDate,
                    isPresent = isPresent,
                    today = today,
                    suppressAlert = true
                )
                val summary = app.database.attendanceDao()
                    .getSubjectSummariesOnce()
                    .firstOrNull { it.subjectId == subjectId }
                if (summary != null) {
                    ReminderNotificationHelper.showAttendanceQuickMarkedConfirmation(
                        context = context.applicationContext,
                        notificationId = notificationId,
                        subjectName = summary.subjectName,
                        isPresent = isPresent,
                        presentCount = summary.presentCount,
                        totalCount = summary.totalCount,
                        targetPercent = summary.targetPercentage
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_PRESENT = "com.studysetu.app.action.QUICK_MARK_PRESENT"
        const val ACTION_MARK_ABSENT = "com.studysetu.app.action.QUICK_MARK_ABSENT"
        const val EXTRA_SUBJECT_ID = "extra_subject_id"
        const val EXTRA_DATE_EPOCH_DAY = "extra_date_epoch_day"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
