package com.studysetu.app.ui.screens.search

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.GlobalSearchFilter
import com.studysetu.app.util.SearchNoteHit
import com.studysetu.app.util.StudyCalculators
import java.time.LocalDate
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun GlobalSearchScreen(
    viewModel: GlobalSearchViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenExams: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Search",
                subtitle = "Subjects, tasks, notes & exams",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text("Search subjects, tasks, notes, exams…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(StudyRadius.control),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = StudySpacing.md, vertical = StudySpacing.sm)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = StudySpacing.md),
                horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
            ) {
                GlobalSearchFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        GlobalSearchFilter.ALL -> if (state.hasQuery) state.results.totalCount else null
                        GlobalSearchFilter.SUBJECTS -> if (state.hasQuery) state.results.subjects.size else state.subjectTotal
                        GlobalSearchFilter.TASKS -> if (state.hasQuery) state.results.tasks.size else state.taskTotal
                        GlobalSearchFilter.NOTES -> if (state.hasQuery) state.results.notes.size else state.noteTotal
                        GlobalSearchFilter.EXAMS -> if (state.hasQuery) state.results.exams.size else state.examTotal
                    }
                    val label = if (count != null) "${filter.label} ($count)" else filter.label
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(StudySpacing.md),
                verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
            ) {
                if (state.isLoading) {
                    item { StudyLoadingState("Loading index…") }
                } else if (state.errorMessage != null) {
                    item {
                        StudyErrorState(
                            message = state.errorMessage ?: "Search could not read local records.",
                            onRetry = viewModel::clearQuery
                        )
                    }
                } else if (!state.hasQuery) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                        ) {
                            Text(
                                text = "Search everything offline",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Find subjects, teachers, tasks, exam dates, notes, and extracted PDF/PPTX/DOCX text.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(StudySpacing.sm))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                            ) {
                                SummaryCountPill(
                                    label = "Subjects",
                                    count = state.subjectTotal,
                                    onClick = onOpenSubjects,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryCountPill(
                                    label = "Tasks",
                                    count = state.taskTotal,
                                    onClick = onOpenTasks,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                            ) {
                                SummaryCountPill(
                                    label = "Notes",
                                    count = state.noteTotal,
                                    onClick = onOpenNotes,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryCountPill(
                                    label = "Exams",
                                    count = state.examTotal,
                                    onClick = onOpenExams,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                } else if (state.filteredCount == 0) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Search,
                            title = "No matching results",
                            message = "Nothing matched \"${state.query.trim()}\"" +
                                if (state.filter != GlobalSearchFilter.ALL) " in ${state.filter.label}." else ".",
                            primaryActionLabel = "Clear search",
                            onPrimaryAction = viewModel::clearQuery
                        )
                    }
                } else {
                    val showSubjects = state.filter == GlobalSearchFilter.ALL || state.filter == GlobalSearchFilter.SUBJECTS
                    val showTasks = state.filter == GlobalSearchFilter.ALL || state.filter == GlobalSearchFilter.TASKS
                    val showNotes = state.filter == GlobalSearchFilter.ALL || state.filter == GlobalSearchFilter.NOTES
                    val showExams = state.filter == GlobalSearchFilter.ALL || state.filter == GlobalSearchFilter.EXAMS

                    if (showSubjects && state.results.subjects.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Subjects",
                                badgeText = "${state.results.subjects.size}"
                            )
                        }
                        items(state.results.subjects, key = { "sub_${it.id}" }) { subject ->
                            SubjectHitCard(subject = subject, onClick = onOpenSubjects)
                        }
                    }

                    if (showTasks && state.results.tasks.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Tasks",
                                badgeText = "${state.results.tasks.size}",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(state.results.tasks, key = { "task_${it.task.id}" }) { item ->
                            TaskHitCard(item = item, onClick = onOpenTasks)
                        }
                    }

                    if (showNotes && state.results.notes.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Notes",
                                badgeText = "${state.results.notes.size}",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(state.results.notes, key = { "note_${it.note.id}" }) { hit ->
                            NoteHitCard(hit = hit, onClick = onOpenNotes)
                        }
                    }

                    if (showExams && state.results.exams.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Exams",
                                badgeText = "${state.results.exams.size}",
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(state.results.exams, key = { "exam_${it.exam.id}" }) { item ->
                            ExamHitCard(item = item, today = state.today, onClick = onOpenExams)
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SummaryCountPill(
    label: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StudyCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SubjectHitCard(subject: SubjectEntity, onClick: () -> Unit) {
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildString {
                    if (subject.teacher.isNotBlank()) {
                        append(subject.teacher)
                        append(" · ")
                    }
                    append("${subject.credits} credits")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StudyBadge(
                text = "Subject",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun TaskHitCard(item: TaskWithSubject, onClick: () -> Unit) {
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.TaskAlt,
                contentDescription = null,
                tint = if (item.task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.task.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (item.task.isDone) TextDecoration.LineThrough else null
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    append("Due ${Formatters.formatDate(item.task.dueDateEpochDay)}")
                    if (!item.subjectName.isNullOrBlank()) append(" · ${item.subjectName}")
                    if (item.task.isDone) append(" · Done")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StudyBadge(
                text = "Task",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun NoteHitCard(hit: SearchNoteHit, onClick: () -> Unit) {
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.StickyNote2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hit.note.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(hit.subjectName)
                        if (hit.attachments.isNotEmpty()) {
                            append(" · ${hit.attachments.size} ${if (hit.attachments.size == 1) "file" else "files"}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hit.snippet.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = hit.snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StudyBadge(
                text = "Note",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun ExamHitCard(item: ExamWithSubject, today: LocalDate, onClick: () -> Unit) {
    val days = StudyCalculators.daysUntil(item.exam.dateEpochDay, today)
    val countdown = when {
        days < 0L -> "Past"
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "In $days days"
    }
    StudyCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.EventNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.subjectName} (${item.exam.type.label})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatDate(item.exam.dateEpochDay)} · $countdown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StudyBadge(
                text = "Exam",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}
