package com.studysetu.app.ui.screens.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyTopBar
import com.studysetu.app.ui.components.SubjectDropdown
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.PomodoroMode
import com.studysetu.app.util.PomodoroPhase
import com.studysetu.app.util.StudyToolsCalculators
import com.studysetu.app.util.SubjectSyllabusProgress
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    onOpenSubjects: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGpa: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenStudyPlan: () -> Unit,
    onOpenPractice: (tab: String, subject: String, chapter: String) -> Unit = { _, _, _ -> },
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.timer.lastMessage) {
        val msg = state.timer.lastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeTimerMessage()
        }
    }

    val expandedSubjects = remember { mutableStateMapOf<Long, Boolean>() }
    var addingForSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var editingChapter by remember { mutableStateOf<SyllabusChapterEntity?>(null) }
    var showCustomTimerDialog by remember { mutableStateOf(false) }

    val subtitle = when (state.tabMode) {
        StudyTabMode.TIMER -> {
            val streakLabel = if (state.streak.currentStreakDays > 0) {
                "${state.streak.currentStreakDays}-day streak"
            } else {
                "Focus timer"
            }
            "$streakLabel · ${StudyToolsCalculators.formatFocusTotal(state.streak.todayMinutes)} today"
        }

        StudyTabMode.SYLLABUS -> {
            if (state.overallSyllabus.totalCount == 0) {
                "Chapter progress tracker"
            } else {
                "${state.overallSyllabus.doneCount}/${state.overallSyllabus.totalCount} chapters done (${Formatters.formatPercent(state.overallSyllabus.percentage)})"
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                StudyTopBar(
                    title = "Study",
                    subtitle = subtitle,
                    onOpenSubjects = onOpenSubjects,
                    onOpenExams = onOpenExams,
                    onOpenGpa = onOpenGpa,
                    onOpenReminders = onOpenReminders,
                    onOpenStudyPlan = onOpenStudyPlan,
                    onOpenPractice = { onOpenPractice("quizzes", "", "") },
                    onOpenRevisions = onOpenRevisions,
                    onOpenAnalytics = onOpenAnalytics,
                    onOpenDoubtChat = onOpenDoubtChat,
                    onOpenMarks = onOpenMarks,
                    onOpenSemesterArchive = onOpenSemesterArchive,
                    onOpenNotes = onOpenNotes,
                    onOpenGlobalSearch = onOpenGlobalSearch,
                    onOpenSettings = onOpenSettings
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    StudyTabMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = StudyTabMode.entries.size
                            ),
                            onClick = { viewModel.setTabMode(mode) },
                            selected = state.tabMode == mode,
                            label = { Text(mode.label, maxLines = 1) }
                        )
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
            if (state.tabMode == StudyTabMode.TIMER) {
                // Mode selector + subject link + circular countdown timer
                item {
                    PomodoroTimerCard(
                        timer = state.timer,
                        subjects = state.subjects,
                        onSelectMode = viewModel::selectMode,
                        onOpenCustomDialog = { showCustomTimerDialog = true },
                        onSelectSubject = viewModel::selectSubject,
                        onToggleStartPause = viewModel::toggleStartPause,
                        onReset = viewModel::resetTimer,
                        onSkip = viewModel::skipPhase
                    )
                }

                // Compact streak & today summary strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniCard(
                            label = "Streak",
                            value = "${state.streak.currentStreakDays}d",
                            highlight = state.streak.currentStreakDays > 0,
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniCard(
                            label = "Today",
                            value = StudyToolsCalculators.formatFocusTotal(state.streak.todayMinutes),
                            highlight = false,
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniCard(
                            label = "Sessions",
                            value = "${state.streak.todaySessionsCount}",
                            highlight = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = "Recent Sessions",
                        badgeText = if (state.recentSessions.isNotEmpty()) "${state.recentSessions.size}" else null,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (state.recentSessions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Timer,
                            title = "No completed sessions yet",
                            message = "Finish a 25-minute or 50-minute focus session to save it here and start your study streak."
                        )
                    }
                } else {
                    items(state.recentSessions, key = { it.id }) { session ->
                        CompletedSessionCard(
                            session = session,
                            onDelete = { viewModel.deleteSession(session) }
                        )
                    }
                }
            } else {
                // SYLLABUS tab
                if (state.subjects.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            title = "Add subjects first",
                            message = "Create your semester subjects so you can add chapters and track syllabus progress %.",
                            primaryActionLabel = "Go to Subjects",
                            onPrimaryAction = onOpenSubjects
                        )
                    }
                } else {
                    item {
                        OverallSyllabusCard(
                            done = state.overallSyllabus.doneCount,
                            total = state.overallSyllabus.totalCount,
                            percentage = state.overallSyllabus.percentage
                        )
                    }

                    items(state.syllabusBySubject, key = { it.subject.id }) { progress ->
                        val isExpanded = expandedSubjects[progress.subject.id] ?: (progress.totalCount > 0)
                        SubjectSyllabusCard(
                            progress = progress,
                            expanded = isExpanded,
                            onToggleExpand = {
                                expandedSubjects[progress.subject.id] = !isExpanded
                            },
                            onAddChapter = { addingForSubject = progress.subject },
                            onQuizSubject = { onOpenPractice("quizzes", progress.subject.name, "") },
                            onFlashcardsSubject = { onOpenPractice("flashcards", progress.subject.name, "") },
                            onQuizChapter = { ch -> onOpenPractice("quizzes", progress.subject.name, ch.title) },
                            onToggleChapter = viewModel::toggleChapterDone,
                            onEditChapter = { editingChapter = it },
                            onDeleteChapter = viewModel::deleteChapter
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    addingForSubject?.let { subject ->
        AddChaptersDialog(
            subjectName = subject.name,
            onDismiss = { addingForSubject = null },
            onAdd = { raw ->
                viewModel.addChapters(subject.id, raw)
                expandedSubjects[subject.id] = true
                addingForSubject = null
            }
        )
    }

    editingChapter?.let { chapter ->
        EditChapterDialog(
            initialTitle = chapter.title,
            onDismiss = { editingChapter = null },
            onSave = { title ->
                viewModel.updateChapterTitle(chapter, title)
                editingChapter = null
            }
        )
    }

    if (showCustomTimerDialog) {
        CustomPomodoroDialog(
            initialFocus = state.timer.customFocusMinutes,
            initialBreak = state.timer.customBreakMinutes,
            onDismiss = { showCustomTimerDialog = false },
            onSave = { focus, brk ->
                viewModel.saveCustomDurations(focus, brk)
                showCustomTimerDialog = false
            }
        )
    }
}

@Composable
private fun PomodoroTimerCard(
    timer: TimerUiState,
    subjects: List<SubjectEntity>,
    onSelectMode: (PomodoroMode) -> Unit,
    onOpenCustomDialog: () -> Unit,
    onSelectSubject: (Long?) -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val isFocus = timer.phase == PomodoroPhase.FOCUS
    val ringColor = if (isFocus) MaterialTheme.colorScheme.primary else semantic.good
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PomodoroMode.entries.forEach { mode ->
                    val label = if (mode == PomodoroMode.CUSTOM) {
                        "${timer.customFocusMinutes}/${timer.customBreakMinutes}"
                    } else {
                        mode.label
                    }
                    FilterChip(
                        selected = timer.mode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
                IconButton(
                    onClick = onOpenCustomDialog,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Set custom timer",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            StudyBadge(
                text = timer.phase.label,
                containerColor = if (isFocus) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    semantic.goodContainer
                },
                contentColor = if (isFocus) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    semantic.good
                }
            )
        }

        if (subjects.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SubjectDropdown(
                subjects = subjects,
                selectedSubjectId = timer.selectedSubjectId,
                onSubjectSelected = onSelectSubject,
                label = "Linked subject",
                allowNone = true,
                noneLabel = "General"
            )
        }

        Spacer(Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
            contentAlignment = Alignment.Center
        ) {
            val smoothProgress by androidx.compose.animation.core.animateFloatAsState(
                targetValue = timer.progressFraction,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 360),
                label = "pomodoro_ring_progress"
            )
            Canvas(modifier = Modifier.size(204.dp)) {
                val strokeWidth = 12.dp.toPx()
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = smoothProgress * 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = StudyToolsCalculators.formatTimerMmSs(timer.remainingSeconds),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 46.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isFocus) {
                        "${timer.activeFocusMinutes}m focus session"
                    } else {
                        "${timer.activeBreakMinutes}m short break"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(onClick = onReset) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer")
            }
            Spacer(Modifier.width(14.dp))
            Button(
                onClick = onToggleStartPause,
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        timer.isRunning -> "Pause"
                        timer.remainingSeconds < timer.totalSeconds && timer.remainingSeconds > 0 -> "Resume"
                        else -> "Start"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.width(14.dp))
            FilledTonalIconButton(onClick = onSkip) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Switch phase")
            }
        }
    }
}

