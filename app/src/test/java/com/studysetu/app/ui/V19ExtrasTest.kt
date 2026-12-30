package com.studysetu.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.OverallAttendanceSummary
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.export.AttendanceReportExporter
import com.studysetu.app.export.NoteShareExporter
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.notifications.WeeklyReportHelper
import com.studysetu.app.security.AppLockHelper
import com.studysetu.app.ui.screens.achievements.AchievementsScreen
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.reminders.RemindersScreen
import com.studysetu.app.ui.screens.reminders.RemindersViewModel
import com.studysetu.app.ui.screens.security.AppLockScreen
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel
import com.studysetu.app.ui.theme.ProvideAppLanguage
import com.studysetu.app.ui.theme.StudySetuTheme
import com.studysetu.app.util.DailyQuotes
import com.studysetu.app.util.GamificationCalculator
import com.studysetu.app.util.TimetableExtras
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h2000dp-xhdpi")
class V19ExtrasTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var prefs: StudyPreferences
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository
    private val activeViewModels = mutableListOf<ViewModel>()

    private fun <T : ViewModel> track(vm: T): T = vm.also { activeViewModels += it }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = StudyPreferences(context)
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
        composeRule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.coroutineContext[Job]?.cancel() }
        activeViewModels.clear()
        ShadowLooper.idleMainLooper()
        db.close()
    }

    private fun pump(frames: Int = 6) {
        repeat(frames) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
        }
        ShadowLooper.idleMainLooper()
    }

    // 1. Timetable clash detection & snapshot round-trip
    @Test
    fun timetableExtras_detectsClashesIgnoresBackToBackAndExcludesSelf() {
        val existing = listOf(
            TimetableWithSubject(
                entry = TimetableEntryEntity(
                    id = 1L,
                    subjectId = 10L,
                    dayOfWeek = 1,
                    startMinutes = 9 * 60,
                    endMinutes = 10 * 60,
                    room = "R1"
                ),
                subjectName = "Algorithms",
                teacherName = "Teacher A"
            )
        )

        assertTrue(TimetableExtras.timesOverlap(9 * 60 + 30, 10 * 60 + 30, 9 * 60, 10 * 60))
        assertFalse(TimetableExtras.timesOverlap(10 * 60, 11 * 60, 9 * 60, 10 * 60))

        val overlapping = TimetableExtras.detectClashes(1, 9 * 60 + 30, 10 * 60 + 30, existing)
        assertEquals(1, overlapping.size)
        assertEquals("Algorithms", overlapping.first().existing.subjectName)

        val backToBack = TimetableExtras.detectClashes(1, 10 * 60, 11 * 60, existing)
        assertTrue(backToBack.isEmpty())

        val otherDay = TimetableExtras.detectClashes(2, 9 * 60, 10 * 60, existing)
        assertTrue(otherDay.isEmpty())

        val selfExcluded = TimetableExtras.detectClashes(1, 9 * 60, 10 * 60, existing, excludeEntryId = 1L)
        assertTrue(selfExcluded.isEmpty())

        val json = TimetableExtras.encodeTimetableSnapshot(existing)
        val decoded = TimetableExtras.decodeTimetableSnapshot(json)
        assertEquals(1, decoded.size)
        assertEquals("Algorithms", decoded.first().subjectName)
        assertEquals("R1", decoded.first().room)
        assertEquals(9 * 60, decoded.first().startMinutes)
    }

    // 2. Attendance CSV export
    @Test
    fun attendanceReportExporter_buildsEscapedCsvWithOverallRow() {
        val summaries = listOf(
            SubjectAttendanceSummary(
                subjectId = 1L,
                subjectName = "Signals, Systems",
                teacher = "Teacher A",
                credits = 4,
                targetPercentage = 75,
                presentCount = 6,
                totalCount = 8
            )
        )
        val overall = OverallAttendanceSummary(presentCount = 6, totalCount = 8)
        val csv = AttendanceReportExporter.buildCsv(
            summaries = summaries,
            overall = overall,
            overallTargetPercent = 75,
            today = LocalDate.of(2026, 12, 30)
        )

        assertTrue(csv.contains("StudySetu Attendance Report,2026-12-30"))
        assertTrue(csv.contains("Subject,Present,Total,Percentage,Target %,Status,Advice"))
        assertTrue(csv.contains("\"Signals, Systems\",6,8,75.0%,75"))
        assertTrue(csv.contains("OVERALL,6,8,75.0%,75"))
    }

    // 3. Weekly report summary & next Sunday scheduling
    @Test
    fun weeklyReportHelper_aggregatesLast7DaysAndSchedulesFutureSunday() {
        val today = LocalDate.of(2026, 12, 30)
        val sessions = listOf(
            StudySessionEntity(subjectId = null, subjectName = "General", durationMinutes = 50, modeLabel = "50/10", dateEpochDay = today.toEpochDay(), completedAtMillis = 1L),
            StudySessionEntity(subjectId = null, subjectName = "General", durationMinutes = 25, modeLabel = "25/5", dateEpochDay = today.minusDays(6).toEpochDay(), completedAtMillis = 2L),
            StudySessionEntity(subjectId = null, subjectName = "General", durationMinutes = 60, modeLabel = "Custom", dateEpochDay = today.minusDays(10).toEpochDay(), completedAtMillis = 3L)
        )
        val attendance = listOf(
            AttendanceRecordEntity(subjectId = 1L, dateEpochDay = today.toEpochDay(), isPresent = true),
            AttendanceRecordEntity(subjectId = 1L, dateEpochDay = today.minusDays(2).toEpochDay(), isPresent = false),
            AttendanceRecordEntity(subjectId = 1L, dateEpochDay = today.minusDays(8).toEpochDay(), isPresent = true)
        )
        val summary = WeeklyReportHelper.buildSummary(sessions, attendance, today)
        assertEquals(75, summary.totalFocusMinutes)
        assertEquals(2, summary.sessionCount)
        assertEquals(1, summary.attendancePresent)
        assertEquals(2, summary.attendanceTotal)
        assertTrue(summary.formatBody().contains("50% attendance (1/2)"))

        val now = LocalDateTime.of(2026, 12, 30, 12, 0)
        val trigger = WeeklyReportHelper.nextSundayEveningTriggerMillis(now)
        val triggerDate = Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(DayOfWeek.SUNDAY, triggerDate.dayOfWeek)
        assertTrue(triggerDate.isAfter(now))
    }

    // 4. Gamification XP, levels, badges & streak freeze
    @Test
    fun gamificationCalculator_bridgesSingleMissedDayWithFreeze() {
        val today = LocalDate.of(2026, 12, 30)
        val days = listOf(
            today.toEpochDay(),
            today.minusDays(2).toEpochDay(), // 1 missed day (yesterday)
            today.minusDays(3).toEpochDay()
        )
        val withFreeze = GamificationCalculator.calculateStreakWithFreeze(days, today, freezeAvailable = true)
        assertEquals(3, withFreeze.streakDays)
        assertTrue(withFreeze.freezeConsumedToday)
        assertEquals(today.minusDays(1).toEpochDay(), withFreeze.freezeUsedEpochDay)

        val withoutFreeze = GamificationCalculator.calculateStreakWithFreeze(days, today, freezeAvailable = false)
        assertEquals(1, withoutFreeze.streakDays)
        assertFalse(withoutFreeze.freezeConsumedToday)

        val twoMissedDays = listOf(today.toEpochDay(), today.minusDays(3).toEpochDay())
        val broken = GamificationCalculator.calculateStreakWithFreeze(twoMissedDays, today, freezeAvailable = true)
        assertEquals(1, broken.streakDays)
        assertFalse(broken.freezeConsumedToday)

        val summary = GamificationCalculator.summarize(
            sessionCount = 2,
            totalFocusMinutes = 100,
            completedTasksCount = 3,
            completedChaptersCount = 1,
            quizAttemptsCount = 1,
            notesCount = 2,
            attendanceMarksCount = 10,
            overallAttendancePercent = 85f,
            streakDays = 3,
            freezeAvailable = true,
            freezeActiveForStreak = true
        )
        assertTrue(summary.xp > 0)
        assertTrue(summary.level >= 2)
        assertTrue(summary.unlockedCount >= 2)
    }

    // 5. Note text share formatter
    @Test
    fun noteShareExporter_formatsTitleSubjectContentAndExtractedText() {
        val text = NoteShareExporter.formatNoteText(
            title = "Unit 2 Notes",
            subjectName = "Physics",
            content = "Laws of motion summary",
            extractedText = "F = ma"
        )
        assertTrue(text.contains("Unit 2 Notes (Physics)"))
        assertTrue(text.contains("Laws of motion summary"))
        assertTrue(text.contains("Extracted text:\nF = ma"))
        assertTrue(text.contains("Shared from StudySetu"))
    }

    // 6. App Lock PIN validation, hashing & prefs persistence
    @Test
    fun appLockHelper_validatesHashesAndPersistsPinSafely() {
        assertFalse(AppLockHelper.isValidPin("123"))
        assertFalse(AppLockHelper.isValidPin("12ab"))
        assertFalse(AppLockHelper.isValidPin("1234567"))
        assertTrue(AppLockHelper.isValidPin("1234"))
        assertTrue(AppLockHelper.isValidPin("987654"))

        val salt1 = AppLockHelper.generateSalt()
        val salt2 = AppLockHelper.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash = AppLockHelper.hashPin("4321", salt1)
        assertTrue(AppLockHelper.verifyPin("4321", salt1, hash))
        assertFalse(AppLockHelper.verifyPin("9999", salt1, hash))

        prefs.setAppLockPin("2580")
        assertTrue(prefs.appLockEnabled.value)
        assertTrue(AppLockHelper.verifyPin("2580", prefs.appLockPinSalt.value, prefs.appLockPinHash.value))
        assertFalse(AppLockHelper.verifyPin("1111", prefs.appLockPinSalt.value, prefs.appLockPinHash.value))

        prefs.disableAppLock()
        assertFalse(prefs.appLockEnabled.value)
        assertEquals("", prefs.appLockPinHash.value)
    }

    // 7. Daily quotes determinism
    @Test
    fun dailyQuotes_isDeterministicPerDayAndCyclesCleanly() {
        val d1 = LocalDate.of(2026, 12, 30)
        val q1a = DailyQuotes.quoteForDay(d1)
        val q1b = DailyQuotes.quoteForDay(d1)
        val q2 = DailyQuotes.quoteForDay(d1.plusDays(1))
        assertEquals(q1a, q1b)
        assertNotEquals(q1a, q2)
        assertTrue(q1a.text.isNotBlank())
    }

    // UI Tests
    @Test
    fun appLockScreen_rejectsWrongPinAndUnlocksWithRightPin() {
        var unlocked = false
        composeRule.setContent {
            StudySetuTheme(darkTheme = false) {
                AppLockScreen(
                    biometricEnabled = false,
                    onVerifyPin = { it == "2468" },
                    onUnlocked = { unlocked = true }
                )
            }
        }
        pump()
        composeRule.onNodeWithText("STUDYSETU LOCKED").assertIsDisplayed()

        composeRule.onNodeWithText("PIN").performTextInput("1111")
        composeRule.onNodeWithText("Unlock").performClick()
        pump()
        assertFalse(unlocked)
        composeRule.onNodeWithText("Incorrect PIN. Try again.").assertIsDisplayed()

        composeRule.onNodeWithText("PIN").performTextInput("2468")
        composeRule.onNodeWithText("Unlock").performClick()
        pump()
        assertTrue(unlocked)
    }

    @Test
    fun achievementsScreen_displaysLevelXpStreakFreezeAndBadges() {
        composeRule.setContent {
            StudySetuTheme(darkTheme = false) {
                AchievementsScreen(
                    repository = repository,
                    onBack = {}
                )
            }
        }
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            pump(2)
            val found = runCatching {
                composeRule.onNodeWithText("STREAK FREEZE").assertIsDisplayed()
            }.isSuccess
            if (found) break
            Thread.sleep(20)
        }
        composeRule.onNodeWithText("STREAK FREEZE").assertIsDisplayed()
        composeRule.onNodeWithText("BADGES", substring = true).assertIsDisplayed()
    }

    @Test
    fun homeScreen_displaysDailyQuoteAndBadgesPill() {
        val vm = track(HomeViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                StudySetuTheme(darkTheme = false) {
                    HomeScreen(
                        viewModel = vm,
                        onOpenSubjects = {},
                        onOpenExams = {},
                        onOpenGpa = {},
                        onOpenReminders = {},
                        onOpenStudyPlan = {},
                        onOpenTimetable = {},
                        onOpenAttendance = {},
                        onOpenTasks = {},
                        onOpenStudy = {},
                        onOpenPractice = {},
                        onOpenRevisions = {},
                        onOpenAnalytics = {},
                        onOpenDoubtChat = {},
                        onOpenAchievements = {},
                        showDebugControls = false
                    )
                }
            }
        }
        pump(10)
        composeRule.onNodeWithText("DAILY QUOTE").assertIsDisplayed()
        composeRule.onNodeWithText("Badges & XP").assertIsDisplayed()
    }

    @Test
    fun timetableScreen_displaysBulkAddAndCopyPrevSemWhenSubjectsExist() {
        runBlocking {
            repository.addSubject("Maths", "Dr. A", 4)
        }
        val vm = track(TimetableViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                StudySetuTheme(darkTheme = false) {
                    TimetableScreen(
                        viewModel = vm,
                        onOpenSubjects = {},
                        onOpenExams = {},
                        onOpenGpa = {},
                        onOpenReminders = {},
                        onOpenStudyPlan = {},
                        onImportTimetable = {}
                    )
                }
            }
        }
        pump(10)
        composeRule.onNodeWithText("Bulk add").assertIsDisplayed()
        composeRule.onNodeWithText("Copy prev sem").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_displaysAppLockCard() {
        val settingsVm = track(SettingsViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                StudySetuTheme(darkTheme = false) {
                    SettingsScreen(
                        viewModel = settingsVm,
                        onBack = {},
                        showDebugControls = false
                    )
                }
            }
        }
        pump(8)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("App Lock"))
        pump(4)
        composeRule.onNodeWithText("App Lock").assertIsDisplayed()
        composeRule.onNodeWithText("Set PIN & enable").assertIsDisplayed()
    }

    @Test
    fun remindersScreen_displaysV19Toggles() {
        val remindersVm = track(RemindersViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                StudySetuTheme(darkTheme = false) {
                    RemindersScreen(
                        viewModel = remindersVm,
                        onBack = {},
                        showDebugControls = false
                    )
                }
            }
        }
        pump(8)
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Quick-add task notification"))
        pump(4)
        composeRule.onNodeWithText("Weekly report").assertIsDisplayed()
        composeRule.onNodeWithText("Quick-add task notification").assertIsDisplayed()
    }
}
