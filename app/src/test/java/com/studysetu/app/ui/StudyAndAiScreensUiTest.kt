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
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.practice.FlashcardDraft
import com.studysetu.app.practice.QuizQuestionDraft
import com.studysetu.app.ui.screens.analytics.AnalyticsScreen
import com.studysetu.app.ui.screens.analytics.AnalyticsViewModel
import com.studysetu.app.ui.screens.chat.DoubtChatScreen
import com.studysetu.app.ui.screens.chat.DoubtChatViewModel
import com.studysetu.app.ui.screens.practice.FlashcardStudyScreen
import com.studysetu.app.ui.screens.practice.PracticeHubScreen
import com.studysetu.app.ui.screens.practice.PracticeTab
import com.studysetu.app.ui.screens.practice.PracticeViewModel
import com.studysetu.app.ui.screens.practice.QuizPlayScreen
import com.studysetu.app.ui.screens.revisions.RevisionsScreen
import com.studysetu.app.ui.screens.revisions.RevisionsViewModel
import com.studysetu.app.ui.screens.study.StudyScreen
import com.studysetu.app.ui.screens.study.StudyViewModel
import com.studysetu.app.ui.screens.studyplan.StudyPlanScreen
import com.studysetu.app.ui.screens.studyplan.StudyPlanViewModel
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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class StudyAndAiScreensUiTest {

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
            composeRule.onAllNodes(hasText(text, substring = substring, ignoreCase = true), useUnmergedTree = false)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    @Test
    fun studyScreen_timerAndSyllabusAddChapter() {
        runBlocking { repository.addSubject("OS", "Dr A", 4) }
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
        composeRule.onNodeWithText("25/5").assertIsDisplayed()
        composeRule.onNodeWithText("50/10").assertIsDisplayed()
        awaitText("No completed sessions yet")

        composeRule.onNodeWithText("Syllabus").performClick()
        awaitText("No chapters added")
        composeRule.onNodeWithContentDescription("Expand").performClick()
        pumpUi(400L)
        awaitText("Chapter")
        composeRule.onNodeWithText("Chapter").performClick()
        awaitText("Chapter(s)")
        composeRule.onNodeWithText("Chapter(s)").performTextInput("Deadlocks")
        pumpUi()
        composeRule.onNodeWithText("Add").performClick()
        awaitCondition { runBlocking { db.syllabusDao().count() == 1 } }
        awaitText("Deadlocks", substring = true)
    }

    @Test
    fun studyPlanScreen_emptyStateAndDisplaysCleanedSavedSession() {
        val vm = track(StudyPlanViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                StudyPlanScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenSubjects = {}
                )
            }
        }
        composeRule.onNodeWithText("Add subjects first", ignoreCase = true).assertIsDisplayed()

        runBlocking {
            repository.addSubject("OS", "", 4)
            repository.replaceStudyPlan(
                listOf(
                    StudyPlanSessionEntity(
                        dateEpochDay = LocalDate.now().toEpochDay(),
                        subjectName = "OS",
                        topic = "**Deadlocks** $\\rightarrow$ `Banker`",
                        minutes = 60
                    )
                )
            )
        }
        awaitText("Deadlocks → Banker")
    }

    @Test
    fun practiceHubScreen_emptyStatesAndSavedItems() {
        val vm = track(PracticeViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                PracticeHubScreen(
                    viewModel = vm,
                    initialTab = PracticeTab.QUIZZES,
                    onBack = {},
                    onOpenQuiz = {},
                    onOpenDeck = {}
                )
            }
        }
        awaitText("No saved quizzes yet")
        composeRule.onNodeWithText("Flashcards").performClick()
        awaitText("No flashcard decks yet")

        runBlocking {
            repository.saveGeneratedFlashcardDeck(
                "OS",
                "Notes",
                listOf(FlashcardDraft("CPU", "Central Processing Unit"))
            )
        }
        awaitText("OS", substring = true)
    }

    @Test
    fun quizPlayScreen_answersAndShowsCleanPlainTextExplanation() {
        val quizId = runBlocking {
            repository.saveGeneratedQuiz(
                subjectName = "DSA",
                chapterName = "Stacks",
                drafts = listOf(
                    QuizQuestionDraft(
                        question = "What is **LIFO**?",
                        options = listOf("Stack", "Queue", "Tree", "Graph"),
                        correctIndex = 0,
                        explanation = "**Stack** pops the *last* item $\\rightarrow$ `top()`."
                    )
                )
            )
        }
        val vm = track(PracticeViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                QuizPlayScreen(quizId = quizId, viewModel = vm, onBack = {})
            }
        }
        awaitText("What is LIFO?")
        composeRule.onNodeWithText("Stack").performClick()
        pumpUi()
        composeRule.onNodeWithText("Finish quiz", substring = true).performClick()
        awaitText("1 / 1", substring = true)
        composeRule.onNodeWithText("All questions (1)").performClick()
        awaitText("Stack pops the last item → top().")
    }

    @Test
    fun flashcardStudyScreen_flipsAndMarksKnown() {
        val deckId = runBlocking {
            repository.saveGeneratedFlashcardDeck(
                subjectName = "OS",
                sourceLabel = "Process States",
                drafts = listOf(FlashcardDraft("PCB", "Process Control Block"))
            )
        }
        val vm = track(PracticeViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                FlashcardStudyScreen(deckId = deckId, viewModel = vm, onBack = {})
            }
        }
        awaitText("PCB")
        composeRule.onNodeWithText("PCB").performClick()
        pumpUi(600L)
        awaitText("Process Control Block")
        composeRule.onNodeWithText("Known").performClick()
        awaitText("1/1 known", substring = true)
    }

    @Test
    fun revisionsScreen_emptyStateAndScheduledCards() {
        val vm = track(RevisionsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                RevisionsScreen(viewModel = vm, onBack = {}, onOpenSyllabus = {})
            }
        }
        awaitText("No revisions scheduled yet")

        runBlocking {
            val subjectId = repository.addSubject("OS", "", 4)
            val chapterId = repository.addSyllabusChapter(subjectId, "Scheduling")
            repository.setSyllabusChapterDone(chapterId, true)
        }
        awaitText("Upcoming")
        awaitText("Scheduling")
    }

    @Test
    fun analyticsScreen_rendersSummaryAndCharts() {
        val vm = track(AnalyticsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                AnalyticsScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.onNodeWithText("Analytics", ignoreCase = true).assertIsDisplayed()
        awaitText("Study hours per subject", substring = true)
        awaitText("Attendance trend", substring = true)
        awaitText("Chapters completed", substring = true)
        awaitText("Quiz scores", substring = true)
    }

    @Test
    fun doubtChatScreen_emptyStateAndCleanedAiBubble() {
        val vm = track(DoubtChatViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                DoubtChatScreen(viewModel = vm, onBack = {})
            }
        }
        composeRule.onNodeWithText("Ask your AI study tutor").assertIsDisplayed()
        composeRule.onNodeWithText("Explain Deadlock simply").assertIsDisplayed()

        runBlocking {
            repository.addChatMessage(ChatRole.USER, "What is paging?", "OS")
            repository.addChatMessage(
                ChatRole.MODEL,
                "**Paging** maps logical $\\rightarrow$ physical `frames`.",
                "OS"
            )
        }
        awaitText("What is paging?")
        awaitText("Paging maps logical → physical frames.")
    }
}
