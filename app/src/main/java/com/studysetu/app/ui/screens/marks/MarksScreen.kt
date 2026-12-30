package com.studysetu.app.ui.screens.marks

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Grading
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyErrorState
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.MarksCalculator
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksScreen(
    viewModel: MarksViewModel,
    onBack: () -> Unit,
    onOpenSubjects: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = StudyTheme.semanticColors
    var editingItem by remember { mutableStateOf<SubjectMarksItem?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            StudyBackTopBar(
                title = "Internal Marks",
                subtitle = "Test 1, Test 2 & Assignment averages",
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
                item { StudyLoadingState("Loading marks…") }
            } else if (state.errorMessage != null) {
                item { StudyErrorState(message = state.errorMessage ?: "Could not load internal marks.") }
            }

            item {
                val overallPct = state.overallAveragePercent
                val (badgeBg, badgeFg) = when {
                    overallPct == null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                    overallPct >= 75f -> semantic.goodContainer to semantic.good
                    overallPct >= 50f -> semantic.warningContainer to semantic.warning
                    else -> semantic.dangerContainer to semantic.danger
                }
                StudyCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Overall Internal Average",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatPercent(overallPct),
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${state.gradedSubjectsCount} of ${state.items.size} subjects have marks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudyBadge(
                            text = when {
                                overallPct == null -> "No marks"
                                overallPct >= 75f -> "Strong"
                                overallPct >= 50f -> "Steady"
                                else -> "Needs focus"
                            },
                            containerColor = badgeBg,
                            contentColor = badgeFg
                        )
                    }
                    if (overallPct != null) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (overallPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = badgeFg,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            if (state.items.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.Grading,
                        title = "No subjects yet",
                        message = "Add your semester subjects first to start tracking Test 1, Test 2, and assignment marks.",
                        primaryActionLabel = "Open Subjects",
                        onPrimaryAction = onOpenSubjects
                    )
                }
            } else {
                items(state.items, key = { it.subject.id }) { item ->
                    SubjectMarksCard(
                        item = item,
                        onEdit = { editingItem = item }
                    )
                }
            }
        }
    }

    editingItem?.let { item ->
        EditMarksDialog(
            item = item,
            onDismiss = { editingItem = null },
            onClear = {
                item.mark?.let { viewModel.clearMarks(it) }
                editingItem = null
            },
            onSave = { t1, t1Max, t2, t2Max, asgn, asgnMax ->
                viewModel.saveMarks(
                    subjectId = item.subject.id,
                    test1 = t1,
                    test1Max = t1Max,
                    test2 = t2,
                    test2Max = t2Max,
                    assignment = asgn,
                    assignmentMax = asgnMax
                )
                editingItem = null
            }
        )
    }
}

