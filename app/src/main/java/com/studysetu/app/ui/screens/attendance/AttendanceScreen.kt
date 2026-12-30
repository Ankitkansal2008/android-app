package com.studysetu.app.ui.screens.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.StudyDatePickerDialog
import com.studysetu.app.ui.components.StudyTopBar
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.AttendanceStatus
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.rememberAnimatedPercent

private sealed class TargetDialogState {
    data object Overall : TargetDialogState()
    data class Subject(val summary: SubjectAttendanceSummary) : TargetDialogState()
}

private data class PendingOverwrite(
    val summary: SubjectAttendanceSummary,
    val existingIsPresent: Boolean,
    val newIsPresent: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    viewModel: AttendanceViewModel,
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
    onOpenSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback = LocalStudyFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showDatePicker by remember { mutableStateOf(false) }
    var targetDialog by remember { mutableStateOf<TargetDialogState?>(null) }
    var pendingOverwrite by remember { mutableStateOf<PendingOverwrite?>(null) }

    val today = remember { LocalDate.now() }

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyTopBar(
                title = "Attendance",
                subtitle = "Skip calculator · Overall target ${state.overallTargetPercent}%",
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
                onOpenSettings = onOpenSettings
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
                item { StudyLoadingState("Loading attendance…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load attendance.") }
            }

            item {
                OverallAttendanceCard(
                    present = state.overall.presentCount,
                    total = state.overall.totalCount,
                    percentage = state.overall.percentage,
                    targetPercent = state.overallTargetPercent,
                    onEditTarget = { targetDialog = TargetDialogState.Overall }
                )
            }

            if (state.subjects.isNotEmpty()) {
                item {
                    val exportContext = androidx.compose.ui.platform.LocalContext.current
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching {
                                            com.studysetu.app.export.AttendanceReportExporter.savePdf(
                                                context = exportContext,
                                                summaries = state.subjects,
                                                overall = state.overall,
                                                overallTargetPercent = state.overallTargetPercent,
                                                today = today
                                            )
                                        }
                                    }
                                    result.onSuccess { file ->
                                        com.studysetu.app.export.AttendanceReportExporter.shareExportFile(
                                            context = exportContext,
                                            file = file,
                                            mimeType = "application/pdf",
                                            chooserTitle = "Export Attendance PDF"
                                        ).onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "Could not share PDF.")
                                        }
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "Could not export PDF.")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Export PDF", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching {
                                            com.studysetu.app.export.AttendanceReportExporter.saveCsv(
                                                context = exportContext,
                                                summaries = state.subjects,
                                                overall = state.overall,
                                                overallTargetPercent = state.overallTargetPercent,
                                                today = today
                                            )
                                        }
                                    }
                                    result.onSuccess { file ->
                                        com.studysetu.app.export.AttendanceReportExporter.shareExportFile(
                                            context = exportContext,
                                            file = file,
                                            mimeType = "text/csv",
                                            chooserTitle = "Export Attendance CSV"
                                        ).onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "Could not share CSV.")
                                        }
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "Could not export CSV.")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Export CSV", maxLines = 1)
                        }
                    }
                }
            }

            if (!state.isLoading && state.subjects.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "No subjects to track",
                        message = "Add your semester subjects to start marking daily attendance and using the skip calculator.",
                        primaryActionLabel = "Go to Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else if (state.subjects.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        onClick = { showDatePicker = true }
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
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Marking for",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val dateLabel = if (state.selectedDate == today) {
                                        "Today · ${Formatters.formatDate(state.selectedDate.toEpochDay())}"
                                    } else {
                                        Formatters.formatDate(state.selectedDate.toEpochDay())
                                    }
                                    Text(
                                        text = dateLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            TextButton(onClick = { showDatePicker = true }) {
                                Text("Change")
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Subjects",
                        badgeText = "${state.subjects.size}",
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(state.subjects, key = { it.subjectId }) { summary ->
                    val existingRecord = state.markedBySubjectId[summary.subjectId]
                    val dateShort = Formatters.formatDate(state.selectedDate.toEpochDay())

                    fun commitMark(isPresent: Boolean) {
                        val label = if (isPresent) "Present" else "Absent"
                        viewModel.markAttendance(
                            subjectId = summary.subjectId,
                            isPresent = isPresent,
                            onError = { errMsg ->
                                feedback.playError()
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = errMsg,
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            },
                            onComplete = { result ->
                                feedback.playAttendanceMark()
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val msg = if (result.replacedExisting) {
                                        "Updated to $label for ${summary.subjectName}"
                                    } else {
                                        "Marked $label for ${summary.subjectName}"
                                    }
                                    val action = snackbarHostState.showSnackbar(
                                        message = msg,
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (action == SnackbarResult.ActionPerformed) {
                                        feedback.playTap()
                                        viewModel.undoAttendance(result)
                                    }
                                }
                            }
                        )
                    }

                    fun handleMarkTap(newIsPresent: Boolean) {
                        when {
                            state.selectedDate.isAfter(today) -> {
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = "Cannot mark attendance for a future date.",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                            existingRecord == null -> commitMark(newIsPresent)
                            existingRecord.isPresent == newIsPresent -> {
                                val label = if (newIsPresent) "Present" else "Absent"
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = "${summary.subjectName} is already marked $label on $dateShort",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                            else -> {
                                pendingOverwrite = PendingOverwrite(
                                    summary = summary,
                                    existingIsPresent = existingRecord.isPresent,
                                    newIsPresent = newIsPresent
                                )
                            }
                        }
                    }

                    SubjectAttendanceCard(
                        summary = summary,
                        markedIsPresent = existingRecord?.isPresent,
                        onMarkPresent = { handleMarkTap(true) },
                        onMarkAbsent = { handleMarkTap(false) },
                        onEditTarget = { targetDialog = TargetDialogState.Subject(summary) },
                        onOpenHistory = { viewModel.openHistory(summary.subjectId) }
                    )
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    pendingOverwrite?.let { pending ->
        val oldLabel = if (pending.existingIsPresent) "Present" else "Absent"
        val newLabel = if (pending.newIsPresent) "Present" else "Absent"
        val dateText = Formatters.formatDate(state.selectedDate.toEpochDay())
        AlertDialog(
            onDismissRequest = { pendingOverwrite = null },
            title = { Text("Already marked — change?") },
            text = {
                Text(
                    "${pending.summary.subjectName} is already marked $oldLabel on $dateText. Change it to $newLabel?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingOverwrite = null
                        viewModel.markAttendance(
                            subjectId = pending.summary.subjectId,
                            isPresent = pending.newIsPresent,
                            onError = { errMsg ->
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = errMsg,
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            },
                            onComplete = { result ->
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    val action = snackbarHostState.showSnackbar(
                                        message = "Updated to $newLabel for ${pending.summary.subjectName}",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short
                                    )
                                    if (action == SnackbarResult.ActionPerformed) {
                                        viewModel.undoAttendance(result)
                                    }
                                }
                            }
                        )
                    }
                ) {
                    Text("Change to $newLabel")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverwrite = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDatePicker) {
        StudyDatePickerDialog(
            initialDate = state.selectedDate,
            maxDate = today,
            onDateSelected = { viewModel.selectDate(it) },
            onDismiss = { showDatePicker = false }
        )
    }

    when (val dialog = targetDialog) {
        TargetDialogState.Overall -> {
            TargetPercentDialog(
                title = "Overall target %",
                initialTarget = state.overallTargetPercent,
                present = state.overall.presentCount,
                total = state.overall.totalCount,
                onDismiss = { targetDialog = null },
                onSave = { target ->
                    viewModel.setOverallTarget(target)
                    targetDialog = null
                }
            )
        }

        is TargetDialogState.Subject -> {
            TargetPercentDialog(
                title = "${dialog.summary.subjectName} target",
                initialTarget = dialog.summary.targetPercentage,
                present = dialog.summary.presentCount,
                total = dialog.summary.totalCount,
                onDismiss = { targetDialog = null },
                onSave = { target ->
                    viewModel.setSubjectTarget(dialog.summary.subjectId, target)
                    targetDialog = null
                }
            )
        }

        null -> Unit
    }

    val historySubject = state.historySubject
    if (historySubject != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::closeHistory,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AttendanceHistorySheet(
                subject = historySubject,
                records = state.historyRecords,
                onToggle = viewModel::toggleRecord,
                onDelete = viewModel::deleteRecord
            )
        }
    }
}

@Composable
private fun OverallAttendanceCard(
    present: Int,
    total: Int,
    percentage: Float?,
    targetPercent: Int,
    onEditTarget: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val status = StudyCalculators.attendanceStatus(percentage, targetPercent)
    val accent = when (status) {
        AttendanceStatus.HEALTHY -> semantic.good
        AttendanceStatus.WARNING -> semantic.warning
        AttendanceStatus.CRITICAL -> semantic.danger
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.primary
    }
    val badgeBg = when (status) {
        AttendanceStatus.HEALTHY -> semantic.goodContainer
        AttendanceStatus.WARNING -> semantic.warningContainer
        AttendanceStatus.CRITICAL -> semantic.dangerContainer
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeLabel = when (status) {
        AttendanceStatus.HEALTHY -> "Safe (≥ $targetPercent%)"
        AttendanceStatus.WARNING -> "Below $targetPercent%"
        AttendanceStatus.CRITICAL -> "Low (< ${targetPercent - 10}%)"
        AttendanceStatus.NO_CLASSES -> "No records"
    }

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Overall Attendance",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.formatPercent(rememberAnimatedPercent(percentage)),
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudyBadge(
                    text = badgeLabel,
                    containerColor = badgeBg,
                    contentColor = accent
                )
                TargetChipButton(
                    targetPercent = targetPercent,
                    onClick = onEditTarget
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AttendanceProgressBar(
            percentage = percentage,
            targetPercent = targetPercent,
            accentColor = accent
        )
        Spacer(Modifier.height(10.dp))
        SkipCalculatorBanner(
            present = present,
            total = total,
            targetPercent = targetPercent,
            status = status
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Present: $present · Absent: ${(total - present).coerceAtLeast(0)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Total: $total",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SubjectAttendanceCard(
    summary: SubjectAttendanceSummary,
    markedIsPresent: Boolean?,
    onMarkPresent: () -> Unit,
    onMarkAbsent: () -> Unit,
    onEditTarget: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val status = StudyCalculators.attendanceStatus(summary.percentage, summary.targetPercentage)
    val accent = when (status) {
        AttendanceStatus.HEALTHY -> semantic.good
        AttendanceStatus.WARNING -> semantic.warning
        AttendanceStatus.CRITICAL -> semantic.danger
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    StudyCard(onClick = onOpenHistory) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append("${summary.presentCount}/${summary.totalCount} classes")
                        if (summary.teacher.isNotBlank()) {
                            append(" · ${summary.teacher}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = Formatters.formatPercent(summary.percentage),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = accent
            )
        }

        if (markedIsPresent != null) {
            Spacer(Modifier.height(8.dp))
            StudyBadge(
                text = if (markedIsPresent) "Marked Present" else "Marked Absent",
                containerColor = if (markedIsPresent) semantic.goodContainer else semantic.dangerContainer,
                contentColor = if (markedIsPresent) semantic.good else semantic.danger
            )
        }

        Spacer(Modifier.height(10.dp))
        AttendanceProgressBar(
            percentage = summary.percentage,
            targetPercent = summary.targetPercentage,
            accentColor = accent
        )
        Spacer(Modifier.height(8.dp))

        SkipCalculatorBanner(
            present = summary.presentCount,
            total = summary.totalCount,
            targetPercent = summary.targetPercentage,
            status = status
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TargetChipButton(
                targetPercent = summary.targetPercentage,
                onClick = onEditTarget
            )
            if (summary.totalCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val presentSelected = markedIsPresent == true
            val absentSelected = markedIsPresent == false
            FilledTonalButton(
                onClick = onMarkPresent,
                modifier = Modifier.weight(1f),
                border = if (presentSelected) BorderStroke(1.5.dp, semantic.good) else null,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (presentSelected) semantic.good.copy(alpha = 0.22f) else semantic.goodContainer,
                    contentColor = semantic.good
                ),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (presentSelected) "Present ✓" else "Present",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            FilledTonalButton(
                onClick = onMarkAbsent,
                modifier = Modifier.weight(1f),
                border = if (absentSelected) BorderStroke(1.5.dp, semantic.danger) else null,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (absentSelected) semantic.danger.copy(alpha = 0.22f) else semantic.dangerContainer,
                    contentColor = semantic.danger
                ),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (absentSelected) "Absent ✓" else "Absent",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SkipCalculatorBanner(
    present: Int,
    total: Int,
    targetPercent: Int,
    status: AttendanceStatus
) {
    val semantic = StudyTheme.semanticColors
    val bg = when (status) {
        AttendanceStatus.HEALTHY -> semantic.goodContainer.copy(alpha = 0.55f)
        AttendanceStatus.WARNING -> semantic.warningContainer.copy(alpha = 0.65f)
        AttendanceStatus.CRITICAL -> semantic.dangerContainer.copy(alpha = 0.65f)
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fg = when (status) {
        AttendanceStatus.HEALTHY -> semantic.good
        AttendanceStatus.WARNING -> semantic.warning
        AttendanceStatus.CRITICAL -> semantic.danger
        AttendanceStatus.NO_CLASSES -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        color = bg
    ) {
        Text(
            text = StudyCalculators.attendanceAdvice(present, total, targetPercent),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = fg
        )
    }
}

@Composable
private fun TargetChipButton(
    targetPercent: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Change target percentage",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "Target: $targetPercent%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun AttendanceProgressBar(
    percentage: Float?,
    targetPercent: Int,
    accentColor: Color
) {
    val targetFraction = (targetPercent.coerceIn(1, 100) / 100f)
    Box(modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { ((percentage ?: 0f) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
        // Dynamic target threshold marker
        if (targetFraction in 0.02f..0.98f) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.weight(targetFraction))
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(8.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                )
                Spacer(modifier = Modifier.weight((1f - targetFraction).coerceAtLeast(0.001f)))
            }
        }
    }
}

@Composable
private fun TargetPercentDialog(
    title: String,
    initialTarget: Int,
    present: Int,
    total: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var sliderValue by remember(initialTarget) { mutableFloatStateOf(initialTarget.toFloat()) }
    val selectedTarget = sliderValue.roundToInt().coerceIn(1, 100)
    val presets = remember { listOf(60, 65, 70, 75, 80, 85, 90) }
    val previewAdvice = StudyCalculators.attendanceAdvice(present, total, selectedTarget)
    val previewStatus = StudyCalculators.attendanceStatus(
        StudyCalculators.attendancePercentage(present, total),
        selectedTarget
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Minimum target",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$selectedTarget%",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    valueRange = 50f..100f,
                    steps = 49
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = selectedTarget == preset,
                            onClick = { sliderValue = preset.toFloat() },
                            label = { Text("$preset%") }
                        )
                    }
                }

                SkipCalculatorBanner(
                    present = present,
                    total = total,
                    targetPercent = selectedTarget,
                    status = previewStatus
                )
                Text(
                    text = if (total == 0) {
                        "Once you record classes, StudySetu will calculate how many you can skip or must attend."
                    } else {
                        "Current: $present / $total (${Formatters.formatPercent(StudyCalculators.attendancePercentage(present, total))}) — $previewAdvice"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selectedTarget) }) {
                Text("Save target")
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
private fun AttendanceHistorySheet(
    subject: SubjectAttendanceSummary,
    records: List<AttendanceRecordEntity>,
    onToggle: (AttendanceRecordEntity) -> Unit,
    onDelete: (AttendanceRecordEntity) -> Unit
) {
    val semantic = StudyTheme.semanticColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Text(
            text = subject.subjectName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${subject.presentCount} present · ${subject.absentCount} absent · ${Formatters.formatPercent(subject.percentage)} (target ${subject.targetPercentage}%)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))

        if (records.isEmpty()) {
            Text(
                text = "No attendance records yet. Use Present or Absent on the subject card.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((records.size * 64).coerceAtMost(360).dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudyBadge(
                                    text = if (record.isPresent) "Present" else "Absent",
                                    containerColor = if (record.isPresent) semantic.goodContainer else semantic.dangerContainer,
                                    contentColor = if (record.isPresent) semantic.good else semantic.danger
                                )
                                Text(
                                    text = Formatters.formatDate(record.dateEpochDay),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row {
                                IconButton(onClick = { onToggle(record) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Toggle Present/Absent",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { onDelete(record) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Delete record",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
