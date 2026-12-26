package com.studysetu.app.settings

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import com.studysetu.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

enum class ApiKeySource {
    SAVED,
    BUILD_CONFIG,
    NONE
}

sealed class AiTarget {
    data class DirectGemini(val apiKey: String) : AiTarget()
    data class Proxy(val url: String, val token: String = "") : AiTarget()
    data object None : AiTarget()
}

sealed class ApiKeyTestResult {
    data object Valid : ApiKeyTestResult()
    data class InvalidKey(val message: String = "Invalid key") : ApiKeyTestResult()
    data object NoInternet : ApiKeyTestResult()
    data class Error(val message: String) : ApiKeyTestResult()
}

object GeminiApiKeyHelper {
    const val MISSING_API_KEY_MESSAGE = "Add your API key in Settings"
    const val DAILY_LIMIT_CODE = "DAILY_LIMIT"
    const val DAILY_LIMIT_MESSAGE =
        "Aaj ki free AI limit khatam ho gayi. Apni free key daalo Settings me (2 min)"
    const val AI_STUDIO_KEY_URL = "https://aistudio.google.com/apikey"

    internal const val DEFAULT_ENDPOINT_BASE_URL =
        "https://generativelanguage.googleapis.com/v1beta/models"

    internal var endpointBaseUrl: String = DEFAULT_ENDPOINT_BASE_URL

    /**
     * AI call order:
     * (a) Saved key in Settings -> call Gemini directly with that key.
     * (b) Else if AI_PROXY_URL is set -> call the Cloudflare Worker proxy with X-Device-Id.
     * (dev fallback) Else if BuildConfig.GEMINI_API_KEY is set -> call Gemini directly.
     * (c) Else -> AiTarget.None (show "Add your API key in Settings").
     */
    fun resolveAiTarget(
        savedKey: String,
        proxyUrl: String = BuildConfig.AI_PROXY_URL,
        proxyToken: String = BuildConfig.AI_PROXY_TOKEN,
        buildConfigKey: String = BuildConfig.GEMINI_API_KEY
    ): AiTarget {
        val trimmedSaved = savedKey.trim()
        if (trimmedSaved.isNotEmpty()) return AiTarget.DirectGemini(trimmedSaved)

        val trimmedProxy = proxyUrl.trim()
        if (trimmedProxy.isNotEmpty()) return AiTarget.Proxy(trimmedProxy, proxyToken.trim())

        val trimmedBuildKey = buildConfigKey.trim()
        if (trimmedBuildKey.isNotEmpty()) return AiTarget.DirectGemini(trimmedBuildKey)

        return AiTarget.None
    }

    /**
     * Prefers the user-saved key; falls back to BuildConfig.GEMINI_API_KEY when empty.
     */
    fun resolveEffectiveKey(
        savedKey: String,
        buildConfigKey: String = BuildConfig.GEMINI_API_KEY
    ): String {
        val trimmedSaved = savedKey.trim()
        if (trimmedSaved.isNotEmpty()) return trimmedSaved
        return buildConfigKey.trim()
    }

    fun resolveKeySource(
        savedKey: String,
        buildConfigKey: String = BuildConfig.GEMINI_API_KEY
    ): ApiKeySource = when {
        savedKey.trim().isNotEmpty() -> ApiKeySource.SAVED
        buildConfigKey.trim().isNotEmpty() -> ApiKeySource.BUILD_CONFIG
        else -> ApiKeySource.NONE
    }

