package com.studysetu.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.studysetu.app.MainActivity
import com.studysetu.app.R
import com.studysetu.app.StudySetuApp
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.util.AttendanceStatus
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WidgetClassRow(
    val timeLabel: String,
    val title: String
)

data class WidgetSnapshot(
    val dateLabel: String,
    val attendanceBadgeText: String,
    val attendanceMetaText: String,
    val attendanceStatus: AttendanceStatus,
    val classRows: List<WidgetClassRow>,
    val overflowCount: Int,
    val emptyMessage: String
)

object StudySetuWidgetBuilder {
    const val MAX_VISIBLE_CLASSES = 4
    private val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    fun buildSnapshot(
        todayClasses: List<TimetableWithSubject>,
        presentCount: Int,
        totalCount: Int,
        targetPercent: Int,
        today: LocalDate = LocalDate.now()
    ): WidgetSnapshot {
        val percent = StudyCalculators.attendancePercentage(presentCount, totalCount)
        val status = StudyCalculators.attendanceStatus(percent, targetPercent)
        val badgeText = percent?.let { Formatters.formatPercent(it) } ?: "No data"
        val metaText = if (totalCount == 0) {
            "Overall attendance · Target $targetPercent%"
        } else {
            "$presentCount/$totalCount classes · Target $targetPercent%"
        }

        val rows = todayClasses.take(MAX_VISIBLE_CLASSES).map { item ->
            val roomSuffix = item.entry.room.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
            WidgetClassRow(
                timeLabel = formatCompactTime(item.entry.startMinutes),
                title = "${item.subjectName}$roomSuffix"
            )
        }
        val overflow = (todayClasses.size - MAX_VISIBLE_CLASSES).coerceAtLeast(0)
        val emptyMsg = if (today.dayOfWeek == DayOfWeek.SUNDAY) {
            "Enjoy your Sunday — no classes"
        } else {
            "No classes scheduled today"
        }

        return WidgetSnapshot(
            dateLabel = today.format(dateFormatter),
            attendanceBadgeText = badgeText,
            attendanceMetaText = metaText,
            attendanceStatus = status,
            classRows = rows,
            overflowCount = overflow,
            emptyMessage = emptyMsg
        )
    }

    private fun formatCompactTime(minutesFromMidnight: Int): String {
        val clamped = minutesFromMidnight.coerceIn(0, 23 * 60 + 59)
        val hour24 = clamped / 60
        val min = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.ENGLISH, "%d:%02d %s", hour12, min, amPm)
    }
}

class StudySetuWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                StudySetuWidgetUpdater.updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        if (action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == ACTION_REFRESH
        ) {
            StudySetuWidgetUpdater.updateAllAsync(context.applicationContext)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.studysetu.app.action.REFRESH_WIDGET"
    }
}

object StudySetuWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val rowContainerIds = intArrayOf(
        R.id.widget_class_1,
        R.id.widget_class_2,
        R.id.widget_class_3,
        R.id.widget_class_4
    )
    private val rowTimeIds = intArrayOf(
        R.id.widget_class_1_time,
        R.id.widget_class_2_time,
        R.id.widget_class_3_time,
        R.id.widget_class_4_time
    )
    private val rowNameIds = intArrayOf(
        R.id.widget_class_1_name,
        R.id.widget_class_2_name,
        R.id.widget_class_3_name,
        R.id.widget_class_4_name
    )

    fun updateAllAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { updateAll(appContext) }
        }
    }

    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, StudySetuWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        updateWidgets(appContext, manager, ids)
    }

    suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as? StudySetuApp ?: return
        val today = LocalDate.now()
        val classes = app.database.timetableDao().getByDayWithSubject(today.dayOfWeek.value)
        val summaries = app.database.attendanceDao().getSubjectSummariesOnce()
        val present = summaries.sumOf { it.presentCount }
        val total = summaries.sumOf { it.totalCount }
        val target = app.preferences.overallTargetPercent.value

        val snapshot = StudySetuWidgetBuilder.buildSnapshot(
            todayClasses = classes,
            presentCount = present,
            totalCount = total,
            targetPercent = target,
            today = today
        )
        val views = buildRemoteViews(context, snapshot)
        appWidgetIds.forEach { id ->
            manager.updateAppWidget(id, views)
        }
    }

    fun buildRemoteViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_studysetu)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

        views.setTextViewText(R.id.widget_date, snapshot.dateLabel)
        views.setTextViewText(R.id.widget_attendance_badge, snapshot.attendanceBadgeText)
        views.setTextViewText(R.id.widget_attendance_meta, snapshot.attendanceMetaText)

        val (badgeBg, badgeColor) = when (snapshot.attendanceStatus) {
            AttendanceStatus.HEALTHY, AttendanceStatus.NO_CLASSES ->
                R.drawable.widget_pill_bg to R.color.widget_status_good
            AttendanceStatus.WARNING ->
                R.drawable.widget_pill_warning_bg to R.color.widget_status_warning
            AttendanceStatus.CRITICAL ->
                R.drawable.widget_pill_danger_bg to R.color.widget_status_danger
        }
        views.setInt(R.id.widget_attendance_badge, "setBackgroundResource", badgeBg)
        views.setTextColor(
            R.id.widget_attendance_badge,
            ContextCompat.getColor(context, badgeColor)
        )

        if (snapshot.classRows.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_empty, snapshot.emptyMessage)
            rowContainerIds.forEach { views.setViewVisibility(it, View.GONE) }
            views.setViewVisibility(R.id.widget_more, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_empty, View.GONE)
            for (i in 0 until StudySetuWidgetBuilder.MAX_VISIBLE_CLASSES) {
                val row = snapshot.classRows.getOrNull(i)
                if (row != null) {
                    views.setViewVisibility(rowContainerIds[i], View.VISIBLE)
                    views.setTextViewText(rowTimeIds[i], row.timeLabel)
                    views.setTextViewText(rowNameIds[i], row.title)
                } else {
                    views.setViewVisibility(rowContainerIds[i], View.GONE)
                }
            }
            if (snapshot.overflowCount > 0) {
                views.setViewVisibility(R.id.widget_more, View.VISIBLE)
                val suffix = if (snapshot.overflowCount == 1) "class" else "classes"
                views.setTextViewText(R.id.widget_more, "+${snapshot.overflowCount} more $suffix")
            } else {
                views.setViewVisibility(R.id.widget_more, View.GONE)
            }
        }

        return views
    }
}
