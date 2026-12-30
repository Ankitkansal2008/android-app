package com.studysetu.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.notes.NotesScreen
import com.studysetu.app.ui.screens.notes.NotesViewModel
import com.studysetu.app.ui.screens.reminders.RemindersScreen
import com.studysetu.app.ui.screens.reminders.RemindersViewModel
import com.studysetu.app.ui.screens.subjects.SubjectsScreen
import com.studysetu.app.ui.screens.subjects.SubjectsViewModel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class NotesAttachmentsAndReleaseUiTest {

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

    private fun pump(frames: Int = 6) {
        repeat(frames) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun notesDetailDialog_showsAttachmentsAndAiGenerationButtons() {
        runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            val noteId = repository.addSubjectNote(s1, "Indexing", "B+ tree leaf nodes are linked.")
            repository.addNoteAttachment(noteId, "lecture.pdf", "application/pdf", "/tmp/missing.pdf", 4096)
        }
        val vm = track(NotesViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                NotesScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.notes.size == 1 && vm.uiState.value.notes[0].attachments.size == 1
        }
        pump(4)
        composeRule.onNodeWithText("Indexing").performClick()
        pump(4)
        composeRule.onNodeWithText("Attachments (1)").assertIsDisplayed()
        composeRule.onNodeWithText("lecture.pdf").assertIsDisplayed()
        composeRule.onNodeWithText("Attach file").assertIsDisplayed()
        composeRule.onNodeWithText("AI teach from this note").assertIsDisplayed()
        composeRule.onNodeWithText("Generate with AI").assertIsDisplayed()
        composeRule.onNodeWithText("Quiz").assertIsDisplayed()
        composeRule.onNodeWithText("Flashcards").assertIsDisplayed()
    }

    @Test
    fun homeScreen_hidesLoadSampleSemesterWhenDebugControlsDisabled() {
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
                    onOpenTasks = {},
                    showDebugControls = false
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            !vm.uiState.value.isLoading
        }
        pump(4)
        composeRule.onNodeWithText("Add first subject").assertIsDisplayed()
        composeRule.onNodeWithText("Load sample semester").assertDoesNotExist()
    }

    @Test
    fun subjectsScreen_hidesLoadSampleSemesterWhenDebugControlsDisabled() {
        val vm = track(SubjectsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SubjectsScreen(
                    viewModel = vm,
                    onBack = {},
                    showDebugControls = false
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            !vm.uiState.value.isLoading
        }
        pump(4)
        composeRule.onNodeWithText("Add subject").assertIsDisplayed()
        composeRule.onNodeWithText("Load sample semester").assertDoesNotExist()
    }

    @Test
    fun remindersScreen_hidesSendTestNotificationWhenDebugControlsDisabled() {
        val vm = track(RemindersViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                RemindersScreen(
                    viewModel = vm,
                    onBack = {},
                    showDebugControls = false
                )
            }
        }
        pump()
        composeRule.onNodeWithText("Before class starts").assertIsDisplayed()
        composeRule.onNodeWithText("Send test notification").assertDoesNotExist()
    }
}
