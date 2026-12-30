package com.studysetu.app.ui.screens.reminders

import androidx.lifecycle.ViewModel
import com.studysetu.app.data.preferences.ReminderSettings
import com.studysetu.app.data.repository.StudyRepository
import kotlinx.coroutines.flow.StateFlow

class RemindersViewModel(private val repository: StudyRepository) : ViewModel() {
    val settings: StateFlow<ReminderSettings> = repository.reminderSettings
    val batteryPromptDismissed: StateFlow<Boolean> = repository.batteryPromptDismissed

    fun updateSettings(transform: (ReminderSettings) -> ReminderSettings) {
        repository.updateReminderSettings(transform(settings.value))
    }

    fun dismissBatteryPrompt() {
        repository.setBatteryPromptDismissed(true)
    }

    fun rescheduleAll() {
        repository.rescheduleReminders()
    }
}
