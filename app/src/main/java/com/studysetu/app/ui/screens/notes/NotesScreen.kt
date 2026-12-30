package com.studysetu.app.ui.screens.notes

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.notes.NoteAttachmentStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.studysetu.app.notes.RenderedPdfPage
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.SubjectDropdown
import com.studysetu.app.ui.theme.StudyMedia
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

private val noteDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit = {},
    onOpenQuiz: (Long) -> Unit = {},
    onOpenDeck: (Long) -> Unit = {},
    onOpenNoteTeach: (Long) -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddTextDialog by remember { mutableStateOf(false) }
    var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingUploadName by remember { mutableStateOf("") }
    var viewingNoteId by remember { mutableStateOf<Long?>(null) }
    var editingNote by remember { mutableStateOf<SubjectNoteEntity?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<SubjectNoteEntity?>(null) }
    var pendingDeleteAttachment by remember { mutableStateOf<NoteAttachmentEntity?>(null) }
    var viewingAttachment by remember { mutableStateOf<NoteAttachmentEntity?>(null) }
    var targetNoteIdForPicker by remember { mutableStateOf<Long?>(null) }

    val uploadNewNoteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingUploadName = NoteAttachmentStorage.queryDisplayName(context, uri)
            pendingUploadUri = uri
        }
    }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val noteId = targetNoteIdForPicker ?: return@rememberLauncherForActivityResult
        targetNoteIdForPicker = null
        if (uri != null) {
            viewModel.attachFileToNote(context, noteId, uri)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val viewingItem = viewingNoteId?.let { id ->
        state.notes.firstOrNull { it.note.id == id }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Notes",
                subtitle = "${state.allNotesCount} ${if (state.allNotesCount == 1) "note" else "notes"} offline",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (state.subjects.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        if (!state.isBusyAttachment) {
                            uploadNewNoteLauncher.launch(NoteAttachmentStorage.PICKER_MIME_TYPES)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = "Upload note"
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
                start = StudySpacing.md,
                end = StudySpacing.md,
                top = StudySpacing.sm,
                bottom = StudySpacing.bottomBarClearance
            ),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            if (state.isLoading) {
                item { StudyLoadingState("Loading notes…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load notes.") }
            } else if (state.subjects.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.StickyNote2,
                        title = "No subjects yet",
                        message = "Add your semester subjects first so you can upload PDF, image, PPT/PPTX, or DOC/DOCX notes under each subject.",
                        primaryActionLabel = "Open Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                uploadNewNoteLauncher.launch(NoteAttachmentStorage.PICKER_MIME_TYPES)
                            },
                            enabled = !state.isBusyAttachment,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Upload note", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showAddTextDialog = true },
                            enabled = !state.isBusyAttachment,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Write text note", maxLines = 1)
                        }
                    }
                }

                if (state.isBusyAttachment) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Saving file & extracting text on-device…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = { Text("Search notes & extracted text…") },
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
                            icon = Icons.Rounded.UploadFile,
                            title = if (isFiltering) "No matching notes" else "Upload your first note",
                            message = if (isFiltering) {
                                "Try a different search word or switch subject filter."
                            } else {
                                "Pick a PDF, image, PPT/PPTX, or DOC/DOCX file to save offline with on-device text extraction. Use AI Teach to explain, summarise, quiz, or ask doubts."
                            },
                            primaryActionLabel = if (isFiltering) "Clear filters" else "Upload note file",
                            onPrimaryAction = {
                                if (isFiltering) {
                                    viewModel.updateSearchQuery("")
                                    viewModel.selectSubjectFilter(null)
                                } else {
                                    uploadNewNoteLauncher.launch(NoteAttachmentStorage.PICKER_MIME_TYPES)
                                }
                            },
                            secondaryActionLabel = if (isFiltering) null else "Write text note",
                            onSecondaryAction = if (isFiltering) null else ({ showAddTextDialog = true })
                        )
                    }
                } else {
                    items(state.notes, key = { it.note.id }) { item ->
                        SubjectNoteCard(
                            item = item,
                            onOpen = {
                                viewModel.clearAiError()
                                viewingNoteId = item.note.id
                            },
                            onEdit = { editingNote = item.note },
                            onDelete = { pendingDeleteNote = item.note }
                        )
                    }
                }
            }
        }
    }

    pendingUploadUri?.let { uri ->
        val defaultTitle = remember(pendingUploadName) {
            pendingUploadName.substringBeforeLast('.').ifBlank { pendingUploadName }.ifBlank { "Uploaded note" }
        }
        UploadNoteMetaDialog(
            fileName = pendingUploadName.ifBlank { "Selected file" },
            subjects = state.subjects,
            initialSubjectId = state.selectedSubjectId ?: state.subjects.first().id,
            initialTitle = defaultTitle,
            onDismiss = {
                pendingUploadUri = null
                pendingUploadName = ""
            },
            onSave = { subjectId, title ->
                val targetUri = uri
                pendingUploadUri = null
                pendingUploadName = ""
                viewModel.uploadNewNoteFromFile(
                    context = context,
                    subjectId = subjectId,
                    title = title,
                    uri = targetUri
                ) { createdId ->
                    viewingNoteId = createdId
                }
            }
        )
    }

    if (showAddTextDialog && state.subjects.isNotEmpty()) {
        NoteEditorDialog(
            dialogTitle = "New Text Note",
            subjects = state.subjects,
            initialSubjectId = state.selectedSubjectId ?: state.subjects.first().id,
            initialTitle = "",
            initialContent = "",
            onDismiss = { showAddTextDialog = false },
            onSave = { subjectId, title, content ->
                viewModel.addNote(subjectId, title, content)
                showAddTextDialog = false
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

    viewingItem?.let { item ->
        NoteDetailDialog(
            item = item,
            isBusyAttachment = state.isBusyAttachment,
            isGeneratingQuiz = state.isGeneratingQuiz,
            isGeneratingFlashcards = state.isGeneratingFlashcards,
            aiError = state.aiError,
            onDismiss = {
                viewModel.clearAiError()
                viewingNoteId = null
            },
            onEdit = {
                editingNote = item.note
            },
            onAttach = {
                targetNoteIdForPicker = item.note.id
                attachLauncher.launch(NoteAttachmentStorage.PICKER_MIME_TYPES)
            },
            onOpenAttachment = { att -> viewingAttachment = att },
            onDeleteAttachment = { att -> pendingDeleteAttachment = att },
            onTeachFromNote = {
                viewModel.clearAiError()
                viewingNoteId = null
                onOpenNoteTeach(item.note.id)
            },
            onGenerateQuiz = {
                viewModel.generateQuizFromNote(context, item) { quizId ->
                    viewingNoteId = null
                    onOpenQuiz(quizId)
                }
            },
            onGenerateFlashcards = {
                viewModel.generateFlashcardsFromNote(context, item) { deckId ->
                    viewingNoteId = null
                    onOpenDeck(deckId)
                }
            },
            onOpenSettings = {
                viewModel.clearAiError()
                viewingNoteId = null
                onOpenSettings()
            }
        )
    }

    viewingAttachment?.let { att ->
        when {
            NoteAttachmentStorage.isImageMime(att.mimeType) -> {
                ImageViewerDialog(
                    attachment = att,
                    onDismiss = { viewingAttachment = null }
                )
            }
            NoteAttachmentStorage.isPdfMime(att.mimeType) ||
                att.displayName.endsWith(".pdf", ignoreCase = true) -> {
                PdfViewerDialog(
                    attachment = att,
                    onDismiss = { viewingAttachment = null }
                )
            }
            else -> {
                ExtractedTextViewerDialog(
                    attachment = att,
                    onDismiss = { viewingAttachment = null }
                )
            }
        }
    }

    pendingDeleteNote?.let { note ->
        ConfirmDeleteDialog(
            title = "Delete note?",
            message = "This removes '${note.title}' and its attached files permanently.",
            onConfirm = {
                if (viewingNoteId == note.id) viewingNoteId = null
                viewModel.deleteNote(note)
                pendingDeleteNote = null
            },
            onDismiss = { pendingDeleteNote = null }
        )
    }

    pendingDeleteAttachment?.let { att ->
        ConfirmDeleteDialog(
            title = "Delete attachment?",
            message = "Remove '${att.displayName}' from this note?",
            onConfirm = {
                viewModel.deleteAttachment(att)
                pendingDeleteAttachment = null
            },
            onDismiss = { pendingDeleteAttachment = null }
        )
    }
}

@Composable
private fun SubjectNoteCard(
    item: NoteWithSubject,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val updatedDate = remember(item.note.updatedAtMillis) {
        Instant.ofEpochMilli(item.note.updatedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(noteDateFormatter)
    }
    val kindLabels = remember(item.attachments) {
        item.attachments.map { NoteAttachmentStorage.fileKindLabel(it.mimeType, it.displayName) }.distinct()
    }
    val previewText = item.note.content.ifBlank { item.note.extractedText }

    StudyCard(onClick = onOpen) {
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
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = item.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    kindLabels.forEach { label ->
                        StudyBadge(
                            text = label,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (item.attachments.size > 1) {
                        StudyBadge(
                            text = "${item.attachments.size} files",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${item.note.title}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete ${item.note.title}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        if (previewText.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = previewText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NoteDetailDialog(
    item: NoteWithSubject,
    isBusyAttachment: Boolean,
    isGeneratingQuiz: Boolean,
    isGeneratingFlashcards: Boolean,
    aiError: NoteAiMessage?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onAttach: () -> Unit,
    onOpenAttachment: (NoteAttachmentEntity) -> Unit,
    onDeleteAttachment: (NoteAttachmentEntity) -> Unit,
    onTeachFromNote: () -> Unit,
    onGenerateQuiz: () -> Unit,
    onGenerateFlashcards: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    var showExtractedText by remember(item.note.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(item.note.title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                StudyBadge(
                    text = item.subjectName,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = onTeachFromNote,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("AI teach from this note")
                }

                val shareContext = LocalContext.current
                val shareScope = rememberCoroutineScope()
                val shareDark = StudyTheme.isDarkTheme
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val text = com.studysetu.app.export.NoteShareExporter.formatNoteText(
                                title = item.note.title,
                                subjectName = item.subjectName,
                                content = item.note.content,
                                extractedText = item.note.extractedText
                            )
                            com.studysetu.app.export.NoteShareExporter.shareAsText(
                                context = shareContext,
                                title = item.note.title,
                                formattedText = text
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Share text", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            shareScope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    com.studysetu.app.export.NoteShareExporter.saveNotePng(
                                        context = shareContext,
                                        title = item.note.title,
                                        subjectName = item.subjectName,
                                        content = item.note.content.ifBlank { item.note.extractedText },
                                        isDark = shareDark
                                    )
                                }
                                com.studysetu.app.export.NoteShareExporter.sharePng(shareContext, file)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Share image", maxLines = 1)
                    }
                }

                if (item.note.content.isNotBlank()) {
                    Text(
                        text = item.note.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else if (item.note.extractedText.isBlank()) {
                    Text(
                        text = "No typed text yet. Upload a file or tap Edit text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (item.note.extractedText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = { showExtractedText = !showExtractedText },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Extracted text (${item.note.extractedText.length} chars)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (showExtractedText) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showExtractedText) "Collapse extracted text" else "Expand extracted text",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (showExtractedText) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.note.extractedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Attachments (${item.attachments.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = onAttach,
                        enabled = !isBusyAttachment
                    ) {
                        if (isBusyAttachment) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Saving…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Attach file")
                        }
                    }
                }

                if (item.attachments.isEmpty()) {
                    Text(
                        text = "Attach PDFs, images, PPT/PPTX, or DOC/DOCX — copied into app storage with on-device text extraction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    item.attachments.forEach { att ->
                        AttachmentRowCard(
                            attachment = att,
                            onOpen = { onOpenAttachment(att) },
                            onDelete = { onDeleteAttachment(att) }
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Generate with AI",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Uses this note's text, extracted text, and attached images/PDF pages (up to 3 pages) via Gemini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onGenerateQuiz,
                        enabled = !isGeneratingQuiz && !isGeneratingFlashcards,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isGeneratingQuiz) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Quiz…", maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Quiz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Quiz", maxLines = 1)
                        }
                    }
                    FilledTonalButton(
                        onClick = onGenerateFlashcards,
                        enabled = !isGeneratingQuiz && !isGeneratingFlashcards,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isGeneratingFlashcards) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Cards…", maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Style,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Flashcards", maxLines = 1)
                        }
                    }
                }

                aiError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = semantic.warningContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = err.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.warning
                            )
                            Text(
                                text = err.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (err.showSettingsAction) {
                                TextButton(
                                    onClick = onOpenSettings,
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Open Settings")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        dismissButton = {
            TextButton(onClick = onEdit) {
                Text("Edit text")
            }
        }
    )
}

@Composable
private fun AttachmentRowCard(
    attachment: NoteAttachmentEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val isImage = NoteAttachmentStorage.isImageMime(attachment.mimeType)
    val isPdf = NoteAttachmentStorage.isPdfMime(attachment.mimeType) ||
        attachment.displayName.endsWith(".pdf", ignoreCase = true)
    val isPpt = NoteAttachmentStorage.isPptMime(attachment.mimeType, attachment.displayName)
    val kindLabel = NoteAttachmentStorage.fileKindLabel(attachment.mimeType, attachment.displayName)
    var thumbBitmap by remember(attachment.localPath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(attachment.localPath, isImage) {
        if (isImage) {
            thumbBitmap = NoteAttachmentStorage.decodeImageBitmap(attachment.localPath, maxDimensionPx = 220)
        }
    }

    val icon = when {
        isImage -> Icons.Rounded.Image
        isPdf -> Icons.Rounded.PictureAsPdf
        isPpt -> Icons.Rounded.Slideshow
        else -> Icons.Rounded.Description
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val bmp = thumbBitmap
            if (isImage && bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val extractNote = if (attachment.extractedText.isNotBlank()) " · Text ready" else ""
                Text(
                    text = "$kindLabel · ${NoteAttachmentStorage.formatFileSize(attachment.sizeBytes)}$extractNote · Tap to view",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete ${attachment.displayName}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ImageViewerDialog(
    attachment: NoteAttachmentEntity,
    onDismiss: () -> Unit
) {
    var bitmap by remember(attachment.localPath) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(attachment.localPath) { mutableStateOf(false) }

    LaunchedEffect(attachment.localPath) {
        bitmap = NoteAttachmentStorage.decodeImageBitmap(attachment.localPath, maxDimensionPx = 1800)
        loaded = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = attachment.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                when {
                    bmp != null -> Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = attachment.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(StudyMedia.previewAspectRatio)
                            .clip(RoundedCornerShape(StudyRadius.media))
                    )
                    !loaded -> CircularProgressIndicator()
                    else -> Text(
                        text = "Image file is missing or unreadable.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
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

@Composable
private fun PdfViewerDialog(
    attachment: NoteAttachmentEntity,
    onDismiss: () -> Unit
) {
    var currentPage by remember(attachment.localPath) { mutableIntStateOf(0) }
    var rendered by remember(attachment.localPath) { mutableStateOf<RenderedPdfPage?>(null) }
    var failed by remember(attachment.localPath) { mutableStateOf(false) }

    LaunchedEffect(attachment.localPath, currentPage) {
        failed = false
        val page = NoteAttachmentStorage.renderPdfPage(attachment.localPath, currentPage)
        if (page == null) {
            failed = true
        } else {
            rendered = page
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                rendered?.let { page ->
                    Text(
                        text = "Page ${page.pageIndex + 1} of ${page.pageCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    val page = rendered
                    when {
                        page != null -> Image(
                            bitmap = page.bitmap.asImageBitmap(),
                            contentDescription = "PDF page ${page.pageIndex + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(StudyRadius.media))
                        )
                        failed -> Text(
                            text = "Could not render this PDF file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        else -> CircularProgressIndicator()
                    }
                }

                rendered?.let { page ->
                    if (page.pageCount > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { currentPage = (currentPage - 1).coerceAtLeast(0) },
                                enabled = page.pageIndex > 0
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Previous page",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Prev")
                            }
                            OutlinedButton(
                                onClick = {
                                    currentPage = (currentPage + 1).coerceAtMost(page.pageCount - 1)
                                },
                                enabled = page.pageIndex < page.pageCount - 1
                            ) {
                                Text("Next")
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Next page",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    placeholder = { Text("Unit 2: Deadlocks") },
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

@Composable
private fun UploadNoteMetaDialog(
    fileName: String,
    subjects: List<SubjectEntity>,
    initialSubjectId: Long,
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, title: String) -> Unit
) {
    var selectedSubjectId by remember {
        mutableStateOf(
            if (subjects.any { it.id == initialSubjectId }) initialSubjectId
            else subjects.first().id
        )
    }
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val kindLabel = remember(fileName) { NoteAttachmentStorage.fileKindLabel("", fileName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save uploaded note", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyBadge(
                        text = kindLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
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
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Text is extracted on-device so you can search it offline and use AI Teach.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    val clean = title.trim()
                    if (clean.isEmpty()) {
                        errorText = "Enter a title for this note."
                        return@Button
                    }
                    onSave(selectedSubjectId, clean)
                }
            ) {
                Text("Save note")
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
private fun ExtractedTextViewerDialog(
    attachment: NoteAttachmentEntity,
    onDismiss: () -> Unit
) {
    val kindLabel = NoteAttachmentStorage.fileKindLabel(attachment.mimeType, attachment.displayName)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$kindLabel · ${NoteAttachmentStorage.formatFileSize(attachment.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (attachment.extractedText.isNotBlank()) {
                    Text(
                        text = attachment.extractedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = "No embedded text could be extracted from this $kindLabel file on-device. Try exporting it as a PDF or DOCX/PPTX for full text extraction and AI Teach.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
