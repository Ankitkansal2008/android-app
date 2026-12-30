package com.studysetu.app.ui.screens.gpa

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.IndianGradeScale
import com.studysetu.app.util.SemesterGpaSummary
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun GpaScreen(
    viewModel: GpaViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<GpaEntryEntity?>(null) }
    var defaultSemester by remember { mutableIntStateOf(1) }
    var deletingEntry by remember { mutableStateOf<GpaEntryEntity?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = "SGPA / CGPA",
                subtitle = "10-point CBCS grading scale",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEntry = null
                    defaultSemester = state.defaultNextSemester.coerceIn(1, 12)
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add course grade")
            }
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
                item { StudyLoadingState("Loading grades…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load grades.") }
            }

            item {
                CgpaHeroCard(
                    cgpa = state.summary.cgpa,
                    totalCredits = state.summary.totalCredits,
                    semesterCount = state.summary.semesters.size,
                    courseCount = state.summary.totalCourses
                )
            }

            if (state.subjects.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Import current subjects into a semester")
                    }
                }
            }

            // Compact 10-point scale legend
            item {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "10-point scale",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = IndianGradeScale.options.joinToString("  ·  ") { "${it.label}=${it.points}" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (state.summary.semesters.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.School,
                        title = "Track your SGPA & CGPA",
                        message = "Add subjects with credits and grades for each semester to calculate credit-weighted SGPA and overall CGPA automatically.",
                        primaryActionLabel = "Add first course",
                        onPrimaryAction = {
                            editingEntry = null
                            defaultSemester = 1
                            showDialog = true
                        }
                    )
                }
            } else {
                items(state.summary.semesters, key = { it.semester }) { semSummary ->
                    SemesterCard(
                        summary = semSummary,
                        onAddCourse = {
                            editingEntry = null
                            defaultSemester = semSummary.semester
                            showDialog = true
                        },
                        onEditEntry = { entry ->
                            editingEntry = entry
                            defaultSemester = entry.semester
                            showDialog = true
                        },
                        onDeleteEntry = { entry -> deletingEntry = entry }
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showDialog) {
        GpaEntryDialog(
            initial = editingEntry,
            defaultSemester = defaultSemester,
            subjects = state.subjects,
            onDismiss = { showDialog = false },
            onSave = { semester, name, credits, gradeLabel, gradePoint ->
                viewModel.saveEntry(editingEntry, semester, name, credits, gradeLabel, gradePoint)
                showDialog = false
            }
        )
    }

    if (showImportDialog) {
        ImportSemesterDialog(
            defaultSemester = state.defaultNextSemester.coerceIn(1, 12),
            subjectCount = state.subjects.size,
            onDismiss = { showImportDialog = false },
            onImport = { sem ->
                showImportDialog = false
                viewModel.importSubjectsToSemester(sem) { count ->
                    scope.launch {
                        snackbarHostState.showSnackbar("Imported $count subjects into Semester $sem (edit grades anytime)")
                    }
                }
            }
        )
    }

    deletingEntry?.let { target ->
        ConfirmDeleteDialog(
            title = "Remove course grade?",
            message = "Delete \"${target.subjectName}\" (${target.gradeLabel}, ${target.credits} credits) from Semester ${target.semester}?",
            confirmLabel = "Remove",
            onConfirm = {
                viewModel.deleteEntry(target)
                deletingEntry = null
            },
            onDismiss = { deletingEntry = null }
        )
    }
}

@Composable
private fun CgpaHeroCard(
    cgpa: Float?,
    totalCredits: Int,
    semesterCount: Int,
    courseCount: Int
) {
    StudyCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Overall CGPA",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = Formatters.formatGpa(cgpa),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (cgpa != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "/ 10.00",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StudyBadge(
                    text = "$semesterCount ${if (semesterCount == 1) "semester" else "semesters"}",
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$totalCredits credits · $courseCount ${if (courseCount == 1) "course" else "courses"}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun SemesterCard(
    summary: SemesterGpaSummary,
    onAddCourse: () -> Unit,
    onEditEntry: (GpaEntryEntity) -> Unit,
    onDeleteEntry: (GpaEntryEntity) -> Unit
) {
    val semantic = StudyTheme.semanticColors

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Semester ${summary.semester}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${summary.totalCredits} credits · ${summary.entries.size} ${if (summary.entries.size == 1) "subject" else "subjects"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "SGPA ${Formatters.formatGpa(summary.sgpa)}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                IconButton(onClick = onAddCourse) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add course to Semester ${summary.semester}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))

        summary.entries.forEachIndexed { index, entry ->
            val gradeBg = when {
                entry.gradePoint >= 9 -> semantic.goodContainer
                entry.gradePoint >= 7 -> MaterialTheme.colorScheme.primaryContainer
                entry.gradePoint >= 4 -> semantic.warningContainer
                else -> semantic.dangerContainer
            }
            val gradeFg = when {
                entry.gradePoint >= 9 -> semantic.good
                entry.gradePoint >= 7 -> MaterialTheme.colorScheme.onPrimaryContainer
                entry.gradePoint >= 4 -> semantic.warning
                else -> semantic.danger
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.surface,
                onClick = { onEditEntry(entry) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyBadge(
                        text = "${entry.gradeLabel} (${entry.gradePoint})",
                        containerColor = gradeBg,
                        contentColor = gradeFg
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.subjectName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${entry.credits} ${if (entry.credits == 1) "credit" else "credits"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDeleteEntry(entry) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete ${entry.subjectName}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (index < summary.entries.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GpaEntryDialog(
    initial: GpaEntryEntity?,
    defaultSemester: Int,
    subjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onSave: (semester: Int, name: String, credits: Int, gradeLabel: String, gradePoint: Int) -> Unit
) {
    var semester by remember(initial, defaultSemester) {
        mutableIntStateOf(initial?.semester ?: defaultSemester)
    }
    var subjectName by remember(initial) { mutableStateOf(initial?.subjectName.orEmpty()) }
    var creditsText by remember(initial) { mutableStateOf(initial?.credits?.toString() ?: "4") }
    var selectedGrade by remember(initial) {
        mutableStateOf(
            initial?.let { IndianGradeScale.byLabel(it.gradeLabel) } ?: IndianGradeScale.options[1]
        )
    }
    var nameError by remember { mutableStateOf<String?>(null) }
    var creditsError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add course grade" else "Edit course grade") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Semester",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..8).forEach { sem ->
                            FilterChip(
                                selected = semester == sem,
                                onClick = { semester = sem },
                                label = { Text("Sem $sem") }
                            )
                        }
                    }
                }

                if (initial == null && subjects.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subject ->
                            FilterChip(
                                selected = subjectName.equals(subject.name, ignoreCase = true),
                                onClick = {
                                    subjectName = subject.name
                                    creditsText = subject.credits.toString()
                                    nameError = null
                                    creditsError = null
                                },
                                label = { Text(subject.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subjectName,
                    onValueChange = {
                        subjectName = it
                        nameError = null
                    },
                    label = { Text("Subject name") },
                    placeholder = { Text("Operating Systems") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 2) {
                            creditsText = input
                            creditsError = null
                        }
                    },
                    label = { Text("Credits") },
                    placeholder = { Text("1 – 12") },
                    singleLine = true,
                    isError = creditsError != null,
                    supportingText = creditsError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Grade (${selectedGrade.description})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IndianGradeScale.options.forEach { option ->
                            FilterChip(
                                selected = selectedGrade.label == option.label,
                                onClick = { selectedGrade = option },
                                label = { Text("${option.label} · ${option.points}") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = subjectName.trim()
                    val credits = creditsText.toIntOrNull()
                    if (trimmed.isEmpty()) {
                        nameError = "Enter a subject name"
                        return@Button
                    }
                    if (credits == null || credits !in 1..12) {
                        creditsError = "Enter credits between 1 and 12"
                        return@Button
                    }
                    onSave(semester, trimmed, credits, selectedGrade.label, selectedGrade.points)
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
}

@Composable
private fun ImportSemesterDialog(
    defaultSemester: Int,
    subjectCount: Int,
    onDismiss: () -> Unit,
    onImport: (Int) -> Unit
) {
    var selectedSem by remember(defaultSemester) { mutableIntStateOf(defaultSemester) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import subjects") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Add all $subjectCount current subjects (with their credits) into the selected semester. Grades default to A (8) so you can adjust them easily.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..8).forEach { sem ->
                        FilterChip(
                            selected = selectedSem == sem,
                            onClick = { selectedSem = sem },
                            label = { Text("Sem $sem") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onImport(selectedSem) }) {
                Text("Import to Sem $selectedSem")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
