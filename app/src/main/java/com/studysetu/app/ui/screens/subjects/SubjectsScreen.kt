package com.studysetu.app.ui.screens.subjects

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.BuildConfig
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudySpacing
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun SubjectsScreen(
    viewModel: SubjectsViewModel,
    onBack: () -> Unit,
    showDebugControls: Boolean = BuildConfig.DEBUG
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showDialog by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var deletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Subjects",
                subtitle = if (state.subjects.isEmpty()) {
                    "Semester courses"
                } else {
                    "${state.subjects.size} ${if (state.subjects.size == 1) "subject" else "subjects"} · ${state.totalCredits} credits"
                },
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingSubject = null
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add subject")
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
            when {
                state.isLoading -> {
                    item { StudyLoadingState("Loading subjects…") }
                }
                state.errorMessage != null -> {
                    item {
                        StudyErrorState(
                            message = state.errorMessage ?: "Could not load subjects.",
                            onRetry = null
                        )
                    }
                }
                state.subjects.isEmpty() -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MenuBook,
                            title = "No subjects yet",
                            message = "Add each course from your semester along with the faculty name and credits.",
                            primaryActionLabel = "Add subject",
                            onPrimaryAction = {
                                editingSubject = null
                                showDialog = true
                            },
                            secondaryActionLabel = if (showDebugControls) "Load sample semester" else null,
                            onSecondaryAction = if (showDebugControls) {
                                {
                                    viewModel.loadSampleSemester()
                                    scope.launch { snackbarHostState.showSnackbar("Sample semester loaded") }
                                }
                            } else null
                        )
                    }
                }
                else -> {
                    items(state.subjects, key = { it.id }) { subject ->
                        SubjectItemCard(
                            subject = subject,
                            onEdit = {
                                editingSubject = subject
                                showDialog = true
                            },
                            onDelete = { deletingSubject = subject }
                        )
                    }
                    item { Spacer(Modifier.height(StudySpacing.bottomBarClearance)) }
                }
            }
        }
    }

    if (showDialog) {
        SubjectFormDialog(
            initial = editingSubject,
            onDismiss = { showDialog = false },
            onSave = { name, teacher, credits ->
                val wasEdit = editingSubject != null
                viewModel.saveSubject(editingSubject, name, teacher, credits)
                showDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(if (wasEdit) "Updated $name" else "Added $name")
                }
            }
        )
    }

    deletingSubject?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete subject?",
            message = "Deleting \"${target.name}\" will also remove its timetable classes, attendance records, and exams. Linked tasks will remain as General tasks.",
            onConfirm = {
                viewModel.deleteSubject(target)
                deletingSubject = null
                scope.launch { snackbarHostState.showSnackbar("Deleted ${target.name}") }
            },
            onDismiss = { deletingSubject = null }
        )
    }
}

@Composable
private fun SubjectItemCard(
    subject: SubjectEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    StudyCard(onClick = onEdit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyBadge(
                        text = "${subject.credits} ${if (subject.credits == 1) "credit" else "credits"}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (subject.teacher.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = subject.teacher,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${subject.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete ${subject.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectFormDialog(
    initial: SubjectEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, teacher: String, credits: Int) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var teacher by remember(initial) { mutableStateOf(initial?.teacher.orEmpty()) }
    var creditsText by remember(initial) { mutableStateOf(initial?.credits?.toString() ?: "4") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var creditsError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Add subject" else "Edit subject")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text("Subject name") },
                    placeholder = { Text("Data Structures & Algorithms") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Teacher (optional)") },
                    placeholder = { Text("Dr. Meera Nair") },
                    singleLine = true,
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val credits = creditsText.toIntOrNull()
                    if (trimmedName.isEmpty()) {
                        nameError = "Enter a subject name"
                        return@Button
                    }
                    if (credits == null || credits !in 1..12) {
                        creditsError = "Enter credits between 1 and 12"
                        return@Button
                    }
                    onSave(trimmedName, teacher.trim(), credits)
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
