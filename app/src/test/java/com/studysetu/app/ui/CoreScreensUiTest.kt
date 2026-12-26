package com.studysetu.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.attendance.AttendanceScreen
import com.studysetu.app.ui.screens.attendance.AttendanceViewModel
import com.studysetu.app.ui.screens.exams.ExamsScreen
import com.studysetu.app.ui.screens.exams.ExamsViewModel
import com.studysetu.app.ui.screens.gpa.GpaScreen
import com.studysetu.app.ui.screens.gpa.GpaViewModel
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.reminders.RemindersScreen
import com.studysetu.app.ui.screens.reminders.RemindersViewModel
import com.studysetu.app.ui.screens.subjects.SubjectsScreen
import com.studysetu.app.ui.screens.subjects.SubjectsViewModel
import com.studysetu.app.ui.screens.tasks.TasksScreen
import com.studysetu.app.ui.screens.tasks.TasksViewModel
import com.studysetu.app.ui.screens.timetable.TimetableImportScreen
import com.studysetu.app.ui.screens.timetable.TimetableImportViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel
import com.studysetu.app.ui.theme.StudySetuTheme
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class CoreScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository
    private val activeViewModels = mutableListOf<ViewModel>()

    private fun <T : ViewModel> track(vm: T): T = vm.also { activeViewModels += it }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = StudyPreferences(context)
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

    private fun pumpUi(advanceMs: Long = 100L) {
        ShadowLooper.idleMainLooper()
        composeRule.mainClock.advanceTimeBy(advanceMs)
        ShadowLooper.idleMainLooper()
    }

    private fun awaitCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            pumpUi(60L)
            if (condition()) return
            Thread.sleep(20)
        }
        pumpUi(100L)
        assertTrue("Timed out waiting for UI condition", condition())
    }

    private fun awaitText(text: String, substring: Boolean = false) {
        awaitCondition {
            composeRule.onAllNodes(hasText(text, substring = substring), useUnmergedTree = false)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun homeScreen_emptyStateAndLoadSampleSemester() {
        val vm = track(HomeViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                HomeScreen(
                    viewModel = vm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {},
                    onOpenPractice = {},
                    onOpenTimetable = {},
                    onOpenAttendance = {},
                    onOpenStudy = {},
                    onOpenTasks = {}
                )
            }
        }
        composeRule.onNodeWithText("Welcome to your offline planner").assertIsDisplayed()
        composeRule.onNodeWithText("Load sample semester").performClick()
        awaitCondition { runBlocking { db.subjectDao().count() > 0 } }
        awaitText("Today's Classes")
    }

    @Test
    fun subjectsScreen_emptyStateAndAddSubject() {
        val vm = track(SubjectsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SubjectsScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.onNodeWithText("No subjects yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add subject").performClick()
        awaitText("Subject name")
        composeRule.onNodeWithText("Subject name").performTextInput("Subject 1")
        composeRule.onNodeWithText("Teacher (optional)").performTextInput("Prof. Teacher A")
        pumpUi()
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.subjectDao().count() == 1 } }
        awaitText("Subject 1")
        awaitText("Prof. Teacher A", substring = true)
    }

    @Test
    fun timetableScreen_emptyStateAndAddClass() {
        runBlocking { repository.addSubject("Subject 1", "Prof. Teacher A", 4) }
        val vm = track(TimetableViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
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
        awaitText("No classes on ", substring = true)
        composeRule.onNodeWithContentDescription("Add class").performClick()
        awaitText("Room / Lab (optional)")
        composeRule.onNodeWithText("Room / Lab (optional)").performTextInput("Room-101")
        pumpUi()
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.timetableDao().getAllWithSubject().isNotEmpty() } }
        awaitText("Subject 1")
    }

    @Test
    fun timetableImportScreen_showsIdlePickers() {
        val vm = track(TimetableImportViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                TimetableImportScreen(
                    viewModel = vm,
                    onBack = {},
                    onSaved = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithText("Import timetable").assertIsDisplayed()
        composeRule.onNodeWithText("Pick photo").assertIsDisplayed()
        composeRule.onNodeWithText("Pick PDF").assertIsDisplayed()
    }

    @Test
    fun attendanceScreen_emptyStateThenMarkAndOverwriteDialog() {
        val vm = track(AttendanceViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                AttendanceScreen(
                    viewModel = vm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {}
                )
            }
        }
        composeRule.onNodeWithText("No subjects to track").assertIsDisplayed()

        runBlocking { repository.addSubject("Subject 1", "Prof. Teacher A", 4) }
        awaitText("Subject 1")
        composeRule.onNodeWithText("Present").performClick()
        awaitText("Marked Present")

        // Tapping opposite status prompts instead of duplicating
        composeRule.onNodeWithText("Absent").performClick()
        awaitText("Already marked — change?")
    }

    @Test
    fun tasksScreen_emptyStateAndAddTask() {
        val vm = track(TasksViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                TasksScreen(
                    viewModel = vm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {}
                )
            }
        }
        composeRule.onNodeWithText("No assignments yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add task").performClick()
        awaitText("Assignment / task")
        composeRule.onNodeWithText("Assignment / task").performTextInput("OS Lab File")
        pumpUi()
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.taskDao().getPendingWithSubject(0L).isNotEmpty() } }
        awaitText("OS Lab File")
    }

    @Test
    fun examsScreen_emptySubjectsThenAddExam() {
        val vm = track(ExamsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                ExamsScreen(viewModel = vm, onBack = {}, onOpenSubjects = {})
            }
        }
        composeRule.onNodeWithText("Add subjects first").assertIsDisplayed()

        runBlocking { repository.addSubject("Subject 2", "Prof. Teacher B", 4) }
        awaitText("No exams added")
        composeRule.onNodeWithText("Add exam").performClick()
        awaitText("Add")
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.examDao().getUpcomingWithSubject(0L).isNotEmpty() } }
        awaitText("Subject 2")
    }

    @Test
    fun gpaScreen_emptyStateAndAddCourse() {
        val vm = track(GpaViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                GpaScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.onNodeWithText("Track your SGPA & CGPA").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Add course grade").performClick()
        awaitText("Subject name")
        composeRule.onNodeWithText("Subject name").performTextInput("Mathematics")
        pumpUi()
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.gpaDao().count() == 1 } }
        awaitText("Mathematics")
    }

    @Test
    fun remindersScreen_showsSettingsAndTestButton() {
        val vm = track(RemindersViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                RemindersScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onNodeWithText("15 min").assertIsDisplayed()
        composeRule.onNodeWithText("Send test notification").assertIsDisplayed()
    }
}
