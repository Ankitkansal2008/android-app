package com.studysetu.app.studyplan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.studysetu.app.BuildConfig
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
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
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale

data class StudyPlanSubjectInput(
    val name: String,
    val examDate: LocalDate?,
    val examTypeLabel: String?,
    val chapters: String
)

data class StudyPlanRequest(
    val startDate: LocalDate = LocalDate.now(),
    val daysAvailable: Int,
    val dailyHours: Float,
    val subjects: List<StudyPlanSubjectInput>
)

sealed class StudyPlanResult {
    data class Success(val sessions: List<StudyPlanSessionEntity>) : StudyPlanResult()
    data object MissingApiKey : StudyPlanResult()
    data object DailyLimit : StudyPlanResult()
    data object NoInternet : StudyPlanResult()
    data class ApiError(val statusCode: Int?, val message: String) : StudyPlanResult()
    data class ParseError(val message: String) : StudyPlanResult()
}

object GeminiStudyPlanGenerator {

    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL

    fun isApiKeyConfigured(apiKey: String = BuildConfig.GEMINI_API_KEY): Boolean =
        apiKey.isNotBlank()

    suspend fun generatePlan(
        context: Context,
        request: StudyPlanRequest,
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        model: String = BuildConfig.GEMINI_MODEL,
        target: AiTarget? = null
    ): StudyPlanResult = withContext(Dispatchers.IO) {
        val effectiveTarget = target ?: if (apiKey.isNotBlank()) {
            AiTarget.DirectGemini(apiKey.trim())
        } else {
            AiTarget.None
        }
        if (effectiveTarget is AiTarget.None) {
            return@withContext StudyPlanResult.MissingApiKey
        }
        if (!hasInternetConnection(context)) {
            return@withContext StudyPlanResult.NoInternet
        }

        val geminiJson = buildRequestJson(request)
        val bodyJson = when (effectiveTarget) {
            is AiTarget.Proxy -> GeminiApiKeyHelper.buildProxyRequestJson(geminiJson, model).toString()
            else -> geminiJson.toString()
        }

        var connection: HttpURLConnection? = null
        try {
            connection = GeminiApiKeyHelper.openGeminiConnection(
                context = context,
                target = effectiveTarget,
                model = model,
                directBaseUrl = endpointBaseUrl,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 45_000
            )

            connection.outputStream.use { os ->
                os.write(bodyJson.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                if (GeminiApiKeyHelper.isDailyLimitResponse(code, body)) {
                    return@withContext StudyPlanResult.DailyLimit
                }
                val friendlyMessage = when (code) {
                    400, 401, 403 -> "Invalid or unauthorized Gemini API key. Check your API key in Settings."
                    404 -> "Gemini model \"$model\" was not found. Check GEMINI_MODEL in local.properties."
                    429 -> "Gemini API quota or rate limit reached. Please wait a moment and try again."
                    in 500..599 -> "Gemini service is temporarily busy. Please try again shortly."
                    else -> extractApiErrorMessage(body) ?: "Gemini API returned HTTP $code."
                }
                return@withContext StudyPlanResult.ApiError(code, friendlyMessage)
            }

            val rawJsonArray = GeminiTimetableParser.extractCandidateText(body)
                ?: return@withContext StudyPlanResult.ParseError("Gemini returned an empty response.")

            val sessions = parseStudyPlanJson(rawJsonArray, request.startDate)
            if (sessions.isEmpty()) {
                StudyPlanResult.ParseError("Gemini did not return any valid study sessions. Please try again.")
            } else {
                StudyPlanResult.Success(sessions)
            }
        } catch (_: UnknownHostException) {
            StudyPlanResult.NoInternet
        } catch (_: SocketTimeoutException) {
            StudyPlanResult.ApiError(null, "Connection to Gemini timed out. Check your internet and try again.")
        } catch (e: IOException) {
            StudyPlanResult.ApiError(
                null,
                e.localizedMessage ?: "Network error while contacting Gemini API."
            )
        } catch (e: IllegalArgumentException) {
            StudyPlanResult.ParseError("Could not parse the generated study plan as JSON.")
        } catch (e: JSONException) {
            StudyPlanResult.ParseError("Could not read the Gemini response.")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun buildRequestJson(request: StudyPlanRequest): JSONObject {
        val dailyMinutes = (request.dailyHours * 60).toInt().coerceAtLeast(30)
        val endDate = request.startDate.plusDays((request.daysAvailable - 1).coerceAtLeast(0).toLong())

        val subjectsBlock = request.subjects.joinToString("\n") { s ->
            val examPart = if (s.examDate != null) {
                val typeText = s.examTypeLabel?.let { " ($it)" }.orEmpty()
                "Exam: ${s.examDate}$typeText"
            } else {
                "Exam: none scheduled"
            }
            val chaptersPart = if (s.chapters.isNotBlank()) s.chapters.trim() else "General syllabus & revision"
            "- ${s.name} | $examPart | Chapters/Topics: $chaptersPart"
        }

        val prompt = """
            Create a practical, realistic day-by-day college exam study plan for an Indian student.
            Return ONLY a strict JSON array of objects matching this exact schema:
            [{"date":"2026-01-15","subject":"Data Structures","topic":"Binary Trees & Traversals","minutes":90}]

            Constraints:
            - Start date: ${request.startDate} (inclusive)
            - End date: $endDate (inclusive, ${request.daysAvailable} days total)
            - Target daily study total: approximately $dailyMinutes minutes per day (split into focused 30–120 minute sessions; never exceed $dailyMinutes minutes on a single day).
            - Prioritize subjects with earlier exams so revision happens before each exam date. Do not schedule a subject after its exam date if an exam date is provided.
            - Break each subject's chapters into concrete, actionable topics plus a short revision/practice session near the exam.
            - "date" must be ISO format "YYYY-MM-DD".
            - "minutes" must be a positive integer.
            - ${PlainTextFormatter.PLAIN_TEXT_AI_RULE}

            SUBJECTS:
            $subjectsBlock
        """.trimIndent()

        val itemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("date", JSONObject().put("type", "STRING"))
                    put("subject", JSONObject().put("type", "STRING"))
                    put("topic", JSONObject().put("type", "STRING"))
                    put("minutes", JSONObject().put("type", "INTEGER"))
                }
            )
            put("required", JSONArray(listOf("date", "subject", "topic", "minutes")))
        }

        val responseSchema = JSONObject().apply {
            put("type", "ARRAY")
            put("items", itemSchema)
        }

        return JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                }
            )
        }
    }

    /**
     * Pure Kotlin parser usable directly from JVM unit tests (reuses
     * GeminiTimetableParser's zero-dependency JSON object array parser).
     */
    fun parseStudyPlanJson(
        rawText: String,
        fallbackStartDate: LocalDate = LocalDate.now()
    ): List<StudyPlanSessionEntity> {
        val cleaned = GeminiTimetableParser.stripCodeFences(rawText)
        val startIdx = cleaned.indexOf('[')
        val endIdx = cleaned.lastIndexOf(']')
        if (startIdx == -1 || endIdx <= startIdx) {
            throw IllegalArgumentException("No JSON array found in study plan response.")
        }
        val items = GeminiTimetableParser.parseJsonObjectArray(cleaned.substring(startIdx, endIdx + 1))

        val nowMillis = System.currentTimeMillis()
        val sessions = mutableListOf<StudyPlanSessionEntity>()

        items.forEachIndexed { idx, obj ->
            val subject = PlainTextFormatter.cleanMarkdownAndLatex(obj["subject"].orEmpty())
            val topic = PlainTextFormatter.cleanMarkdownAndLatex(obj["topic"].orEmpty())
            if (subject.isEmpty() || topic.isEmpty()) return@forEachIndexed

            val date = parsePlanDate(obj["date"].orEmpty(), fallbackStartDate, idx) ?: return@forEachIndexed
            val parsedMinutes = obj["minutes"]?.trim()?.toDoubleOrNull()?.toInt() ?: 60
            val minutes = parsedMinutes.coerceIn(10, 480)

            sessions.add(
                StudyPlanSessionEntity(
                    dateEpochDay = date.toEpochDay(),
                    subjectName = subject,
                    topic = topic,
                    minutes = minutes,
                    isDone = false,
                    createdAtMillis = nowMillis + idx
                )
            )
        }

        return sessions.sortedWith(compareBy({ it.dateEpochDay }, { it.createdAtMillis }))
    }

    internal fun parsePlanDate(
        raw: String,
        fallbackStartDate: LocalDate,
        fallbackIndex: Int
    ): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Standard ISO YYYY-MM-DD (also handles YYYY-MM-DDTHH:mm...)
        val isoCandidate = trimmed.take(10)
        try {
            return LocalDate.parse(isoCandidate)
        } catch (_: DateTimeParseException) {
            // Fall through to check "Day N" format
        }

        val dayMatch = Regex("""^DAY\s*(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (dayMatch != null) {
            val dayNum = dayMatch.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: (fallbackIndex + 1)
            return fallbackStartDate.plusDays((dayNum - 1).toLong())
        }

        return null
    }

    fun formatMinutesCompact(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hrs = safe / 60
        val mins = safe % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }

    fun formatHoursSliderLabel(hours: Float): String {
        val rounded = (hours * 2f).toInt() / 2f
        return if (rounded % 1f == 0f) {
            String.format(Locale.ENGLISH, "%d hr/day", rounded.toInt())
        } else {
            String.format(Locale.ENGLISH, "%.1f hr/day", rounded)
        }
    }

    private fun extractApiErrorMessage(body: String): String? {
        return try {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasInternetConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
