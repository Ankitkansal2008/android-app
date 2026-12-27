package com.studysetu.app

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.AttendanceAlertHelper
import com.studysetu.app.notifications.ReminderNotificationHelper
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.util.AttendanceStatus
import com.studysetu.app.widget.StudySetuWidgetBuilder
import com.studysetu.app.widget.StudySetuWidgetUpdater
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V8FeaturesTest {

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var prefs: StudyPreferences
    private lateinit var repository: StudyRepository
    private var widgetUpdates = 0
    private val attendanceAlertCalls = mutableListOf<Long?>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = StudyPreferences(context)
        val scheduler = ReminderScheduler(context, db, prefs)
        widgetUpdates = 0
        attendanceAlertCalls.clear()
        repository = StudyRepository(
            db = db,
            preferences = prefs,
            reminderScheduler = scheduler,
            onDataChanged = { widgetUpdates++ },
            onAttendanceChanged = { attendanceAlertCalls.add(it) }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun themeMode_persistsAndDefaultsToSystem() {
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode.value)
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("unknown"))

        repository.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repository.themeMode.value)
        assertEquals(ThemeMode.DARK, StudyPreferences(context).themeMode.value)

        repository.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, repository.themeMode.value)
        assertEquals(ThemeMode.LIGHT, StudyPreferences(context).themeMode.value)
    }

    @Test
    fun widgetBuilder_formatsWeekdayOverflowAndEmptySunday() {
        val monday = LocalDate.of(2026, 1, 19)
        val sunday = LocalDate.of(2026, 1, 18)

        val sampleClasses = (1..5).map { idx ->
            TimetableWithSubject(
                entry = TimetableEntryEntity(
                    id = idx.toLong(),
                    subjectId = idx.toLong(),
                    dayOfWeek = 1,
                    startMinutes = (8 + idx) * 60,
                    endMinutes = (9 + idx) * 60,
                    room = if (idx == 1) "Room-101" else ""
                ),
                subjectName = "Subject $idx",
                teacherName = ""
            )
        }

        val weekdaySnap = StudySetuWidgetBuilder.buildSnapshot(
            todayClasses = sampleClasses,
            presentCount = 15,
            totalCount = 20,
            targetPercent = 75,
            today = monday
        )
        assertEquals("Mon, 19 Jan", weekdaySnap.dateLabel)
        assertEquals("75%", weekdaySnap.attendanceBadgeText)
        assertEquals(AttendanceStatus.HEALTHY, weekdaySnap.attendanceStatus)
        assertEquals(4, weekdaySnap.classRows.size)
        assertEquals(1, weekdaySnap.overflowCount)
        assertEquals("9:00 AM", weekdaySnap.classRows[0].timeLabel)
        assertEquals("Subject 1 · Room-101", weekdaySnap.classRows[0].title)
        assertEquals("Subject 2", weekdaySnap.classRows[1].title)

        val sundaySnap = StudySetuWidgetBuilder.buildSnapshot(
            todayClasses = emptyList(),
            presentCount = 6,
            totalCount = 10,
            targetPercent = 75,
            today = sunday
        )
        assertEquals("60%", sundaySnap.attendanceBadgeText)
        assertEquals(AttendanceStatus.CRITICAL, sundaySnap.attendanceStatus)
        assertTrue(sundaySnap.classRows.isEmpty())
        assertTrue(sundaySnap.emptyMessage.contains("Sunday"))

        val views = StudySetuWidgetUpdater.buildRemoteViews(context, weekdaySnap)
        assertNotNull(views)
    }

    @Test
    fun repositoryMutations_triggerWidgetAndAttendanceCallbacks() = runBlocking {
        val subjectId = repository.addSubject("Subject 1", "", 4)
        assertEquals(1, widgetUpdates)

        repository.addTimetableEntry(subjectId, 1, 540, 600, "Room-101")
        assertEquals(2, widgetUpdates)

        repository.markAttendance(subjectId, LocalDate.of(2026, 1, 15), isPresent = false)
        assertEquals(3, widgetUpdates)
        assertEquals(listOf<Long?>(subjectId), attendanceAlertCalls)

        // suppressAlert skips re-firing the attendance alert callback while still refreshing widget
        repository.markAttendance(
            subjectId,
            LocalDate.of(2026, 1, 15),
            isPresent = true,
            suppressAlert = true
        )
        assertEquals(4, widgetUpdates)
        assertEquals(listOf<Long?>(subjectId), attendanceAlertCalls)
    }

    @Test
    fun attendanceAlert_shouldSendAlertEnforcesThresholdAndDailyLimit() {
        val today = LocalDate.of(2026, 1, 15)
        val below = SubjectAttendanceSummary(1, "Subject 1", "", 4, 75, presentCount = 6, totalCount = 9)
        val exact = SubjectAttendanceSummary(2, "Subject 2", "", 4, 75, presentCount = 3, totalCount = 4)
        val empty = SubjectAttendanceSummary(3, "Subject 3", "", 4, 75, presentCount = 0, totalCount = 0)

        assertTrue(AttendanceAlertHelper.shouldSendAlert(below, true, null, today))
        assertTrue(AttendanceAlertHelper.shouldSendAlert(below, true, today.minusDays(1).toEpochDay(), today))
        assertFalse(AttendanceAlertHelper.shouldSendAlert(below, true, today.toEpochDay(), today))
        assertFalse(AttendanceAlertHelper.shouldSendAlert(below, false, null, today))
        assertFalse(AttendanceAlertHelper.shouldSendAlert(exact, true, null, today))
        assertFalse(AttendanceAlertHelper.shouldSendAlert(empty, true, null, today))
    }

    @Test
    fun attendanceAlert_checkAndNotifySendsOncePerDayWithQuickMarkActions() = runBlocking {
        val app = context.applicationContext as Application
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = shadowOf(nm)

        val today = LocalDate.of(2026, 1, 15)
        val lowId = repository.addSubject("Subject Low", "", 4)
        val okId = repository.addSubject("Subject OK", "", 4)

        // Low: 2/4 = 50% (< 75%)
        repository.markAttendance(lowId, today.minusDays(3), isPresent = true, today = today, suppressAlert = true)
        repository.markAttendance(lowId, today.minusDays(2), isPresent = true, today = today, suppressAlert = true)
        repository.markAttendance(lowId, today.minusDays(1), isPresent = false, today = today, suppressAlert = true)
        repository.markAttendance(lowId, today.minusDays(4), isPresent = false, today = today, suppressAlert = true)

        // OK: 3/4 = 75% (== 75%)
        repository.markAttendance(okId, today.minusDays(3), isPresent = true, today = today, suppressAlert = true)
        repository.markAttendance(okId, today.minusDays(2), isPresent = true, today = today, suppressAlert = true)
        repository.markAttendance(okId, today.minusDays(1), isPresent = true, today = today, suppressAlert = true)
        repository.markAttendance(okId, today.minusDays(4), isPresent = false, today = today, suppressAlert = true)

        val firstCount = AttendanceAlertHelper.checkAndNotify(context, db, prefs, today)
        assertEquals(1, firstCount)
        assertEquals(1, shadowNm.size())
        val notification = shadowNm.allNotifications.first()
        assertEquals(ReminderNotificationHelper.CHANNEL_ATTENDANCE, notification.channelId)
        assertEquals(2, notification.actions.size)
        assertEquals("Present", notification.actions[0].title.toString())
        assertEquals("Absent", notification.actions[1].title.toString())

        // Second check on the same day must NOT re-notify
        val secondCount = AttendanceAlertHelper.checkAndNotify(context, db, prefs, today)
        assertEquals(0, secondCount)

        // Next day notifies again if still below target
        val nextDayCount = AttendanceAlertHelper.checkAndNotify(context, db, prefs, today.plusDays(1))
        assertEquals(1, nextDayCount)

        // Disabling attendance alerts suppresses notifications
        prefs.updateReminderSettings(prefs.reminderSettings.value.copy(attendanceAlertEnabled = false))
        assertEquals(0, AttendanceAlertHelper.checkAndNotify(context, db, prefs, today.plusDays(2)))
    }
}
