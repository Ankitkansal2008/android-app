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

data class ReminderSettings(
    val classEnabled: Boolean = true,
    val classLeadMinutes: Int = 15,
    val examEnabled: Boolean = true,
    val examReminderHour: Int = 9,
    val examReminderMinute: Int = 0,
    val taskEnabled: Boolean = true,
    val taskReminderHour: Int = 8,
    val taskReminderMinute: Int = 0,
    val attendanceAlertEnabled: Boolean = true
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

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
        _themeMode.value = mode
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

    private fun readReminderSettings(): ReminderSettings = ReminderSettings(
        classEnabled = prefs.getBoolean(KEY_CLASS_ENABLED, true),
        classLeadMinutes = prefs.getInt(KEY_CLASS_LEAD_MINUTES, 15).coerceIn(5, 120),
        examEnabled = prefs.getBoolean(KEY_EXAM_ENABLED, true),
        examReminderHour = prefs.getInt(KEY_EXAM_HOUR, 9).coerceIn(0, 23),
        examReminderMinute = prefs.getInt(KEY_EXAM_MINUTE, 0).coerceIn(0, 59),
        taskEnabled = prefs.getBoolean(KEY_TASK_ENABLED, true),
        taskReminderHour = prefs.getInt(KEY_TASK_HOUR, 8).coerceIn(0, 23),
        taskReminderMinute = prefs.getInt(KEY_TASK_MINUTE, 0).coerceIn(0, 59),
        attendanceAlertEnabled = prefs.getBoolean(KEY_ATTENDANCE_ALERT_ENABLED, true)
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
        private const val KEY_ATTENDANCE_ALERT_DAY_PREFIX = "attendance_alert_day_"
        private const val KEY_ACTIVE_ALARMS = "tracked_alarm_codes"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
