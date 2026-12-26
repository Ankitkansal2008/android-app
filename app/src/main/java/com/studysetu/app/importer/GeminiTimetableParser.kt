package com.studysetu.app.importer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.studysetu.app.BuildConfig
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

sealed class GeminiParseResult {
    data class Success(val drafts: List<ImportedClassDraft>) : GeminiParseResult()
    data object MissingApiKey : GeminiParseResult()
    data object DailyLimit : GeminiParseResult()
    data object NoInternet : GeminiParseResult()
    data object EmptyText : GeminiParseResult()
    data class ApiError(val statusCode: Int?, val message: String) : GeminiParseResult()
    data class ParseError(val message: String, val rawSnippet: String) : GeminiParseResult()
}

data class DayCountMismatch(
    val dayOfWeek: Int,
    val expected: Int,
    val actual: Int
)

data class TimetableImportValidation(
    val dayCounts: Map<Int, Int>,
    val mismatches: List<DayCountMismatch>,
    val blankSubjectDraftIds: Set<Long>,
    val duplicateSlotDraftIds: Set<Long>
) {
    val hasIssues: Boolean
        get() = mismatches.isNotEmpty() ||
            blankSubjectDraftIds.isNotEmpty() ||
            duplicateSlotDraftIds.isNotEmpty()
}

object GeminiTimetableParser {

    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL

    fun isApiKeyConfigured(apiKey: String = BuildConfig.GEMINI_API_KEY): Boolean =
        apiKey.isNotBlank()

