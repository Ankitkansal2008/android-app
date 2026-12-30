package com.studysetu.app.ui.screens.timetable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.export.TimetablePngExporter
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.components.StudyTimePickerDialog
import com.studysetu.app.ui.components.StudyTopBar
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.components.SubjectDropdown
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.TimetableExtras
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs
import com.studysetu.app.ui.theme.blueprintBackground

private data class SubjectBlockColor(val container: Color, val content: Color, val accent: Color)

private val LightBlockPalette = listOf(
    SubjectBlockColor(Color(0xFFE2ECFC), Color(0xFF0A204A), Color(0xFF1F6FEB)),
    SubjectBlockColor(Color(0xFFEAF0FA), Color(0xFF0A204A), Color(0xFF3E557D)),
    SubjectBlockColor(Color(0xFFD6E4FA), Color(0xFF0A204A), Color(0xFF1F6FEB)),
    SubjectBlockColor(Color(0xFFF2F6FB), Color(0xFF0A204A), Color(0xFF51648A))
)

private val DarkBlockPalette = listOf(
    SubjectBlockColor(Color(0xFF143D78), Color(0xFFE8F0FF), Color(0xFF6FD3FF)),
    SubjectBlockColor(Color(0xFF133368), Color(0xFFE8F0FF), Color(0xFF9FB7D8)),
    SubjectBlockColor(Color(0xFF184487), Color(0xFFE8F0FF), Color(0xFF6FD3FF)),
    SubjectBlockColor(Color(0xFF112C5B), Color(0xFFDCE8FC), Color(0xFF8AA6CE))
)

@Composable
private fun blockColorForSubject(subjectId: Long): SubjectBlockColor {
    val palette = if (StudyTheme.isDarkTheme) DarkBlockPalette else LightBlockPalette
    val index = abs(subjectId.toInt()) % palette.size
    return palette[index]
}

