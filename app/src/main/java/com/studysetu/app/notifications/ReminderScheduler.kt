package com.studysetu.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

class ReminderScheduler(
    private val context: Context,
    private val db: StudySetuDatabase,
    private val preferences: StudyPreferences
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun rescheduleAllAsync() {
        scope.launch {
            try {
                rescheduleAll()
            } catch (e: IllegalStateException) {
                if (db.isOpen) throw e
            }
        }
    }

    suspend fun rescheduleAll() {
        ReminderNotificationHelper.createChannels(appContext)
        cancelTrackedAlarms()

        val settings = preferences.reminderSettings.value
        val now = LocalDateTime.now()
        val todayEpoch = LocalDate.now().toEpochDay()
        val newAlarmCodes = mutableSetOf<Int>()

        if (settings.classEnabled) {
            val entries = db.timetableDao().getAllWithSubject()
            entries.forEach { item ->
                val triggerAt = StudyCalculators.nextClassReminderTriggerMillis(
                    dayOfWeek = item.entry.dayOfWeek,
                    startMinutes = item.entry.startMinutes,
                    leadMinutes = settings.classLeadMinutes,
                    now = now
                )
                val code = requestCodeFor(TYPE_CLASS, item.entry.id)
                scheduleAlarm(
                    requestCode = code,
                    triggerAtMillis = triggerAt,
                    type = TYPE_CLASS,
                    entityId = item.entry.id
                )
                newAlarmCodes.add(code)
            }
        }

        if (settings.examEnabled) {
            val upcomingExams = db.examDao().getUpcomingWithSubject(todayEpoch)
            upcomingExams.forEach { item ->
                val triggerAt = StudyCalculators.examReminderTriggerMillis(
                    examDateEpochDay = item.exam.dateEpochDay,
                    reminderHour = settings.examReminderHour,
                    reminderMinute = settings.examReminderMinute,
                    now = now
                )
                if (triggerAt != null) {
                    val code = requestCodeFor(TYPE_EXAM, item.exam.id)
                    scheduleAlarm(
                        requestCode = code,
                        triggerAtMillis = triggerAt,
                        type = TYPE_EXAM,
                        entityId = item.exam.id
                    )
                    newAlarmCodes.add(code)
                }
            }
        }

        if (settings.taskEnabled) {
            val pendingTasks = db.taskDao().getPendingWithSubject(todayEpoch)
            pendingTasks.forEach { item ->
                val triggerAt = StudyCalculators.taskReminderTriggerMillis(
                    dueDateEpochDay = item.task.dueDateEpochDay,
                    reminderHour = settings.taskReminderHour,
                    reminderMinute = settings.taskReminderMinute,
                    now = now
                )
                if (triggerAt != null) {
                    val code = requestCodeFor(TYPE_TASK, item.task.id)
                    scheduleAlarm(
                        requestCode = code,
                        triggerAtMillis = triggerAt,
                        type = TYPE_TASK,
                        entityId = item.task.id
                    )
                    newAlarmCodes.add(code)
                }
            }
        }

        if (settings.weeklyReportEnabled) {
            val triggerAt = WeeklyReportHelper.nextSundayEveningTriggerMillis(now)
            val code = WeeklyReportHelper.ALARM_REQUEST_CODE
            scheduleAlarm(
                requestCode = code,
                triggerAtMillis = triggerAt,
                type = TYPE_WEEKLY_REPORT,
                entityId = 1L
            )
            newAlarmCodes.add(code)
        }

        if (settings.quickAddNotificationEnabled) {
            ReminderNotificationHelper.showQuickAddTaskNotification(appContext)
        } else {
            ReminderNotificationHelper.cancelQuickAddTaskNotification(appContext)
        }

        preferences.setTrackedAlarmCodes(newAlarmCodes)
    }

    fun scheduleSingleClassNextWeek(entityId: Long, dayOfWeek: Int, startMinutes: Int) {
        val settings = preferences.reminderSettings.value
        if (!settings.classEnabled) return
        val nowPlusOneMinute = LocalDateTime.now().plusMinutes(2)
        val triggerAt = StudyCalculators.nextClassReminderTriggerMillis(
            dayOfWeek = dayOfWeek,
            startMinutes = startMinutes,
            leadMinutes = settings.classLeadMinutes,
            now = nowPlusOneMinute
        )
        val code = requestCodeFor(TYPE_CLASS, entityId)
        scheduleAlarm(code, triggerAt, TYPE_CLASS, entityId)
        val current = preferences.getTrackedAlarmCodes()
        if (code !in current) {
            preferences.setTrackedAlarmCodes(current + code)
        }
    }

    private fun cancelTrackedAlarms() {
        preferences.getTrackedAlarmCodes().forEach { code ->
            val intent = Intent(appContext, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                appContext,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        preferences.setTrackedAlarmCodes(emptySet())
    }

    private fun scheduleAlarm(
        requestCode: Int,
        triggerAtMillis: Long,
        type: String,
        entityId: Long
    ) {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, type)
            putExtra(EXTRA_ENTITY_ID, entityId)
            putExtra(EXTRA_NOTIFICATION_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.set(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun requestCodeFor(type: String, entityId: Long): Int {
        val base = when (type) {
            TYPE_CLASS -> 100_000
            TYPE_EXAM -> 200_000
            TYPE_WEEKLY_REPORT -> 400_000
            else -> 300_000
        }
        return base + (entityId % 99_999L).toInt()
    }

    companion object {
        const val TYPE_CLASS = "class"
        const val TYPE_EXAM = "exam"
        const val TYPE_TASK = "task"
        const val TYPE_WEEKLY_REPORT = "weekly_report"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_ENTITY_ID = "extra_entity_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
