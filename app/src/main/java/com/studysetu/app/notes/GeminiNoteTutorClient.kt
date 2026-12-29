package com.studysetu.app.notes

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.studysetu.app.BuildConfig
import com.studysetu.app.chat.ChatApiResult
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

data class NoteTeachTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

object GeminiNoteTutorClient {
    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL
    private const val MAX_NOTE_CONTEXT_CHARS = 12_000
    private const val MAX_HISTORY_TURNS = 10

    suspend fun teachFromNote(
        context: Context,
        subjectName: String,
        noteTitle: String,
        noteSourceText: String,
        images: List<Pair<String, String>>,
        history: List<NoteTeachTurn>,
        target: AiTarget,
        model: String = BuildConfig.GEMINI_MODEL
    ): ChatApiResult = withContext(Dispatchers.IO) {
        if (target is AiTarget.None) return@withContext ChatApiResult.MissingApiKey
        if (!hasInternetConnection(context)) return@withContext ChatApiResult.NoInternet
        if (history.isEmpty()) {
            return@withContext ChatApiResult.ApiError(null, "Type a question or pick an action first.")
        }

        val geminiJson = buildNoteTeachRequestJson(
            subjectName = subjectName,
            noteTitle = noteTitle,
            noteSourceText = noteSourceText,
            images = images,
            history = history
        )
        val bodyJson = when (target) {
            is AiTarget.Proxy -> GeminiApiKeyHelper.buildProxyRequestJson(geminiJson, model).toString()
            else -> geminiJson.toString()
        }

        var connection: HttpURLConnection? = null
        try {
            connection = GeminiApiKeyHelper.openGeminiConnection(
                context = context,
                target = target,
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
                    return@withContext ChatApiResult.DailyLimit
                }
                val message = when (code) {
                    400, 401, 403 -> "Invalid or unauthorized Gemini API key. Check your API key in Settings."
                    404 -> "Gemini model \"$model\" was not found. Check GEMINI_MODEL in local.properties."
                    429 -> "Gemini API quota or rate limit reached. Please wait a moment and try again."
                    in 500..599 -> "Gemini service is temporarily busy. Please try again shortly."
                    else -> extractApiErrorMessage(body) ?: "Gemini API returned HTTP $code."
                }
                return@withContext ChatApiResult.ApiError(code, message)
            }

            val reply = GeminiTimetableParser.extractCandidateText(body)
                ?: return@withContext ChatApiResult.ApiError(null, "Gemini returned an empty answer.")
            ChatApiResult.Success(PlainTextFormatter.cleanMarkdownAndLatex(reply))
        } catch (_: UnknownHostException) {
            ChatApiResult.NoInternet
        } catch (_: SocketTimeoutException) {
            ChatApiResult.ApiError(null, "Connection to Gemini timed out. Check your internet and try again.")
        } catch (e: IOException) {
            ChatApiResult.ApiError(null, e.localizedMessage ?: "Network error while contacting Gemini API.")
        } catch (_: JSONException) {
            ChatApiResult.ApiError(null, "Could not read the Gemini response.")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun buildNoteTeachRequestJson(
        subjectName: String,
        noteTitle: String,
        noteSourceText: String,
        images: List<Pair<String, String>>,
        history: List<NoteTeachTurn>
    ): JSONObject {
        val clippedText = noteSourceText.trim().take(MAX_NOTE_CONTEXT_CHARS)
        val systemText = buildString {
            append("You are StudySetu's tutor teaching an Indian college student directly from their uploaded study note. ")
            append("Subject: $subjectName. Note title: $noteTitle. ")
            append("Ground every answer, explanation, and summary primarily in the provided note text and any attached note pages/images. ")
            append("If the student asks something that is not covered in the note, briefly mention that it is not in the note and then give a short helpful answer. ")
            append(PlainTextFormatter.PLAIN_TEXT_AI_RULE)
        }

        // Trim history cleanly so it starts and ends on a user turn.
        var window = history.takeLast(MAX_HISTORY_TURNS)
        while (window.isNotEmpty() && !window.first().isUser) {
            window = window.drop(1)
        }
        while (window.isNotEmpty() && window.last().isUser.not()) {
            window = window.dropLast(1)
        }

        val contents = JSONArray()
        window.forEachIndexed { idx, turn ->
            val role = if (turn.isUser) "user" else "model"
            val parts = JSONArray()
            if (idx == 0 && turn.isUser) {
                val contextHeader = buildString {
                    if (clippedText.isNotBlank()) {
                        append("NOTE CONTENT:\n")
                        append(clippedText)
                        append("\n\n")
                    } else {
                        append("NOTE CONTENT: (Read the attached note page image(s).)\n\n")
                    }
                    append("STUDENT REQUEST:\n")
                    append(turn.text)
                }
                parts.put(JSONObject().put("text", contextHeader))
                images.forEach { (mime, b64) ->
                    parts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", mime)
                                .put("data", b64)
                        )
                    )
                }
            } else {
                parts.put(JSONObject().put("text", turn.text))
            }
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", parts)
            )
        }

        return JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.35))
    }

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