@Composable
fun TimetableScreen(
    viewModel: TimetableViewModel,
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
    onImportTimetable: () -> Unit,
    importMessage: String? = null,
    onImportMessageConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = StudyTheme.isDarkTheme
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val days = remember { (1..6).toList() }
    val todayDayValue = remember { LocalDate.now().dayOfWeek.value }
    val snackbarHostState = remember { SnackbarHostState() }
    var isExportingPng by remember { mutableStateOf(false) }

    LaunchedEffect(importMessage) {
        if (!importMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(importMessage)
            onImportMessageConsumed()
        }
    }

    var showDialog by remember { mutableStateOf(false) }
    var showBulkAddDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<TimetableEntryEntity?>(null) }
    var deletingEntry by remember { mutableStateOf<TimetableWithSubject?>(null) }
    var previewingEntry by remember { mutableStateOf<TimetableWithSubject?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                val localizedFullDay = localizedDayFullLabel(state.selectedDay)
                StudyTopBar(
                    title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_title),
                    subtitle = if (state.viewMode == TimetableViewMode.DAY) {
                        androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_subtitle_day, localizedFullDay)
                    } else if (state.allEntries.size == 1) {
                        androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_subtitle_week_one, 1)
                    } else {
                        androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_subtitle_week_many, state.allEntries.size)
                    },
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
                                if (state.allEntries.isEmpty()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(com.studysetu.app.R.string.tt_share_empty))
                                    }
                                    return@IconButton
                                }
                                if (isExportingPng) return@IconButton
                                isExportingPng = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            TimetablePngExporter.saveTimetablePng(context, state.allEntries, isDark)
                                        }
                                    }
                                    isExportingPng = false
                                    result.onSuccess { file ->
                                        TimetablePngExporter.shareSavedTimetablePng(context, file)
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar(err.message ?: context.getString(com.studysetu.app.R.string.tt_share_error))
                                            }
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: context.getString(com.studysetu.app.R.string.tt_export_error))
                                    }
                                }
                            },
                            enabled = !isExportingPng
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_share_cd)
                            )
                        }
                    }
                )

                // Day / Week toggle + Import timetable button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        TimetableViewMode.entries.forEachIndexed { index, mode ->
                            val modeLabel = if (mode == TimetableViewMode.DAY) {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_mode_day)
                            } else {
                                androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_mode_week)
                            }
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = TimetableViewMode.entries.size
                                ),
                                onClick = { viewModel.setViewMode(mode) },
                                selected = state.viewMode == mode,
                                label = { Text(modeLabel, maxLines = 1) }
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onImportTimetable,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_import),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (state.subjects.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showBulkAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlaylistAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Bulk add",
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.copyPreviousSemesterTimetable { copied ->
                                    scope.launch {
                                        val msg = if (copied > 0) {
                                            "Copied $copied ${if (copied == 1) "class" else "classes"} from previous semester."
                                        } else {
                                            "No previous semester timetable found to copy."
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Copy prev sem",
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                if (state.viewMode == TimetableViewMode.DAY) {
                    TabRow(
                        selectedTabIndex = (state.selectedDay - 1).coerceIn(0, 5),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        days.forEach { day ->
                            val selected = state.selectedDay == day
                            Tab(
                                selected = selected,
                                onClick = { viewModel.selectDay(day) },
                                text = {
                                    Text(
                                        text = localizedDayShortLabel(day),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (state.subjects.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        editingEntry = null
                        showDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_add_class)
                    )
                }
            }
        }
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(StudySpacing.md)
            ) {
                StudyLoadingState(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_loading))
            }
        } else if (state.errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(StudySpacing.md)
            ) {
                StudyErrorState(
                    message = state.errorMessage ?: androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_load_error)
                )
            }
        } else if (state.subjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(StudySpacing.md)
            ) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_no_subjects_title),
                    message = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_no_subjects_msg),
                    primaryActionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_import),
                    onPrimaryAction = onImportTimetable,
                    secondaryActionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_go_to_subjects),
                    onSecondaryAction = onOpenSubjects
                )
            }
        } else if (state.viewMode == TimetableViewMode.DAY) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(StudySpacing.md),
                verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
            ) {
                if (state.classesForSelectedDay.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.CalendarMonth,
                            title = androidx.compose.ui.res.stringResource(
                                com.studysetu.app.R.string.tt_empty_day_title,
                                localizedDayFullLabel(state.selectedDay)
                            ),
                            message = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_empty_day_msg),
                            primaryActionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_add_class),
                            onPrimaryAction = {
                                editingEntry = null
                                showDialog = true
                            }
                        )
                    }
                } else {
                    items(state.classesForSelectedDay, key = { it.entry.id }) { item ->
                        TimetableClassCard(
                            item = item,
                            onEdit = {
                                editingEntry = item.entry
                                showDialog = true
                            },
                            onDelete = { deletingEntry = item }
                        )
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        } else {
            // Full-week grid view
            if (state.allEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp)
                ) {
                    EmptyStateCard(
                        icon = Icons.Rounded.CalendarMonth,
                        title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_empty_week_title),
                        message = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_empty_week_msg),
                        primaryActionLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_add_class),
                        onPrimaryAction = {
                            editingEntry = null
                            showDialog = true
                        }
                    )
                }
            } else {
                TimetableWeekGrid(
                    entriesByDay = state.entriesByDay,
                    todayDayValue = todayDayValue,
                    onClassClick = { item -> previewingEntry = item },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                )
            }
        }
    }

    previewingEntry?.let { item ->
        AlertDialog(
            onDismissRequest = { previewingEntry = null },
            title = { Text(item.subjectName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${localizedDayFullLabel(item.entry.dayOfWeek)} · ${Formatters.formatTimeRange(item.entry.startMinutes, item.entry.endMinutes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (item.entry.room.isNotBlank()) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_room_prefix, item.entry.room),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.teacherName.isNotBlank()) {
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_teacher_prefix, item.teacherName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        previewingEntry = null
                        editingEntry = item.entry
                        showDialog = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_edit))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        previewingEntry = null
                        deletingEntry = item
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_delete))
                }
            }
        )
    }

    if (showDialog && state.subjects.isNotEmpty()) {
        TimetableFormDialog(
            subjects = state.subjects,
            existingEntries = state.allEntries,
            defaultDay = state.selectedDay,
            initial = editingEntry,
            onDismiss = { showDialog = false },
            onSave = { subjectId, day, start, end, room ->
                viewModel.saveEntry(editingEntry, subjectId, day, start, end, room)
                showDialog = false
            }
        )
    }

    if (showBulkAddDialog && state.subjects.isNotEmpty()) {
        BulkAddTimetableDialog(
            subjects = state.subjects,
            existingEntries = state.allEntries,
            defaultDay = state.selectedDay,
            onDismiss = { showBulkAddDialog = false },
            onSave = { subjectId, daysSelected, start, end, room ->
                viewModel.bulkAddEntries(subjectId, daysSelected, start, end, room) { count ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Added $count ${if (count == 1) "class" else "classes"} to timetable."
                        )
                    }
                }
                showBulkAddDialog = false
            }
        )
    }

    deletingEntry?.let { target ->
        ConfirmDeleteDialog(
            title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_remove_title),
            message = androidx.compose.ui.res.stringResource(
                com.studysetu.app.R.string.tt_remove_message,
                target.subjectName,
                Formatters.formatTimeRange(target.entry.startMinutes, target.entry.endMinutes),
                localizedDayFullLabel(target.entry.dayOfWeek)
            ),
            confirmLabel = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_remove),
            onConfirm = {
                viewModel.deleteEntry(target.entry)
                deletingEntry = null
            },
            onDismiss = { deletingEntry = null }
        )
    }
}