    fun buildProxyGenerateUrl(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.endsWith("/generate")) clean else "$clean/generate"
    }

    /**
     * Adapts a Gemini generateContent JSON body into the Worker's /generate contract.
     * Sends both rich Gemini fields (`contents`, `systemInstruction`, `generationConfig`) and
     * top-level `prompt` + `model` so simple and multimodal requests both work cleanly.
     */
    fun buildProxyRequestJson(geminiBody: JSONObject, model: String): JSONObject {
        val payload = JSONObject()
        payload.put("model", model)

        val contents = geminiBody.optJSONArray("contents")
        if (contents != null) {
            payload.put("contents", contents)
            val firstText = extractFirstTextPart(contents)
            if (firstText.isNotEmpty()) {
                payload.put("prompt", firstText)
            }
        } else if (geminiBody.has("prompt")) {
            payload.put("prompt", geminiBody.optString("prompt"))
        }

        geminiBody.optJSONObject("systemInstruction")?.let {
            payload.put("systemInstruction", it)
        }
        geminiBody.optJSONObject("generationConfig")?.let {
            payload.put("generationConfig", it)
        }
        return payload
    }

    private fun extractFirstTextPart(contents: JSONArray): String {
        for (i in 0 until contents.length()) {
            val parts = contents.optJSONObject(i)?.optJSONArray("parts") ?: continue
            for (j in 0 until parts.length()) {
                val text = parts.optJSONObject(j)?.optString("text").orEmpty()
                if (text.isNotBlank()) return text
            }
        }
        return ""
    }

    fun isDailyLimitResponse(statusCode: Int, responseBody: String): Boolean {
        if (statusCode != 429) return false
        return try {
            val json = JSONObject(responseBody)
            val nestedCode = json.optJSONObject("error")?.optString("code").orEmpty()
            val topCode = json.optString("code").orEmpty()
            nestedCode.equals(DAILY_LIMIT_CODE, ignoreCase = true) ||
                topCode.equals(DAILY_LIMIT_CODE, ignoreCase = true)
        } catch (_: Exception) {
            responseBody.contains(DAILY_LIMIT_CODE, ignoreCase = true)
        }
    }

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val raw = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ).orEmpty().trim()
        return raw.ifEmpty { "unknown-device" }
    }

    fun openGeminiConnection(
        context: Context,
        target: AiTarget,
        model: String,
        directBaseUrl: String,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 45_000
    ): HttpURLConnection {
        val endpoint = when (target) {
            is AiTarget.DirectGemini -> "$directBaseUrl/${model}:generateContent"
            is AiTarget.Proxy -> buildProxyGenerateUrl(target.url)
            AiTarget.None -> error("AI target is not configured")
        }

        return (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            when (target) {
                is AiTarget.DirectGemini -> {
                    setRequestProperty("x-goog-api-key", target.apiKey)
                }
                is AiTarget.Proxy -> {
                    setRequestProperty("X-Device-Id", getDeviceId(context))
                    if (target.token.isNotBlank()) {
                        setRequestProperty("X-Proxy-Token", target.token)
                        setRequestProperty("Authorization", "Bearer ${target.token}")
                    }
                }
                AiTarget.None -> Unit
            }
        }
    }

    /**
     * Sends a tiny generateContent request to verify the key without ever logging it or putting
     * it in the URL.
     */
    suspend fun testApiKey(
        context: Context,
        apiKey: String,
        model: String = BuildConfig.GEMINI_MODEL
    ): ApiKeyTestResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext ApiKeyTestResult.InvalidKey(MISSING_API_KEY_MESSAGE)
        }
        if (!hasInternetConnection(context)) {
            return@withContext ApiKeyTestResult.NoInternet
        }

        val bodyJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "Reply OK"))
                    )
                )
            )
            put("generationConfig", JSONObject().put("maxOutputTokens", 8))
        }.toString()

        var connection: HttpURLConnection? = null
        try {
            connection = openGeminiConnection(
                context = context,
                target = AiTarget.DirectGemini(trimmedKey),
                model = model,
                directBaseUrl = endpointBaseUrl,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 20_000
            )

            connection.outputStream.use { os ->
                os.write(bodyJson.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            when {
                code in 200..299 -> ApiKeyTestResult.Valid
                code == 400 || code == 401 || code == 403 -> ApiKeyTestResult.InvalidKey("Invalid key")
                code == 404 -> ApiKeyTestResult.Error("Configured Gemini model \"$model\" was not found.")
                code == 429 -> ApiKeyTestResult.Error("Quota or rate limit reached. Try again shortly.")
                code in 500..599 -> ApiKeyTestResult.Error("Gemini service is temporarily busy. Try again shortly.")
                else -> {
                    val safeHint = extractSafeErrorStatus(body)
                    ApiKeyTestResult.Error(
                        if (safeHint != null) "Request failed (HTTP $code: $safeHint)."
                        else "Request failed (HTTP $code)."
                    )
                }
            }
        } catch (_: UnknownHostException) {
            ApiKeyTestResult.NoInternet
        } catch (_: SocketTimeoutException) {
            ApiKeyTestResult.Error("Connection timed out. Check your internet and try again.")
        } catch (_: IOException) {
            ApiKeyTestResult.Error("Network error while checking the key.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractSafeErrorStatus(body: String): String? {
        return try {
            val status = JSONObject(body).optJSONObject("error")?.optString("status").orEmpty().trim()
            status.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun hasInternetConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
