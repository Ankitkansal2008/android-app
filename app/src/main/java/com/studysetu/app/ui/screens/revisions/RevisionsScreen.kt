package com.studysetu.app.ui.screens.revisions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.V7Calculators
import java.time.LocalDate
import com.studysetu.app.ui.theme.blueprintBackground

private enum class RevisionBucket { MISSED, DUE_TODAY, UPCOMING, DONE }

@Composable
fun RevisionsScreen(
    viewModel: RevisionsViewModel,
    onBack: () -> Unit,
    onOpenSyllabus: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = StudyTheme.semanticColors
    var showDone by remember { mutableStateOf(false) }
    var showIntervalsDialog by remember { mutableStateOf(false) }
    val scheduleText = V7Calculators.formatRevisionIntervals(state.intervals)

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Revisions",
                subtitle = "Spaced repetition · $scheduleText",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showIntervalsDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Customize revision intervals"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isLoading) {
                item { StudyLoadingState("Loading revisions…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load revisions.") }
            } else if (!state.hasAnyItems) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Autorenew,
                        title = "No revisions scheduled yet",
                        message = "Whenever you tick a chapter as done in Study → Syllabus, StudySetu automatically schedules revision cards at $scheduleText.",
                        primaryActionLabel = "Open Syllabus Tracker",
                        onPrimaryAction = onOpenSyllabus,
                        secondaryActionLabel = "Customize intervals",
                        onSecondaryAction = { showIntervalsDialog = true }
                    )
                }
            } else {
                // Summary strip: Missed / Today / Done
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RevisionCountTile(
                            label = "Missed",
                            count = state.grouped.missed.size,
                            containerColor = semantic.dangerContainer,
                            contentColor = semantic.danger,
                            modifier = Modifier.weight(1f)
                        )
                        RevisionCountTile(
                            label = "Due today",
                            count = state.grouped.dueToday.size,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        RevisionCountTile(
                            label = "Done",
                            count = state.grouped.done.size,
                            containerColor = semantic.goodContainer,
                            contentColor = semantic.good,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (state.grouped.missed.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Missed",
                            badgeText = "${state.grouped.missed.size}",
                            badgeContainerColor = semantic.dangerContainer,
                            badgeContentColor = semantic.danger,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(state.grouped.missed, key = { "m_${it.id}" }) { item ->
                        RevisionCard(
                            item = item,
                            bucket = RevisionBucket.MISSED,
                            today = state.today,
                            onToggleDone = { checked -> viewModel.setDone(item.id, checked) },
                            onRescheduleToday = { viewModel.rescheduleToToday(item.id) },
                            onDelete = { viewModel.deleteItem(item) }
                        )
                    }
                }

                if (state.grouped.dueToday.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Due Today",
                            badgeText = "${state.grouped.dueToday.size}",
                            badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(state.grouped.dueToday, key = { "t_${it.id}" }) { item ->
                        RevisionCard(
                            item = item,
                            bucket = RevisionBucket.DUE_TODAY,
                            today = state.today,
                            onToggleDone = { checked -> viewModel.setDone(item.id, checked) },
                            onRescheduleToday = null,
                            onDelete = { viewModel.deleteItem(item) }
                        )
                    }
                }

                if (state.grouped.upcoming.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Upcoming",
                            badgeText = "${state.grouped.upcoming.size}",
                            badgeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(state.grouped.upcoming, key = { "u_${it.id}" }) { item ->
                        RevisionCard(
                            item = item,
                            bucket = RevisionBucket.UPCOMING,
                            today = state.today,
                            onToggleDone = { checked -> viewModel.setDone(item.id, checked) },
                            onRescheduleToday = null,
                            onDelete = { viewModel.deleteItem(item) }
                        )
                    }
                }

                if (state.grouped.done.isNotEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            onClick = { showDone = !showDone }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Done",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    StudyBadge(
                                        text = "${state.grouped.done.size}",
                                        containerColor = semantic.goodContainer,
                                        contentColor = semantic.good
                                    )
                                }
                                Icon(
                                    imageVector = if (showDone) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showDone) "Hide done" else "Show done",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        AnimatedVisibility(visible = showDone) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.grouped.done.forEach { item ->
                                    RevisionCard(
                                        item = item,
                                        bucket = RevisionBucket.DONE,
                                        today = state.today,
                                        onToggleDone = { checked -> viewModel.setDone(item.id, checked) },
                                        onRescheduleToday = null,
                                        onDelete = { viewModel.deleteItem(item) }
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showIntervalsDialog) {
        EditRevisionIntervalsDialog(
            currentIntervals = state.intervals,
            onDismiss = { showIntervalsDialog = false },
            onResetDefault = {
                viewModel.resetIntervals()
                showIntervalsDialog = false
            },
            onSave = { parsed ->
                viewModel.saveIntervals(parsed)
                showIntervalsDialog = false
            }
        )
    }
}

@Composable
private fun EditRevisionIntervalsDialog(
    currentIntervals: List<Int>,
    onDismiss: () -> Unit,
    onResetDefault: () -> Unit,
    onSave: (List<Int>) -> Unit
) {
    var input by remember { mutableStateOf(currentIntervals.joinToString(", ")) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val presets = listOf(
        "Default" to listOf(1, 3, 7, 15),
        "Exam sprint" to listOf(1, 2, 4, 7),
        "Long term" to listOf(1, 7, 14, 30)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revision Intervals", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Set days after finishing a chapter to schedule revision cards (1–8 values, 1–365 days). Changes apply to newly completed chapters.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorText = null
                    },
                    label = { Text("Days (comma-separated)") },
                    placeholder = { Text("1, 3, 7, 15") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (label, days) ->
                        FilterChip(
                            selected = V7Calculators.parseRevisionIntervals(input) == days,
                            onClick = {
                                input = days.joinToString(", ")
                                errorText = null
                            },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                errorText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = V7Calculators.parseRevisionIntervals(input)
                    if (parsed == null) {
                        errorText = "Enter 1 to 8 whole numbers between 1 and 365 (e.g. 1, 3, 7, 15)."
                    } else {
                        onSave(parsed)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onResetDefault) {
                    Text("Reset")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun RevisionCountTile(
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = containerColor.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = contentColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@Composable
private fun RevisionCard(
    item: RevisionItemEntity,
    bucket: RevisionBucket,
    today: LocalDate,
    onToggleDone: (Boolean) -> Unit,
    onRescheduleToday: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val dueBg = when (bucket) {
        RevisionBucket.MISSED -> semantic.dangerContainer
        RevisionBucket.DUE_TODAY -> MaterialTheme.colorScheme.primaryContainer
        RevisionBucket.UPCOMING -> MaterialTheme.colorScheme.secondaryContainer
        RevisionBucket.DONE -> semantic.goodContainer
    }
    val dueFg = when (bucket) {
        RevisionBucket.MISSED -> semantic.danger
        RevisionBucket.DUE_TODAY -> MaterialTheme.colorScheme.onPrimaryContainer
        RevisionBucket.UPCOMING -> MaterialTheme.colorScheme.onSecondaryContainer
        RevisionBucket.DONE -> semantic.good
    }

    StudyCard(
        containerColor = if (bucket == RevisionBucket.DONE) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.isDone,
                onCheckedChange = onToggleDone,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.chapterTitle,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.isDone) {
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
                        text = "Day ${item.intervalDays}",
                        containerColor = dueBg,
                        contentColor = dueFg
                    )
                    Text(
                        text = "${item.subjectName} · ${Formatters.formatRelativeDate(item.dueDateEpochDay, today)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete revision",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (onRescheduleToday != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onRescheduleToday) {
                    Icon(
                        imageVector = Icons.Rounded.Today,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.padding(start = 4.dp))
                    Text("Move to today", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