@Composable
private fun localizedDayShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_mon_short)
    2 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_tue_short)
    3 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_wed_short)
    4 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_thu_short)
    5 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_fri_short)
    6 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_sat_short)
    else -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_sun_short)
}

@Composable
private fun localizedDayFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_mon_full)
    2 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_tue_full)
    3 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_wed_full)
    4 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_thu_full)
    5 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_fri_full)
    6 -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_sat_full)
    else -> androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.day_sun_full)
}

@Composable
private fun TimetableWeekGrid(
    entriesByDay: Map<Int, List<TimetableWithSubject>>,
    todayDayValue: Int,
    onClassClick: (TimetableWithSubject) -> Unit,
    modifier: Modifier = Modifier
) {
    val all = remember(entriesByDay) { entriesByDay.values.flatten() }
    val minHour = remember(all) {
        ((all.minOfOrNull { it.entry.startMinutes / 60 } ?: 8)).coerceIn(0, 8)
    }
    val maxHour = remember(all) {
        val lastEnd = all.maxOfOrNull { (it.entry.endMinutes + 59) / 60 } ?: 17
        lastEnd.coerceIn(minHour + 6, 23)
    }

    val hourHeightDp = 68.dp
    val dayColWidth = 114.dp
    val timeAxisWidth = 52.dp
    val gridHeight = hourHeightDp * (maxHour - minHour)
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.padding(top = 6.dp)) {
        Text(
            text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_week_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // Sticky day headers row + fixed corner spacer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            Box(modifier = Modifier.width(timeAxisWidth).height(38.dp))
            Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
                (1..6).forEach { day ->
                    val isToday = day == todayDayValue
                    val shortDay = localizedDayShortLabel(day)
                    Surface(
                        modifier = Modifier
                            .width(dayColWidth)
                            .height(38.dp)
                            .padding(horizontal = 3.dp),
                        shape = RoundedCornerShape(4.dp),
                        color = if (isToday) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isToday) {
                                    androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_today_suffix, shortDay)
                                } else shortDay,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = if (isToday) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Vertically scrollable grid with fixed time axis and synchronized horizontal scroll
        Row(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(verticalScroll)
                .padding(bottom = 84.dp)
        ) {
            // Left time axis
            Box(
                modifier = Modifier
                    .width(timeAxisWidth)
                    .height(gridHeight + 16.dp)
            ) {
                for (hour in minHour..maxHour) {
                    val yOffset = hourHeightDp * (hour - minHour)
                    Text(
                        text = Formatters.formatHourCompact(hour),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(y = yOffset)
                            .padding(end = 6.dp)
                    )
                }
            }

            // Day columns
            Row(modifier = Modifier.horizontalScroll(horizontalScroll)) {
                (1..6).forEach { day ->
                    val dayEntries = entriesByDay[day].orEmpty()
                    Box(
                        modifier = Modifier
                            .width(dayColWidth)
                            .height(gridHeight + 16.dp)
                            .padding(horizontal = 3.dp)
                    ) {
                        // Hour lines
                        for (hour in minHour..maxHour) {
                            val yOffset = hourHeightDp * (hour - minHour) + 6.dp
                            HorizontalDivider(
                                color = dividerColor.copy(alpha = 0.65f),
                                thickness = 0.8.dp,
                                modifier = Modifier.offset(y = yOffset)
                            )
                        }

                        // Class blocks
                        dayEntries.forEach { item ->
                            val startOffsetHours = (item.entry.startMinutes - minHour * 60) / 60f
                            val durationHours = ((item.entry.endMinutes - item.entry.startMinutes) / 60f)
                                .coerceAtLeast(0.5f)
                            val topOffset = (hourHeightDp * startOffsetHours) + 6.dp
                            val blockHeight = (hourHeightDp * durationHours - 2.dp).coerceAtLeast(48.dp)
                            val colors = blockColorForSubject(item.entry.subjectId)

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(blockHeight)
                                    .offset(y = topOffset),
                                shape = RoundedCornerShape(4.dp),
                                color = colors.container,
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                                onClick = { onClassClick(item) }
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxSize()
                                            .background(colors.accent)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp, vertical = 5.dp)
                                            .fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.subjectName,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = colors.content,
                                            maxLines = if (blockHeight >= 76.dp) 2 else 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = Formatters.formatMinutes(item.entry.startMinutes),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = colors.content.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                        if (item.entry.room.isNotBlank() && blockHeight >= 60.dp) {
                                            Text(
                                                text = item.entry.room,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.content.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
    }
}

@Composable
private fun TimetableClassCard(
    item: TimetableWithSubject,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val blockColor = blockColorForSubject(item.entry.subjectId)

    StudyCard(onClick = onEdit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.width(74.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = Formatters.formatMinutes(item.entry.startMinutes),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = Formatters.formatMinutes(item.entry.endMinutes),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(blockColor.accent)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.entry.room.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = item.entry.room,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    StudyBadge(
                        text = Formatters.formatDurationMinutes(item.entry.startMinutes, item.entry.endMinutes),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.teacherName.isNotBlank()) {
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
                            text = item.teacherName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_delete_class_cd),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun TimetableFormDialog(
    subjects: List<SubjectEntity>,
    existingEntries: List<TimetableWithSubject>,
    defaultDay: Int,
    initial: TimetableEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, dayOfWeek: Int, startMinutes: Int, endMinutes: Int, room: String) -> Unit
) {
    val context = LocalContext.current
    val semantic = StudyTheme.semanticColors
    var selectedSubjectId by remember(initial, subjects) {
        mutableStateOf<Long?>(initial?.subjectId ?: subjects.firstOrNull()?.id)
    }
    var selectedDay by remember(initial, defaultDay) {
        mutableIntStateOf(initial?.dayOfWeek ?: defaultDay)
    }
    var startMinutes by remember(initial) { mutableIntStateOf(initial?.startMinutes ?: 9 * 60) }
    var endMinutes by remember(initial) { mutableIntStateOf(initial?.endMinutes ?: 10 * 60) }
    var room by remember(initial) { mutableStateOf(initial?.room.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val clashes = remember(selectedDay, startMinutes, endMinutes, existingEntries, initial) {
        TimetableExtras.detectClashes(
            dayOfWeek = selectedDay,
            startMinutes = startMinutes,
            endMinutes = endMinutes,
            existingEntries = existingEntries,
            excludeEntryId = initial?.id
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                androidx.compose.ui.res.stringResource(
                    if (initial == null) com.studysetu.app.R.string.tt_add_class else com.studysetu.app.R.string.tt_edit_class
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SubjectDropdown(
                    subjects = subjects,
                    selectedSubjectId = selectedSubjectId,
                    onSubjectSelected = {
                        selectedSubjectId = it
                        validationError = null
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_form_day),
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
                                label = { Text(localizedDayShortLabel(day)) }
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
                                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_form_start_time),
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
                                text = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_form_end_time),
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

                if (clashes.isNotEmpty()) {
                    Surface(
                        color = semantic.warningContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(StudyRadius.card),
                        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = semantic.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Time clash detected",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.warning
                                )
                                clashes.forEach { clash ->
                                    Text(
                                        text = "${clash.existing.subjectName} (${Formatters.formatTimeRange(clash.existing.entry.startMinutes, clash.existing.entry.endMinutes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_form_room_label)) },
                    placeholder = { Text("LH-204, Lab-2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subjectId = selectedSubjectId
                    if (subjectId == null) {
                        validationError = context.getString(com.studysetu.app.R.string.tt_form_err_subject)
                        return@Button
                    }
                    if (endMinutes <= startMinutes) {
                        validationError = context.getString(com.studysetu.app.R.string.tt_form_err_time)
                        return@Button
                    }
                    onSave(subjectId, selectedDay, startMinutes, endMinutes, room.trim())
                }
            ) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        if (initial == null) com.studysetu.app.R.string.action_add else com.studysetu.app.R.string.action_save
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.action_cancel))
            }
        }
    )

    if (showStartPicker) {
        StudyTimePickerDialog(
            title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_picker_start),
            initialMinutes = startMinutes,
            onTimeSelected = { picked ->
                startMinutes = picked
                if (endMinutes <= picked) {
                    endMinutes = (picked + 60).coerceAtMost(23 * 60 + 59)
                }
                validationError = null
            },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showEndPicker) {
        StudyTimePickerDialog(
            title = androidx.compose.ui.res.stringResource(com.studysetu.app.R.string.tt_picker_end),
            initialMinutes = endMinutes,
            onTimeSelected = { picked ->
                endMinutes = picked
                validationError = null
            },
            onDismiss = { showEndPicker = false }
        )
    }
}

@Composable
private fun BulkAddTimetableDialog(
    subjects: List<SubjectEntity>,
    existingEntries: List<TimetableWithSubject>,
    defaultDay: Int,
    onDismiss: () -> Unit,
    onSave: (subjectId: Long, days: Set<Int>, startMinutes: Int, endMinutes: Int, room: String) -> Unit
) {
    val semantic = StudyTheme.semanticColors
    var selectedSubjectId by remember(subjects) { mutableStateOf<Long?>(subjects.firstOrNull()?.id) }
    var selectedDays by remember(defaultDay) { mutableStateOf(setOf(defaultDay.coerceIn(1, 6))) }
    var startMinutes by remember { mutableIntStateOf(9 * 60) }
    var endMinutes by remember { mutableIntStateOf(10 * 60) }
    var room by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val clashCount = remember(selectedDays, startMinutes, endMinutes, existingEntries) {
        selectedDays.count { day ->
            TimetableExtras.detectClashes(day, startMinutes, endMinutes, existingEntries).isNotEmpty()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk add classes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SubjectDropdown(
                    subjects = subjects,
                    selectedSubjectId = selectedSubjectId,
                    onSubjectSelected = {
                        selectedSubjectId = it
                        validationError = null
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Select days",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..6).forEach { day ->
                            val isSelected = day in selectedDays
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDays = if (isSelected) selectedDays - day else selectedDays + day
                                    validationError = null
                                },
                                label = { Text(localizedDayShortLabel(day)) }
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
                            Text(
                                text = Formatters.formatMinutes(startMinutes),
                                style = MaterialTheme.typography.labelLarge
                            )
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
                            Text(
                                text = Formatters.formatMinutes(endMinutes),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                if (clashCount > 0) {
                    Surface(
                        color = semantic.warningContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(StudyRadius.card),
                        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = semantic.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Overlaps with existing classes on $clashCount selected ${if (clashCount == 1) "day" else "days"}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Room (optional)") },
                    placeholder = { Text("LH-204, Lab-2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val subjectId = selectedSubjectId
                    if (subjectId == null) {
                        validationError = "Please select a subject."
                        return@Button
                    }
                    if (selectedDays.isEmpty()) {
                        validationError = "Pick at least one day."
                        return@Button
                    }
                    if (endMinutes <= startMinutes) {
                        validationError = "End time must be after start time."
                        return@Button
                    }
                    onSave(subjectId, selectedDays, startMinutes, endMinutes, room.trim())
                }
            ) {
                Text("Add ${selectedDays.size} ${if (selectedDays.size == 1) "class" else "classes"}")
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
            title = "Start time",
            initialMinutes = startMinutes,
            onTimeSelected = { picked ->
                startMinutes = picked
                if (endMinutes <= picked) {
                    endMinutes = (picked + 60).coerceAtMost(23 * 60 + 59)
                }
                validationError = null
            },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showEndPicker) {
        StudyTimePickerDialog(
            title = "End time",
            initialMinutes = endMinutes,
            onTimeSelected = { picked ->
                endMinutes = picked
                validationError = null
            },
            onDismiss = { showEndPicker = false }
        )
    }
}

