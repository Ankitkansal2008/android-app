package com.studysetu.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.theme.StudySetuTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class SettingsScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository
    private val activeViewModels = mutableListOf<ViewModel>()

    private lateinit var serverSocket: ServerSocket
    private val running = AtomicBoolean(true)
    @Volatile private var nextStatusCode = 200
    @Volatile private var nextResponseBody = """{"candidates":[{"content":{"parts":[{"text":"OK"}]}}]}"""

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

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

        running.set(true)
        serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true, name = "settings-mock-http") {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                try {
                    client.use { socket ->
                        val input = BufferedInputStream(socket.getInputStream())
                        var contentLength = 0
                        fun readLine(): String {
                            val sb = StringBuilder()
                            while (true) {
                                val b = input.read()
                                if (b == -1 || b == '\n'.code) break
                                if (b != '\r'.code) sb.append(b.toChar())
                            }
                            return sb.toString()
                        }
                        readLine()
                        while (true) {
                            val line = readLine()
                            if (line.isEmpty()) break
                            if (line.lowercase().startsWith("content-length:")) {
                                contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        val buf = ByteArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = input.read(buf, read, contentLength - read)
                            if (n <= 0) break
                            read += n
                        }
                        val respBytes = nextResponseBody.toByteArray(Charsets.UTF_8)
                        val reason = if (nextStatusCode in 200..299) "OK" else "Error"
                        val head = "HTTP/1.1 $nextStatusCode $reason\r\n" +
                            "Content-Type: application/json; charset=UTF-8\r\n" +
                            "Content-Length: ${respBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        socket.getOutputStream().apply {
                            write(head.toByteArray(Charsets.UTF_8))
                            write(respBytes)
                            flush()
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        GeminiApiKeyHelper.endpointBaseUrl = "http://127.0.0.1:${serverSocket.localPort}/models"
    }

    @After
    fun tearDown() {
        running.set(false)
        try {
            serverSocket.close()
        } catch (_: Exception) {
        }
        GeminiApiKeyHelper.endpointBaseUrl = GeminiApiKeyHelper.DEFAULT_ENDPOINT_BASE_URL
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

    private fun awaitCondition(timeoutMs: Long = 4_000L, condition: () -> Boolean) {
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
    fun settingsScreen_savesMasksTestsAndClearsApiKey() {
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SettingsScreen(viewModel = vm, onBack = {})
            }
        }

        composeRule.onNodeWithText("Settings", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Gemini API key").assertIsDisplayed()
        composeRule.onNodeWithText("Get a free key from Google AI Studio", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open Google AI Studio").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Show key").assertIsDisplayed()

        composeRule.onNodeWithText("Gemini API key").performTextInput("test-key-abc")
        pumpUi()
        composeRule.onNodeWithText("Save key").performClick()
        awaitCondition { repository.customGeminiApiKey.value == "test-key-abc" }
        awaitText("Using saved key")
        assertEquals("test-key-abc", repository.getEffectiveGeminiApiKey())

        // Test key -> HTTP 200 -> "Key works"
        nextStatusCode = 200
        composeRule.onNodeWithText("Test key").performClick()
        awaitText("Key works")
        awaitText("Test key")

        // Test key -> HTTP 403 -> "Invalid key"
        nextStatusCode = 403
        nextResponseBody = """{"error":{"message":"forbidden","status":"PERMISSION_DENIED"}}"""
        composeRule.onNodeWithText("Test key").performClick()
        awaitText("Invalid key")

        // Clear saved key
        composeRule.onNodeWithText("Clear saved key").performClick()
        awaitCondition { repository.customGeminiApiKey.value.isEmpty() }

        // Ensure text field cleared cleanly
        composeRule.onNodeWithText("Gemini API key").performTextClearance()
        pumpUi()
    }
}
