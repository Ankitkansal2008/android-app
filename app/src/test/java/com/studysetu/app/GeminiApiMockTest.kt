package com.studysetu.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.chat.ChatApiResult
import com.studysetu.app.chat.GeminiDoubtChatClient
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.importer.GeminiParseResult
import com.studysetu.app.importer.GeminiTimetableParser
import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.practice.PracticeResult
import com.studysetu.app.settings.ApiKeyTestResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.studyplan.GeminiStudyPlanGenerator
import com.studysetu.app.studyplan.StudyPlanRequest
import com.studysetu.app.studyplan.StudyPlanResult
import com.studysetu.app.studyplan.StudyPlanSubjectInput
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiApiMockTest {

    private lateinit var context: Context
    private lateinit var serverSocket: ServerSocket
    private val running = AtomicBoolean(true)
    @Volatile private var nextStatusCode = 200
    @Volatile private var nextResponseBody = ""
    @Volatile private var lastRequestBody = ""
    @Volatile private var lastRequestLine = ""
    @Volatile private var lastApiKeyHeader = ""
    @Volatile private var lastDeviceIdHeader = ""
    @Volatile private var lastProxyTokenHeader = ""

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        setOnline(true)
        running.set(true)

        serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true, name = "gemini-mock-http") {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                try {
                    client.use { socket ->
                        val input = BufferedInputStream(socket.getInputStream())
                        val headers = mutableMapOf<String, String>()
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

                        lastRequestLine = readLine() // request line
                        while (true) {
                            val line = readLine()
                            if (line.isEmpty()) break
                            val colon = line.indexOf(':')
                            if (colon > 0) {
                                val k = line.substring(0, colon).trim().lowercase()
                                val v = line.substring(colon + 1).trim()
                                headers[k] = v
                                if (k == "content-length") contentLength = v.toIntOrNull() ?: 0
                            }
                        }

                        val bodyBytes = ByteArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = input.read(bodyBytes, read, contentLength - read)
                            if (n <= 0) break
                            read += n
                        }
                        lastRequestBody = String(bodyBytes, 0, read, Charsets.UTF_8)
                        lastApiKeyHeader = headers["x-goog-api-key"].orEmpty()
                        lastDeviceIdHeader = headers["x-device-id"].orEmpty()
                        lastProxyTokenHeader = headers["x-proxy-token"].orEmpty()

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
                    // Ignore client disconnect during teardown
                }
            }
        }

        val baseUrl = "http://127.0.0.1:${serverSocket.localPort}/models"
        GeminiTimetableParser.endpointBaseUrl = baseUrl
        GeminiStudyPlanGenerator.endpointBaseUrl = baseUrl
        GeminiPracticeGenerator.endpointBaseUrl = baseUrl
        GeminiDoubtChatClient.endpointBaseUrl = baseUrl
        GeminiApiKeyHelper.endpointBaseUrl = baseUrl
    }

    @After
    fun tearDown() {
        running.set(false)
        try {
            serverSocket.close()
        } catch (_: Exception) {
        }
        GeminiTimetableParser.endpointBaseUrl = GeminiTimetableParser.DEFAULT_ENDPOINT_BASE_URL
        GeminiStudyPlanGenerator.endpointBaseUrl = GeminiStudyPlanGenerator.DEFAULT_ENDPOINT_BASE_URL
        GeminiPracticeGenerator.endpointBaseUrl = GeminiPracticeGenerator.DEFAULT_ENDPOINT_BASE_URL
        GeminiDoubtChatClient.endpointBaseUrl = GeminiDoubtChatClient.DEFAULT_ENDPOINT_BASE_URL
        GeminiApiKeyHelper.endpointBaseUrl = GeminiApiKeyHelper.DEFAULT_ENDPOINT_BASE_URL
    }

    private fun setOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        val caps = ShadowNetworkCapabilities.newInstance()
        if (online) {
            shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
    }

    private fun wrapCandidateText(text: String): String {
        val escaped = text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""
    }

    @Test
    fun timetableParser_mockSuccessWithImageAndLegend() = runTest {
        val fakeJson = """[{"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":"","teacherCode":"TA","teacher":""}]"""
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText(fakeJson)

        val result = GeminiTimetableParser.parseWithGemini(
            context = context,
            extractedText = "Time | Mon\n09:30 | Subject 1 TA\nTA = Prof. Teacher A",
            knownSubjects = listOf("Subject 1", "Subject 1 Lab"),
            pageImagesBase64 = listOf("ZmFrZQ=="),
            apiKey = "test-key",
            model = "fake-model"
        )

        assertTrue(result is GeminiParseResult.Success)
        val drafts = (result as GeminiParseResult.Success).drafts
        assertEquals(1, drafts.size)
        assertEquals("Subject 1", drafts[0].subjectName)
        assertEquals("Prof. Teacher A", drafts[0].teacher)
        assertEquals("test-key", lastApiKeyHeader)
        assertTrue(lastRequestBody.contains("inlineData"))
        assertTrue(lastRequestBody.contains("Subject 1 Lab"))
    }

    @Test
    fun timetableParser_handlesMissingKeyOfflineAndErrors() = runTest {
        assertEquals(
            GeminiParseResult.MissingApiKey,
            GeminiTimetableParser.parseWithGemini(context, "Mon | Subject 1", apiKey = "")
        )

        setOnline(false)
        assertEquals(
            GeminiParseResult.NoInternet,
            GeminiTimetableParser.parseWithGemini(context, "Mon | Subject 1", apiKey = "k")
        )

        setOnline(true)
        nextStatusCode = 429
        nextResponseBody = """{"error":{"message":"Quota exceeded"}}"""
        val rateLimited = GeminiTimetableParser.parseWithGemini(context, "Mon | Subject 1", apiKey = "k")
        assertTrue(rateLimited is GeminiParseResult.ApiError)
        assertEquals(429, (rateLimited as GeminiParseResult.ApiError).statusCode)

        nextStatusCode = 200
        nextResponseBody = wrapCandidateText("not json at all")
        assertTrue(GeminiTimetableParser.parseWithGemini(context, "Mon | Subject 1", apiKey = "k") is GeminiParseResult.ParseError)
    }

    @Test
    fun studyPlanGenerator_mockSuccessAndPlainTextCleaning() = runTest {
        val fakeJson = """[{"date":"2026-01-15","subject":"**OS**","topic":"Deadlocks $\\rightarrow$ `Banker`","minutes":60}]"""
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText(fakeJson)

        val req = StudyPlanRequest(
            startDate = LocalDate.of(2026, 1, 15),
            daysAvailable = 3,
            dailyHours = 2f,
            subjects = listOf(StudyPlanSubjectInput("OS", LocalDate.of(2026, 1, 19), "End-Sem", "Deadlocks"))
        )
        val result = GeminiStudyPlanGenerator.generatePlan(context, req, apiKey = "plan-key")
        assertTrue(result is StudyPlanResult.Success)
        val sessions = (result as StudyPlanResult.Success).sessions
        assertEquals(1, sessions.size)
        assertEquals("OS", sessions[0].subjectName)
        assertEquals("Deadlocks → Banker", sessions[0].topic)
        assertTrue(lastRequestBody.contains("plain text", ignoreCase = true))

        assertEquals(StudyPlanResult.MissingApiKey, GeminiStudyPlanGenerator.generatePlan(context, req, apiKey = ""))
        setOnline(false)
        assertEquals(StudyPlanResult.NoInternet, GeminiStudyPlanGenerator.generatePlan(context, req, apiKey = "k"))
    }

    @Test
    fun practiceGenerator_mockQuizAndFlashcardsAndErrors() = runTest {
        val fakeQuiz = """[{"question":"What is **LIFO**?","options":["`Stack`","Queue","Tree","Heap"],"correctIndex":0,"explanation":"Pops *last* item $\\rightarrow$ top."}]"""
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText(fakeQuiz)

        val quizResult = GeminiPracticeGenerator.generateQuiz(context, "DSA", "Stacks", apiKey = "quiz-key")
        assertTrue(quizResult is PracticeResult.Success)
        val q = (quizResult as PracticeResult.Success).data.first()
        assertEquals("What is LIFO?", q.question)
        assertEquals("Stack", q.options[0])
        assertEquals("Pops last item → top.", q.explanation)

        val fakeCards = """[{"front":"**FIFO**","back":"First in $\\rightarrow$ first out"}]"""
        nextResponseBody = wrapCandidateText(fakeCards)
        val cardResult = GeminiPracticeGenerator.generateFlashcards(context, "DSA", "Queues", apiKey = "quiz-key")
        assertTrue(cardResult is PracticeResult.Success)
        val c = (cardResult as PracticeResult.Success).data.first()
        assertEquals("FIFO", c.front)
        assertEquals("First in → first out", c.back)

        nextStatusCode = 403
        nextResponseBody = """{"error":{"message":"Forbidden"}}"""
        val err = GeminiPracticeGenerator.generateQuiz(context, "DSA", "Stacks", apiKey = "bad")
        assertTrue(err is PracticeResult.ApiError)
        assertEquals(403, (err as PracticeResult.ApiError).statusCode)

        assertEquals(PracticeResult.MissingApiKey, GeminiPracticeGenerator.generateQuiz(context, "DSA", "", apiKey = ""))
    }

    @Test
    fun doubtChatClient_mockSuccessStripsMarkdownAndSendsPlainTextInstruction() = runTest {
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText("**Deadlock**: P1 $\\rightarrow$ P2 using `lock_a` and *waiting*.")

        val history = listOf(ChatMessageEntity(role = ChatRole.USER, content = "Explain deadlock", subjectTag = "OS"))
        val result = GeminiDoubtChatClient.askDoubt(context, history, "OS", apiKey = "chat-key")

        assertTrue(result is ChatApiResult.Success)
        val reply = (result as ChatApiResult.Success).reply
        assertFalse(reply.contains("**"))
        assertFalse(reply.contains("`"))
        assertFalse(reply.contains("*"))
        assertFalse(reply.contains("rightarrow"))
        assertEquals("Deadlock: P1 → P2 using lock_a and waiting.", reply)
        assertTrue(lastRequestBody.contains("plain text", ignoreCase = true))

        assertEquals(ChatApiResult.MissingApiKey, GeminiDoubtChatClient.askDoubt(context, history, "OS", apiKey = ""))
        setOnline(false)
        assertEquals(ChatApiResult.NoInternet, GeminiDoubtChatClient.askDoubt(context, history, "OS", apiKey = "k"))

        setOnline(true)
        nextStatusCode = 500
        nextResponseBody = """{"error":{"message":"Server error"}}"""
        val serverErr = GeminiDoubtChatClient.askDoubt(context, history, "OS", apiKey = "k")
        assertTrue(serverErr is ChatApiResult.ApiError)
        assertEquals(500, (serverErr as ChatApiResult.ApiError).statusCode)
    }

    @Test
    fun testApiKey_validInvalidOfflineAndNeverExposesKeyInUrlOrError() = runTest {
        val secret = "super-secret-test-key-999"

        // Blank key
        val blank = GeminiApiKeyHelper.testApiKey(context, "   ")
        assertTrue(blank is ApiKeyTestResult.InvalidKey)
        assertEquals(GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE, (blank as ApiKeyTestResult.InvalidKey).message)

        // Valid key -> HTTP 200
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText("OK")
        assertEquals(ApiKeyTestResult.Valid, GeminiApiKeyHelper.testApiKey(context, secret))
        assertEquals(secret, lastApiKeyHeader)
        assertFalse(lastRequestLine.contains(secret))

        // Invalid key -> HTTP 400 / 401 / 403
        for (status in listOf(400, 401, 403)) {
            nextStatusCode = status
            nextResponseBody = """{"error":{"message":"API key $secret is invalid","status":"INVALID_ARGUMENT"}}"""
            val invalid = GeminiApiKeyHelper.testApiKey(context, secret)
            assertTrue(invalid is ApiKeyTestResult.InvalidKey)
            assertEquals("Invalid key", (invalid as ApiKeyTestResult.InvalidKey).message)
            assertFalse((invalid).message.contains(secret))
        }

        // Server error -> Error without leaking key
        nextStatusCode = 503
        nextResponseBody = """{"error":{"message":"Busy for $secret","status":"UNAVAILABLE"}}"""
        val err = GeminiApiKeyHelper.testApiKey(context, secret)
        assertTrue(err is ApiKeyTestResult.Error)
        assertFalse((err as ApiKeyTestResult.Error).message.contains(secret))

        // Offline -> NoInternet
        setOnline(false)
        assertEquals(ApiKeyTestResult.NoInternet, GeminiApiKeyHelper.testApiKey(context, secret))
    }

    @Test
    fun proxyRouting_sendsDeviceIdAndTokenAndHandlesDailyLimitAcrossAllClients() = runTest {
        val proxyUrl = "http://127.0.0.1:${serverSocket.localPort}"
        val proxyTarget = com.studysetu.app.settings.AiTarget.Proxy(proxyUrl, "my-proxy-tok")

        // Success through Worker proxy
        nextStatusCode = 200
        nextResponseBody = wrapCandidateText("Proxy answer works.")
        val history = listOf(ChatMessageEntity(role = ChatRole.USER, content = "Hi", subjectTag = "OS"))
        val ok = GeminiDoubtChatClient.askDoubt(context, history, "OS", target = proxyTarget)
        assertEquals(ChatApiResult.Success("Proxy answer works."), ok)
        assertTrue(lastRequestLine.startsWith("POST /generate "))
        assertTrue(lastDeviceIdHeader.isNotBlank())
        assertEquals("my-proxy-tok", lastProxyTokenHeader)
        assertEquals("", lastApiKeyHeader)
        assertTrue(lastRequestBody.contains("\"model\""))
        assertTrue(lastRequestBody.contains("\"prompt\""))

        // 429 DAILY_LIMIT across all 4 clients
        nextStatusCode = 429
        nextResponseBody = """{"error":{"code":"DAILY_LIMIT","message":"limit reached"}}"""
        assertEquals(
            ChatApiResult.DailyLimit,
            GeminiDoubtChatClient.askDoubt(context, history, "OS", target = proxyTarget)
        )
        assertEquals(
            GeminiParseResult.DailyLimit,
            GeminiTimetableParser.parseWithGemini(context, "Mon 09:30 Subject 1", target = proxyTarget)
        )
        val planReq = StudyPlanRequest(
            startDate = LocalDate.of(2026, 1, 15),
            daysAvailable = 2,
            dailyHours = 2f,
            subjects = listOf(StudyPlanSubjectInput("OS", null, null, "Deadlocks"))
        )
        assertEquals(
            StudyPlanResult.DailyLimit,
            GeminiStudyPlanGenerator.generatePlan(context, planReq, target = proxyTarget)
        )
        assertEquals(
            PracticeResult.DailyLimit,
            GeminiPracticeGenerator.generateQuiz(context, "OS", "Deadlocks", target = proxyTarget)
        )
        assertEquals(
            PracticeResult.DailyLimit,
            GeminiPracticeGenerator.generateFlashcards(context, "OS", "Deadlocks", target = proxyTarget)
        )

        // Plain 429 (non-DAILY_LIMIT) stays ApiError(429)
        nextResponseBody = """{"error":{"code":"RESOURCE_EXHAUSTED","message":"quota"}}"""
        val plain429 = GeminiDoubtChatClient.askDoubt(context, history, "OS", target = proxyTarget)
        assertTrue(plain429 is ChatApiResult.ApiError)
        assertEquals(429, (plain429 as ChatApiResult.ApiError).statusCode)
    }
}