    suspend fun parseWithGemini(
        context: Context,
        extractedText: String,
        knownSubjects: List<String> = emptyList(),
        pageImagesBase64: List<String> = emptyList(),
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        model: String = BuildConfig.GEMINI_MODEL,
        target: AiTarget? = null
    ): GeminiParseResult = withContext(Dispatchers.IO) {
        if (extractedText.isBlank() && pageImagesBase64.isEmpty()) {
            return@withContext GeminiParseResult.EmptyText
        }
        val effectiveTarget = target ?: if (apiKey.isNotBlank()) {
            AiTarget.DirectGemini(apiKey.trim())
        } else {
            AiTarget.None
        }
        if (effectiveTarget is AiTarget.None) {
            return@withContext GeminiParseResult.MissingApiKey
        }
        if (!hasInternetConnection(context)) {
            return@withContext GeminiParseResult.NoInternet
        }

        val geminiJson = buildRequestJson(
            extractedText = extractedText,
            knownSubjects = knownSubjects,
            pageImagesBase64 = pageImagesBase64
        )
        val requestBody = when (effectiveTarget) {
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
                os.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                if (GeminiApiKeyHelper.isDailyLimitResponse(code, body)) {
                    return@withContext GeminiParseResult.DailyLimit
                }
                val friendlyMessage = when (code) {
                    400, 401, 403 -> "Invalid or unauthorized Gemini API key. Check your API key in Settings."
                    404 -> "Gemini model \"$model\" was not found. Check GEMINI_MODEL in local.properties."
                    429 -> "Gemini API quota or rate limit reached. Please wait a moment and retry."
                    in 500..599 -> "Gemini service is temporarily busy. Please try again shortly."
                    else -> extractApiErrorMessage(body) ?: "Gemini API returned HTTP $code."
                }
                return@withContext GeminiParseResult.ApiError(code, friendlyMessage)
            }

            val rawJsonArray = extractCandidateText(body)
                ?: return@withContext GeminiParseResult.ParseError(
                    message = "Gemini returned an empty response.",
                    rawSnippet = body.take(240)
                )

            val legend = parseTeacherLegend(extractedText)
            val parsed = parseTimetableJson(rawJsonArray, knownSubjects, legend)
            if (parsed.isEmpty()) {
                GeminiParseResult.ParseError(
                    message = "No valid classes were found in the timetable. Try a clearer photo or add classes manually.",
                    rawSnippet = rawJsonArray.take(240)
                )
            } else {
                GeminiParseResult.Success(parsed)
            }
        } catch (_: UnknownHostException) {
            GeminiParseResult.NoInternet
        } catch (_: SocketTimeoutException) {
            GeminiParseResult.ApiError(null, "Connection to Gemini timed out. Check your internet connection and retry.")
        } catch (e: IOException) {
            GeminiParseResult.ApiError(
                null,
                e.localizedMessage ?: "Network error while contacting Gemini API."
            )
        } catch (e: IllegalArgumentException) {
            GeminiParseResult.ParseError(
                message = "Could not parse the AI response as JSON.",
                rawSnippet = e.localizedMessage.orEmpty()
            )
        } catch (e: JSONException) {
            GeminiParseResult.ParseError(
                message = "Could not parse the AI response as JSON.",
                rawSnippet = e.localizedMessage.orEmpty()
            )
        } finally {
            connection?.disconnect()
        }
    }

    internal fun buildRequestJson(
        extractedText: String,
        knownSubjects: List<String> = emptyList(),
        pageImagesBase64: List<String> = emptyList()
    ): JSONObject {
        val cleanedKnown = knownSubjects
            .map { cleanSubjectName(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { normalizeSubjectKey(it) }

        val knownSubjectsBlock = if (cleanedKnown.isNotEmpty()) {
            """
            Known subjects (use these exact names whenever a cell matches):
            ${cleanedKnown.joinToString("\n") { "- $it" }}
            """.trimIndent()
        } else {
            "Known subjects: none pre-saved yet — use the exact subject codes/names from the timetable grid or legend."
        }

        val detectedLegend = parseTeacherLegend(extractedText)
        val legendBlock = if (detectedLegend.isNotEmpty()) {
            """
            Detected teacher code legend:
            ${detectedLegend.entries.joinToString("\n") { "- ${it.key} = ${it.value}" }}
            """.trimIndent()
        } else {
            "Teacher legend: look for any faculty/teacher code legend on the timetable (for example: TA = Prof. Teacher A, TB = Dr. Teacher B, TC = Ms. Teacher C)."
        }

        val hasImages = pageImagesBase64.isNotEmpty()
        val sourceInstruction = if (hasImages) {
            "The timetable IMAGE(S) are attached — treat the visual table borders, column headers, row times, empty cells, teacher codes, and legend in the image as the PRIMARY source of truth. Use the OCR text below only as a secondary hint."
        } else {
            "Read the OCR grid below (columns separated by \"|\")."
        }

        val prompt = """
            Extract ALL college timetable classes row by row from the timetable table.
            $sourceInstruction
            Return ONLY a strict JSON array of objects matching this exact schema:
            [{"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":"","teacherCode":"TA","teacher":"Prof. Teacher A"}]

            $knownSubjectsBlock

            $legendBlock

            CRITICAL RULES — follow strictly:
            1. Read the table ROW BY ROW using visual column borders:
               - For each time row (e.g. 09:30, 10:30, 11:30, 01:30, 02:30), inspect EVERY day column header in order: Mon, Tue, Wed, Thu, Fri, Sat.
               - Take the class time from the LEFT time column and the weekday strictly from that cell's COLUMN HEADER (if transposed, day from left row and time from column header).
               - If a cell is visually empty / blank / "-" / "<empty>", output NOTHING for that cell. NEVER shift a neighbor column left/right into an empty cell and NEVER invent a class.
               - Skip Sunday, headers, breaks, lunch periods, and legends.
            2. Keep LAB / practical subjects strictly SEPARATE from theory subjects:
               - "SUB1 LAB" / "Subject 1 Lab" is SEPARATE from "SUB1" / "Subject 1".
               - "SUB2 LAB" / "Subject 2 Lab" is SEPARATE from "SUB2" / "Subject 2".
               - Never drop "LAB" / "Lab" from a lab cell, and never add "LAB" to a theory cell.
            3. Teacher codes & full names:
               - Most cells include a 2-4 letter teacher code (e.g. TA, TB, TC, TD).
               - Put the raw code in "teacherCode" and expand it to the full faculty name from the legend in "teacher" (or "" if no teacher code is present).
            4. Time format:
               - "startTime" and "endTime" must be 24-hour "HH:mm".
               - In Indian college timetables, afternoon slots like "01:30" or "02:30" mean "13:30" and "14:30".
               - If only a start time is shown, assume a 1-hour slot for endTime.
               - If a lab spans two consecutive 1-hour rows (e.g. 10:30 and 11:30), emit one entry per row cell unless explicitly marked as a single merged block.
            5. "room" should be the room/lab code, or "" if not listed. Do NOT put teacher codes in "room".
            6. Self-check before returning JSON: count the exact number of non-empty class cells in each column (Mon, Tue, Wed, Thu, Fri, Sat) and verify your JSON array has those exact counts with zero shifted cells.

            OCR TEXT (secondary hint):
            $extractedText
        """.trimIndent()

        val itemSchema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("day", JSONObject().apply {
                        put("type", "STRING")
                        put("enum", JSONArray(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat")))
                    })
                    put("subject", JSONObject().put("type", "STRING"))
                    put("startTime", JSONObject().put("type", "STRING"))
                    put("endTime", JSONObject().put("type", "STRING"))
                    put("room", JSONObject().put("type", "STRING"))
                    put("teacherCode", JSONObject().put("type", "STRING"))
                    put("teacher", JSONObject().put("type", "STRING"))
                }
            )
            put(
                "required",
                JSONArray(listOf("day", "subject", "startTime", "endTime", "room", "teacherCode", "teacher"))
            )
        }

        val responseSchema = JSONObject().apply {
            put("type", "ARRAY")
            put("items", itemSchema)
        }

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            pageImagesBase64.forEach { base64 ->
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", base64)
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
                    put("temperature", 0.0)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                }
            )
        }
    }

    internal fun extractCandidateText(responseBody: String): String? {
        val root = JSONObject(responseBody)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        val buffer = StringBuilder()
        for (i in 0 until parts.length()) {
            val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
            buffer.append(partText)
        }
        return buffer.toString().trim().ifEmpty { null }
    }

    private fun extractApiErrorMessage(body: String): String? {
        return try {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pure Kotlin JSON parser usable directly from JVM unit tests with zero external dependencies.
     * Accepts a raw JSON array (and strips accidental markdown code fences if present).
     * Deduplicates exact (day, start, end, normalized subject) entries, resolves known subjects
     * without merging Lab/Theory, and resolves teacher codes via the provided legend map.
     */
    fun parseTimetableJson(
        rawText: String,
        knownSubjects: List<String> = emptyList(),
        teacherLegend: Map<String, String> = emptyMap()
    ): List<ImportedClassDraft> {
        val cleaned = stripCodeFences(rawText)
        val startIdx = cleaned.indexOf('[')
        val endIdx = cleaned.lastIndexOf(']')
        if (startIdx == -1 || endIdx <= startIdx) {
            throw IllegalArgumentException("No JSON array found in response.")
        }
        val items = parseJsonObjectArray(cleaned.substring(startIdx, endIdx + 1))

        val normalizedLegend = teacherLegend.entries.associate {
            it.key.trim().uppercase(Locale.ENGLISH) to cleanSubjectName(it.value)
        }

        val drafts = mutableListOf<ImportedClassDraft>()
        items.forEachIndexed { i, obj ->
            val dayValue = parseDayOfWeek(obj["day"].orEmpty()) ?: return@forEachIndexed
            val rawSubject = obj["subject"].orEmpty()
            val subject = resolveCanonicalSubjectName(rawSubject, knownSubjects)
            if (subject.isEmpty()) return@forEachIndexed
            if (isEmptySlotToken(subject)) return@forEachIndexed

            val startMinutes = parseTimeToMinutes(obj["startTime"].orEmpty()) ?: return@forEachIndexed
            val rawEnd = parseTimeToMinutes(obj["endTime"].orEmpty())
            val endMinutes = when {
                rawEnd != null && rawEnd > startMinutes -> rawEnd
                else -> (startMinutes + 60).coerceAtMost(23 * 60 + 59)
            }
            val room = obj["room"].orEmpty().trim().let {
                if (it.equals("null", ignoreCase = true) || isEmptySlotToken(it)) "" else it
            }

            val rawCode = obj["teacherCode"].orEmpty().trim().let {
                if (it.equals("null", ignoreCase = true) || isEmptySlotToken(it)) "" else it.uppercase(Locale.ENGLISH)
            }
            val rawTeacher = obj["teacher"].orEmpty().trim().let {
                if (it.equals("null", ignoreCase = true) || isEmptySlotToken(it)) "" else cleanSubjectName(it)
            }
            val resolvedTeacher = resolveTeacherName(rawTeacher, rawCode, normalizedLegend)

            drafts.add(
                ImportedClassDraft(
                    draftId = (i + 1).toLong(),
                    dayOfWeek = dayValue,
                    subjectName = subject,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    room = room,
                    teacher = resolvedTeacher,
                    teacherCode = rawCode,
                    selected = true
                )
            )
        }

        return deduplicateDrafts(drafts)
            .sortedWith(compareBy({ it.dayOfWeek }, { it.startMinutes }, { it.subjectName }))
    }

    /**
     * Extracts teacher code -> full name pairs from OCR legend text
     * (e.g. "TA = Prof. Teacher A", "TB - Dr. Teacher B", "TC: Ms. Teacher C").
     */
    fun parseTeacherLegend(text: String): Map<String, String> {
        if (text.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        val pairRegex = Regex(
            """\b([A-Z]{2,4})\s*[=:\-]\s*((?:Dr\.?|Ms\.?|Mr\.?|Mrs\.?|Prof\.?)\s+[A-Za-z][A-Za-z.\s]{1,36}?)(?=\s*(?:[,;|/\n]|\b[A-Z]{2,4}\s*[=:\-]|$))"""
        )
        pairRegex.findAll(text).forEach { match ->
            val code = match.groupValues[1].trim().uppercase(Locale.ENGLISH)
            val name = cleanSubjectName(match.groupValues[2]).trimEnd(',', '.', ';', '|', '-')
            if (code.length in 2..4 && name.length >= 3) {
                result[code] = name
            }
        }
        return result
    }

    fun resolveTeacherName(
        rawTeacher: String,
        rawCode: String,
        legend: Map<String, String>
    ): String {
        val normalizedLegend = legend.entries.associate {
            it.key.trim().uppercase(Locale.ENGLISH) to cleanSubjectName(it.value)
        }
        val codeUpper = rawCode.trim().uppercase(Locale.ENGLISH)
        val teacherClean = cleanSubjectName(rawTeacher)
        val teacherUpper = teacherClean.uppercase(Locale.ENGLISH)

        return when {
            codeUpper.isNotEmpty() && normalizedLegend.containsKey(codeUpper) ->
                normalizedLegend[codeUpper].orEmpty()
            teacherUpper.isNotEmpty() && normalizedLegend.containsKey(teacherUpper) ->
                normalizedLegend[teacherUpper].orEmpty()
            teacherClean.isNotEmpty() -> teacherClean
            else -> codeUpper
        }
    }

    fun cleanSubjectName(raw: String): String =
        raw.trim().replace(Regex("""\s+"""), " ")

    fun normalizeSubjectKey(raw: String): String =
        cleanSubjectName(raw).lowercase(Locale.ENGLISH)

    /**
     * Resolves a raw subject string against existing subjects using exact normalized equality,
     * preserving LAB/practical subjects as distinct from theory subjects.
     */
    fun resolveCanonicalSubjectName(
        rawName: String,
        knownSubjects: List<String> = emptyList()
    ): String {
        val cleaned = cleanSubjectName(rawName)
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return ""
        val key = normalizeSubjectKey(cleaned)
        val match = knownSubjects.firstOrNull { normalizeSubjectKey(it) == key }
        return if (match != null) cleanSubjectName(match) else cleaned
    }

    fun isEmptySlotToken(raw: String): Boolean {
        val norm = raw.trim().lowercase(Locale.ENGLISH)
        return norm.isEmpty() ||
            norm == "-" ||
            norm == "--" ||
            norm == "—" ||
            norm == "none" ||
            norm == "empty" ||
            norm == "<empty>" ||
            norm == "n/a" ||
            norm == "na" ||
            norm == "nil" ||
            norm == "free" ||
            norm == "lunch" ||
            norm == "break"
    }

    fun deduplicateDrafts(drafts: List<ImportedClassDraft>): List<ImportedClassDraft> {
        val seen = linkedMapOf<String, ImportedClassDraft>()
        drafts.forEach { draft ->
            val key = "${draft.dayOfWeek}|${draft.startMinutes}|${draft.endMinutes}|${normalizeSubjectKey(draft.subjectName)}"
            val existing = seen[key]
            if (existing == null || (existing.room.isBlank() && draft.room.isNotBlank())) {
                seen[key] = draft
            }
        }
        return seen.values.toList()
    }

    fun countClassesPerDay(drafts: List<ImportedClassDraft>): Map<Int, Int> {
        val counts = (1..6).associateWith { 0 }.toMutableMap()
        drafts.filter { it.selected && it.subjectName.isNotBlank() && it.dayOfWeek in 1..6 }
            .forEach { draft ->
                counts[draft.dayOfWeek] = (counts[draft.dayOfWeek] ?: 0) + 1
            }
        return counts
    }

    fun validateImportedDrafts(
        drafts: List<ImportedClassDraft>,
        expectedPerDay: Map<Int, Int>? = null
    ): TimetableImportValidation {
        val dayCounts = countClassesPerDay(drafts)
        val blankIds = drafts
            .filter { it.selected && cleanSubjectName(it.subjectName).isEmpty() }
            .map { it.draftId }
            .toSet()

        val slotGroups = drafts
            .filter { it.selected && it.dayOfWeek in 1..6 }
            .groupBy { "${it.dayOfWeek}|${it.startMinutes}" }
        val duplicateSlotIds = slotGroups.values
            .filter { it.size > 1 }
            .flatten()
            .map { it.draftId }
            .toSet()

        val mismatches = if (expectedPerDay == null) {
            emptyList()
        } else {
            (1..6).mapNotNull { day ->
                val expected = expectedPerDay[day] ?: return@mapNotNull null
                val actual = dayCounts[day] ?: 0
                if (actual != expected) DayCountMismatch(day, expected, actual) else null
            }
        }

        return TimetableImportValidation(
            dayCounts = dayCounts,
            mismatches = mismatches,
            blankSubjectDraftIds = blankIds,
            duplicateSlotDraftIds = duplicateSlotIds
        )
    }

    fun formatDayCountsSummary(counts: Map<Int, Int>): String {
        val labels = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat")
        return labels.joinToString(" · ") { (day, label) -> "$label ${counts[day] ?: 0}" }
    }

    /**
     * Lightweight strict JSON parser for an array of flat objects, supporting
     * strings with escapes, unicode escapes, numbers, booleans, and null.
     */
    internal fun parseJsonObjectArray(json: String): List<Map<String, String>> {
        var pos = 0
        fun skipWs() {
            while (pos < json.length && json[pos].isWhitespace()) pos++
        }
        fun parseString(): String {
            if (pos >= json.length || json[pos] != '"') {
                throw IllegalArgumentException("Expected '\"' at index $pos")
            }
            pos++
            val sb = StringBuilder()
            while (pos < json.length) {
                val ch = json[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= json.length) throw IllegalArgumentException("Incomplete escape")
                        when (val esc = json[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > json.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = json.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }
        fun skipNested(openChar: Char, closeChar: Char) {
            var depth = 0
            while (pos < json.length) {
                val c = json[pos]
                if (c == '"') {
                    parseString()
                    continue
                }
                pos++
                if (c == openChar) depth++
                else if (c == closeChar) {
                    depth--
                    if (depth == 0) return
                }
            }
            throw IllegalArgumentException("Unterminated nested value")
        }
        fun parseValueAsString(): String {
            skipWs()
            if (pos >= json.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (json[pos]) {
                '"' -> parseString()
                '{' -> {
                    val start = pos
                    skipNested('{', '}')
                    json.substring(start, pos)
                }
                '[' -> {
                    val start = pos
                    skipNested('[', ']')
                    json.substring(start, pos)
                }
                else -> {
                    val start = pos
                    while (pos < json.length && json[pos] != ',' && json[pos] != '}' && json[pos] != ']') {
                        pos++
                    }
                    val token = json.substring(start, pos).trim()
                    if (token == "null") "" else token
                }
            }
        }
        fun parseObject(): Map<String, String> {
            skipWs()
            if (pos >= json.length || json[pos] != '{') {
                throw IllegalArgumentException("Expected '{' at index $pos")
            }
            pos++
            val map = mutableMapOf<String, String>()
            skipWs()
            if (pos < json.length && json[pos] == '}') {
                pos++
                return map
            }
            while (pos < json.length) {
                skipWs()
                val key = parseString()
                skipWs()
                if (pos >= json.length || json[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at index $pos")
                }
                pos++
                map[key] = parseValueAsString()
                skipWs()
                if (pos >= json.length) throw IllegalArgumentException("Unterminated object")
                when (json[pos++]) {
                    ',' -> continue
                    '}' -> return map
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index ${pos - 1}")
                }
            }
            throw IllegalArgumentException("Unterminated object")
        }

        skipWs()
        if (pos >= json.length || json[pos] != '[') {
            throw IllegalArgumentException("Expected '[' at index $pos")
        }
        pos++
        val result = mutableListOf<Map<String, String>>()
        skipWs()
        if (pos < json.length && json[pos] == ']') {
            pos++
            return result
        }
        while (pos < json.length) {
            skipWs()
            if (pos < json.length && json[pos] == '{') {
                result.add(parseObject())
            } else {
                parseValueAsString()
            }
            skipWs()
            if (pos >= json.length) throw IllegalArgumentException("Unterminated array")
            when (json[pos++]) {
                ',' -> continue
                ']' -> return result
                else -> throw IllegalArgumentException("Expected ',' or ']' at index ${pos - 1}")
            }
        }
        throw IllegalArgumentException("Unterminated array")
    }

    fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    fun parseDayOfWeek(raw: String): Int? {
        val normalized = raw.trim().lowercase(Locale.ENGLISH)
        return when {
            normalized.startsWith("mon") -> 1
            normalized.startsWith("tue") -> 2
            normalized.startsWith("wed") -> 3
            normalized.startsWith("thu") -> 4
            normalized.startsWith("fri") -> 5
            normalized.startsWith("sat") -> 6
            else -> null
        }
    }

    fun parseTimeToMinutes(raw: String): Int? {
        val text = raw.trim().uppercase(Locale.ENGLISH).replace('.', ':')
        val match = Regex("""^(\d{1,2}):(\d{2})(?:\s*(AM|PM))?$""").matchEntire(text)
            ?: Regex("""^(\d{1,2})\s*(AM|PM)$""").matchEntire(text)?.let { m ->
                val hour = m.groupValues[1].toIntOrNull() ?: return null
                val amPm = m.groupValues[2]
                return toMinutes(hour, 0, amPm)
            }
            ?: return null

        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        val amPm = match.groupValues[3].ifEmpty { null }
        return toMinutes(hour, minute, amPm)
    }

    private fun toMinutes(rawHour: Int, minute: Int, amPm: String?): Int? {
        if (minute !in 0..59) return null
        val hour24 = if (amPm == null) {
            if (rawHour !in 0..23) return null
            rawHour
        } else {
            if (rawHour !in 1..12) return null
            when {
                amPm == "AM" && rawHour == 12 -> 0
                amPm == "PM" && rawHour != 12 -> rawHour + 12
                else -> rawHour
            }
        }
        return hour24 * 60 + minute
    }

    private fun hasInternetConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
