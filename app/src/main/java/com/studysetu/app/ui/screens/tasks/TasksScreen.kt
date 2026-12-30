package com.studysetu.app.ui.screens.tasks

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.export.IcsCalendarExporter
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyDatePickerDialog
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.StudyTopBar
import com.studysetu.app.ui.components.SubjectDropdown
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.feedback.LocalStudyFeedback

private enum class TaskBucket { OVERDUE, TODAY, UPCOMING, COMPLETED }

@Composable
fun TasksScreen(
    viewModel: TasksViewModel,
    onOpenSubjects: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGpa: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenStudyPlan: () -> Unit,
    onOpenPractice: () -> Unit = {},
    onOpenRevisions: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onOpenDoubtChat: () -> Unit = {},
    onOpenMarks: () -> Unit = {},
    onOpenSemesterArchive: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    openAddDialogRequest: Boolean = false,
    onAddDialogRequestConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback = LocalStudyFeedback.current
    val semantic = StudyTheme.semanticColors

    var showDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var deletingTask by remember { mutableStateOf<TaskWithSubject?>(null) }
    var showCompleted by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(openAddDialogRequest) {
        if (openAddDialogRequest) {
            editingTask = null
            showDialog = true
            onAddDialogRequestConsumed()
        }
    }

    val pendingTotal = state.grouped.overdue.size + state.grouped.today.size + state.grouped.upcoming.size

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyTopBar(
                title = "Tasks",
                subtitle = if (pendingTotal == 0) "Assignments & deadlines" else "$pendingTotal pending",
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
                    IconButton(
                        onClick = {
                            if (pendingTotal == 0 && state.allExams.isEmpty()) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Add a pending task or exam first to export a calendar.")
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
            FloatingActionButton(
                onClick = {
                    editingTask = null
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add task")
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
                item { StudyLoadingState("Loading tasks…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load tasks.") }
            } else if (!state.hasAnyTasks) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.TaskAlt,
                        title = "No assignments yet",
                        message = "Add assignments, lab records, or revision tasks with due dates. They'll automatically group into Overdue, Today, and Upcoming.",
                        primaryActionLabel = "Add assignment",
                        onPrimaryAction = {
                            editingTask = null
                            showDialog = true
                        }
                    )
                }
            } else {
                // Summary counts strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TaskCountChip(
                            label = "Overdue",
                            count = state.grouped.overdue.size,
                            containerColor = semantic.dangerContainer,
                            contentColor = semantic.danger,
                            modifier = Modifier.weight(1f)
                        )
                        TaskCountChip(
                            label = "Today",
                            count = state.grouped.today.size,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TaskCountChip(
                            label = "Upcoming",
                            count = state.grouped.upcoming.size,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (state.grouped.overdue.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Overdue",
                            badgeText = "${state.grouped.overdue.size}",
                            badgeContainerColor = semantic.dangerContainer,
                            badgeContentColor = semantic.danger,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(state.grouped.overdue, key = { "od_${it.task.id}" }) { item ->
                        TaskItemCard(
                            item = item,
                            bucket = TaskBucket.OVERDUE,
                            today = state.today,
                            onToggleDone = { done -> if (done) feedback.playSuccess() else feedback.playTap(); viewModel.setTaskDone(item.task.id, done) },
                            onEdit = {
                                editingTask = item.task
                                showDialog = true
                            },
                            onDelete = { deletingTask = item }
                        )
                    }
                }

                if (state.grouped.today.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Today",
                            badgeText = "${state.grouped.today.size}",
                            badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(state.grouped.today, key = { "td_${it.task.id}" }) { item ->
                        TaskItemCard(
                            item = item,
                            bucket = TaskBucket.TODAY,
                            today = state.today,
                            onToggleDone = { done -> if (done) feedback.playSuccess() else feedback.playTap(); viewModel.setTaskDone(item.task.id, done) },
                            onEdit = {
                                editingTask = item.task
                                showDialog = true
                            },
                            onDelete = { deletingTask = item }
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
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(state.grouped.upcoming, key = { "up_${it.task.id}" }) { item ->
                        TaskItemCard(
                            item = item,
                            bucket = TaskBucket.UPCOMING,
                            today = state.today,
                            onToggleDone = { done -> if (done) feedback.playSuccess() else feedback.playTap(); viewModel.setTaskDone(item.task.id, done) },
                            onEdit = {
                                editingTask = item.task
                                showDialog = true
                            },
                            onDelete = { deletingTask = item }
                        )
                    }
                }

                if (state.grouped.completed.isNotEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            onClick = { showCompleted = !showCompleted }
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
                                        text = "Completed",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    StudyBadge(
                                        text = "${state.grouped.completed.size}",
                                        containerColor = semantic.goodContainer,
                                        contentColor = semantic.good
                                    )
                                }
                                Icon(
                                    imageVector = if (showCompleted) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showCompleted) "Hide completed" else "Show completed",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        AnimatedVisibility(visible = showCompleted) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.grouped.completed.forEach { item ->
                                    TaskItemCard(
                                        item = item,
                                        bucket = TaskBucket.COMPLETED,
                                        today = state.today,
                                        onToggleDone = { done -> if (done) feedback.playSuccess() else feedback.playTap(); viewModel.setTaskDone(item.task.id, done) },
                                        onEdit = {
                                            editingTask = item.task
                                            showDialog = true
                                        },
                                        onDelete = { deletingTask = item }
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showDialog) {
        TaskFormDialog(
            subjects = state.subjects,
            initial = editingTask,
            onDismiss = { showDialog = false },
            onSave = { title, subjectId, dueDate ->
                viewModel.saveTask(editingTask, title, subjectId, dueDate)
                showDialog = false
            }
        )
    }

    deletingTask?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete task?",
            message = "Delete \"${target.task.title}\"?",
            onConfirm = {
                viewModel.deleteTask(target.task)
                deletingTask = null
            },
            onDismiss = { deletingTask = null }
        )
    }

    if (showExportDialog) {
        val pendingTasks = state.allTasks.filter { !it.task.isDone }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export to Google Calendar") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Creates an .ics file you can import directly into Google Calendar for your assignment deadlines and exam dates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showExportDialog = false
                            val ics = IcsCalendarExporter.generateTasksIcs(state.allTasks)
                            IcsCalendarExporter.saveAndShareIcs(
                                context = context,
                                fileName = IcsCalendarExporter.TASKS_FILE_NAME,
                                icsContent = ics
                            ).onFailure { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(err.message ?: "Could not export tasks calendar.")
                                }
                            }
                        },
                        enabled = pendingTasks.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pending tasks only (${pendingTasks.size})")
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
                        Text("Exams & tasks (${state.allExams.size + pendingTasks.size})")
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
private fun TaskCountChip(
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
private fun TaskItemCard(
    item: TaskWithSubject,
    bucket: TaskBucket,
    today: LocalDate,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val dueBg = when (bucket) {
        TaskBucket.OVERDUE -> semantic.dangerContainer
        TaskBucket.TODAY -> MaterialTheme.colorScheme.primaryContainer
        TaskBucket.UPCOMING -> MaterialTheme.colorScheme.secondaryContainer
        TaskBucket.COMPLETED -> semantic.goodContainer
    }
    val dueFg = when (bucket) {
        TaskBucket.OVERDUE -> semantic.danger
        TaskBucket.TODAY -> MaterialTheme.colorScheme.onPrimaryContainer
        TaskBucket.UPCOMING -> MaterialTheme.colorScheme.onSecondaryContainer
        TaskBucket.COMPLETED -> semantic.good
    }
    val relativeLabel = when (bucket) {
        TaskBucket.COMPLETED -> "Done · ${Formatters.formatShortDate(item.task.dueDateEpochDay)}"
        else -> "${Formatters.formatRelativeDate(item.task.dueDateEpochDay, today)} · ${Formatters.formatShortDate(item.task.dueDateEpochDay)}"
    }

    StudyCard(
        containerColor = if (bucket == TaskBucket.COMPLETED) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        onClick = onEdit
    ) {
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
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (item.task.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (item.task.isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = relativeLabel,
                        containerColor = dueBg,
                        contentColor = dueFg
                    )
                    if (!item.subjectName.isNullOrBlank()) {
                        StudyBadge(
                            text = item.subjectName,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun TaskFormDialog(
    subjects: List<SubjectEntity>,
    initial: TaskEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, subjectId: Long?, dueDate: LocalDate) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var selectedSubjectId by remember(initial) { mutableStateOf(initial?.subjectId) }
    var dueDate by remember(initial) {
        mutableStateOf(
            initial?.let { LocalDate.ofEpochDay(it.dueDateEpochDay) } ?: LocalDate.now()
        )
    }
    var titleError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add task" else "Edit task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleError = null
                    },
                    label = { Text("Assignment / task") },
                    placeholder = { Text("DBMS Lab Record") },
                    isError = titleError != null,
                    supportingText = titleError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )

                if (subjects.isNotEmpty()) {
                    SubjectDropdown(
                        subjects = subjects,
                        selectedSubjectId = selectedSubjectId,
                        onSubjectSelected = { selectedSubjectId = it },
                        allowNone = true,
                        noneLabel = "General (no subject)"
                    )
                }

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
                                text = "Due date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatDate(dueDate.toEpochDay()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (initial != null) {
                    val calContext = LocalContext.current
                    val subjectName = subjects.firstOrNull { it.id == selectedSubjectId }?.name
                    OutlinedButton(
                        onClick = {
                            val item = TaskWithSubject(
                                task = initial.copy(
                                    title = title.trim().ifBlank { initial.title },
                                    subjectId = selectedSubjectId,
                                    dueDateEpochDay = dueDate.toEpochDay()
                                ),
                                subjectName = subjectName
                            )
                            IcsCalendarExporter.openTaskInCalendarApp(calContext, item)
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
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        titleError = "Enter a task title"
                        return@Button
                    }
                    onSave(trimmed, selectedSubjectId, dueDate)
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
            initialDate = dueDate,
            onDateSelected = { dueDate = it },
            onDismiss = { showDatePicker = false }
        )
    }
}