@Composable
private fun SubjectMarksCard(
    item: SubjectMarksItem,
    onEdit: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val summary = item.summary
    val mark = item.mark
    val (accentBg, accentFg) = when {
        summary == null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        summary.percent >= 75f -> semantic.goodContainer to semantic.good
        summary.percent >= 50f -> semantic.warningContainer to semantic.warning
        else -> semantic.dangerContainer to semantic.danger
    }

    StudyCard(onClick = onEdit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (summary != null) {
                        "Total: ${MarksCalculator.formatScore(summary.scored)} / ${MarksCalculator.formatScore(summary.maxTotal)}"
                    } else {
                        "Tap to enter internal marks"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StudyBadge(
                    text = Formatters.formatPercent(summary?.percent),
                    containerColor = accentBg,
                    contentColor = accentFg
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit marks for ${item.subject.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MarkScoreCell(
                label = "Test 1",
                score = mark?.test1,
                max = mark?.test1Max ?: 20.0,
                modifier = Modifier.weight(1f)
            )
            MarkScoreCell(
                label = "Test 2",
                score = mark?.test2,
                max = mark?.test2Max ?: 20.0,
                modifier = Modifier.weight(1f)
            )
            MarkScoreCell(
                label = "Assignment",
                score = mark?.assignment,
                max = mark?.assignmentMax ?: 10.0,
                modifier = Modifier.weight(1f)
            )
        }

        if (summary != null) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (summary.percent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = accentFg,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun MarkScoreCell(
    label: String,
    score: Double?,
    max: Double,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = if (score != null) {
                "${MarksCalculator.formatScore(score)}/${MarksCalculator.formatScore(max)}"
            } else {
                "—"
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditMarksDialog(
    item: SubjectMarksItem,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onSave: (Double?, Double, Double?, Double, Double?, Double) -> Unit
) {
    val existing = item.mark
    var test1Text by remember { mutableStateOf(existing?.test1?.let(MarksCalculator::formatScore) ?: "") }
    var test1MaxText by remember { mutableStateOf(MarksCalculator.formatScore(existing?.test1Max ?: 20.0)) }
    var test2Text by remember { mutableStateOf(existing?.test2?.let(MarksCalculator::formatScore) ?: "") }
    var test2MaxText by remember { mutableStateOf(MarksCalculator.formatScore(existing?.test2Max ?: 20.0)) }
    var asgnText by remember { mutableStateOf(existing?.assignment?.let(MarksCalculator::formatScore) ?: "") }
    var asgnMaxText by remember { mutableStateOf(MarksCalculator.formatScore(existing?.assignmentMax ?: 10.0)) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun validatePair(
        label: String,
        scoreStr: String,
        maxStr: String
    ): Pair<Double?, Double>? {
        val maxVal = maxStr.trim().toDoubleOrNull()
        if (maxVal == null || maxVal <= 0.0) {
            errorText = "$label max marks must be greater than 0."
            return null
        }
        val cleanScore = scoreStr.trim()
        if (cleanScore.isEmpty()) return null to maxVal
        val scoreVal = cleanScore.toDoubleOrNull()
        if (scoreVal == null || scoreVal < 0.0) {
            errorText = "$label score must be 0 or higher."
            return null
        }
        if (scoreVal > maxVal) {
            errorText = "$label score cannot exceed max marks (${MarksCalculator.formatScore(maxVal)})."
            return null
        }
        return scoreVal to maxVal
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Marks — ${item.subject.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Leave any component blank if not graded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                MarkFieldRow(
                    label = "Test 1",
                    score = test1Text,
                    onScoreChange = { test1Text = it; errorText = null },
                    max = test1MaxText,
                    onMaxChange = { test1MaxText = it; errorText = null }
                )
                MarkFieldRow(
                    label = "Test 2",
                    score = test2Text,
                    onScoreChange = { test2Text = it; errorText = null },
                    max = test2MaxText,
                    onMaxChange = { test2MaxText = it; errorText = null }
                )
                MarkFieldRow(
                    label = "Assignment",
                    score = asgnText,
                    onScoreChange = { asgnText = it; errorText = null },
                    max = asgnMaxText,
                    onMaxChange = { asgnMaxText = it; errorText = null }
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
                    errorText = null
                    val p1 = validatePair("Test 1", test1Text, test1MaxText) ?: return@Button
                    val p2 = validatePair("Test 2", test2Text, test2MaxText) ?: return@Button
                    val pa = validatePair("Assignment", asgnText, asgnMaxText) ?: return@Button
                    onSave(p1.first, p1.second, p2.first, p2.second, pa.first, pa.second)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (existing != null) {
                    TextButton(onClick = onClear) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun MarkFieldRow(
    label: String,
    score: String,
    onScoreChange: (String) -> Unit,
    max: String,
    onMaxChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = score,
            onValueChange = onScoreChange,
            label = { Text(label) },
            placeholder = { Text("Score") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = max,
            onValueChange = onMaxChange,
            label = { Text("Max") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(0.7f)
        )
    }
}
