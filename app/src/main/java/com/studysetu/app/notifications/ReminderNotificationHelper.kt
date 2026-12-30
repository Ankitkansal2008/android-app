package com.studysetu.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.studysetu.app.MainActivity
import com.studysetu.app.R
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators

object ReminderNotificationHelper {
    const val CHANNEL_CLASSES = "studysetu_classes"
    const val CHANNEL_EXAMS = "studysetu_exams"
    const val CHANNEL_TASKS = "studysetu_tasks"
    const val CHANNEL_ATTENDANCE = "studysetu_attendance"
    const val CHANNEL_WEEKLY_REPORT = "studysetu_weekly_report"
    const val CHANNEL_QUICK_ADD = "studysetu_quick_add"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channels = listOf(
            NotificationChannel(
                CHANNEL_CLASSES,
                "Class Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts before your scheduled timetable classes start"
            },
            NotificationChannel(
                CHANNEL_EXAMS,
                "Exam Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts one day before internal and end-sem exams"
            },
            NotificationChannel(
                CHANNEL_TASKS,
                "Task Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts on the due date of pending assignments and tasks"
            },
            NotificationChannel(
                CHANNEL_ATTENDANCE,
                "Attendance Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Daily alerts when a subject drops below its attendance target, with quick Present/Absent actions"
            },
            NotificationChannel(
                CHANNEL_WEEKLY_REPORT,
                "Weekly Report",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Weekly summary of study hours and attendance"
            },
            NotificationChannel(
                CHANNEL_QUICK_ADD,
                "Quick Add Task",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent shortcut notification for adding tasks inline"
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        createChannels(context)
        if (!hasNotificationPermission(context)) return

        val contentPendingIntent = openAppPendingIntent(context, notificationId)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setPriority(
                if (channelId == CHANNEL_TASKS) NotificationCompat.PRIORITY_DEFAULT
                else NotificationCompat.PRIORITY_HIGH
            )
            .build()

        postNotificationSafely(context, notificationId, notification)
    }

    fun showAttendanceAlert(
        context: Context,
        subjectId: Long,
        subjectName: String,
        presentCount: Int,
        totalCount: Int,
        targetPercent: Int,
        dateEpochDay: Long
    ) {
        createChannels(context)
        if (!hasNotificationPermission(context)) return

        val notificationId = AttendanceAlertHelper.notificationIdForSubject(subjectId)
        val percent = StudyCalculators.attendancePercentage(presentCount, totalCount) ?: 0f
        val advice = StudyCalculators.attendanceAdvice(presentCount, totalCount, targetPercent)
        val title = "Low attendance: $subjectName"
        val body = "${Formatters.formatPercent(percent)} ($presentCount/$totalCount) — below $targetPercent% target. $advice"

        val presentIntent = Intent(context, AttendanceActionReceiver::class.java).apply {
            action = AttendanceActionReceiver.ACTION_MARK_PRESENT
            putExtra(AttendanceActionReceiver.EXTRA_SUBJECT_ID, subjectId)
            putExtra(AttendanceActionReceiver.EXTRA_DATE_EPOCH_DAY, dateEpochDay)
            putExtra(AttendanceActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val absentIntent = Intent(context, AttendanceActionReceiver::class.java).apply {
            action = AttendanceActionReceiver.ACTION_MARK_ABSENT
            putExtra(AttendanceActionReceiver.EXTRA_SUBJECT_ID, subjectId)
            putExtra(AttendanceActionReceiver.EXTRA_DATE_EPOCH_DAY, dateEpochDay)
            putExtra(AttendanceActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }

        val presentPi = PendingIntent.getBroadcast(
            context,
            notificationId * 2,
            presentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val absentPi = PendingIntent.getBroadcast(
            context,
            notificationId * 2 + 1,
            absentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ATTENDANCE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent(context, notificationId))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Present", presentPi)
            .addAction(0, "Absent", absentPi)
            .build()

        postNotificationSafely(context, notificationId, notification)
    }

    fun showAttendanceQuickMarkedConfirmation(
        context: Context,
        notificationId: Int,
        subjectName: String,
        isPresent: Boolean,
        presentCount: Int,
        totalCount: Int,
        targetPercent: Int
    ) {
        createChannels(context)
        if (!hasNotificationPermission(context)) return

        val status = if (isPresent) "Present" else "Absent"
        val pct = StudyCalculators.attendancePercentage(presentCount, totalCount)
        val pctLabel = pct?.let { Formatters.formatPercent(it) } ?: "—"
        val body = "Marked $status for today · $pctLabel ($presentCount/$totalCount, target $targetPercent%)"

        val notification = NotificationCompat.Builder(context, CHANNEL_ATTENDANCE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$subjectName updated")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(8_000L)
            .setContentIntent(openAppPendingIntent(context, notificationId))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        postNotificationSafely(context, notificationId, notification)
    }

    fun sendTestNotification(context: Context) {
        showNotification(
            context = context,
            channelId = CHANNEL_CLASSES,
            notificationId = 990001,
            title = "StudySetu reminders are active",
            body = "You'll get timely alerts before classes, 1 day before exams, on task due dates, and when attendance drops below target."
        )
    }

    fun showWeeklyReport(context: Context, summary: WeeklyReportSummary) {
        showNotification(
            context = context,
            channelId = CHANNEL_WEEKLY_REPORT,
            notificationId = WeeklyReportHelper.NOTIFICATION_ID,
            title = "Weekly Study Report",
            body = summary.formatBody()
        )
    }

    fun showQuickAddTaskNotification(
        context: Context,
        statusMessage: String = "Tap Reply to add a task due today"
    ) {
        createChannels(context)
        if (!hasNotificationPermission(context)) return

        val remoteInput = androidx.core.app.RemoteInput.Builder(QuickAddTaskReceiver.KEY_TASK_TITLE)
            .setLabel("Task title…")
            .build()

        val replyIntent = Intent(context, QuickAddTaskReceiver::class.java).apply {
            action = QuickAddTaskReceiver.ACTION_QUICK_ADD_TASK
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(
            context,
            QuickAddTaskReceiver.NOTIFICATION_ID,
            replyIntent,
            flags
        )
        val action = NotificationCompat.Action.Builder(
            0,
            "Add task",
            replyPi
        ).addRemoteInput(remoteInput).build()

        val notification = NotificationCompat.Builder(context, CHANNEL_QUICK_ADD)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Quick add task")
            .setContentText(statusMessage)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent(context, QuickAddTaskReceiver.NOTIFICATION_ID))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(action)
            .build()

        postNotificationSafely(context, QuickAddTaskReceiver.NOTIFICATION_ID, notification)
    }

    fun cancelQuickAddTaskNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(QuickAddTaskReceiver.NOTIFICATION_ID)
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postNotificationSafely(
        context: Context,
        notificationId: Int,
        notification: android.app.Notification
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and notify.
        }
    }
}
