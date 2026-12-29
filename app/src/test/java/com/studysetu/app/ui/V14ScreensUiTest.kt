package com.studysetu.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.exams.ExamsScreen
import com.studysetu.app.ui.screens.exams.ExamsViewModel
import com.studysetu.app.ui.screens.search.GlobalSearchScreen
import com.studysetu.app.ui.screens.search.GlobalSearchViewModel
import com.studysetu.app.ui.screens.tasks.TasksScreen
import com.studysetu.app.ui.screens.tasks.TasksViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel
import com.studysetu.app.ui.theme.StudySetuTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class V14ScreensUiTest {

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
        runBlocking {
            activeViewModels.forEach { vm ->
                vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            }
            activeViewModels.clear()
        }
        db.close()
    }

    private fun pump(frames: Int = 6) {
        repeat(frames) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun globalSearchScreen_findsAcrossEntitiesAndFilters() {
        runBlocking {
            val osId = repository.addSubject("Operating Systems", "Teacher A", 4)
            repository.addTask("OS Lab Record", osId, LocalDate.now().plusDays(2))
            repository.addSubjectNote(osId, "Scheduling", "", extractedText = "CPU bursts and operating systems queues")
            repository.addExam(osId, LocalDate.now().plusDays(10), ExamType.INTERNAL)
        }
        val vm = track(GlobalSearchViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                GlobalSearchScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenSubjects = {},
                    onOpenTasks = {},
                    onOpenNotes = {},
                    onOpenExams = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.subjectTotal == 1 &&
                vm.uiState.value.taskTotal == 1 &&
                vm.uiState.value.noteTotal == 1 &&
                vm.uiState.value.examTotal == 1
        }
        pump(4)
        composeRule.onNodeWithText("Search everything offline").assertIsDisplayed()

        composeRule.onNodeWithText("Search subjects, tasks, notes, exams…").performTextInput("Operating")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.results.totalCount == 4
        }
        pump(4)
        composeRule.onNodeWithText("Teacher A · 4 credits").assertIsDisplayed()
        composeRule.onNodeWithText("OS Lab Record").assertIsDisplayed()
        composeRule.onNodeWithText("Scheduling").assertIsDisplayed()
        composeRule.onNodeWithText("Operating Systems (Internal)").assertIsDisplayed()

        composeRule.onNodeWithText("Tasks (1)").performClick()
        pump(4)
        composeRule.onNodeWithText("OS Lab Record").assertIsDisplayed()
        composeRule.onNodeWithText("Scheduling").assertDoesNotExist()
    }

    @Test
    fun examsAndTasksScreens_openCalendarExportDialog() {
        runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            repository.addExam(s1, LocalDate.now().plusDays(5), ExamType.END_SEM)
            repository.addTask("SQL Worksheet", s1, LocalDate.now().plusDays(1))
        }
        val examsVm = track(ExamsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                ExamsScreen(viewModel = examsVm, onBack = {}, onOpenSubjects = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            examsVm.uiState.value.allExams.size == 1 && examsVm.uiState.value.allTasks.size == 1
        }
        pump(4)
        composeRule.onNodeWithContentDescription("Export to Google Calendar (.ics)").performClick()
        pump(4)
        composeRule.onNodeWithText("Export to Google Calendar").assertIsDisplayed()
        composeRule.onNodeWithText("Exams only (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Exams & tasks (2)").assertIsDisplayed()
    }

    @Test
    fun tasksScreen_opensCalendarExportDialog() {
        runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            repository.addExam(s1, LocalDate.now().plusDays(5), ExamType.INTERNAL)
            repository.addTask("ER Diagram", s1, LocalDate.now().plusDays(1))
        }
        val tasksVm = track(TasksViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                TasksScreen(
                    viewModel = tasksVm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            tasksVm.uiState.value.allTasks.size == 1 && tasksVm.uiState.value.allExams.size == 1
        }
        pump(4)
        composeRule.onNodeWithContentDescription("Export to Google Calendar (.ics)").performClick()
        pump(4)
        composeRule.onNodeWithText("Export to Google Calendar").assertIsDisplayed()
        composeRule.onNodeWithText("Pending tasks only (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Exams & tasks (2)").assertIsDisplayed()
    }

    @Test
    fun timetableScreen_showsSharePngButton() {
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
        pump(4)
        composeRule.onNodeWithContentDescription("Share timetable as PNG").assertIsDisplayed()
    }
}
