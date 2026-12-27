package com.studysetu.app.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.ApiKeyTestResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.sync.SyncState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val savedApiKey: String = "",
    val keySource: ApiKeySource = ApiKeySource.NONE,
    val aiTarget: AiTarget = AiTarget.None,
    val isTestingKey: Boolean = false,
    val testResult: ApiKeyTestResult? = null,
    val syncState: SyncState = SyncState()
) {
    val hasSavedKey: Boolean get() = savedApiKey.isNotBlank()
    val isAnyKeyConfigured: Boolean get() = aiTarget !is AiTarget.None
}

class SettingsViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    private val isTestingKey = MutableStateFlow(false)
    private val testResult = MutableStateFlow<ApiKeyTestResult?>(null)
    private val fallbackSyncState = MutableStateFlow(SyncState())

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.themeMode,
        repository.customGeminiApiKey,
        isTestingKey,
        testResult,
        repository.syncState ?: fallbackSyncState
    ) { mode, saved, testing, result, sync ->
        SettingsUiState(
            themeMode = mode,
            savedApiKey = saved,
            keySource = GeminiApiKeyHelper.resolveKeySource(saved),
            aiTarget = GeminiApiKeyHelper.resolveAiTarget(saved),
            isTestingKey = testing,
            testResult = result,
            syncState = sync
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            themeMode = repository.themeMode.value,
            savedApiKey = repository.customGeminiApiKey.value,
            keySource = repository.getGeminiApiKeySource(),
            aiTarget = repository.resolveAiTarget(),
            syncState = repository.syncState?.value ?: SyncState()
        )
    )

    fun setThemeMode(mode: ThemeMode) {
        repository.setThemeMode(mode)
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            repository.signIn(email, password)
        }
    }

    fun signUp(email: String, password: String) {
        viewModelScope.launch {
            repository.signUp(email, password)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            repository.syncNow()
        }
    }

    fun clearSyncAuthMessages() {
        repository.clearSyncAuthMessages()
    }

    fun saveApiKey(rawKey: String) {
        repository.setGeminiApiKey(rawKey)
        testResult.value = null
    }

    fun clearSavedApiKey() {
        repository.clearGeminiApiKey()
        testResult.value = null
    }

    fun testApiKey(context: Context, candidateKey: String) {
        if (isTestingKey.value) return
        val keyToTest = GeminiApiKeyHelper.resolveEffectiveKey(
            savedKey = candidateKey.trim().ifEmpty { repository.customGeminiApiKey.value }
        )
        if (keyToTest.isEmpty()) {
            testResult.value = ApiKeyTestResult.InvalidKey(GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE)
            return
        }

        val appContext = context.applicationContext
        testResult.value = null
        isTestingKey.value = true
        viewModelScope.launch {
            try {
                testResult.value = GeminiApiKeyHelper.testApiKey(appContext, keyToTest)
            } finally {
                isTestingKey.value = false
            }
        }
    }

    fun clearTestResult() {
        testResult.value = null
    }
}
