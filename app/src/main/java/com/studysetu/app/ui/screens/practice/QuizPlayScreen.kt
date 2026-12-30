package com.studysetu.app.ui.screens.practice

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.util.PlainTextFormatter
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.feedback.LocalStudyFeedback

@Composable
fun QuizPlayScreen(
    quizId: Long,
    viewModel: PracticeViewModel,
    onBack: () -> Unit
) {
    val quizFlow = remember(quizId) { viewModel.observeQuiz(quizId) }
    val quizWithQuestions by quizFlow.collectAsState(initial = null)
    val semantic = StudyTheme.semanticColors

    val data = quizWithQuestions
    if (data == null) {
        Scaffold(
            topBar = { StudyBackTopBar(title = "Quiz", onBack = onBack) }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Loading quiz…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val questions = data.questions
    var currentIndex by remember(quizId) { mutableIntStateOf(0) }
    val selections = remember(quizId) { mutableStateMapOf<Long, Int>() }
    var isFinished by remember(quizId) { mutableStateOf(false) }
    var showWrongOnly by remember(quizId) { mutableStateOf(true) }

    val total = questions.size
    val optionLabels = remember { listOf("A", "B", "C", "D") }
    val feedback = LocalStudyFeedback.current

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = data.quiz.title,
                subtitle = if (isFinished) {
                    "Quiz complete · Saved offline"
                } else {
                    "Question ${(currentIndex + 1).coerceAtMost(total)} of $total"
                },
                onBack = onBack
            )
        }
    ) { padding ->
        if (questions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("No questions found in this quiz.")
            }
            return@Scaffold
        }

        if (!isFinished) {
            val question = questions[currentIndex.coerceIn(0, total - 1)]
            val selectedOpt = selections[question.id]
            val progress = (currentIndex + 1).toFloat() / total.toFloat()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )

                StudyCard {
                    StudyBadge(
                        text = data.quiz.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = PlainTextFormatter.cleanMarkdownAndLatex(question.question),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    question.optionsList().forEachIndexed { idx, optText ->
                        val isSelected = selectedOpt == idx
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(4.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            onClick = {
                                selections[question.id] = idx
                                feedback.playQuizAnswer(idx == question.correctIndex)
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    Text(
                                        text = optionLabels.getOrElse(idx) { "${idx + 1}" },
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Text(
                                    text = PlainTextFormatter.cleanMarkdownAndLatex(optText),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (currentIndex > 0) currentIndex-- },
                        enabled = currentIndex > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Previous")
                    }
                    Button(
                        onClick = {
                            if (currentIndex < total - 1) {
                                currentIndex++
                            } else {
                                viewModel.saveQuizAttempt(quizId, questions, selections.toMap())
                                isFinished = true
                            }
                        },
                        enabled = selectedOpt != null,
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(if (currentIndex < total - 1) "Next" else "Finish quiz")
                    }
                }
            }
        } else {
            // Results & Review wrong answers
            val score = GeminiPracticeGenerator.calculateQuizScore(questions, selections)
            val pct = if (total == 0) 0 else (score * 100) / total
            val wrongQuestions = questions.filter { q -> selections[q.id] != q.correctIndex }
            val reviewList = if (showWrongOnly) wrongQuestions else questions

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    val goodScore = pct >= 60
                    StudyCard(
                        containerColor = if (goodScore) {
                            semantic.goodContainer.copy(alpha = 0.7f)
                        } else {
                            semantic.warningContainer.copy(alpha = 0.7f)
                        }
                    ) {
                        Text(
                            text = "Your score",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (goodScore) semantic.good else semantic.warning
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$score / $total",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "($pct%)",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when {
                                score == total -> "Perfect score! You're well prepared on this topic."
                                goodScore -> "Solid effort — review the missed question(s) below."
                                else -> "Good practice run! Review the explanations and try again."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    selections.clear()
                                    currentIndex = 0
                                    isFinished = false
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Retake quiz")
                            }
                            OutlinedButton(onClick = onBack) {
                                Text("Done")
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = showWrongOnly,
                            onClick = { showWrongOnly = true },
                            label = { Text("Wrong answers (${wrongQuestions.size})") }
                        )
                        FilterChip(
                            selected = !showWrongOnly,
                            onClick = { showWrongOnly = false },
                            label = { Text("All questions ($total)") }
                        )
                    }
                }

                if (reviewList.isEmpty()) {
                    item {
                        StudyCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = semantic.good
                                )
                                Text(
                                    text = "No wrong answers — you got every question right!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(reviewList, key = { _, q -> q.id }) { idx, q ->
                        ReviewQuestionCard(
                            number = questions.indexOf(q) + 1,
                            question = q,
                            selectedIndex = selections[q.id],
                            optionLabels = optionLabels
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ReviewQuestionCard(
    number: Int,
    question: QuizQuestionEntity,
    selectedIndex: Int?,
    optionLabels: List<String>
) {
    val semantic = StudyTheme.semanticColors
    val isCorrect = selectedIndex == question.correctIndex
    val options = question.optionsList()

    StudyCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                contentDescription = null,
                tint = if (isCorrect) semantic.good else semantic.danger,
                modifier = Modifier.size(18.dp)
            )
            StudyBadge(
                text = if (isCorrect) "Q$number · Correct" else "Q$number · Incorrect",
                containerColor = if (isCorrect) semantic.goodContainer else semantic.dangerContainer,
                contentColor = if (isCorrect) semantic.good else semantic.danger
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = PlainTextFormatter.cleanMarkdownAndLatex(question.question),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        if (!isCorrect && selectedIndex != null) {
            Text(
                text = "Your answer: ${optionLabels.getOrElse(selectedIndex) { "" }}. ${PlainTextFormatter.cleanMarkdownAndLatex(options.getOrElse(selectedIndex) { "" })}",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.danger
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = "Correct answer: ${optionLabels.getOrElse(question.correctIndex) { "" }}. ${PlainTextFormatter.cleanMarkdownAndLatex(options.getOrElse(question.correctIndex) { "" })}",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = semantic.good
        )
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Text(
                text = PlainTextFormatter.cleanMarkdownAndLatex(question.explanation),
                modifier = Modifier.padding(10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
