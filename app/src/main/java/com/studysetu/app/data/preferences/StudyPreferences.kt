package com.studysetu.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.studysetu.app.BuildConfig
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val storageValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorage(raw: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी");

    companion object {
        fun fromStorage(raw: String?): AppLanguage =
            entries.firstOrNull { it.code == raw } ?: ENGLISH
    }
}

data class ReminderSettings(
    val classEnabled: Boolean = true,
    val classLeadMinutes: Int = 15,
    val examEnabled: Boolean = true,
    val examReminderHour: Int = 9,
    val examReminderMinute: Int = 0,
    val taskEnabled: Boolean = true,
    val taskReminderHour: Int = 8,
    val taskReminderMinute: Int = 0,
    val attendanceAlertEnabled: Boolean = true,
    val weeklyReportEnabled: Boolean = true,
    val quickAddNotificationEnabled: Boolean = false
)

class StudyPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _overallTargetPercent = MutableStateFlow(
        prefs.getInt(KEY_OVERALL_TARGET, DEFAULT_TARGET_PERCENT).coerceIn(1, 100)
    )
    val overallTargetPercent: StateFlow<Int> = _overallTargetPercent.asStateFlow()

    private val _reminderSettings = MutableStateFlow(readReminderSettings())
    val reminderSettings: StateFlow<ReminderSettings> = _reminderSettings.asStateFlow()

    private val _customGeminiApiKey = MutableStateFlow(
        prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty().trim()
    )
    val customGeminiApiKey: StateFlow<String> = _customGeminiApiKey.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.storageValue))
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _customPomodoroConfig = MutableStateFlow(readCustomPomodoroConfig())
    val customPomodoroConfig: StateFlow<com.studysetu.app.util.CustomPomodoroConfig> =
        _customPomodoroConfig.asStateFlow()

    private val _revisionIntervals = MutableStateFlow(readRevisionIntervals())
    val revisionIntervals: StateFlow<List<Int>> = _revisionIntervals.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    )
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private val _soundEffectsEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_SOUND_EFFECTS_ENABLED, true)
    )
    val soundEffectsEnabled: StateFlow<Boolean> = _soundEffectsEnabled.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
    )
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _appLanguage = MutableStateFlow(
        AppLanguage.fromStorage(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.ENGLISH.code))
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _lastArchivedTimetableJson = MutableStateFlow(
        prefs.getString(KEY_LAST_ARCHIVED_TIMETABLE_JSON, "[]").orEmpty()
    )
    val lastArchivedTimetableJson: StateFlow<String> = _lastArchivedTimetableJson.asStateFlow()

    private val _streakFreezeAvailable = MutableStateFlow(
        prefs.getBoolean(KEY_STREAK_FREEZE_AVAILABLE, true)
    )
    val streakFreezeAvailable: StateFlow<Boolean> = _streakFreezeAvailable.asStateFlow()

    private val _streakFreezeUsedEpochDay = MutableStateFlow(
        prefs.getLong(KEY_STREAK_FREEZE_USED_DAY, 0L)
    )
    val streakFreezeUsedEpochDay: StateFlow<Long> = _streakFreezeUsedEpochDay.asStateFlow()

    private val _appLockEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)
    )
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    private val _appLockBiometricEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_APP_LOCK_BIOMETRIC_ENABLED, false)
    )
    val appLockBiometricEnabled: StateFlow<Boolean> = _appLockBiometricEnabled.asStateFlow()

    private val _appLockPinHash = MutableStateFlow(
        prefs.getString(KEY_APP_LOCK_PIN_HASH, "").orEmpty()
    )
    val appLockPinHash: StateFlow<String> = _appLockPinHash.asStateFlow()

    private val _appLockPinSalt = MutableStateFlow(
        prefs.getString(KEY_APP_LOCK_PIN_SALT, "").orEmpty()
    )
    val appLockPinSalt: StateFlow<String> = _appLockPinSalt.asStateFlow()

    fun setLastArchivedTimetableJson(json: String) {
        prefs.edit().putString(KEY_LAST_ARCHIVED_TIMETABLE_JSON, json).apply()
        _lastArchivedTimetableJson.value = json
    }

    fun setStreakFreezeAvailable(available: Boolean) {
        prefs.edit().putBoolean(KEY_STREAK_FREEZE_AVAILABLE, available).apply()
        _streakFreezeAvailable.value = available
    }

    fun setStreakFreezeUsedEpochDay(epochDay: Long) {
        prefs.edit().putLong(KEY_STREAK_FREEZE_USED_DAY, epochDay).apply()
        _streakFreezeUsedEpochDay.value = epochDay
    }

    fun setAppLockPin(pin: String) {
        val salt = com.studysetu.app.security.AppLockHelper.generateSalt()
        val hash = com.studysetu.app.security.AppLockHelper.hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_APP_LOCK_PIN_SALT, salt)
            .putString(KEY_APP_LOCK_PIN_HASH, hash)
            .putBoolean(KEY_APP_LOCK_ENABLED, true)
            .apply()
        _appLockPinSalt.value = salt
        _appLockPinHash.value = hash
        _appLockEnabled.value = true
    }

    fun disableAppLock() {
        prefs.edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, false)
            .putBoolean(KEY_APP_LOCK_BIOMETRIC_ENABLED, false)
            .remove(KEY_APP_LOCK_PIN_SALT)
            .remove(KEY_APP_LOCK_PIN_HASH)
            .apply()
        _appLockEnabled.value = false
        _appLockBiometricEnabled.value = false
        _appLockPinSalt.value = ""
        _appLockPinHash.value = ""
    }

    fun setAppLockBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK_BIOMETRIC_ENABLED, enabled).apply()
        _appLockBiometricEnabled.value = enabled
    }

    private val _lastUpdateCheckMillis = MutableStateFlow(
        prefs.getLong(KEY_LAST_UPDATE_CHECK_MILLIS, 0L)
    )
    val lastUpdateCheckMillis: StateFlow<Long> = _lastUpdateCheckMillis.asStateFlow()

    private val _availableUpdate = MutableStateFlow(readAvailableUpdate())
    val availableUpdate: StateFlow<com.studysetu.app.updates.UpdateInfo?> =
        _availableUpdate.asStateFlow()

    private val _dismissedUpdateTag = MutableStateFlow(
        prefs.getString(KEY_DISMISSED_UPDATE_TAG, "").orEmpty()
    )
    val dismissedUpdateTag: StateFlow<String> = _dismissedUpdateTag.asStateFlow()

    private val _lastSeenVersionCode = MutableStateFlow(
        prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)
    )
    val lastSeenVersionCode: StateFlow<Int> = _lastSeenVersionCode.asStateFlow()

    private val _lastBackupAtMillis = MutableStateFlow(
        prefs.getLong(KEY_LAST_BACKUP_AT_MILLIS, 0L)
    )
    val lastBackupAtMillis: StateFlow<Long> = _lastBackupAtMillis.asStateFlow()

    private val _backupSnoozedUntilMillis = MutableStateFlow(
        prefs.getLong(KEY_BACKUP_SNOOZED_UNTIL_MILLIS, 0L)
    )
    val backupSnoozedUntilMillis: StateFlow<Long> = _backupSnoozedUntilMillis.asStateFlow()

    fun setAppLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language.code).apply()
        _appLanguage.value = language
    }

    fun setLastUpdateCheckMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MILLIS, millis).apply()
        _lastUpdateCheckMillis.value = millis
    }

    fun setAvailableUpdate(info: com.studysetu.app.updates.UpdateInfo?) {
        val editor = prefs.edit()
        if (info == null) {
            editor.remove(KEY_AVAILABLE_UPDATE_TAG)
                .remove(KEY_AVAILABLE_UPDATE_URL)
                .remove(KEY_AVAILABLE_UPDATE_NOTES)
        } else {
            editor.putString(KEY_AVAILABLE_UPDATE_TAG, info.latestTag)
                .putString(KEY_AVAILABLE_UPDATE_URL, info.downloadUrl)
                .putString(KEY_AVAILABLE_UPDATE_NOTES, info.releaseNotes)
        }
        editor.apply()
        _availableUpdate.value = info
    }

    fun dismissUpdateTag(tag: String) {
        prefs.edit().putString(KEY_DISMISSED_UPDATE_TAG, tag).apply()
        _dismissedUpdateTag.value = tag
    }

    fun setLastSeenVersionCode(versionCode: Int) {
        prefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode).apply()
        _lastSeenVersionCode.value = versionCode
    }

    fun recordBackupCompleted(millis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_BACKUP_AT_MILLIS, millis)
            .putLong(KEY_BACKUP_SNOOZED_UNTIL_MILLIS, 0L)
            .apply()
        _lastBackupAtMillis.value = millis
        _backupSnoozedUntilMillis.value = 0L
    }

    fun ensureBackupClockStarted(nowMillis: Long = System.currentTimeMillis()) {
        if (_lastBackupAtMillis.value <= 0L) {
            prefs.edit().putLong(KEY_LAST_BACKUP_AT_MILLIS, nowMillis).apply()
            _lastBackupAtMillis.value = nowMillis
        }
    }

    fun snoozeBackupReminder(untilMillis: Long) {
        prefs.edit().putLong(KEY_BACKUP_SNOOZED_UNTIL_MILLIS, untilMillis).apply()
        _backupSnoozedUntilMillis.value = untilMillis
    }

    private fun readAvailableUpdate(): com.studysetu.app.updates.UpdateInfo? {
        val tag = prefs.getString(KEY_AVAILABLE_UPDATE_TAG, "").orEmpty().trim()
        val url = prefs.getString(KEY_AVAILABLE_UPDATE_URL, "").orEmpty().trim()
        if (tag.isEmpty() || url.isEmpty()) return null
        val notes = prefs.getString(KEY_AVAILABLE_UPDATE_NOTES, "").orEmpty()
        return com.studysetu.app.updates.UpdateInfo(tag, url, notes)
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
        _onboardingCompleted.value = completed
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_EFFECTS_ENABLED, enabled).apply()
        _soundEffectsEnabled.value = enabled
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
        _hapticsEnabled.value = enabled
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
        _themeMode.value = mode
    }

    fun setCustomPomodoroConfig(focusMinutes: Int, breakMinutes: Int) {
        val clean = com.studysetu.app.util.CustomPomodoroConfig.validated(focusMinutes, breakMinutes)
        prefs.edit()
            .putInt(KEY_CUSTOM_POMODORO_FOCUS, clean.focusMinutes)
            .putInt(KEY_CUSTOM_POMODORO_BREAK, clean.breakMinutes)
            .apply()
        _customPomodoroConfig.value = clean
    }

    fun setRevisionIntervals(intervals: List<Int>) {
        val clean = com.studysetu.app.util.V7Calculators.parseRevisionIntervals(
            intervals.joinToString(",")
        ) ?: com.studysetu.app.util.V7Calculators.SPACED_REPETITION_INTERVALS
        prefs.edit()
            .putString(KEY_REVISION_INTERVALS, clean.joinToString(","))
            .apply()
        _revisionIntervals.value = clean
    }

    fun resetRevisionIntervals() {
        setRevisionIntervals(com.studysetu.app.util.V7Calculators.SPACED_REPETITION_INTERVALS)
    }

    fun setOverallTargetPercent(target: Int) {
        val clamped = target.coerceIn(1, 100)
        prefs.edit().putInt(KEY_OVERALL_TARGET, clamped).apply()
        _overallTargetPercent.value = clamped
    }

    fun updateReminderSettings(settings: ReminderSettings) {
        prefs.edit()
            .putBoolean(KEY_CLASS_ENABLED, settings.classEnabled)
            .putInt(KEY_CLASS_LEAD_MINUTES, settings.classLeadMinutes.coerceIn(5, 120))
            .putBoolean(KEY_EXAM_ENABLED, settings.examEnabled)
            .putInt(KEY_EXAM_HOUR, settings.examReminderHour.coerceIn(0, 23))
            .putInt(KEY_EXAM_MINUTE, settings.examReminderMinute.coerceIn(0, 59))
            .putBoolean(KEY_TASK_ENABLED, settings.taskEnabled)
            .putInt(KEY_TASK_HOUR, settings.taskReminderHour.coerceIn(0, 23))
            .putInt(KEY_TASK_MINUTE, settings.taskReminderMinute.coerceIn(0, 59))
            .putBoolean(KEY_ATTENDANCE_ALERT_ENABLED, settings.attendanceAlertEnabled)
            .putBoolean(KEY_WEEKLY_REPORT_ENABLED, settings.weeklyReportEnabled)
            .putBoolean(KEY_QUICK_ADD_NOTIF_ENABLED, settings.quickAddNotificationEnabled)
            .apply()
        _reminderSettings.value = readReminderSettings()
    }

    fun setGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        val editor = prefs.edit()
        if (trimmed.isEmpty()) {
            editor.remove(KEY_GEMINI_API_KEY)
        } else {
            editor.putString(KEY_GEMINI_API_KEY, trimmed)
        }
        editor.apply()
        _customGeminiApiKey.value = trimmed
    }

    fun clearGeminiApiKey() {
        setGeminiApiKey("")
    }

    fun getEffectiveGeminiApiKey(buildConfigKey: String = BuildConfig.GEMINI_API_KEY): String =
        GeminiApiKeyHelper.resolveEffectiveKey(_customGeminiApiKey.value, buildConfigKey)

    fun getGeminiApiKeySource(buildConfigKey: String = BuildConfig.GEMINI_API_KEY): ApiKeySource =
        GeminiApiKeyHelper.resolveKeySource(_customGeminiApiKey.value, buildConfigKey)

    fun resolveAiTarget(
        proxyUrl: String = BuildConfig.AI_PROXY_URL,
        proxyToken: String = BuildConfig.AI_PROXY_TOKEN,
        buildConfigKey: String = BuildConfig.GEMINI_API_KEY
    ): com.studysetu.app.settings.AiTarget =
        GeminiApiKeyHelper.resolveAiTarget(
            savedKey = _customGeminiApiKey.value,
            proxyUrl = proxyUrl,
            proxyToken = proxyToken,
            buildConfigKey = buildConfigKey
        )

    fun getTrackedAlarmCodes(): Set<Int> {
        return prefs.getStringSet(KEY_ACTIVE_ALARMS, emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: emptySet()
    }

    fun setTrackedAlarmCodes(codes: Set<Int>) {
        prefs.edit()
            .putStringSet(KEY_ACTIVE_ALARMS, codes.map { it.toString() }.toSet())
            .apply()
    }

    fun getLastAttendanceAlertDay(subjectId: Long): Long? {
        val key = "$KEY_ATTENDANCE_ALERT_DAY_PREFIX$subjectId"
        return if (prefs.contains(key)) prefs.getLong(key, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE } else null
    }

    fun markAttendanceAlertSent(subjectId: Long, epochDay: Long) {
        prefs.edit().putLong("$KEY_ATTENDANCE_ALERT_DAY_PREFIX$subjectId", epochDay).apply()
    }

    fun clearAttendanceAlertDay(subjectId: Long) {
        prefs.edit().remove("$KEY_ATTENDANCE_ALERT_DAY_PREFIX$subjectId").apply()
    }

    private fun readCustomPomodoroConfig(): com.studysetu.app.util.CustomPomodoroConfig =
        com.studysetu.app.util.CustomPomodoroConfig.validated(
            focusMinutes = prefs.getInt(
                KEY_CUSTOM_POMODORO_FOCUS,
                com.studysetu.app.util.CustomPomodoroConfig.DEFAULT_FOCUS_MINUTES
            ),
            breakMinutes = prefs.getInt(
                KEY_CUSTOM_POMODORO_BREAK,
                com.studysetu.app.util.CustomPomodoroConfig.DEFAULT_BREAK_MINUTES
            )
        )

    private fun readRevisionIntervals(): List<Int> {
        val raw = prefs.getString(KEY_REVISION_INTERVALS, null)
        return raw?.let { com.studysetu.app.util.V7Calculators.parseRevisionIntervals(it) }
            ?: com.studysetu.app.util.V7Calculators.SPACED_REPETITION_INTERVALS
    }

    private fun readReminderSettings(): ReminderSettings = ReminderSettings(
        classEnabled = prefs.getBoolean(KEY_CLASS_ENABLED, true),
        classLeadMinutes = prefs.getInt(KEY_CLASS_LEAD_MINUTES, 15).coerceIn(5, 120),
        examEnabled = prefs.getBoolean(KEY_EXAM_ENABLED, true),
        examReminderHour = prefs.getInt(KEY_EXAM_HOUR, 9).coerceIn(0, 23),
        examReminderMinute = prefs.getInt(KEY_EXAM_MINUTE, 0).coerceIn(0, 59),
        taskEnabled = prefs.getBoolean(KEY_TASK_ENABLED, true),
        taskReminderHour = prefs.getInt(KEY_TASK_HOUR, 8).coerceIn(0, 23),
        taskReminderMinute = prefs.getInt(KEY_TASK_MINUTE, 0).coerceIn(0, 59),
        attendanceAlertEnabled = prefs.getBoolean(KEY_ATTENDANCE_ALERT_ENABLED, true),
        weeklyReportEnabled = prefs.getBoolean(KEY_WEEKLY_REPORT_ENABLED, true),
        quickAddNotificationEnabled = prefs.getBoolean(KEY_QUICK_ADD_NOTIF_ENABLED, false)
    )

    companion object {
        const val DEFAULT_TARGET_PERCENT = 75
        private const val PREFS_NAME = "studysetu_prefs"
        private const val KEY_OVERALL_TARGET = "overall_attendance_target"
        private const val KEY_CLASS_ENABLED = "reminder_class_enabled"
        private const val KEY_CLASS_LEAD_MINUTES = "reminder_class_lead_minutes"
        private const val KEY_EXAM_ENABLED = "reminder_exam_enabled"
        private const val KEY_EXAM_HOUR = "reminder_exam_hour"
        private const val KEY_EXAM_MINUTE = "reminder_exam_minute"
        private const val KEY_TASK_ENABLED = "reminder_task_enabled"
        private const val KEY_TASK_HOUR = "reminder_task_hour"
        private const val KEY_TASK_MINUTE = "reminder_task_minute"
        private const val KEY_ATTENDANCE_ALERT_ENABLED = "reminder_attendance_alert_enabled"
        private const val KEY_WEEKLY_REPORT_ENABLED = "reminder_weekly_report_enabled"
        private const val KEY_QUICK_ADD_NOTIF_ENABLED = "reminder_quick_add_notif_enabled"
        private const val KEY_ATTENDANCE_ALERT_DAY_PREFIX = "attendance_alert_day_"
        private const val KEY_ACTIVE_ALARMS = "tracked_alarm_codes"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CUSTOM_POMODORO_FOCUS = "custom_pomodoro_focus_minutes"
        private const val KEY_CUSTOM_POMODORO_BREAK = "custom_pomodoro_break_minutes"
        private const val KEY_REVISION_INTERVALS = "revision_intervals_days"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_SOUND_EFFECTS_ENABLED = "sound_effects_enabled"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_LAST_UPDATE_CHECK_MILLIS = "last_update_check_millis"
        private const val KEY_AVAILABLE_UPDATE_TAG = "available_update_tag"
        private const val KEY_AVAILABLE_UPDATE_URL = "available_update_url"
        private const val KEY_AVAILABLE_UPDATE_NOTES = "available_update_notes"
        private const val KEY_DISMISSED_UPDATE_TAG = "dismissed_update_tag"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_LAST_BACKUP_AT_MILLIS = "last_backup_at_millis"
        private const val KEY_BACKUP_SNOOZED_UNTIL_MILLIS = "backup_snoozed_until_millis"
        private const val KEY_LAST_ARCHIVED_TIMETABLE_JSON = "last_archived_timetable_json"
        private const val KEY_STREAK_FREEZE_AVAILABLE = "streak_freeze_available"
        private const val KEY_STREAK_FREEZE_USED_DAY = "streak_freeze_used_day"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_APP_LOCK_BIOMETRIC_ENABLED = "app_lock_biometric_enabled"
        private const val KEY_APP_LOCK_PIN_HASH = "app_lock_pin_hash"
        private const val KEY_APP_LOCK_PIN_SALT = "app_lock_pin_salt"
    }
}
