package com.studysetu.app.ui.screens.studyplan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.studyplan.GeminiStudyPlanGenerator
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.PlainTextFormatter
import java.time.LocalDate
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.ui.components.StudyAiLoadingBanner

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyPlanScreen(
    viewModel: StudyPlanViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val semantic = StudyTheme.semanticColors

    var showConfig by remember { mutableStateOf(state.sessions.isEmpty()) }
    var initializedSelection by remember { mutableStateOf(false) }
    var selectedExamIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedSubjectIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val chaptersMap = remember { mutableStateMapOf<Long, String>() }
    var dailyHours by remember { mutableFloatStateOf(3.0f) }
    var daysAvailable by remember { mutableFloatStateOf(7f) }
    var confirmClear by remember { mutableStateOf(false) }

    // Pre-select upcoming exams & subjects once loaded so the user can generate quickly
    LaunchedEffect(state.subjects, state.upcomingExams) {
        if (!initializedSelection && state.subjects.isNotEmpty()) {
            val examIds = state.upcomingExams.map { it.exam.id }.toSet()
            selectedExamIds = examIds
            selectedSubjectIds = if (examIds.isNotEmpty()) {
                state.upcomingExams.map { it.exam.subjectId }.toSet()
            } else {
                state.subjects.map { it.id }.toSet()
            }
            initializedSelection = true
        }
    }

    // Auto-show configurator when no plan exists yet
    LaunchedEffect(state.sessions.isEmpty()) {
        if (state.sessions.isEmpty()) {
            showConfig = true
        }
    }

    LaunchedEffect(state.successMessage) {
        val msg = state.successMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSuccessMessage()
        }
    }

    val roundedHours = (dailyHours * 2f).roundToInt() / 2f
    val roundedDays = daysAvailable.roundToInt().coerceIn(1, 60)

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = "Study Plan",
                subtitle = if (state.sessions.isNotEmpty()) {
                    "Saved offline · ${state.doneSessions}/${state.totalSessions} done"
                } else {
                    "AI day-by-day revision plan"
                },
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
            if (state.subjects.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "Add subjects first",
                        message = "Add your semester subjects (and optional exams) before generating a personalized AI study plan.",
                        primaryActionLabel = "Go to Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else {
                // Saved plan progress hero card
                if (state.sessions.isNotEmpty()) {
                    item {
                        PlanProgressCard(
                            doneSessions = state.doneSessions,
                            totalSessions = state.totalSessions,
                            doneMinutes = state.doneMinutes,
                            totalMinutes = state.totalMinutes,
                            onToggleConfig = { showConfig = !showConfig },
                            configExpanded = showConfig,
                            onClear = { confirmClear = true }
                        )
                    }
                }

                // Missing API key notice (non-blocking — saved offline plan remains usable)
                if (!state.isApiKeyConfigured) {
                    item {
                        StudyCard(
                            containerColor = semantic.warningContainer.copy(alpha = 0.72f),
                            borderColor = semantic.warning.copy(alpha = 0.35f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyOff,
                                    contentDescription = null,
                                    tint = semantic.warning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Add your API key in Settings",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semantic.warning
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "Paste a free Gemini API key in Settings to generate study plans with AI. Any previously saved plan remains available offline.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = onOpenSettings) {
                                        Text("Open Settings")
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline error banner
                if (state.errorTitle != null && state.errorMessage != null) {
                    item {
                        val icon = when {
                            state.errorTitle!!.contains("key", ignoreCase = true) -> Icons.Rounded.KeyOff
                            state.errorTitle!!.contains("internet", ignoreCase = true) -> Icons.Rounded.CloudOff
                            else -> Icons.Rounded.WarningAmber
                        }
                        StudyCard(
                            containerColor = semantic.dangerContainer.copy(alpha = 0.55f),
                            borderColor = semantic.danger.copy(alpha = 0.35f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = semantic.danger,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.errorTitle!!,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semantic.danger
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = state.errorMessage!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (state.showSettingsAction) {
                                    OutlinedButton(onClick = onOpenSettings) {
                                        Text("Open Settings")
                                    }
                                    Spacer(Modifier.width(8.dp))
                                }
                                TextButton(onClick = viewModel::dismissError) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }

                // Collapsible Plan Configurator
                item {
                    StudyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (state.sessions.isEmpty()) "Plan your study schedule" else "Configure / regenerate plan",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (state.sessions.isNotEmpty()) {
                                IconButton(onClick = { showConfig = !showConfig }) {
                                    Icon(
                                        imageVector = if (showConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (showConfig) "Collapse" else "Expand"
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showConfig || state.sessions.isEmpty()) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // Pick upcoming exams
                                if (state.upcomingExams.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Upcoming exams",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            state.upcomingExams.forEach { examItem ->
                                                val isSelected = examItem.exam.id in selectedExamIds
                                                FilterChip(
                                                    selected = isSelected,
                                                    onClick = {
                                                        selectedExamIds = if (isSelected) {
                                                            selectedExamIds - examItem.exam.id
                                                        } else {
                                                            selectedSubjectIds = selectedSubjectIds + examItem.exam.subjectId
                                                            selectedExamIds + examItem.exam.id
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            "${examItem.subjectName} · ${Formatters.formatShortDate(examItem.exam.dateEpochDay)}",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Pick subjects
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Subjects to include",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        state.subjects.forEach { subject ->
                                            val isSelected = subject.id in selectedSubjectIds
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedSubjectIds = if (isSelected) {
                                                        selectedSubjectIds - subject.id
                                                    } else {
                                                        selectedSubjectIds + subject.id
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        text = subject.name,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }

                                // Chapters per selected subject
                                val chosenSubjects = state.subjects.filter { it.id in selectedSubjectIds }
                                if (chosenSubjects.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Chapters / topics per subject (optional)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        chosenSubjects.forEach { subject ->
                                            OutlinedTextField(
                                                value = chaptersMap[subject.id].orEmpty(),
                                                onValueChange = { chaptersMap[subject.id] = it },
                                                label = { Text(subject.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                placeholder = { Text("Trees, Graphs, DP, Sorting") },
                                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                                singleLine = false,
                                                maxLines = 2,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                // Daily study hours
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Daily study hours",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = GeminiStudyPlanGenerator.formatHoursSliderLabel(roundedHours),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = dailyHours,
                                        onValueChange = { dailyHours = it },
                                        valueRange = 1f..10f,
                                        steps = 17
                                    )
                                }

                                // Days available
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Days available",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "$roundedDays ${if (roundedDays == 1) "day" else "days"}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = daysAvailable,
                                        onValueChange = { daysAvailable = it },
                                        valueRange = 1f..45f,
                                        steps = 43
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(3, 7, 14, 21, 30).forEach { preset ->
                                            FilterChip(
                                                selected = roundedDays == preset,
                                                onClick = { daysAvailable = preset.toFloat() },
                                                label = { Text("${preset}d") }
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        viewModel.generatePlan(
                                            context = context,
                                            selectedSubjectIds = selectedSubjectIds,
                                            selectedExamIds = selectedExamIds,
                                            chaptersBySubjectId = chaptersMap.toMap(),
                                            dailyHours = roundedHours,
                                            daysAvailable = roundedDays,
                                            onGenerated = { showConfig = false }
                                        )
                                    },
                                    enabled = !state.isGenerating && selectedSubjectIds.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (state.isGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generating plan…")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (state.sessions.isEmpty()) "Generate study plan"
                                            else "Regenerate study plan"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Date-wise generated study plan
                state.dayGroups.forEach { group ->
                    item(key = "hdr_${group.dateEpochDay}") {
                        val headerLabel = formatPlanDateHeader(group.dateEpochDay, state.today)
                        val totalText = GeminiStudyPlanGenerator.formatMinutesCompact(group.totalMinutes)
                        val allDone = group.doneCount == group.sessions.size && group.sessions.isNotEmpty()
                        SectionHeader(
                            title = headerLabel,
                            badgeText = "${group.doneCount}/${group.sessions.size} · $totalText",
                            badgeContainerColor = if (allDone) {
                                semantic.goodContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            badgeContentColor = if (allDone) {
                                semantic.good
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    items(group.sessions, key = { it.id }) { session ->
                        StudyPlanSessionCard(
                            session = session,
                            onToggleDone = { checked -> viewModel.toggleSessionDone(session.id, checked) },
                            onDelete = { viewModel.deleteSession(session) }
                        )
                    }
                }

                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    if (confirmClear) {
        ConfirmDeleteDialog(
            title = "Clear study plan?",
            message = "Remove all ${state.totalSessions} saved study sessions? You can generate a new plan anytime.",
            confirmLabel = "Clear plan",
            onConfirm = {
                confirmClear = false
                viewModel.clearPlan()
                showConfig = true
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun PlanProgressCard(
    doneSessions: Int,
    totalSessions: Int,
    doneMinutes: Int,
    totalMinutes: Int,
    onToggleConfig: () -> Unit,
    configExpanded: Boolean,
    onClear: () -> Unit
) {
    val progress = if (totalSessions == 0) 0f else (doneSessions.toFloat() / totalSessions.toFloat())
    val doneText = GeminiStudyPlanGenerator.formatMinutesCompact(doneMinutes)
    val totalText = GeminiStudyPlanGenerator.formatMinutesCompact(totalMinutes)

    StudyCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Plan progress",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                StudyBadge(
                    text = "$doneSessions / $totalSessions done",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$doneText / $totalText",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surface,
            strokeCap = StrokeCap.Round
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onToggleConfig) {
                Text(if (configExpanded) "Hide setup" else "Edit & regenerate")
            }
            TextButton(onClick = onClear) {
                Text(
                    text = "Clear",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun StudyPlanSessionCard(
    session: StudyPlanSessionEntity,
    onToggleDone: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    StudyCard(
        containerColor = if (session.isDone) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        onClick = { onToggleDone(!session.isDone) }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = session.isDone,
                onCheckedChange = onToggleDone,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = PlainTextFormatter.cleanMarkdownAndLatex(session.topic),
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (session.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (session.isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = session.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = GeminiStudyPlanGenerator.formatMinutesCompact(session.minutes),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete session",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun formatPlanDateHeader(epochDay: Long, today: LocalDate): String {
    val diff = epochDay - today.toEpochDay()
    val formatted = Formatters.formatDate(epochDay)
    return when (diff) {
        0L -> "Today · $formatted"
        1L -> "Tomorrow · $formatted"
        -1L -> "Yesterday · $formatted"
        else -> formatted
    }
}
