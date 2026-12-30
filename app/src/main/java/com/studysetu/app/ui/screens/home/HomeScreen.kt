package com.studysetu.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.BuildConfig
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.StudyTopBar
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.AttendanceStatus
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import com.studysetu.app.util.StudyStreakSummary
import com.studysetu.app.util.StudyToolsCalculators
import com.studysetu.app.ui.theme.blueprintBackground
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.rememberAnimatedPercent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSubjects: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGpa: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenStudyPlan: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenRevisions: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onOpenDoubtChat: () -> Unit = {},
    onOpenMarks: () -> Unit = {},
    onOpenSemesterArchive: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenTimetable: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenStudy: () -> Unit,
    onOpenTasks: () -> Unit,
    showDebugControls: Boolean = BuildConfig.DEBUG,
    availableUpdate: com.studysetu.app.updates.UpdateInfo? = null,
    onDismissUpdate: (String) -> Unit = {},
    showWhatsNewBanner: Boolean = false,
    onOpenWhatsNew: () -> Unit = {},
    onDismissWhatsNew: () -> Unit = {},
    showBackupReminder: Boolean = false,
    onSnoozeBackupReminder: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback = LocalStudyFeedback.current
    val scope = rememberCoroutineScope()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var isRefreshing by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().blueprintBackground()) {
        StudyTopBar(
            title = "StudySetu",
            subtitle = Formatters.formatTodayHeader(state.today),
            onOpenSubjects = onOpenSubjects,
            onOpenExams = onOpenExams,
            onOpenGpa = onOpenGpa,
            onOpenReminders = onOpenReminders,
            onOpenStudyPlan = onOpenStudyPlan,
            onOpenPractice = onOpenPractice,
            onOpenRevisions = onOpenRevisions,
            onOpenAnalytics = onOpenAnalytics,
            onOpenDoubtChat = onOpenDoubtChat,
            onOpenMarks = onOpenMarks,
            onOpenSemesterArchive = onOpenSemesterArchive,
            onOpenNotes = onOpenNotes,
            onOpenGlobalSearch = onOpenGlobalSearch,
            onOpenSettings = onOpenSettings,
            leadingActions = {
                IconButton(onClick = onOpenGlobalSearch) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.cd_global_search)
                    )
                }
            }
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                feedback.playTap()
                isRefreshing = true
                scope.launch {
                    delay(350L)
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.md)
        ) {
            if (availableUpdate != null) {
                item(key = "update_banner") {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.update_banner_title).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(
                                com.studysetu.app.R.string.update_banner_message,
                                availableUpdate.latestTag
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    feedback.playTap()
                                    runCatching { uriHandler.openUri(availableUpdate.downloadUrl) }
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_download))
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    feedback.playTap()
                                    onDismissUpdate(availableUpdate.latestTag)
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_dismiss))
                            }
                        }
                    }
                }
            }

            if (showWhatsNewBanner) {
                item(key = "whats_new_banner") {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(
                                com.studysetu.app.R.string.whats_new_banner_title,
                                BuildConfig.VERSION_NAME
                            ).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.whats_new_banner_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    feedback.playTap()
                                    onOpenWhatsNew()
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_open))
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    feedback.playTap()
                                    onDismissWhatsNew()
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_dismiss))
                            }
                        }
                    }
                }
            }

            if (showBackupReminder) {
                item(key = "backup_reminder_banner") {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        borderColor = MaterialTheme.colorScheme.outline
                    ) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.backup_reminder_title).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.backup_reminder_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    feedback.playTap()
                                    onOpenSettings()
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_backup_now))
                            }
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    feedback.playTap()
                                    onSnoozeBackupReminder()
                                }
                            ) {
                                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_remind_later))
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                item { StudyLoadingState(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_loading)) }
            } else if (state.errorMessage != null) {
                item {
                    StudyErrorState(
                        message = state.errorMessage ?: androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_load_error)
                    )
                }
            }

            // Quick-access grid — unified neutral surface with single teal accent
            item {
                val neutralBg = MaterialTheme.colorScheme.surface
                val neutralFg = MaterialTheme.colorScheme.onSurface
                val accentBg = MaterialTheme.colorScheme.primaryContainer
                val accentFg = MaterialTheme.colorScheme.onPrimaryContainer
                Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        QuickAccessPill(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            label = if (state.subjectCount > 0) {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_subjects_count, state.subjectCount)
                            } else {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_subjects)
                            },
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenSubjects,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessPill(
                            icon = Icons.AutoMirrored.Rounded.EventNote,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_exams),
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenExams,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        QuickAccessPill(
                            icon = Icons.Rounded.School,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_gpa),
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenGpa,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessPill(
                            icon = Icons.Rounded.Notifications,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_reminders),
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenReminders,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        QuickAccessPill(
                            icon = Icons.Rounded.AutoAwesome,
                            label = if (state.studyPlanTotalCount > 0) {
                                androidx.compose.ui.res.stringResource(
                                    com.studysetu.app.R.string.home_pill_study_plan_progress,
                                    state.studyPlanDoneCount,
                                    state.studyPlanTotalCount
                                )
                            } else {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_study_plan)
                            },
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenStudyPlan,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessPill(
                            icon = Icons.Rounded.Quiz,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_quiz_cards),
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenPractice,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        QuickAccessPill(
                            icon = Icons.Rounded.Autorenew,
                            label = if (state.revisionsDueCount > 0) {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_revisions_due, state.revisionsDueCount)
                            } else {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_revisions)
                            },
                            containerColor = if (state.revisionsDueCount > 0) accentBg else neutralBg,
                            contentColor = if (state.revisionsDueCount > 0) accentFg else neutralFg,
                            onClick = onOpenRevisions,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessPill(
                            icon = Icons.Rounded.BarChart,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_analytics),
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenAnalytics,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        QuickAccessPill(
                            icon = Icons.AutoMirrored.Rounded.Chat,
                            label = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_pill_doubt_chat),
                            containerColor = accentBg,
                            contentColor = accentFg,
                            onClick = onOpenDoubtChat,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessPill(
                            icon = Icons.Rounded.CheckCircle,
                            label = "Badges & XP",
                            containerColor = neutralBg,
                            contentColor = neutralFg,
                            onClick = onOpenAchievements,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "daily_quote_card") {
                val quote = remember(state.today) {
                    com.studysetu.app.util.DailyQuotes.quoteForDay(state.today)
                }
                StudyCard(containerColor = MaterialTheme.colorScheme.surface) {
                    Text(
                        text = "DAILY QUOTE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "“${quote.text}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "— ${quote.author}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!state.isLoading && !state.hasSubjects) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AutoStories,
                        title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_welcome_title),
                        message = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_welcome_message),
                        primaryActionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_add_first_subject),
                        onPrimaryAction = onOpenSubjects,
                        secondaryActionLabel = if (showDebugControls) {
                            androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_load_sample)
                        } else null,
                        onSecondaryAction = if (showDebugControls) viewModel::loadSampleSemester else null
                    )
                }
            }

            // Summary row: Overall Attendance + Next Exam countdown
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AttendanceSummaryTile(
                        present = state.overallAttendance.presentCount,
                        total = state.overallAttendance.totalCount,
                        percentage = state.overallAttendance.percentage,
                        targetPercent = state.overallTargetPercent,
                        onClick = onOpenAttendance,
                        modifier = Modifier.weight(1f)
                    )
                    NextExamTile(
                        nextExam = state.nextExam,
                        today = state.today,
                        onClick = onOpenExams,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Study Streak card
            item {
                StudyStreakCard(
                    streak = state.streak,
                    onClick = onOpenStudy
                )
            }

            // Today's Classes
            item {
                SectionHeader(
                    title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_todays_classes),
                    badgeText = if (state.todayClasses.isNotEmpty()) "${state.todayClasses.size}" else null,
                    actionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_action_timetable),
                    onAction = onOpenTimetable,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (state.isSunday) {
                item {
                    StudyCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Weekend,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_sunday_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_sunday_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (state.todayClasses.isEmpty()) {
                item {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = onOpenTimetable
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_no_classes_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_no_classes_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(state.todayClasses, key = { "cls_${it.entry.id}" }) { item ->
                    TodayClassCard(item = item, onClick = onOpenTimetable)
                }
            }

            // Due Tasks (Overdue + Today)
            val dueTasks = state.overdueTasks + state.todayTasks
            item {
                val badge = when {
                    state.overdueTasks.isNotEmpty() -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_badge_overdue_count, state.overdueTasks.size)
                    dueTasks.isNotEmpty() -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_badge_due_count, dueTasks.size)
                    else -> null
                }
                val badgeBg = if (state.overdueTasks.isNotEmpty()) {
                    StudyTheme.semanticColors.dangerContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val badgeFg = if (state.overdueTasks.isNotEmpty()) {
                    StudyTheme.semanticColors.danger
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }

                SectionHeader(
                    title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_due_tasks),
                    badgeText = badge,
                    badgeContainerColor = badgeBg,
                    badgeContentColor = badgeFg,
                    actionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_action_all_tasks),
                    onAction = onOpenTasks,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (dueTasks.isEmpty()) {
                item {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = onOpenTasks
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TaskAlt,
                                contentDescription = null,
                                tint = StudyTheme.semanticColors.good
                            )
                            Column {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_caught_up_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val sub = when {
                                    state.upcomingTasksCount == 1 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_caught_up_upcoming_one, 1)
                                    state.upcomingTasksCount > 1 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_caught_up_upcoming_many, state.upcomingTasksCount)
                                    else -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_caught_up_empty)
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(dueTasks.take(5), key = { "task_${it.task.id}" }) { taskItem ->
                    val isOverdue = taskItem.task.dueDateEpochDay < state.today.toEpochDay()
                    HomeTaskCard(
                        item = taskItem,
                        isOverdue = isOverdue,
                        onToggleDone = { checked -> if (checked) feedback.playSuccess() else feedback.playTap(); viewModel.toggleTaskDone(taskItem.task.id, checked) },
                        onClick = onOpenTasks
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
        }
    }
}

@Composable
private fun QuickAccessPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = containerColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AttendanceSummaryTile(
    present: Int,
    total: Int,
    percentage: Float?,
    targetPercent: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = StudyTheme.semanticColors
    val status = StudyCalculators.attendanceStatus(percentage, targetPercent)
    val accent = when (status) {
        AttendanceStatus.HEALTHY -> semantic.good
        AttendanceStatus.WARNING -> semantic.warning
        AttendanceStatus.CRITICAL -> semantic.danger
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    StudyCard(onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_tile_attendance),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = Formatters.formatPercent(rememberAnimatedPercent(percentage)),
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { ((percentage ?: 0f) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (total == 0) {
                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_target_no_logs, targetPercent)
            } else {
                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_attendance_meta, present, total, targetPercent)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NextExamTile(
    nextExam: ExamWithSubject?,
    today: java.time.LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StudyCard(onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.EventNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_upcoming_exam),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        if (nextExam == null) {
            Text(
                text = "—",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_no_upcoming_exams),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        } else {
            val days = StudyCalculators.daysUntil(nextExam.exam.dateEpochDay, today)
            val (main, unit) = Formatters.formatCountdownUnit(days)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = main,
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (days >= 1) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = nextExam.subjectName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            StudyBadge(
                text = "${nextExam.exam.type.label} · ${Formatters.formatShortDate(nextExam.exam.dateEpochDay)}",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun TodayClassCard(
    item: TimetableWithSubject,
    onClick: () -> Unit
) {
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = Formatters.formatTimeRange(item.entry.startMinutes, item.entry.endMinutes),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.entry.room.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = item.entry.room,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTaskCard(
    item: TaskWithSubject,
    isOverdue: Boolean,
    onToggleDone: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.task.isDone,
                onCheckedChange = onToggleDone,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = if (isOverdue) {
                            androidx.compose.ui.res.stringResource(
                                com.studysetu.app.R.string.home_task_overdue,
                                Formatters.formatShortDate(item.task.dueDateEpochDay)
                            )
                        } else {
                            androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_task_due_today)
                        },
                        containerColor = if (isOverdue) semantic.dangerContainer else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isOverdue) semantic.danger else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (!item.subjectName.isNullOrBlank()) {
                        Text(
                            text = item.subjectName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyStreakCard(
    streak: StudyStreakSummary,
    onClick: () -> Unit
) {
    val active = streak.currentStreakDays > 0
    val containerColor = if (active) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentTint = if (active) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    StudyCard(
        containerColor = containerColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                val pulseScale = if (active) {
                    val pulseTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "streak_pulse")
                    val scale by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.09f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(950),
                            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                        ),
                        label = "streak_scale"
                    )
                    scale
                } else {
                    1f
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (active) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.tertiary else contentTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        text = when (streak.currentStreakDays) {
                            0 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_start)
                            1 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_one)
                            else -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_many, streak.currentStreakDays)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) contentTint else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    val sub = when {
                        streak.studiedToday && streak.todaySessionsCount == 1 -> androidx.compose.ui.res.stringResource(
                            com.studysetu.app.R.string.home_streak_focused_one,
                            StudyToolsCalculators.formatFocusTotal(streak.todayMinutes),
                            1
                        )
                        streak.studiedToday -> androidx.compose.ui.res.stringResource(
                            com.studysetu.app.R.string.home_streak_focused_many,
                            StudyToolsCalculators.formatFocusTotal(streak.todayMinutes),
                            streak.todaySessionsCount
                        )
                        streak.currentStreakDays > 0 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_keep_going)
                        else -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_empty_sub)
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentTint.copy(alpha = 0.85f)
                    )
                }
            }
            StudyBadge(
                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.home_streak_badge),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            )
        }
    }
}

