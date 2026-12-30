package com.studysetu.app.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.practice.QuizQuestionDraft
import com.studysetu.app.ui.screens.attendance.AttendanceScreen
import com.studysetu.app.ui.screens.attendance.AttendanceViewModel
import com.studysetu.app.ui.screens.chat.DoubtChatScreen
import com.studysetu.app.ui.screens.chat.DoubtChatViewModel
import com.studysetu.app.ui.screens.exams.ExamsScreen
import com.studysetu.app.ui.screens.exams.ExamsViewModel
import com.studysetu.app.ui.screens.gpa.GpaScreen
import com.studysetu.app.ui.screens.gpa.GpaViewModel
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.practice.PracticeViewModel
import com.studysetu.app.ui.screens.practice.QuizPlayScreen
import com.studysetu.app.ui.screens.study.StudyScreen
import com.studysetu.app.ui.screens.study.StudyViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel
import com.studysetu.app.ui.theme.StudySetuTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotsTest {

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

        runBlocking { repository.loadSampleSemester() }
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

    private fun awaitText(text: String, substring: Boolean = false, timeoutMs: Long = 3_000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            pumpUi(60L)
            val found = composeRule.onAllNodes(hasText(text, substring = substring, ignoreCase = true), useUnmergedTree = false)
                .fetchSemanticsNodes()
                .isNotEmpty()
            if (found) {
                pumpUi(200L)
                return
            }
            Thread.sleep(20)
        }
        pumpUi(100L)
        assertTrue(
            "Timed out waiting for text: $text",
            composeRule.onAllNodes(hasText(text, substring = substring, ignoreCase = true), useUnmergedTree = false)
                .fetchSemanticsNodes()
                .isNotEmpty()
        )
    }

    private fun capture(name: String) {
        pumpUi(250L)
        val outDir = java.io.File(
            System.getProperty("roborazzi.output.dir")?.takeIf { it.isNotBlank() }
                ?: "../screenshots"
        )
        outDir.mkdirs()
        composeRule.onRoot().captureRoboImage(
            filePath = java.io.File(outDir, "$name.png").path
        )
    }

    @Test
    fun captureHome() {
        // Use the upcoming Monday if today is Sunday so today's classes are populated in the shot
        val now = LocalDate.now()
        val shotDate = if (now.dayOfWeek == DayOfWeek.SUNDAY) now.plusDays(1) else now
        val vm = track(HomeViewModel(repository, today = shotDate))
        composeRule.setContent {
            StudySetuTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        }
        awaitText("Today's Classes")
        awaitText("Data Structures & Algorithms", substring = true)
        capture("home")
    }

    @Test
    fun captureTimetable() {
        val vm = track(TimetableViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        awaitText("Timetable")
        // Ensure Monday is selected so classes are visible even when run on Sunday
        composeRule.onNodeWithText("Mon").performClick()
        awaitText("Data Structures & Algorithms", substring = true)
        capture("timetable")
    }

    @Test
    fun captureAttendance() {
        val vm = track(AttendanceViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        }
        awaitText("Overall Attendance", substring = true)
        awaitText("Data Structures & Algorithms", substring = true)
        capture("attendance")
    }

    @Test
    fun captureExams() {
        val vm = track(ExamsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                ExamsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenSubjects = {}
                )
            }
        }
        awaitText("Data Structures & Algorithms", substring = true)
        awaitText("days", substring = true)
        capture("exams")
    }

    @Test
    fun captureStudy() {
        val vm = track(StudyViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        }
        awaitText("25/5")
        awaitText("50/10")
        awaitText("3-day streak", substring = true)
        capture("study")
    }

    @Test
    fun captureQuiz() {
        val quizId = runBlocking {
            repository.saveGeneratedQuiz(
                subjectName = "Data Structures & Algorithms",
                chapterName = "Trees & Binary Search Trees",
                drafts = listOf(
                    QuizQuestionDraft(
                        question = "What is the average time complexity of searching for a key in a balanced Binary Search Tree (BST)?",
                        options = listOf("O(1)", "O(log n)", "O(n)", "O(n log n)"),
                        correctIndex = 1,
                        explanation = "Each comparison halves the remaining subtree in a balanced BST, giving O(log n) search time."
                    ),
                    QuizQuestionDraft(
                        question = "Which traversal of a BST visits all nodes in sorted ascending order?",
                        options = listOf("Preorder", "Inorder", "Postorder", "Level order"),
                        correctIndex = 1,
                        explanation = "Inorder visits left subtree → root → right subtree."
                    ),
                    QuizQuestionDraft(
                        question = "What is the maximum number of nodes at level k (root is level 0) of a binary tree?",
                        options = listOf("k", "2k", "2^k", "2^(k+1) - 1"),
                        correctIndex = 2,
                        explanation = "Each level doubles the possible nodes: 2^k."
                    ),
                    QuizQuestionDraft(
                        question = "Which data structure is used for Breadth-First Traversal of a tree?",
                        options = listOf("Stack", "Queue", "Priority Queue", "Linked List"),
                        correctIndex = 1,
                        explanation = "BFS explores level by level using a FIFO Queue."
                    ),
                    QuizQuestionDraft(
                        question = "What is the worst-case height of an unbalanced BST with n nodes?",
                        options = listOf("O(log n)", "O(sqrt n)", "O(n)", "O(n^2)"),
                        correctIndex = 2,
                        explanation = "Inserting sorted elements skews the BST into a linked list of height n - 1."
                    )
                )
            )
        }
        val vm = track(PracticeViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                QuizPlayScreen(
                    quizId = quizId,
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        awaitText("average time complexity", substring = true)
        composeRule.onNodeWithText("O(log n)").performClick()
        capture("quiz")
    }

    @Test
    fun captureDoubtChat() {
        runBlocking {
            repository.addChatMessage(
                role = ChatRole.USER,
                content = "What is the difference between a process and a thread?",
                subjectTag = "Operating Systems"
            )
            repository.addChatMessage(
                role = ChatRole.MODEL,
                content = "1. A process is an independent program in execution with its own memory space.\n" +
                    "2. A thread is the smallest unit of CPU execution inside a process.\n" +
                    "3. Threads of the same process share code, data, and open files, so switching between them is faster → lower overhead than process switching.",
                subjectTag = "Operating Systems"
            )
            repository.addChatMessage(
                role = ChatRole.USER,
                content = "Give me a quick real-world example.",
                subjectTag = "Operating Systems"
            )
            repository.addChatMessage(
                role = ChatRole.MODEL,
                content = "Think of a web browser:\n" +
                    "1. Each open tab runs as a separate process for isolation.\n" +
                    "2. Inside one tab, separate threads handle rendering, JavaScript, and network downloads simultaneously.",
                subjectTag = "Operating Systems"
            )
        }
        val vm = track(DoubtChatViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                DoubtChatScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        awaitText("process and a thread", substring = true)
        awaitText("Think of a web browser", substring = true)
        capture("doubt_chat")
    }

    @Test
    fun captureSgpa() {
        val vm = track(GpaViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                GpaScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        awaitText("Engineering Mathematics I", substring = true)
        awaitText("CGPA", substring = true)
        capture("sgpa")
    }

    @Test
    fun captureDarkHome() {
        val now = LocalDate.now()
        val shotDate = if (now.dayOfWeek == DayOfWeek.SUNDAY) now.plusDays(1) else now
        val vm = track(HomeViewModel(repository, today = shotDate))
        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        }
        awaitText("Today's Classes")
        awaitText("Data Structures & Algorithms", substring = true)
        capture("dark_home")
    }

    @Test
    fun captureDarkTimetable() {
        val vm = track(TimetableViewModel(repository))
        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        awaitText("Timetable")
        composeRule.onNodeWithText("Mon").performClick()
        awaitText("Data Structures & Algorithms", substring = true)
        capture("dark_timetable")
    }

    @Test
    fun captureDarkAttendance() {
        val vm = track(AttendanceViewModel(repository))
        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
        }
        awaitText("Overall Attendance", substring = true)
        awaitText("Data Structures & Algorithms", substring = true)
        capture("dark_attendance")
    }

    @Test
    fun captureDarkSettings() {
        repository.setThemeMode(com.studysetu.app.data.preferences.ThemeMode.DARK)
        val vm = track(com.studysetu.app.ui.screens.settings.SettingsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                com.studysetu.app.ui.screens.settings.SettingsScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        awaitText("Appearance")
        awaitText("Sound & Haptics")
        capture("dark_settings")
    }
}
