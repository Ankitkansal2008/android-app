package com.studysetu.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.studysetu.app.StudySetuApp
import com.studysetu.app.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra(ReminderScheduler.EXTRA_TYPE) ?: return
        val entityId = intent.getLongExtra(ReminderScheduler.EXTRA_ENTITY_ID, -1L)
        if (entityId <= 0L) return
        val notificationId = intent.getIntExtra(
            ReminderScheduler.EXTRA_NOTIFICATION_ID,
            entityId.toInt()
        )

        val app = context.applicationContext as StudySetuApp
        val db = app.database
        val settings = app.preferences.reminderSettings.value
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (type) {
                    ReminderScheduler.TYPE_CLASS -> {
                        if (!settings.classEnabled) return@launch
                        val item = db.timetableDao().getByIdWithSubject(entityId) ?: return@launch
                        val roomPart = if (item.entry.room.isNotBlank()) " in ${item.entry.room}" else ""
                        ReminderNotificationHelper.showNotification(
                            context = context,
                            channelId = ReminderNotificationHelper.CHANNEL_CLASSES,
                            notificationId = notificationId,
                            title = "${item.subjectName} starts soon",
                            body = "${Formatters.formatMinutes(item.entry.startMinutes)}$roomPart · in ${settings.classLeadMinutes} min"
                        )
                        // Schedule next week's recurrence
                        app.reminderScheduler.scheduleSingleClassNextWeek(
                            entityId = item.entry.id,
                            dayOfWeek = item.entry.dayOfWeek,
                            startMinutes = item.entry.startMinutes
                        )
                    }

                    ReminderScheduler.TYPE_EXAM -> {
                        if (!settings.examEnabled) return@launch
                        val item = db.examDao().getByIdWithSubject(entityId) ?: return@launch
                        ReminderNotificationHelper.showNotification(
                            context = context,
                            channelId = ReminderNotificationHelper.CHANNEL_EXAMS,
                            notificationId = notificationId,
                            title = "Exam tomorrow: ${item.subjectName}",
                            body = "${item.exam.type.label} exam on ${Formatters.formatDate(item.exam.dateEpochDay)}. Good luck!"
                        )
                    }

                    ReminderScheduler.TYPE_TASK -> {
                        if (!settings.taskEnabled) return@launch
                        val item = db.taskDao().getByIdWithSubject(entityId) ?: return@launch
                        if (item.task.isDone) return@launch
                        val subjectPart = item.subjectName?.let { " · $it" }.orEmpty()
                        ReminderNotificationHelper.showNotification(
                            context = context,
                            channelId = ReminderNotificationHelper.CHANNEL_TASKS,
                            notificationId = notificationId,
                            title = "Task due today",
                            body = "${item.task.title}$subjectPart"
                        )
                    }

                    ReminderScheduler.TYPE_WEEKLY_REPORT -> {
                        if (!settings.weeklyReportEnabled) return@launch
                        val sessions = db.studySessionDao().observeAll().first()
                        val attendance = db.attendanceDao().observeAll().first()
                        val summary = WeeklyReportHelper.buildSummary(sessions, attendance)
                        ReminderNotificationHelper.showWeeklyReport(context, summary)
                        app.reminderScheduler.rescheduleAll()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
