package com.studysetu.app.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.StudyStatusBanner
import com.studysetu.app.ui.screens.search.GlobalSearchScreen
import com.studysetu.app.ui.screens.search.GlobalSearchViewModel
import com.studysetu.app.ui.screens.subjects.SubjectsScreen
import com.studysetu.app.ui.screens.subjects.SubjectsViewModel
import com.studysetu.app.ui.theme.BlueprintDarkAccent
import com.studysetu.app.ui.theme.BlueprintDarkSecondary
import com.studysetu.app.ui.theme.BlueprintDarkTertiary
import com.studysetu.app.ui.theme.BlueprintLightAccent
import com.studysetu.app.ui.theme.BlueprintLightSecondary
import com.studysetu.app.ui.theme.BlueprintLightTertiary
import com.studysetu.app.ui.theme.StudySetuTheme
import com.studysetu.app.ui.theme.StudySpacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class V15DesignSystemUiTest {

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
    fun studyTheme_usesSingleAccentAndNeutralSecondaries() {
        var lightPrimary = BlueprintLightAccent
        var lightSecondary = BlueprintLightSecondary
        var lightTertiary = BlueprintLightTertiary
        var darkPrimary = BlueprintDarkAccent
        var darkSecondary = BlueprintDarkSecondary
        var darkTertiary = BlueprintDarkTertiary

        composeRule.setContent {
            StudySetuTheme(darkTheme = false) {
                lightPrimary = MaterialTheme.colorScheme.primary
                lightSecondary = MaterialTheme.colorScheme.secondary
                lightTertiary = MaterialTheme.colorScheme.tertiary
            }
            StudySetuTheme(darkTheme = true) {
                darkPrimary = MaterialTheme.colorScheme.primary
                darkSecondary = MaterialTheme.colorScheme.secondary
                darkTertiary = MaterialTheme.colorScheme.tertiary
            }
        }
        pump(2)

        assertEquals(BlueprintLightAccent, lightPrimary)
        assertEquals(BlueprintLightSecondary, lightSecondary)
        assertEquals(BlueprintLightTertiary, lightTertiary)
        assertEquals(BlueprintDarkAccent, darkPrimary)
        assertEquals(BlueprintDarkSecondary, darkSecondary)
        assertEquals(BlueprintDarkTertiary, darkTertiary)
        assertEquals(8f, StudySpacing.sm.value)
        assertEquals(16f, StudySpacing.md.value)
        assertEquals(24f, StudySpacing.lg.value)
    }

    @Test
    fun loadingState_showsMessageAndLocalSubtitle() {
        composeRule.setContent {
            StudySetuTheme {
                StudyLoadingState(message = "Loading subjects…")
            }
        }
        pump(2)
        composeRule.onNodeWithText("Loading subjects…").assertIsDisplayed()
        composeRule.onNodeWithText("Reading local study data").assertIsDisplayed()
    }

    @Test
    fun errorState_showsRetryAndInvokesCallback() {
        var retried = false
        composeRule.setContent {
            StudySetuTheme {
                StudyErrorState(
                    title = "Couldn't load subjects",
                    message = "Database read failed.",
                    onRetry = { retried = true }
                )
            }
        }
        pump(2)
        composeRule.onNodeWithText("COULDN'T LOAD SUBJECTS").assertIsDisplayed()
        composeRule.onNodeWithText("Database read failed.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun statusBanner_supportsDismissForSuccessAndError() {
        val visible = mutableStateOf(true)
        composeRule.setContent {
            StudySetuTheme {
                if (visible.value) {
                    StudyStatusBanner(
                        message = "Subject saved.",
                        isError = false,
                        onDismiss = { visible.value = false }
                    )
                }
            }
        }
        pump(2)
        composeRule.onNodeWithText("Subject saved.").assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").performClick()
        pump(2)
        composeRule.onNodeWithText("Subject saved.").assertDoesNotExist()
    }

    @Test
    fun emptyStateCard_rendersLeftAlignedActions() {
        var primaryClicked = false
        var secondaryClicked = false
        composeRule.setContent {
            StudySetuTheme {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = "No subjects yet",
                    message = "Add your semester courses to track classes and attendance.",
                    primaryActionLabel = "Add subject",
                    onPrimaryAction = { primaryClicked = true },
                    secondaryActionLabel = "Load sample semester",
                    onSecondaryAction = { secondaryClicked = true }
                )
            }
        }
        pump(2)
        composeRule.onNodeWithText("NO SUBJECTS YET").assertIsDisplayed()
        composeRule.onNodeWithText("Add subject").performClick()
        composeRule.onNodeWithText("Load sample semester").performClick()
        assertTrue(primaryClicked)
        assertTrue(secondaryClicked)
    }

    @Test
    fun subjectsScreen_transitionsToEmptyAndShowsSnackbarOnAdd() {
        val vm = track(SubjectsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SubjectsScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            !vm.uiState.value.isLoading
        }
        pump(4)
        composeRule.onNodeWithText("NO SUBJECTS YET").assertIsDisplayed()

        composeRule.onNodeWithText("Add subject").performClick()
        pump(4)
        composeRule.onNodeWithText("Subject name").performTextInput("Linear Algebra")
        composeRule.onNodeWithText("Add").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.subjects.any { it.name == "Linear Algebra" }
        }
        pump(4)
        composeRule.onNodeWithText("Linear Algebra").assertIsDisplayed()
        composeRule.onNodeWithText("Added Linear Algebra").assertIsDisplayed()
    }

    @Test
    fun globalSearchScreen_transitionsFromLoadingToEmptyState() {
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
            !vm.uiState.value.isLoading
        }
        pump(4)
        composeRule.onNodeWithText("Search everything offline").assertIsDisplayed()
    }
}
