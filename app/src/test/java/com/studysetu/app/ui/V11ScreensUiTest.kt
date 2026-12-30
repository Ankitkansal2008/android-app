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
import com.studysetu.app.ui.screens.archive.SemesterArchiveScreen
import com.studysetu.app.ui.screens.archive.SemesterArchiveViewModel
import com.studysetu.app.ui.screens.marks.MarksScreen
import com.studysetu.app.ui.screens.marks.MarksViewModel
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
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
class V11ScreensUiTest {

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
    fun marksScreen_showsEmptyStateThenSubjectMarksAndAverage() {
        val vm = track(MarksViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                MarksScreen(viewModel = vm, onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("No subjects yet", ignoreCase = true).assertIsDisplayed()

        runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            repository.upsertInternalMark(s1, 18.0, 20.0, 16.0, 20.0, 9.0, 10.0)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.items.any { it.subject.name == "DBMS" && it.summary != null }
        }
        pump(4)
        composeRule.onNodeWithText("DBMS").assertIsDisplayed()
        composeRule.onNodeWithText("Total: 43 / 50").assertIsDisplayed()
    }

    @Test
    fun semesterArchiveScreen_showsEmptyStateAndArchiveDialog() {
        runBlocking {
            val s1 = repository.addSubject("OS", "Teacher B", 4)
            repository.upsertInternalMark(s1, 15.0, 20.0, null, 20.0, null, 10.0)
        }
        val vm = track(SemesterArchiveViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SemesterArchiveScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            !vm.uiState.value.isLoading
        }
        pump(4)
        composeRule.onNodeWithText("No archived semesters yet", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Archive current & start new").performClick()
        pump()
        composeRule.onNodeWithText("Archive & Start New").assertIsDisplayed()
        composeRule.onNodeWithText("Keep cumulative GPA history").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_showsBackupRestoreCardAndConfirmDialogOnValidImport() {
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SettingsScreen(viewModel = vm, onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("Backup & Restore").assertIsDisplayed()
        composeRule.onNodeWithText("Export JSON").assertIsDisplayed()
        composeRule.onNodeWithText("Import JSON").assertIsDisplayed()

        // Invalid JSON shows error without confirmation dialog
        vm.validateAndStageRestore("{invalid json")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            !vm.uiState.value.backupState.isBusy
        }
        composeRule.onNodeWithText("Restore backup?").assertDoesNotExist()

        // Valid JSON stages confirmation dialog before overwriting
        val validJson = """{"app":"StudySetu","schemaVersion":1,"exportedAtMillis":1700000000000,"data":{"subjects":[{"id":1,"name":"Math","teacher":"","credits":4,"targetPercentage":75}]}}"""
        vm.validateAndStageRestore(validJson)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.backupState.pendingRestore != null
        }
        pump(4)
        composeRule.onNodeWithText("Restore backup?").assertIsDisplayed()
        composeRule.onNodeWithText("Restore & overwrite").assertIsDisplayed()
    }
}
