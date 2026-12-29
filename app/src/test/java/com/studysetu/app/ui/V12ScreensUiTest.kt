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
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.notes.NotesScreen
import com.studysetu.app.ui.screens.notes.NotesViewModel
import com.studysetu.app.ui.screens.revisions.RevisionsScreen
import com.studysetu.app.ui.screens.revisions.RevisionsViewModel
import com.studysetu.app.ui.screens.study.StudyScreen
import com.studysetu.app.ui.screens.study.StudyViewModel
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
class V12ScreensUiTest {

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
    fun notesScreen_displaysNotesAndFiltersBySearchContent() {
        runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            repository.addSubjectNote(s1, "Normalization", "BCNF removes transitive dependency")
            repository.addSubjectNote(s1, "Transactions", "ACID properties ensure reliability")
        }
        val vm = track(NotesViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                NotesScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.notes.size == 2
        }
        pump(4)
        composeRule.onNodeWithText("Normalization").assertIsDisplayed()
        composeRule.onNodeWithText("Transactions").assertIsDisplayed()

        // Search inside note body
        composeRule.onNodeWithText("Search notes & extracted text…").performTextInput("ACID")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.notes.size == 1
        }
        pump(4)
        composeRule.onNodeWithText("Transactions").assertIsDisplayed()
        composeRule.onNodeWithText("Normalization").assertDoesNotExist()
    }

    @Test
    fun studyScreen_opensCustomTimerDialog() {
        val vm = track(StudyViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                StudyScreen(
                    viewModel = vm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {}
                )
            }
        }
        pump()
        composeRule.onNodeWithText("40/10").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Set custom timer").performClick()
        pump()
        composeRule.onNodeWithText("Custom Timer").assertIsDisplayed()
        composeRule.onNodeWithText("Focus (min)").assertIsDisplayed()
        composeRule.onNodeWithText("Break (min)").assertIsDisplayed()
    }

    @Test
    fun revisionsScreen_opensCustomizeIntervalsDialogAndUpdatesSubtitle() {
        val vm = track(RevisionsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                RevisionsScreen(viewModel = vm, onBack = {}, onOpenSyllabus = {})
            }
        }
        pump()
        composeRule.onNodeWithText("Spaced repetition · 1 / 3 / 7 / 15 days").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Customize revision intervals").performClick()
        pump()
        composeRule.onNodeWithText("Revision Intervals").assertIsDisplayed()
        composeRule.onNodeWithText("Exam sprint").performClick()
        pump()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.intervals == listOf(1, 2, 4, 7)
        }
        pump(4)
        composeRule.onNodeWithText("Spaced repetition · 1 / 2 / 4 / 7 days").assertIsDisplayed()
    }
}