@Composable
private fun CustomPomodoroDialog(
    initialFocus: Int,
    initialBreak: Int,
    onDismiss: () -> Unit,
    onSave: (focusMinutes: Int, breakMinutes: Int) -> Unit
) {
    var focusText by remember { mutableStateOf(initialFocus.toString()) }
    var breakText by remember { mutableStateOf(initialBreak.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Timer", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Set your own focus (1–180 min) and break (1–60 min) durations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = focusText,
                        onValueChange = { focusText = it; errorText = null },
                        label = { Text("Focus (min)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = breakText,
                        onValueChange = { breakText = it; errorText = null },
                        label = { Text("Break (min)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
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
                    val focus = focusText.trim().toIntOrNull()
                    val brk = breakText.trim().toIntOrNull()
                    if (focus == null || focus !in 1..180) {
                        errorText = "Focus minutes must be between 1 and 180."
                        return@Button
                    }
                    if (brk == null || brk !in 1..60) {
                        errorText = "Break minutes must be between 1 and 60."
                        return@Button
                    }
                    onSave(focus, brk)
                }
            ) {
                Text("Apply")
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
private fun StatMiniCard(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (highlight) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fg = if (highlight) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (highlight) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = fg
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) fg.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompletedSessionCard(
    session: StudySessionEntity,
    onDelete: () -> Unit
) {
    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.subjectName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = "${session.durationMinutes} min · ${session.modeLabel}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = Formatters.formatDate(session.dateEpochDay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete session",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun OverallSyllabusCard(
    done: Int,
    total: Int,
    percentage: Float?
) {
    StudyCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Overall Syllabus",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Formatters.formatPercent(percentage),
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            StudyBadge(
                text = if (total == 0) "No chapters yet" else "$done / $total done",
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { ((percentage ?: 0f) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surface,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun SubjectSyllabusCard(
    progress: SubjectSyllabusProgress,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddChapter: () -> Unit,
    onQuizSubject: () -> Unit,
    onFlashcardsSubject: () -> Unit,
    onQuizChapter: (SyllabusChapterEntity) -> Unit,
    onToggleChapter: (Long, Boolean) -> Unit,
    onEditChapter: (SyllabusChapterEntity) -> Unit,
    onDeleteChapter: (SyllabusChapterEntity) -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val pct = progress.percentage
    val accent = when {
        pct == null -> MaterialTheme.colorScheme.onSurfaceVariant
        pct >= 100f -> semantic.good
        else -> MaterialTheme.colorScheme.primary
    }

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = progress.subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (progress.totalCount == 0) {
                        "No chapters added"
                    } else {
                        "${progress.doneCount} / ${progress.totalCount} chapters · ${Formatters.formatPercent(pct)}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = accent
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (pct == null) "—" else "${pct.roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = accent
                )
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand"
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { ((pct ?: 0f) / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                if (progress.chapters.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(6.dp))
                    progress.chapters.forEach { chapter ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = chapter.isDone,
                                onCheckedChange = { checked -> onToggleChapter(chapter.id, checked) },
                                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = chapter.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = if (chapter.isDone) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (chapter.isDone) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { onQuizChapter(chapter) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Quiz,
                                    contentDescription = "Quiz this chapter",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onEditChapter(chapter) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit chapter",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteChapter(chapter) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete chapter",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onQuizSubject,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Quiz,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Quiz", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    FilledTonalButton(
                        onClick = onFlashcardsSubject,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Style,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Cards", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onAddChapter,
                        modifier = Modifier.weight(1.25f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Chapter", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddChaptersDialog(
    subjectName: String,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add chapters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "For $subjectName. Add one chapter or separate multiple chapters with commas or new lines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = { Text("Chapter(s)") },
                    placeholder = { Text("Trees, Graphs, Dynamic Programming") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (input.isBlank()) {
                        error = "Enter at least one chapter"
                        return@Button
                    }
                    onAdd(input)
                }
            ) {
                Text("Add")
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
private fun EditChapterDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit chapter") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    error = null
                },
                label = { Text("Chapter title") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        error = "Enter a chapter title"
                        return@Button
                    }
                    onSave(trimmed)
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
