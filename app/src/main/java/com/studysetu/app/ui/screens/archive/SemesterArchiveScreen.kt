package com.studysetu.app.ui.screens.archive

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.MarksCalculator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

private val archiveDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterArchiveScreen(
    viewModel: SemesterArchiveViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedArchive by remember { mutableStateOf<ArchivedSemesterUiItem?>(null) }
    var pendingDelete by remember { mutableStateOf<ArchivedSemesterUiItem?>(null) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = "Semester Archive",
                subtitle = "Archive old semesters & start fresh",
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
            if (state.isLoading) {
                item { StudyLoadingState("Loading archives…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load archives.") }
            }

            item {
                StudyCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Start a New Semester",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saves a snapshot of your current ${state.currentSubjectCount} ${if (state.currentSubjectCount == 1) "subject" else "subjects"}, attendance, marks, and CGPA before clearing active data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { showCreateDialog = true },
                        enabled = !state.isArchiving,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Archive current & start new")
                    }
                }
            }

            if (state.archives.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.HistoryEdu,
                        title = "No archived semesters yet",
                        message = "When a semester ends, archive it here to keep subjects, attendance, internal marks, and CGPA saved separately."
                    )
                }
            } else {
                items(state.archives, key = { it.entity.id }) { item ->
                    ArchivedSemesterCard(
                        item = item,
                        onOpen = { selectedArchive = item },
                        onDelete = { pendingDelete = item }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        val suggestedSem = (state.archives.maxOfOrNull { it.entity.semesterNumber } ?: 0) + 1
        CreateArchiveDialog(
            suggestedSemester = suggestedSem,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, semNum, keepGpa ->
                showCreateDialog = false
                viewModel.archiveAndStartNew(
                    archiveName = name,
                    semesterNumber = semNum,
                    keepGpaHistory = keepGpa
                )
            }
        )
    }

    selectedArchive?.let { archive ->
        ArchivedSemesterDetailDialog(
            item = archive,
            onDismiss = { selectedArchive = null }
        )
    }

    pendingDelete?.let { archive ->
        ConfirmDeleteDialog(
            title = "Delete archived semester?",
            message = "This permanently removes '${archive.entity.name}' from your archive.",
            onConfirm = {
                viewModel.deleteArchive(archive.entity)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun ArchivedSemesterCard(
    item: ArchivedSemesterUiItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val entity = item.entity
    val archivedDate = remember(entity.archivedAtMillis) {
        Instant.ofEpochMilli(entity.archivedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(archiveDateFormatter)
    }
    val semantic = StudyTheme.semanticColors

    StudyCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entity.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudyBadge(
                        text = "Sem ${entity.semesterNumber}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Archived $archivedDate • ${item.subjects.size} ${if (item.subjects.size == 1) "subject" else "subjects"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${entity.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ArchiveMetric(
                label = "SGPA",
                value = Formatters.formatGpa(entity.sgpa),
                modifier = Modifier.weight(1f)
            )
            ArchiveMetric(
                label = "CGPA",
                value = Formatters.formatGpa(entity.cgpa),
                modifier = Modifier.weight(1f)
            )
            ArchiveMetric(
                label = "Attendance",
                value = Formatters.formatPercent(entity.overallAttendancePercent),
                valueColor = entity.overallAttendancePercent?.let {
                    if (it >= 75f) semantic.good else semantic.warning
                } ?: MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            ArchiveMetric(
                label = "Marks Avg",
                value = Formatters.formatPercent(entity.overallMarksPercent),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ArchiveMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor
        )
    }
}

@Composable
private fun CreateArchiveDialog(
    suggestedSemester: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, semesterNumber: Int, keepGpaHistory: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("Semester $suggestedSemester") }
    var semText by remember { mutableStateOf(suggestedSemester.toString()) }
    var keepGpa by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Archive & Start New", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Your current subjects, timetable, attendance, internal marks, tasks, study sessions, and study plan will be cleared after saving this archive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Archive name") },
                    placeholder = { Text("Semester 3 (Odd 2026)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = semText,
                    onValueChange = { semText = it; error = null },
                    label = { Text("Semester number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Keep cumulative GPA history",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Keep past entries in SGPA/CGPA calculator",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = keepGpa, onCheckedChange = { keepGpa = it })
                }
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val semNum = semText.trim().toIntOrNull()
                    if (cleanName.isEmpty()) {
                        error = "Enter a name for this archive."
                        return@Button
                    }
                    if (semNum == null || semNum !in 1..20) {
                        error = "Semester number must be between 1 and 20."
                        return@Button
                    }
                    onConfirm(cleanName, semNum, keepGpa)
                }
            ) {
                Text("Archive & reset")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ArchivedSemesterDetailDialog(
    item: ArchivedSemesterUiItem,
    onDismiss: () -> Unit
) {
    val entity = item.entity
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(entity.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Sem ${entity.semesterNumber} • SGPA ${Formatters.formatGpa(entity.sgpa)} • CGPA ${Formatters.formatGpa(entity.cgpa)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Subjects (${item.subjects.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (item.subjects.isEmpty()) {
                    Text(
                        text = "No subjects were recorded in this semester.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    item.subjects.forEach { s ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${s.name} (${s.credits} cr)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Attendance: ${s.presentCount}/${s.totalCount} (${Formatters.formatPercent(s.attendancePercent)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val marksParts = buildList {
                                s.test1?.let { add("T1 ${MarksCalculator.formatScore(it)}/${MarksCalculator.formatScore(s.test1Max)}") }
                                s.test2?.let { add("T2 ${MarksCalculator.formatScore(it)}/${MarksCalculator.formatScore(s.test2Max)}") }
                                s.assignment?.let { add("Asgn ${MarksCalculator.formatScore(it)}/${MarksCalculator.formatScore(s.assignmentMax)}") }
                            }
                            Text(
                                text = if (marksParts.isNotEmpty()) {
                                    "Marks: ${marksParts.joinToString(" • ")} (${Formatters.formatPercent(s.marksPercent)})"
                                } else {
                                    "Marks: —"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider()
                    }
                }

                if (item.gpaEntries.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "GPA Entries (${item.gpaEntries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    item.gpaEntries.forEach { e ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sem ${e.semester} • ${e.subjectName}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${e.credits}cr • ${e.gradeLabel} (${e.gradePoint})",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
