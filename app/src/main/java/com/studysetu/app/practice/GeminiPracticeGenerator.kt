package com.studysetu.app.practice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.studysetu.app.BuildConfig
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.importer.GeminiTimetableParser
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.util.PlainTextFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class PracticeResult<out T> {
    data class Success<T>(val data: T) : PracticeResult<T>()
    data object MissingApiKey : PracticeResult<Nothing>()
    data object DailyLimit : PracticeResult<Nothing>()
    data object NoInternet : PracticeResult<Nothing>()
    data class ApiError(val statusCode: Int?, val message: String) : PracticeResult<Nothing>()
    data class ParseError(val message: String) : PracticeResult<Nothing>()
}

data class QuizQuestionDraft(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class FlashcardDraft(
    val front: String,
    val back: String
)

object GeminiPracticeGenerator {

    fun isApiKeyConfigured(apiKey: String = BuildConfig.GEMINI_API_KEY): Boolean =
        apiKey.isNotBlank()

    suspend fun generateQuiz(
        context: Context,
        subjectName: String,
        chapterName: String,
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        model: String = BuildConfig.GEMINI_MODEL,
        target: AiTarget? = null,
        notesText: String = "",
        images: List<Pair<String, String>> = emptyList()
    ): PracticeResult<List<QuizQuestionDraft>> = withContext(Dispatchers.IO) {
        val effectiveTarget = target ?: if (apiKey.isNotBlank()) {
            AiTarget.DirectGemini(apiKey.trim())
        } else {
            AiTarget.None
        }
        if (effectiveTarget is AiTarget.None) return@withContext PracticeResult.MissingApiKey
        if (!hasInternetConnection(context)) return@withContext PracticeResult.NoInternet

        val requestJson = buildQuizRequestJson(subjectName, chapterName, notesText, images)
        when (val raw = executeGeminiPost(context, requestJson, effectiveTarget, model)) {
            is PracticeResult.Success -> {
                try {
                    val questions = parseQuizJson(raw.data)
                    if (questions.isEmpty()) {
                        PracticeResult.ParseError("Gemini did not return valid MCQs. Please try again.")
                    } else {
                        PracticeResult.Success(questions.take(5))
                    }
                } catch (_: IllegalArgumentException) {
                    PracticeResult.ParseError("Could not parse the generated quiz JSON.")
                }
            }

            is PracticeResult.ApiError -> raw
            PracticeResult.MissingApiKey -> PracticeResult.MissingApiKey
            PracticeResult.DailyLimit -> PracticeResult.DailyLimit
            PracticeResult.NoInternet -> PracticeResult.NoInternet
            is PracticeResult.ParseError -> raw
        }
    }

    suspend fun generateFlashcards(
        context: Context,
        subjectName: String,
        topicOrNotes: String,
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        model: String = BuildConfig.GEMINI_MODEL,
        target: AiTarget? = null,
        images: List<Pair<String, String>> = emptyList()
    ): PracticeResult<List<FlashcardDraft>> = withContext(Dispatchers.IO) {
        val effectiveTarget = target ?: if (apiKey.isNotBlank()) {
            AiTarget.DirectGemini(apiKey.trim())
        } else {
            AiTarget.None
        }
        if (effectiveTarget is AiTarget.None) return@withContext PracticeResult.MissingApiKey
        if (!hasInternetConnection(context)) return@withContext PracticeResult.NoInternet

        val requestJson = buildFlashcardsRequestJson(subjectName, topicOrNotes, images)
        when (val raw = executeGeminiPost(context, requestJson, effectiveTarget, model)) {
            is PracticeResult.Success -> {
                try {
                    val cards = parseFlashcardsJson(raw.data)
                    if (cards.isEmpty()) {
                        PracticeResult.ParseError("Gemini did not return valid flashcards. Please try again.")
                    } else {
                        PracticeResult.Success(cards.take(10))
                    }
                } catch (_: IllegalArgumentException) {
                    PracticeResult.ParseError("Could not parse the generated flashcards JSON.")
                }
            }

            is PracticeResult.ApiError -> raw
            PracticeResult.MissingApiKey -> PracticeResult.MissingApiKey
            PracticeResult.DailyLimit -> PracticeResult.DailyLimit
            PracticeResult.NoInternet -> PracticeResult.NoInternet
            is PracticeResult.ParseError -> raw
        }
    }

    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL

    private fun executeGeminiPost(
        context: Context,
        bodyJson: JSONObject,
        target: AiTarget,
        model: String
    ): PracticeResult<String> {
        val serializedBody = when (target) {
            is AiTarget.Proxy -> GeminiApiKeyHelper.buildProxyRequestJson(bodyJson, model).toString()
            else -> bodyJson.toString()
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = GeminiApiKeyHelper.openGeminiConnection(
                context = context,
                target = target,
                model = model,
                directBaseUrl = endpointBaseUrl,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 45_000
            )

            connection.outputStream.use { os ->
                os.write(serializedBody.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                if (GeminiApiKeyHelper.isDailyLimitResponse(code, body)) {
                    return PracticeResult.DailyLimit
                }
                val message = when (code) {
                    400, 401, 403 -> "Invalid or unauthorized Gemini API key. Check your API key in Settings."
                    404 -> "Gemini model \"$model\" was not found. Check GEMINI_MODEL in local.properties."
                    429 -> "Gemini API quota or rate limit reached. Please wait a moment and try again."
                    in 500..599 -> "Gemini service is temporarily busy. Please try again shortly."
                    else -> extractApiErrorMessage(body) ?: "Gemini API returned HTTP $code."
                }
                return PracticeResult.ApiError(code, message)
            }

            val text = GeminiTimetableParser.extractCandidateText(body)
                ?: return PracticeResult.ParseError("Gemini returned an empty response.")
            PracticeResult.Success(text)
        } catch (_: UnknownHostException) {
            PracticeResult.NoInternet
        } catch (_: SocketTimeoutException) {
            PracticeResult.ApiError(null, "Connection to Gemini timed out. Check your internet and try again.")
        } catch (e: IOException) {
            PracticeResult.ApiError(null, e.localizedMessage ?: "Network error while contacting Gemini API.")
        } catch (_: JSONException) {
            PracticeResult.ParseError("Could not read the Gemini response.")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun buildQuizRequestJson(
        subjectName: String,
        chapterName: String,
        notesText: String = "",
        images: List<Pair<String, String>> = emptyList()
    ): JSONObject {
        val target = buildString {
            if (chapterName.isNotBlank()) {
                append("Subject: $subjectName\nChapter / Topic: $chapterName")
            } else {
                append("Subject: $subjectName (cover core concepts from the subject)")
            }
            if (notesText.isNotBlank()) {
                append("\n\nNOTES:\n${notesText.take(8_000)}")
            }
            if (images.isNotEmpty()) {
                append("\n\nUse the attached note image(s) / document page(s) as the primary source for the questions.")
            }
        }

        val prompt = """
            Generate exactly 5 multiple-choice exam practice questions (MCQs) for an Indian college student.
            Return ONLY a strict JSON array of objects matching this exact schema:
            [{"question":"...","options":["Option A","Option B","Option C","Option D"],"correctIndex":0,"explanation":"Brief explanation of why the answer is correct."}]

            Rules:
            - Exactly 5 questions.
            - Each "options" array must contain exactly 4 distinct, concise answer strings.
            - "correctIndex" must be an integer from 0 to 3.
            - Keep explanations clear, concise (1–2 sentences), and accurate.
            - ${PlainTextFormatter.PLAIN_TEXT_AI_RULE}

            $target
        """.trimIndent()

        val itemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("question", JSONObject().put("type", "STRING"))
                    put(
                        "options",
                        JSONObject().apply {
                            put("type", "ARRAY")
                            put("items", JSONObject().put("type", "STRING"))
                        }
                    )
                    put("correctIndex", JSONObject().put("type", "INTEGER"))
                    put("explanation", JSONObject().put("type", "STRING"))
                }
            )
            put("required", JSONArray(listOf("question", "options", "correctIndex", "explanation")))
        }

        val parts = JSONArray().put(JSONObject().put("text", prompt)).apply {
            images.forEach { (mime, base64Data) ->
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mime)
                            .put("data", base64Data)
                    )
                )
            }
        }

        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.3)
                    put("responseMimeType", "application/json")
                    put(
                        "responseSchema",
                        JSONObject().apply {
                            put("type", "ARRAY")
                            put("items", itemSchema)
                        }
                    )
                }
            )
        }
    }

    internal fun buildFlashcardsRequestJson(
        subjectName: String,
        topicOrNotes: String,
        images: List<Pair<String, String>> = emptyList()
    ): JSONObject {
        val contextLine = if (subjectName.isNotBlank()) "Subject: $subjectName\n" else ""
        val imageHint = if (images.isNotEmpty()) {
            "\nAlso read the attached note image(s) / document page(s) as a primary source."
        } else {
            ""
        }
        val notesBlock = topicOrNotes.take(8_000)
        val prompt = """
            Generate exactly 10 concise study flashcards for an Indian college student based on the topic or notes below.
            Return ONLY a strict JSON array of objects matching this exact schema:
            [{"front":"Question or key term","back":"Clear, concise answer or definition"}]

            Rules:
            - Exactly 10 flashcards.
            - Keep "front" short (a prompt, term, formula name, or conceptual question).
            - Keep "back" crisp and exam-ready (1–3 short sentences).
            - ${PlainTextFormatter.PLAIN_TEXT_AI_RULE}

            $contextLine$imageHint
            TOPIC OR NOTES:
            $notesBlock
        """.trimIndent()

        val itemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("front", JSONObject().put("type", "STRING"))
                    put("back", JSONObject().put("type", "STRING"))
                }
            )
            put("required", JSONArray(listOf("front", "back")))
        }

        val parts = JSONArray().put(JSONObject().put("text", prompt)).apply {
            images.forEach { (mime, base64Data) ->
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mime)
                            .put("data", base64Data)
                    )
                )
            }
        }

        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.3)
                    put("responseMimeType", "application/json")
                    put(
                        "responseSchema",
                        JSONObject().apply {
                            put("type", "ARRAY")
                            put("items", itemSchema)
                        }
                    )
                }
            )
        }
    }

    /**
     * Pure Kotlin parser usable directly from JVM unit tests.
     */
    fun parseQuizJson(rawText: String): List<QuizQuestionDraft> {
        val cleaned = GeminiTimetableParser.stripCodeFences(rawText)
        val startIdx = cleaned.indexOf('[')
        val endIdx = cleaned.lastIndexOf(']')
        if (startIdx == -1 || endIdx <= startIdx) {
            throw IllegalArgumentException("No JSON array found in quiz response.")
        }

        val items = GeminiTimetableParser.parseJsonObjectArray(cleaned.substring(startIdx, endIdx + 1))
        val parsed = mutableListOf<QuizQuestionDraft>()

        items.forEach { obj ->
            val question = PlainTextFormatter.cleanMarkdownAndLatex(obj["question"].orEmpty())
            val rawOptions = obj["options"].orEmpty()
            val options = parseJsonStringArray(rawOptions)
                .map { PlainTextFormatter.cleanMarkdownAndLatex(it) }
                .filter { it.isNotEmpty() }

            if (question.isEmpty() || options.size < 4) return@forEach

            val rawIndex = obj["correctIndex"]?.trim()?.toDoubleOrNull()?.toInt() ?: 0
            val correctIndex = rawIndex.coerceIn(0, 3)
            val explanation = PlainTextFormatter.cleanMarkdownAndLatex(obj["explanation"].orEmpty())
                .ifEmpty { "Review this concept in your class notes." }

            parsed.add(
                QuizQuestionDraft(
                    question = question,
                    options = options.take(4),
                    correctIndex = correctIndex,
                    explanation = explanation
                )
            )
        }
        return parsed
    }

    /**
     * Pure Kotlin parser usable directly from JVM unit tests.
     */
    fun parseFlashcardsJson(rawText: String): List<FlashcardDraft> {
        val cleaned = GeminiTimetableParser.stripCodeFences(rawText)
        val startIdx = cleaned.indexOf('[')
        val endIdx = cleaned.lastIndexOf(']')
        if (startIdx == -1 || endIdx <= startIdx) {
            throw IllegalArgumentException("No JSON array found in flashcards response.")
        }

        val items = GeminiTimetableParser.parseJsonObjectArray(cleaned.substring(startIdx, endIdx + 1))
        val parsed = mutableListOf<FlashcardDraft>()

        items.forEach { obj ->
            val front = PlainTextFormatter.cleanMarkdownAndLatex(obj["front"].orEmpty())
            val back = PlainTextFormatter.cleanMarkdownAndLatex(obj["back"].orEmpty())
            if (front.isNotEmpty() && back.isNotEmpty()) {
                parsed.add(FlashcardDraft(front = front, back = back))
            }
        }
        return parsed
    }

    /**
     * Zero-dependency parser for a JSON array of strings such as ["A","B","C","D"].
     */
    internal fun parseJsonStringArray(json: String): List<String> {
        val trimmed = json.trim()
        if (!trimmed.startsWith('[') || !trimmed.endsWith(']')) return emptyList()
        var pos = 1
        val result = mutableListOf<String>()

        fun skipWs() {
            while (pos < trimmed.length && trimmed[pos].isWhitespace()) pos++
        }

        fun readQuoted(): String {
            pos++ // skip opening "
            val sb = StringBuilder()
            while (pos < trimmed.length) {
                val c = trimmed[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= trimmed.length) return sb.toString()
                        when (val esc = trimmed[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 <= trimmed.length) {
                                    sb.append(trimmed.substring(pos, pos + 4).toInt(16).toChar())
                                    pos += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        while (pos < trimmed.length) {
            skipWs()
            if (pos >= trimmed.length || trimmed[pos] == ']') break
            if (trimmed[pos] == '"') {
                result.add(readQuoted())
            } else {
                val start = pos
                while (pos < trimmed.length && trimmed[pos] != ',' && trimmed[pos] != ']') pos++
                val token = trimmed.substring(start, pos).trim()
                if (token.isNotEmpty() && token != "null") result.add(token)
            }
            skipWs()
            if (pos < trimmed.length && trimmed[pos] == ',') pos++
        }
        return result
    }

    fun QuizQuestionDraft.toEntity(quizId: Long): QuizQuestionEntity = QuizQuestionEntity(
        quizId = quizId,
        question = question,
        optionA = options[0],
        optionB = options[1],
        optionC = options[2],
        optionD = options[3],
        correctIndex = correctIndex,
        explanation = explanation,
        lastSelectedIndex = null
    )

    fun FlashcardDraft.toEntity(deckId: Long): FlashcardEntity = FlashcardEntity(
        deckId = deckId,
        front = front,
        back = back,
        status = FlashcardStatus.UNSEEN
    )

    fun calculateQuizScore(questions: List<QuizQuestionEntity>, selections: Map<Long, Int>): Int =
        questions.count { q -> selections[q.id] == q.correctIndex }

    private fun extractApiErrorMessage(body: String): String? = try {
        JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    private fun hasInternetConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
