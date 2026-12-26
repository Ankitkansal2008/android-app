package com.studysetu.app.chat

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.studysetu.app.BuildConfig
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.importer.GeminiTimetableParser
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.util.PlainTextFormatter
import com.studysetu.app.util.V7Calculators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class ChatApiResult {
    data class Success(val reply: String) : ChatApiResult()
    data object MissingApiKey : ChatApiResult()
    data object DailyLimit : ChatApiResult()
    data object NoInternet : ChatApiResult()
    data class ApiError(val statusCode: Int?, val message: String) : ChatApiResult()
}

object GeminiDoubtChatClient {

    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL

    fun isApiKeyConfigured(apiKey: String = BuildConfig.GEMINI_API_KEY): Boolean =
        apiKey.isNotBlank()

    suspend fun askDoubt(
        context: Context,
        conversationHistory: List<ChatMessageEntity>,
        subjectTag: String,
        apiKey: String = BuildConfig.GEMINI_API_KEY,
        model: String = BuildConfig.GEMINI_MODEL,
        target: AiTarget? = null
    ): ChatApiResult = withContext(Dispatchers.IO) {
        val effectiveTarget = target ?: if (apiKey.isNotBlank()) {
            AiTarget.DirectGemini(apiKey.trim())
        } else {
            AiTarget.None
        }
        if (effectiveTarget is AiTarget.None) return@withContext ChatApiResult.MissingApiKey
        if (!hasInternetConnection(context)) return@withContext ChatApiResult.NoInternet

        val trimmed = V7Calculators.trimChatContext(conversationHistory)
        if (trimmed.isEmpty()) {
            return@withContext ChatApiResult.ApiError(null, "Type a study question first.")
        }

        val geminiJson = buildRequestJson(trimmed, subjectTag)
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
                readTimeoutMs = 40_000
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

    internal fun buildRequestJson(
        messages: List<ChatMessageEntity>,
        subjectTag: String
    ): JSONObject {
        val subjectHint = if (subjectTag.isNotBlank()) {
            " The student is currently asking about: $subjectTag."
        } else {
            ""
        }

        val systemText = "You are StudySetu's friendly, concise tutor for Indian college students." +
            subjectHint +
            " Explain concepts clearly in simple steps and stay focused on exam-ready understanding. " +
            PlainTextFormatter.PLAIN_TEXT_AI_RULE

        val contents = JSONArray()
        messages.forEach { msg ->
            val role = if (msg.role == ChatRole.MODEL) "model" else "user"
            contents.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                }
            )
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemText)))
                }
            )
            put("contents", contents)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.4)
                }
            )
        }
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
