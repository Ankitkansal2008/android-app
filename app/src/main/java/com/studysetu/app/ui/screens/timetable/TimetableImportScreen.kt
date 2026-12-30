package com.studysetu.app.ui.screens.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.importer.GeminiTimetableParser
import com.studysetu.app.importer.ImportedClassDraft
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyTimePickerDialog
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun TimetableImportScreen(
    viewModel: TimetableImportViewModel,
    onBack: () -> Unit,
    onSaved: (savedClasses: Int, createdSubjects: Int) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = StudyTheme.semanticColors

    var showEditDialog by remember { mutableStateOf(false) }
    var editingDraft by remember { mutableStateOf<ImportedClassDraft?>(null) }
    var showRawText by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            showRawText = false
            viewModel.processFile(context, uri, sourceLabel = "photo")
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showRawText = false
            viewModel.processFile(context, uri, sourceLabel = "PDF")
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Import timetable",
                subtitle = "On-device ML Kit OCR + Gemini AI",
                onBack = onBack
            )
        },
        bottomBar = {
            if (state.step is ImportStep.Preview) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = viewModel::reset,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Start over")
                            }
                            Button(
                                onClick = {
                                    viewModel.saveAllSelected { summary ->
                                        onSaved(summary.savedClassesCount, summary.createdSubjectsCount)
                                    }
                                },
                                enabled = state.selectedDraftsCount > 0,
                                modifier = Modifier.weight(1.4f)
                            ) {
                                Text(
                                    text = if (state.selectedDraftsCount == 1) {
                                        "Save 1 class"
                                    } else {
                                        "Save ${state.selectedDraftsCount} classes"
                                    }
                                )
                            }
                        }
                    }
                }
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
            when (val step = state.step) {
                ImportStep.Idle -> {
                    if (!state.isApiKeyConfigured) {
                        item {
                            StudyCard(
                                containerColor = semantic.warningContainer.copy(alpha = 0.72f),
                                borderColor = semantic.warning.copy(alpha = 0.35f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyOff,
                                        contentDescription = null,
                                        tint = semantic.warning,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Add your API key in Settings",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = semantic.warning
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Paste a free Gemini API key in Settings to parse timetables with AI. You can still scan text on device or add classes manually.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = onOpenSettings) {
                                                Text("Open Settings")
                                            }
                                            OutlinedButton(onClick = onBack) {
                                                Text("Add manually")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        StudyCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Scan your college timetable",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "1. Pick a clear photo or PDF of your timetable.\n" +
                                    "2. ML Kit extracts the text directly on your phone.\n" +
                                    "3. Gemini converts the text into structured classes.\n" +
                                    "4. Review and fix anything before saving.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { imagePicker.launch("image/*") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick photo")
                                }
                                OutlinedButton(
                                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick PDF")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            TextButton(
                                onClick = onBack,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("Or add classes manually")
                            }
                        }
                    }

                    item {
                        StudyBadge(
                            text = if (state.isApiKeyConfigured) {
                                "API key detected · Ready to parse"
                            } else {
                                "No API key · Manual entry available"
                            },
                            containerColor = if (state.isApiKeyConfigured) {
                                semantic.goodContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (state.isApiKeyConfigured) {
                                semantic.good
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                is ImportStep.ExtractingText -> {
                    item {
                        ProcessingCard(
                            title = "Reading your ${step.sourceLabel}…",
                            subtitle = "Extracting text on device with ML Kit Text Recognition. No image is uploaded."
                        )
                    }
                }

                ImportStep.ParsingWithGemini -> {
                    item {
                        ProcessingCard(
                            title = "Structuring timetable with Gemini…",
                            subtitle = "Sending only the extracted text to convert it into classes you can review."
                        )
                    }
                }

                ImportStep.Saving -> {
                    item {
                        ProcessingCard(
                            title = "Saving classes…",
                            subtitle = "Updating your offline Room timetable and refreshing reminders."
                        )
                    }
                }

                is ImportStep.Error -> {
                    item {
                        val icon = when {
                            step.title.contains("key", ignoreCase = true) -> Icons.Rounded.KeyOff
                            step.title.contains("internet", ignoreCase = true) -> Icons.Rounded.CloudOff
                            else -> Icons.Rounded.WarningAmber
                        }
                        StudyCard(
                            containerColor = semantic.dangerContainer.copy(alpha = 0.55f),
                            borderColor = semantic.danger.copy(alpha = 0.35f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = semantic.danger,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semantic.danger
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = step.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (step.showSettingsAction) {
                                    Button(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Open Settings")
                                    }
                                } else if (step.canRetryParsing) {
                                    Button(
                                        onClick = { viewModel.retryGeminiParsing(context) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onBack,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Add manually")
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            TextButton(
                                onClick = viewModel::reset,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("Pick another photo or PDF")
                            }
                        }
                    }

                    if (state.extractedText.isNotBlank()) {
                        item {
                            ExtractedTextCard(
                                text = state.extractedText,
                                expanded = showRawText,
                                onToggle = { showRawText = !showRawText }
                            )
                        }
                    }
                }

                ImportStep.Preview -> {
                    item {
                        val validation = state.validation
                        val hasWarnings = validation.hasIssues
                        StudyCard(
                            containerColor = if (hasWarnings) {
                                StudyTheme.semanticColors.warningContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            }
                        ) {
                            Text(
                                text = "Preview & edit before saving",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (hasWarnings) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                            Spacer(Modifier.height(4.dp))
                            val newSubjNote = if (state.newSubjectsCount > 0) {
                                " · ${state.newSubjectsCount} new ${if (state.newSubjectsCount == 1) "subject" else "subjects"} will be created"
                            } else {
                                ""
                            }
                            Text(
                                text = "${state.selectedDraftsCount} of ${state.drafts.size} classes selected$newSubjNote",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasWarnings) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                }
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Per day: ${GeminiTimetableParser.formatDayCountsSummary(validation.dayCounts)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasWarnings) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                            if (validation.duplicateSlotDraftIds.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Warning: Duplicate classes share the same day & start time. Uncheck or edit extras before saving.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudyTheme.semanticColors.danger
                                )
                            }
                            if (validation.blankSubjectDraftIds.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Warning: Blank subject names will be skipped unless edited.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudyTheme.semanticColors.danger
                                )
                            }
                            if (validation.mismatches.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                val detail = validation.mismatches.joinToString(", ") {
                                    "${Formatters.dayShortLabel(it.dayOfWeek)} ${it.actual}/${it.expected}"
                                }
                                Text(
                                    text = "Check day counts ($detail).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudyTheme.semanticColors.warning
                                )
                            }
                        }
                    }

                    if (state.extractedText.isNotBlank()) {
                        item {
                            ExtractedTextCard(
                                text = state.extractedText,
                                expanded = showRawText,
                                onToggle = { showRawText = !showRawText }
                            )
                        }
                    }

                    items(state.drafts, key = { it.draftId }) { draft ->
                        DraftClassCard(
                            draft = draft,
                            isNewSubject = state.isNewSubject(draft.subjectName),
                            onToggleSelected = { checked ->
                                viewModel.toggleDraftSelected(draft.draftId, checked)
                            },
                            onEdit = {
                                editingDraft = draft
                                showEditDialog = true
                            },
                            onDelete = { viewModel.deleteDraft(draft.draftId) }
                        )
                    }

                    item {
                        OutlinedButton(
                            onClick = {
                                editingDraft = null
                                showEditDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add missing class")
                        }
                    }

                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showEditDialog) {
        DraftEditDialog(
            initial = editingDraft,
            existingSubjects = state.existingSubjects,
            onDismiss = { showEditDialog = false },
            onSave = { day, subject, start, end, room, teacher ->
                viewModel.saveDraftEdit(
                    editingDraftId = editingDraft?.draftId,
                    dayOfWeek = day,
                    subjectName = subject,
                    startMinutes = start,
                    endMinutes = end,
                    room = room,
                    teacher = teacher
                )
                showEditDialog = false
            }
        )
    }
}

@Composable
private fun ProcessingCard(
    title: String,
    subtitle: String
) {
    StudyCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExtractedTextCard(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    StudyCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Extracted OCR text (ML Kit)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun DraftClassCard(
    draft: ImportedClassDraft,
    isNewSubject: Boolean,
    onToggleSelected: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    StudyCard(
        containerColor = if (draft.selected) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        onClick = onEdit
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = draft.selected,
                onCheckedChange = onToggleSelected,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.subjectName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (draft.selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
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
                        text = Formatters.dayShortLabel(draft.dayOfWeek),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = Formatters.formatTimeRange(draft.startMinutes, draft.endMinutes),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (draft.teacher.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (draft.teacherCode.isNotBlank() &&
                                !draft.teacher.equals(draft.teacherCode, ignoreCase = true)
                            ) {
                                "${draft.teacher} (${draft.teacherCode})"
                            } else {
                                draft.teacher
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (draft.room.isNotBlank() || isNewSubject) {
                    Spacer(Modifier.height(5.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (draft.room.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = draft.room,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                        if (isNewSubject) {
                            StudyBadge(
                                text = "New subject",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit class",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Remove class",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftEditDialog(
    initial: ImportedClassDraft?,
    existingSubjects: List<SubjectEntity>,
    onDismiss: () -> Unit,
    onSave: (
        dayOfWeek: Int,
        subjectName: String,
        startMinutes: Int,
        endMinutes: Int,
        room: String,
        teacher: String
    ) -> Unit
) {
    var subjectName by remember(initial) { mutableStateOf(initial?.subjectName.orEmpty()) }
    var teacher by remember(initial) { mutableStateOf(initial?.teacher.orEmpty()) }
    var selectedDay by remember(initial) { mutableIntStateOf(initial?.dayOfWeek ?: 1) }
    var startMinutes by remember(initial) { mutableIntStateOf(initial?.startMinutes ?: 9 * 60) }
    var endMinutes by remember(initial) { mutableIntStateOf(initial?.endMinutes ?: 10 * 60) }
    var room by remember(initial) { mutableStateOf(initial?.room.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add class" else "Edit parsed class") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = subjectName,
                    onValueChange = {
                        subjectName = it
                        error = null
                    },
                    label = { Text("Subject name") },
                    placeholder = { Text("Computer Networks") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingSubjects.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingSubjects.forEach { subject ->
                            FilterChip(
                                selected = subjectName.equals(subject.name, ignoreCase = true),
                                onClick = {
                                    subjectName = subject.name
                                    if (teacher.isBlank() && subject.teacher.isNotBlank()) {
                                        teacher = subject.teacher
                                    }
                                    error = null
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Day",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..6).forEach { day ->
                            FilterChip(
                                selected = selectedDay == day,
                                onClick = { selectedDay = day },
                                label = { Text(Formatters.dayShortLabel(day)) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showStartPicker = true }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Start time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = Formatters.formatMinutes(startMinutes),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showEndPicker = true }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "End time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = Formatters.formatMinutes(endMinutes),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("Teacher name (optional)") },
                    placeholder = { Text("Dr. Rajesh Kulkarni") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Room / Lab (optional)") },
                    placeholder = { Text("LH-204") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = subjectName.trim()
                    if (trimmed.isEmpty()) {
                        error = "Enter a subject name"
                        return@Button
                    }
                    if (endMinutes <= startMinutes) {
                        error = "End time must be after start time"
                        return@Button
                    }
                    onSave(selectedDay, trimmed, startMinutes, endMinutes, room.trim(), teacher.trim())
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

    if (showStartPicker) {
        StudyTimePickerDialog(
            title = "Select start time",
            initialMinutes = startMinutes,
            onTimeSelected = { picked ->
                startMinutes = picked
                if (endMinutes <= picked) {
                    endMinutes = (picked + 60).coerceAtMost(23 * 60 + 59)
                }
                error = null
            },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showEndPicker) {
        StudyTimePickerDialog(
            title = "Select end time",
            initialMinutes = endMinutes,
            onTimeSelected = { picked ->
                endMinutes = picked
                error = null
            },
            onDismiss = { showEndPicker = false }
        )
    }
}
