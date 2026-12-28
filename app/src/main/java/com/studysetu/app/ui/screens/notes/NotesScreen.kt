package com.studysetu.app.ui.screens.notes

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.SubjectDropdown
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val noteDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<SubjectNoteEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<SubjectNoteEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            StudyBackTopBar(
                title = "Notes",
                subtitle = "${state.allNotesCount} ${if (state.allNotesCount == 1) "note" else "notes"} saved offline",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (state.subjects.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add note"
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.subjects.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.StickyNote2,
                        title = "No subjects yet",
                        message = "Add your semester subjects first so you can organize study notes under each subject.",
                        primaryActionLabel = "Open Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else {
                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = { Text("Search inside notes…") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedSubjectId == null,
                            onClick = { viewModel.selectSubjectFilter(null) },
                            label = { Text("All") }
                        )
                        state.subjects.forEach { subject ->
                            FilterChip(
                                selected = state.selectedSubjectId == subject.id,
                                onClick = { viewModel.selectSubjectFilter(subject.id) },
                                label = { Text(subject.name, maxLines = 1) }
                            )
                        }
                    }
                }

                if (state.notes.isEmpty()) {
                    item {
                        val isFiltering = state.searchQuery.isNotBlank() || state.selectedSubjectId != null
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.StickyNote2,
                            title = if (isFiltering) "No matching notes" else "No notes yet",
                            message = if (isFiltering) {
                                "Try a different search word or switch subject filter."
                            } else {
                                "Save lecture summaries, formulas, and exam points under each subject for offline search anytime."
                            },
                            primaryActionLabel = if (isFiltering) "Clear filters" else "Add first note",
                            onPrimaryAction = {
                                if (isFiltering) {
                                    viewModel.updateSearchQuery("")
                                    viewModel.selectSubjectFilter(null)
                                } else {
                                    showAddDialog = true
                                }
                            }
                        )
                    }
                } else {
                    items(state.notes, key = { it.note.id }) { item ->
                        SubjectNoteCard(
                            item = item,
                            onEdit = { editingNote = item.note },
                            onDelete = { pendingDelete = item.note }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog && state.subjects.isNotEmpty()) {
        NoteEditorDialog(
            dialogTitle = "New Note",
            subjects = state.subjects,
            initialSubjectId = state.selectedSubjectId ?: state.subjects.first().id,
            initialTitle = "",
            initialContent = "",
            onDismiss = { showAddDialog = false },
            onSave = { subjectId, title, content ->
                viewModel.addNote(subjectId, title, content)
                showAddDialog = false
            }
        )
    }

    editingNote?.let { note ->
        NoteEditorDialog(
            dialogTitle = "Edit Note",
            subjects = state.subjects,
            initialSubjectId = note.subjectId,
            initialTitle = note.title,
            initialContent = note.content,
            onDismiss = { editingNote = null },
            onSave = { subjectId, title, content ->
                viewModel.updateNote(note, subjectId, title, content)
                editingNote = null
            }
        )
    }

    pendingDelete?.let { note ->
        ConfirmDeleteDialog(
            title = "Delete note?",
            message = "This removes '${note.title}' permanently.",
            onConfirm = {
                viewModel.deleteNote(note)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun SubjectNoteCard(
    item: NoteWithSubject,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val updatedDate = remember(item.note.updatedAtMillis) {
        Instant.ofEpochMilli(item.note.updatedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(noteDateFormatter)
    }

    StudyCard(onClick = onEdit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.note.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = item.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = updatedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit ${item.note.title}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete ${item.note.title}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        if (item.note.content.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.note.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NoteEditorDialog(
    dialogTitle: String,
    subjects: List<SubjectEntity>,
    initialSubjectId: Long,
    initialTitle: String,
    initialContent: String,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, title: String, content: String) -> Unit
) {
    var selectedSubjectId by remember {
        mutableStateOf(
            if (subjects.any { it.id == initialSubjectId }) initialSubjectId
            else subjects.first().id
        )
    }
    var title by remember { mutableStateOf(initialTitle) }
    var content by remember { mutableStateOf(initialContent) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SubjectDropdown(
                    subjects = subjects,
                    selectedSubjectId = selectedSubjectId,
                    onSubjectSelected = { id ->
                        if (id != null) selectedSubjectId = id
                    },
                    label = "Subject",
                    allowNone = false
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text("Note title") },
                    placeholder = { Text("e.g. Unit 2: Deadlocks") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Notes") },
                    placeholder = { Text("Write key points, formulas, definitions…") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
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
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) {
                        errorText = "Enter a title for this note."
                        return@Button
                    }
                    onSave(selectedSubjectId, cleanTitle, content.trim())
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
