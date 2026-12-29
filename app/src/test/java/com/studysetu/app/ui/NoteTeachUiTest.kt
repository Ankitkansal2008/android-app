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
import com.studysetu.app.ui.screens.notes.NoteTeachScreen
import com.studysetu.app.ui.screens.notes.NoteTeachViewModel
import com.studysetu.app.ui.screens.notes.NotesScreen
import com.studysetu.app.ui.screens.notes.NotesViewModel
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
class NoteTeachUiTest {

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
    fun notesScreen_uploadFirstControlsAndExtractedTextPreview() {
        var teachNoteId: Long? = null
        runBlocking {
            val s1 = repository.addSubject("Computer Networks", "Teacher B", 4)
            val noteId = repository.addSubjectNote(s1, "OSI Model", "", extractedText = "Seven layers from Physical to Application.")
            repository.addNoteAttachment(
                noteId = noteId,
                displayName = "osi_deck.pptx",
                mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                localPath = "/tmp/osi_deck.pptx",
                sizeBytes = 8192,
                extractedText = "Seven layers from Physical to Application."
            )
        }
        val vm = track(NotesViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                NotesScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenNoteTeach = { teachNoteId = it }
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.notes.size == 1 && vm.uiState.value.notes[0].attachments.size == 1
        }
        pump(4)
        composeRule.onNodeWithText("Upload note").assertIsDisplayed()
        composeRule.onNodeWithText("Write text note").assertIsDisplayed()
        composeRule.onNodeWithText("PPTX").assertIsDisplayed()
        composeRule.onNodeWithText("OSI Model").performClick()
        pump(4)
        composeRule.onNodeWithText("Extracted text (42 chars)").assertIsDisplayed()
        composeRule.onNodeWithText("osi_deck.pptx").assertIsDisplayed()
        composeRule.onNodeWithText("AI teach from this note").assertIsDisplayed()
        composeRule.onNodeWithText("AI teach from this note").performClick()
        pump(4)
        assert(teachNoteId != null && teachNoteId!! > 0L)
    }

    @Test
    fun noteTeachScreen_displaysQuickActionsAndPromptInput() {
        val noteId = runBlocking {
            val s1 = repository.addSubject("DBMS", "Teacher A", 4)
            repository.addSubjectNote(s1, "Normalization", "", extractedText = "1NF eliminates repeating groups.")
        }
        val vm = track(NoteTeachViewModel(noteId, repository))
        composeRule.setContent {
            StudySetuTheme {
                NoteTeachScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenQuiz = {},
                    onOpenDeck = {},
                    onOpenSettings = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            pump(2)
            vm.uiState.value.note != null
        }
        pump(4)
        composeRule.onNodeWithText("Normalization").assertIsDisplayed()
        composeRule.onNodeWithText("Explain").assertIsDisplayed()
        composeRule.onNodeWithText("Summarise").assertIsDisplayed()
        composeRule.onNodeWithText("Make quiz").assertIsDisplayed()
        composeRule.onNodeWithText("Make flashcards").assertIsDisplayed()
        composeRule.onNodeWithText("Ask a doubt from this note…").assertIsDisplayed()
    }
}
