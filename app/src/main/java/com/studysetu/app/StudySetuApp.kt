package com.studysetu.app

import android.app.Application
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.AttendanceAlertHelper
import com.studysetu.app.notifications.ReminderNotificationHelper
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.sync.CloudSyncManager
import com.studysetu.app.sync.SupabasePreferences
import com.studysetu.app.widget.StudySetuWidgetUpdater

class StudySetuApp : Application() {
    val database: StudySetuDatabase by lazy { StudySetuDatabase.getInstance(this) }
    val preferences: StudyPreferences by lazy { StudyPreferences(this) }
    val supabasePreferences: SupabasePreferences by lazy { SupabasePreferences(this) }
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(this, database, preferences)
    }
    val syncManager: CloudSyncManager by lazy {
        CloudSyncManager(
            db = database,
            prefs = supabasePreferences,
            onRemoteDataApplied = {
                reminderScheduler.rescheduleAllAsync()
                StudySetuWidgetUpdater.updateAllAsync(this)
            }
        )
    }
    val repository: StudyRepository by lazy {
        StudyRepository(
            db = database,
            preferences = preferences,
            reminderScheduler = reminderScheduler,
            onDataChanged = { StudySetuWidgetUpdater.updateAllAsync(this) },
            onAttendanceChanged = { subjectId ->
                AttendanceAlertHelper.checkAndNotifyAsync(
                    context = this,
                    db = database,
                    preferences = preferences,
                    subjectIdFilter = subjectId
                )
            },
            syncManager = syncManager
        )
    }

    override fun onCreate() {
        super.onCreate()
        ReminderNotificationHelper.createChannels(this)
        reminderScheduler.rescheduleAllAsync()
        StudySetuWidgetUpdater.updateAllAsync(this)
        AttendanceAlertHelper.checkAndNotifyAsync(this, database, preferences)
        syncManager.syncOnAppStartAsync()
    }
}
