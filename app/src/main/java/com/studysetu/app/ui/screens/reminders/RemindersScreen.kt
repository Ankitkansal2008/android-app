package com.studysetu.app.ui.screens.reminders

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.BuildConfig
import com.studysetu.app.R
import com.studysetu.app.notifications.ReminderNotificationHelper
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyTimePickerDialog
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RemindersScreen(
    viewModel: RemindersViewModel,
    onBack: () -> Unit,
    showDebugControls: Boolean = BuildConfig.DEBUG
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val semantic = StudyTheme.semanticColors

    var hasPermission by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }
    var showExamTimePicker by remember { mutableStateOf(false) }
    var showTaskTimePicker by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            viewModel.rescheduleAll()
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.reminders_enabled_snackbar)
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.reminders_title),
                subtitle = stringResource(R.string.reminders_subtitle),
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // Permission status banner
            if (!hasPermission) {
                item {
                    StudyCard(
                        containerColor = semantic.warningContainer.copy(alpha = 0.7f),
                        borderColor = semantic.warning.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = semantic.warning,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.reminders_off_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.warning
                                )
                                Text(
                                    text = stringResource(R.string.reminders_off_message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            ) {
                                Text(stringResource(R.string.reminders_allow_button))
                            }
                        }
                    }
                }
            }

            // Class reminders
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_class_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_class_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.classEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(classEnabled = enabled) }
                            }
                        )
                    }
                    if (settings.classEnabled) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.reminders_notify_before),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 30).forEach { mins ->
                                FilterChip(
                                    selected = settings.classLeadMinutes == mins,
                                    onClick = {
                                        viewModel.updateSettings { it.copy(classLeadMinutes = mins) }
                                    },
                                    label = { Text(stringResource(R.string.reminders_minutes_chip, mins)) }
                                )
                            }
                        }
                    }
                }
            }

            // Exam reminders (1 day before)
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.EventNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_exam_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_exam_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.examEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(examEnabled = enabled) }
                            }
                        )
                    }
                    if (settings.examEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminders_alert_time,
                                        Formatters.formatMinutes(settings.examReminderHour * 60 + settings.examReminderMinute)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(onClick = { showExamTimePicker = true }) {
                                Text(stringResource(R.string.reminders_change))
                            }
                        }
                    }
                }
            }

            // Task reminders (on due date)
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TaskAlt,
                                contentDescription = null,
                                tint = semantic.good
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_task_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_task_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.taskEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(taskEnabled = enabled) }
                            }
                        )
                    }
                    if (settings.taskEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminders_alert_time,
                                        Formatters.formatMinutes(settings.taskReminderHour * 60 + settings.taskReminderMinute)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(onClick = { showTaskTimePicker = true }) {
                                Text(stringResource(R.string.reminders_change))
                            }
                        }
                    }
                }
            }

            // Low attendance daily alerts
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_attendance_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_attendance_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.attendanceAlertEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(attendanceAlertEnabled = enabled) }
                            }
                        )
                    }
                }
            }

            // Weekly report summary (Sunday evening)
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Assessment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_weekly_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_weekly_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.weeklyReportEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(weeklyReportEnabled = enabled) }
                            }
                        )
                    }
                }
            }

            // Quick-add task persistent notification
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddTask,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.reminders_quick_add_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.reminders_quick_add_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.quickAddNotificationEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(quickAddNotificationEnabled = enabled) }
                            }
                        )
                    }
                }
            }

            // Test notification buttons (debug builds only)
            if (showDebugControls) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (!ReminderNotificationHelper.hasNotificationPermission(context)) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.reminders_enable_in_settings)
                                            )
                                        }
                                    }
                                } else {
                                    ReminderNotificationHelper.sendTestNotification(context)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.reminders_test_sent)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.reminders_send_test))
                        }

                        OutlinedButton(
                            onClick = {
                                if (!ReminderNotificationHelper.hasNotificationPermission(context)) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.reminders_enable_in_settings)
                                            )
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        val summary = withContext(Dispatchers.IO) {
                                            viewModel.buildWeeklyReportSummary()
                                        }
                                        ReminderNotificationHelper.showWeeklyReport(context, summary)
                                        snackbarHostState.showSnackbar(summary.formatBody())
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.reminders_send_weekly_now))
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.reminders_footer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (showExamTimePicker) {
        StudyTimePickerDialog(
            title = stringResource(R.string.reminders_picker_exam),
            initialMinutes = settings.examReminderHour * 60 + settings.examReminderMinute,
            onTimeSelected = { mins ->
                viewModel.updateSettings {
                    it.copy(examReminderHour = mins / 60, examReminderMinute = mins % 60)
                }
            },
            onDismiss = { showExamTimePicker = false }
        )
    }

    if (showTaskTimePicker) {
        StudyTimePickerDialog(
            title = stringResource(R.string.reminders_picker_task),
            initialMinutes = settings.taskReminderHour * 60 + settings.taskReminderMinute,
            onTimeSelected = { mins ->
                viewModel.updateSettings {
                    it.copy(taskReminderHour = mins / 60, taskReminderMinute = mins % 60)
                }
            },
            onDismiss = { showTaskTimePicker = false }
        )
    }
}
