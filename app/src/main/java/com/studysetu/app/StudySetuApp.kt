package com.studysetu.app

import android.app.Application
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderNotificationHelper
import com.studysetu.app.notifications.ReminderScheduler

class StudySetuApp : Application() {
    val database: StudySetuDatabase by lazy { StudySetuDatabase.getInstance(this) }
    val preferences: StudyPreferences by lazy { StudyPreferences(this) }
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(this, database, preferences)
    }
    val repository: StudyRepository by lazy {
        StudyRepository(database, preferences, reminderScheduler)
    }

    override fun onCreate() {
        super.onCreate()
        ReminderNotificationHelper.createChannels(this)
        reminderScheduler.rescheduleAllAsync()
    }
}
