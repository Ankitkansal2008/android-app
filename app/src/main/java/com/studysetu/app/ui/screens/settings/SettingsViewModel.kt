package com.studysetu.app.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupPayload
import com.studysetu.app.backup.BackupSummary
import com.studysetu.app.backup.BackupValidationResult
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.ApiKeyTestResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.sync.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingBackupRestore(
    val payload: BackupPayload,
    val summary: BackupSummary
)

data class BackupUiState(
    val isBusy: Boolean = false,
    val pendingRestore: PendingBackupRestore? = null,
    val message: String? = null,
    val error: String? = null
)

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val savedApiKey: String = "",
    val keySource: ApiKeySource = ApiKeySource.NONE,
    val aiTarget: AiTarget = AiTarget.None,
    val isTestingKey: Boolean = false,
    val testResult: ApiKeyTestResult? = null,
    val syncState: SyncState = SyncState(),
    val backupState: BackupUiState = BackupUiState(),
    val soundEffectsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val appLanguage: com.studysetu.app.data.preferences.AppLanguage = com.studysetu.app.data.preferences.AppLanguage.ENGLISH,
    val appLockEnabled: Boolean = false,
    val appLockBiometricEnabled: Boolean = false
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
    private val backupState = MutableStateFlow(BackupUiState())

    private val baseState = combine(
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
    }

    private val polishPrefs = combine(
        repository.soundEffectsEnabled,
        repository.hapticsEnabled,
        repository.appLanguage
    ) { sound, haptics, language -> Triple(sound, haptics, language) }

    private val lockPrefs = combine(
        repository.appLockEnabled,
        repository.appLockBiometricEnabled
    ) { enabled, bio -> enabled to bio }

    val uiState: StateFlow<SettingsUiState> = combine(
        baseState,
        backupState,
        polishPrefs,
        lockPrefs
    ) { base, backup, polish, lock ->
        base.copy(
            backupState = backup,
            soundEffectsEnabled = polish.first,
            hapticsEnabled = polish.second,
            appLanguage = polish.third,
            appLockEnabled = lock.first,
            appLockBiometricEnabled = lock.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            themeMode = repository.themeMode.value,
            savedApiKey = repository.customGeminiApiKey.value,
            keySource = repository.getGeminiApiKeySource(),
            aiTarget = repository.resolveAiTarget(),
            syncState = repository.syncState?.value ?: SyncState(),
            soundEffectsEnabled = repository.soundEffectsEnabled.value,
            hapticsEnabled = repository.hapticsEnabled.value,
            appLanguage = repository.appLanguage.value,
            appLockEnabled = repository.appLockEnabled.value,
            appLockBiometricEnabled = repository.appLockBiometricEnabled.value
        )
    )

    fun setThemeMode(mode: ThemeMode) {
        repository.setThemeMode(mode)
    }

    fun setAppLanguage(language: com.studysetu.app.data.preferences.AppLanguage) {
        repository.setAppLanguage(language)
    }

    fun setAppLockPin(pin: String) {
        repository.setAppLockPin(pin)
    }

    fun disableAppLock() {
        repository.disableAppLock()
    }

    fun setAppLockBiometricEnabled(enabled: Boolean) {
        repository.setAppLockBiometricEnabled(enabled)
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        repository.setSoundEffectsEnabled(enabled)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        repository.setHapticsEnabled(enabled)
    }

    fun recordBackupCompleted() {
        repository.recordBackupCompleted()
    }

    fun simulateBackupOverdue14Days() {
        repository.simulateBackupOverdue14Days()
    }

    fun deleteCloudAccount() {
        viewModelScope.launch {
            repository.deleteCloudAccount()
        }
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

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportBackupJson()
    }

    fun setBackupBusy(busy: Boolean) {
        backupState.value = backupState.value.copy(isBusy = busy)
    }

    fun reportBackupMessage(message: String) {
        backupState.value = backupState.value.copy(
            isBusy = false,
            message = message,
            error = null
        )
    }

    fun reportBackupError(error: String) {
        backupState.value = backupState.value.copy(
            isBusy = false,
            message = null,
            error = error
        )
    }

    fun validateAndStageRestore(rawJson: String) {
        backupState.value = backupState.value.copy(isBusy = true, message = null, error = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                BackupManager.validateBackupJson(rawJson)
            }
            when (result) {
                is BackupValidationResult.Valid -> {
                    backupState.value = BackupUiState(
                        isBusy = false,
                        pendingRestore = PendingBackupRestore(result.payload, result.summary)
                    )
                }
                is BackupValidationResult.Invalid -> {
                    backupState.value = BackupUiState(
                        isBusy = false,
                        error = "Invalid backup: ${result.reason}"
                    )
                }
            }
        }
    }

    fun confirmPendingRestore() {
        val pending = backupState.value.pendingRestore ?: return
        backupState.value = backupState.value.copy(isBusy = true, pendingRestore = null, error = null)
        viewModelScope.launch {
            try {
                val restored = withContext(Dispatchers.IO) {
                    repository.restoreFromBackup(pending.payload)
                }
                backupState.value = BackupUiState(
                    isBusy = false,
                    message = "Restored ${restored.totalRestored} records (${restored.subjectsCount} subjects, ${restored.archivedSemestersCount} archives)."
                )
            } catch (e: Exception) {
                backupState.value = BackupUiState(
                    isBusy = false,
                    error = "Restore failed: ${e.message ?: "unexpected error"}. Existing data was kept safe."
                )
            }
        }
    }

    fun cancelPendingRestore() {
        backupState.value = backupState.value.copy(pendingRestore = null)
    }

    fun clearBackupMessages() {
        backupState.value = backupState.value.copy(message = null, error = null)
    }
}
