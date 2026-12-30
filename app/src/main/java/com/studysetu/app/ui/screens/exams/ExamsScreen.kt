package com.studysetu.app.ui.screens.exams

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.export.IcsCalendarExporter
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyDatePickerDialog
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.SubjectDropdown
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun ExamsScreen(
    viewModel: ExamsViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamEntity?>(null) }
    var deletingExam by remember { mutableStateOf<ExamWithSubject?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Exams",
                subtitle = "Internal & end-sem countdown",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            if (state.allExams.isEmpty() && state.allTasks.none { !it.task.isDone }) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Add an exam or task first to export a calendar.")
                                }
                            } else {
                                showExportDialog = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = "Export to Google Calendar (.ics)"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (state.subjects.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        editingExam = null
                        showDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add exam")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            if (state.isLoading) {
                item { StudyLoadingState("Loading exams…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load exams.") }
            } else if (state.subjects.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.MenuBook,
                        title = "Add subjects first",
                        message = "Create your semester subjects before scheduling internal or end-sem exams.",
                        primaryActionLabel = "Go to Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = state.filter == filter,
                                onClick = { viewModel.selectFilter(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }
                }

                if (state.upcomingExams.isEmpty() && state.pastExams.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.EventNote,
                            title = "No exams added",
                            message = "Add your internal tests and end-semester exams to see live countdowns here and on Home.",
                            primaryActionLabel = "Add exam",
                            onPrimaryAction = {
                                editingExam = null
                                showDialog = true
                            }
                        )
                    }
                } else {
                    if (state.upcomingExams.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Upcoming",
                                badgeText = "${state.upcomingExams.size}"
                            )
                        }
                        items(state.upcomingExams, key = { it.exam.id }) { item ->
                            ExamItemCard(
                                item = item,
                                today = state.today,
                                isPast = false,
                                onEdit = {
                                    editingExam = item.exam
                                    showDialog = true
                                },
                                onDelete = { deletingExam = item }
                            )
                        }
                    }

                    if (state.pastExams.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Past",
                                badgeText = "${state.pastExams.size}",
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(state.pastExams, key = { it.exam.id }) { item ->
                            ExamItemCard(
                                item = item,
                                today = state.today,
                                isPast = true,
                                onEdit = {
                                    editingExam = item.exam
                                    showDialog = true
                                },
                                onDelete = { deletingExam = item }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showDialog && state.subjects.isNotEmpty()) {
        ExamFormDialog(
            subjects = state.subjects,
            initial = editingExam,
            onDismiss = { showDialog = false },
            onSave = { subjectId, date, type ->
                viewModel.saveExam(editingExam, subjectId, date, type)
                showDialog = false
            }
        )
    }

    deletingExam?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete exam?",
            message = "Remove ${target.subjectName} (${target.exam.type.label}) on ${Formatters.formatDate(target.exam.dateEpochDay)}?",
            onConfirm = {
                viewModel.deleteExam(target.exam)
                deletingExam = null
            },
            onDismiss = { deletingExam = null }
        )
    }

    if (showExportDialog) {
        val pendingTaskCount = state.allTasks.count { !it.task.isDone }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export to Google Calendar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Creates an .ics file you can import directly into Google Calendar (with 1-day exam reminders).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showExportDialog = false
                            val ics = IcsCalendarExporter.generateExamsIcs(state.allExams)
                            IcsCalendarExporter.saveAndShareIcs(
                                context = context,
                                fileName = IcsCalendarExporter.EXAMS_FILE_NAME,
                                icsContent = ics
                            ).onFailure { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(err.message ?: "Could not export exams calendar.")
                                }
                            }
                        },
                        enabled = state.allExams.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Exams only (${state.allExams.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            showExportDialog = false
                            val ics = IcsCalendarExporter.generateCalendarIcs(
                                exams = state.allExams,
                                tasks = state.allTasks
                            )
                            IcsCalendarExporter.saveAndShareIcs(
                                context = context,
                                fileName = IcsCalendarExporter.COMBINED_FILE_NAME,
                                icsContent = ics
                            ).onFailure { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(err.message ?: "Could not export calendar.")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Exams & tasks (${state.allExams.size + pendingTaskCount})")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ExamItemCard(
    item: ExamWithSubject,
    today: LocalDate,
    isPast: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val days = StudyCalculators.daysUntil(item.exam.dateEpochDay, today)
    val typeBg = if (item.exam.type == ExamType.END_SEM) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val typeFg = if (item.exam.type == ExamType.END_SEM) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    StudyCard(
        containerColor = if (isPast) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        onClick = onEdit
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Countdown pill box
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = when {
                    isPast -> MaterialTheme.colorScheme.surfaceVariant
                    days == 0L -> MaterialTheme.colorScheme.errorContainer
                    days <= 3L -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.width(68.dp)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val value = when {
                        isPast -> "Past"
                        days == 0L -> "Today"
                        else -> "$days"
                    }
                    val sub = when {
                        isPast -> "Done"
                        days == 0L -> "Exam"
                        days == 1L -> "day"
                        else -> "days"
                    }
                    val fg = when {
                        isPast -> MaterialTheme.colorScheme.onSurfaceVariant
                        days == 0L -> MaterialTheme.colorScheme.error
                        days <= 3L -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = fg
                    )
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = fg
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = item.exam.type.label,
                        containerColor = typeBg,
                        contentColor = typeFg
                    )
                    Text(
                        text = Formatters.formatDate(item.exam.dateEpochDay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete exam",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ExamFormDialog(
    subjects: List<SubjectEntity>,
    initial: ExamEntity?,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, date: LocalDate, type: ExamType) -> Unit
) {
    var selectedSubjectId by remember(initial, subjects) {
        mutableStateOf<Long?>(initial?.subjectId ?: subjects.firstOrNull()?.id)
    }
    var selectedDate by remember(initial) {
        mutableStateOf(
            initial?.let { LocalDate.ofEpochDay(it.dateEpochDay) } ?: LocalDate.now().plusDays(7)
        )
    }
    var selectedType by remember(initial) {
        mutableStateOf(initial?.type ?: ExamType.INTERNAL)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add exam" else "Edit exam") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SubjectDropdown(
                    subjects = subjects,
                    selectedSubjectId = selectedSubjectId,
                    onSubjectSelected = { selectedSubjectId = it }
                )

                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Exam date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatDate(selectedDate.toEpochDay()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Exam type",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(type.label) }
                            )
                        }
                    }
                }

                if (initial != null) {
                    val calContext = LocalContext.current
                    val subject = subjects.firstOrNull { it.id == selectedSubjectId }
                    if (subject != null) {
                        OutlinedButton(
                            onClick = {
                                val item = ExamWithSubject(
                                    exam = initial.copy(
                                        subjectId = subject.id,
                                        dateEpochDay = selectedDate.toEpochDay(),
                                        type = selectedType
                                    ),
                                    subjectName = subject.name,
                                    teacherName = subject.teacher
                                )
                                IcsCalendarExporter.openExamInCalendarApp(calContext, item)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add to Google Calendar")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subjectId = selectedSubjectId ?: return@Button
                    onSave(subjectId, selectedDate, selectedType)
                }
            ) {
                Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        StudyDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = { selectedDate = it },
            onDismiss = { showDatePicker = false }
        )
    }
}
