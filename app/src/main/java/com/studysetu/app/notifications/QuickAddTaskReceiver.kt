package com.studysetu.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.studysetu.app.StudySetuApp
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.sync.SyncTable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class QuickAddTaskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_QUICK_ADD_TASK) return
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val rawTitle = results.getCharSequence(KEY_TASK_TITLE)?.toString()?.trim().orEmpty()
        if (rawTitle.isEmpty()) return

        val app = context.applicationContext as StudySetuApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = app.database.taskDao().insert(
                    TaskEntity(
                        title = rawTitle,
                        subjectId = null,
                        dueDateEpochDay = LocalDate.now().toEpochDay(),
                        isDone = false
                    )
                )
                app.syncManager.recordLocalChange(SyncTable.TASKS, id)
                app.reminderScheduler.rescheduleAll()
                // Refresh persistent quick-add notification with confirmation
                ReminderNotificationHelper.showQuickAddTaskNotification(
                    context = context,
                    statusMessage = "Added: $rawTitle"
                )
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_QUICK_ADD_TASK = "com.studysetu.app.action.QUICK_ADD_TASK"
        const val KEY_TASK_TITLE = "key_quick_task_title"
        const val NOTIFICATION_ID = 990_300
    }
}
