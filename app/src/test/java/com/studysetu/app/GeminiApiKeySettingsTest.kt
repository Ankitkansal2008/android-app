package com.studysetu.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.GeminiApiKeyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeminiApiKeySettingsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun resolveEffectiveKey_prefersSavedKeyThenBuildConfigThenEmpty() {
        assertEquals(
            "saved-key",
            GeminiApiKeyHelper.resolveEffectiveKey(savedKey = "  saved-key  ", buildConfigKey = "build-key")
        )
        assertEquals(
            "build-key",
            GeminiApiKeyHelper.resolveEffectiveKey(savedKey = "   ", buildConfigKey = "  build-key ")
        )
        assertEquals(
            "",
            GeminiApiKeyHelper.resolveEffectiveKey(savedKey = "", buildConfigKey = "")
        )
    }

    @Test
    fun resolveKeySource_returnsExpectedSource() {
        assertEquals(
            ApiKeySource.SAVED,
            GeminiApiKeyHelper.resolveKeySource(savedKey = "saved-key", buildConfigKey = "build-key")
        )
        assertEquals(
            ApiKeySource.BUILD_CONFIG,
            GeminiApiKeyHelper.resolveKeySource(savedKey = "", buildConfigKey = "build-key")
        )
        assertEquals(
            ApiKeySource.NONE,
            GeminiApiKeyHelper.resolveKeySource(savedKey = " ", buildConfigKey = " ")
        )
    }

    @Test
    fun resolveAiTarget_followsFallbackOrder() {
        // (a) Saved key always wins over proxy and BuildConfig
        assertEquals(
            AiTarget.DirectGemini("saved-key"),
            GeminiApiKeyHelper.resolveAiTarget(
                savedKey = "  saved-key ",
                proxyUrl = "https://proxy.example.com",
                proxyToken = "tok",
                buildConfigKey = "build-key"
            )
        )

        // (b) No saved key + proxy URL set -> use Cloudflare Worker proxy
        assertEquals(
            AiTarget.Proxy("https://proxy.example.com", "tok"),
            GeminiApiKeyHelper.resolveAiTarget(
                savedKey = "   ",
                proxyUrl = "  https://proxy.example.com  ",
                proxyToken = " tok ",
                buildConfigKey = "build-key"
            )
        )

        // (dev fallback) No saved key, no proxy, BuildConfig key set -> direct Gemini
        assertEquals(
            AiTarget.DirectGemini("build-key"),
            GeminiApiKeyHelper.resolveAiTarget(
                savedKey = "",
                proxyUrl = "",
                proxyToken = "",
                buildConfigKey = "build-key"
            )
        )

        // (c) Nothing configured -> AiTarget.None ("Add your API key in Settings")
        assertEquals(
            AiTarget.None,
            GeminiApiKeyHelper.resolveAiTarget(
                savedKey = "",
                proxyUrl = "",
                proxyToken = "",
                buildConfigKey = ""
            )
        )
    }

    @Test
    fun buildProxyGenerateUrl_handlesTrailingSlashAndExistingPath() {
        assertEquals(
            "https://proxy.example.com/generate",
            GeminiApiKeyHelper.buildProxyGenerateUrl("https://proxy.example.com")
        )
        assertEquals(
            "https://proxy.example.com/generate",
            GeminiApiKeyHelper.buildProxyGenerateUrl("https://proxy.example.com/")
        )
        assertEquals(
            "https://proxy.example.com/generate",
            GeminiApiKeyHelper.buildProxyGenerateUrl("https://proxy.example.com/generate")
        )
    }

    @Test
    fun isDailyLimitResponse_detectsOnly429DailyLimit() {
        assertTrue(
            GeminiApiKeyHelper.isDailyLimitResponse(
                429,
                """{"error":{"code":"DAILY_LIMIT","message":"limit hit"}}"""
            )
        )
        assertTrue(
            GeminiApiKeyHelper.isDailyLimitResponse(
                429,
                """{"code":"DAILY_LIMIT"}"""
            )
        )
        assertFalse(
            GeminiApiKeyHelper.isDailyLimitResponse(
                429,
                """{"error":{"code":"RESOURCE_EXHAUSTED","message":"quota"}}"""
            )
        )
        assertFalse(
            GeminiApiKeyHelper.isDailyLimitResponse(
                500,
                """{"error":{"code":"DAILY_LIMIT"}}"""
            )
        )
    }

    @Test
    fun studyPreferences_persistsSavedKeyAndFallsBackAfterClear() {
        val prefs = StudyPreferences(context)
        assertEquals("", prefs.customGeminiApiKey.value)
        assertEquals("fallback-key", prefs.getEffectiveGeminiApiKey(buildConfigKey = "fallback-key"))
        assertEquals(
            AiTarget.Proxy("https://worker.example.com", "secret-tok"),
            prefs.resolveAiTarget(
                proxyUrl = "https://worker.example.com",
                proxyToken = "secret-tok",
                buildConfigKey = ""
            )
        )
        assertEquals(
            AiTarget.None,
            prefs.resolveAiTarget(proxyUrl = "", proxyToken = "", buildConfigKey = "")
        )

        prefs.setGeminiApiKey("  user-key-123  ")
        assertEquals(
            AiTarget.DirectGemini("user-key-123"),
            prefs.resolveAiTarget(
                proxyUrl = "https://worker.example.com",
                proxyToken = "secret-tok",
                buildConfigKey = "fallback-key"
            )
        )

        // Re-read from SharedPreferences via a fresh instance to verify persistence
        val reloaded = StudyPreferences(context)
        assertEquals("user-key-123", reloaded.customGeminiApiKey.value)

        reloaded.clearGeminiApiKey()
        assertEquals("", reloaded.customGeminiApiKey.value)
        assertEquals(
            AiTarget.Proxy("https://worker.example.com", "secret-tok"),
            reloaded.resolveAiTarget(
                proxyUrl = "https://worker.example.com",
                proxyToken = "secret-tok",
                buildConfigKey = ""
            )
        )
    }

    @Test
    fun messages_matchExactUserPrompt() {
        assertEquals("Add your API key in Settings", GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE)
        assertEquals(
            "Aaj ki free AI limit khatam ho gayi. Apni free key daalo Settings me (2 min)",
            GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE
        )
    }
}
