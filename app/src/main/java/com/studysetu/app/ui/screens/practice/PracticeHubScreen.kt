package com.studysetu.app.ui.screens.practice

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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.local.dao.FlashcardDeckWithCards
import com.studysetu.app.data.local.dao.QuizWithQuestions
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.ui.components.ConfirmDeleteDialog
import com.studysetu.app.ui.components.EmptyStateCard
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyTheme
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.ui.components.StudyAiLoadingBanner

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeHubScreen(
    viewModel: PracticeViewModel,
    initialTab: PracticeTab = PracticeTab.QUIZZES,
    initialSubject: String = "",
    initialChapter: String = "",
    onBack: () -> Unit,
    onOpenQuiz: (Long) -> Unit,
    onOpenDeck: (Long) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semantic = StudyTheme.semanticColors

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var quizSubject by remember(initialSubject) { mutableStateOf(initialSubject) }
    var quizChapter by remember(initialChapter) { mutableStateOf(initialChapter) }
    var cardSubject by remember(initialSubject) { mutableStateOf(initialSubject) }
    var cardNotes by remember(initialChapter) { mutableStateOf(initialChapter) }

    var deletingQuiz by remember { mutableStateOf<QuizEntity?>(null) }
    var deletingDeck by remember { mutableStateOf<FlashcardDeckEntity?>(null) }

    LaunchedEffect(state.subjects) {
        if (quizSubject.isBlank() && state.subjects.isNotEmpty()) {
            quizSubject = state.subjects.first().name
        }
        if (cardSubject.isBlank() && state.subjects.isNotEmpty()) {
            cardSubject = state.subjects.first().name
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        topBar = {
            Column {
                StudyBackTopBar(
                    title = "AI Quiz & Flashcards",
                    subtitle = "Saved offline after generation",
                    onBack = onBack
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    PracticeTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PracticeTab.entries.size
                            ),
                            onClick = {
                                selectedTab = tab
                                viewModel.dismissError()
                            },
                            selected = selectedTab == tab,
                            label = { Text(tab.label, maxLines = 1) }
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
            if (!state.isApiKeyConfigured) {
                item {
                    StudyCard(
                        containerColor = semantic.warningContainer.copy(alpha = 0.72f),
                        borderColor = semantic.warning.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyOff,
                                contentDescription = null,
                                tint = semantic.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add your API key in Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.warning
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "Paste a free Gemini API key in Settings to generate new quizzes and flashcards. Any saved items below stay available offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = onOpenSettings) {
                                    Text("Open Settings")
                                }
                            }
                        }
                    }
                }
            }

            if (state.errorTitle != null && state.errorMessage != null) {
                item {
                    val icon = when {
                        state.errorTitle!!.contains("key", ignoreCase = true) -> Icons.Rounded.KeyOff
                        state.errorTitle!!.contains("internet", ignoreCase = true) -> Icons.Rounded.CloudOff
                        else -> Icons.Rounded.WarningAmber
                    }
                    StudyCard(
                        containerColor = semantic.dangerContainer.copy(alpha = 0.55f),
                        borderColor = semantic.danger.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = semantic.danger,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.errorTitle!!,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.danger
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = state.errorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (state.showSettingsAction) {
                                OutlinedButton(onClick = onOpenSettings) {
                                    Text("Open Settings")
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            TextButton(onClick = viewModel::dismissError) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            if (selectedTab == PracticeTab.QUIZZES) {
                item {
                    StudyCard {
                        Text(
                            text = "Generate 5-MCQ Quiz",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Pick a subject or chapter and Gemini will create 5 exam-style questions with explanations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))

                        if (state.subjects.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.subjects.forEach { subject ->
                                    FilterChip(
                                        selected = quizSubject.equals(subject.name, ignoreCase = true),
                                        onClick = { quizSubject = subject.name },
                                        label = {
                                            Text(
                                                subject.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = quizSubject,
                            onValueChange = { quizSubject = it },
                            label = { Text("Subject") },
                            placeholder = { Text("Operating Systems") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(10.dp))

                        val subjectChapters = state.chaptersForSubject(quizSubject)
                        if (subjectChapters.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                subjectChapters.forEach { ch ->
                                    FilterChip(
                                        selected = quizChapter.equals(ch.title, ignoreCase = true),
                                        onClick = { quizChapter = ch.title },
                                        label = {
                                            Text(
                                                ch.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = quizChapter,
                            onValueChange = { quizChapter = it },
                            label = { Text("Chapter / topic (optional)") },
                            placeholder = { Text("Deadlocks & Banker's Algorithm") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(14.dp))

                        if (state.isGeneratingQuiz) {
                            StudyAiLoadingBanner(
                                label = "Generating quiz…",
                                subtitle = "Drafting 5 MCQs with explanations"
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Button(
                            onClick = {
                                viewModel.generateQuiz(
                                    context = context,
                                    subjectName = quizSubject,
                                    chapterName = quizChapter,
                                    onCreated = onOpenQuiz
                                )
                            },
                            enabled = !state.isGeneratingQuiz,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.isGeneratingQuiz) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Generating 5 MCQs…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Generate quiz")
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Saved Quizzes",
                        badgeText = if (state.quizzes.isNotEmpty()) "${state.quizzes.size}" else null,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (state.quizzes.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Quiz,
                            title = "No saved quizzes yet",
                            message = "Generated quizzes are stored in Room so you can retake them and review explanations anytime offline."
                        )
                    }
                } else {
                    items(state.quizzes, key = { "q_${it.quiz.id}" }) { item ->
                        SavedQuizCard(
                            item = item,
                            onOpen = { onOpenQuiz(item.quiz.id) },
                            onDelete = { deletingQuiz = item.quiz }
                        )
                    }
                }
            } else {
                // FLASHCARDS TAB
                item {
                    StudyCard {
                        Text(
                            text = "Generate 10 Flashcards",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enter a topic or paste your short notes and Gemini will build 10 flip-ready revision cards.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))

                        if (state.subjects.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.subjects.forEach { subject ->
                                    FilterChip(
                                        selected = cardSubject.equals(subject.name, ignoreCase = true),
                                        onClick = { cardSubject = subject.name },
                                        label = {
                                            Text(
                                                subject.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = cardNotes,
                            onValueChange = { cardNotes = it },
                            label = { Text("Topic or notes") },
                            placeholder = { Text("e.g. ACID properties, 1NF to BCNF, indexing & B+ trees…") },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(14.dp))

                        if (state.isGeneratingFlashcards) {
                            StudyAiLoadingBanner(
                                label = "Generating flashcards…",
                                subtitle = "Creating 10 flip cards for quick revision"
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Button(
                            onClick = {
                                viewModel.generateFlashcards(
                                    context = context,
                                    subjectName = cardSubject,
                                    topicOrNotes = cardNotes,
                                    onCreated = onOpenDeck
                                )
                            },
                            enabled = !state.isGeneratingFlashcards,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.isGeneratingFlashcards) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Generating 10 cards…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Generate flashcards")
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Saved Decks",
                        badgeText = if (state.decks.isNotEmpty()) "${state.decks.size}" else null,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (state.decks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Style,
                            title = "No flashcard decks yet",
                            message = "Generated decks stay in Room so you can flip cards and mark Known / Again offline anytime."
                        )
                    }
                } else {
                    items(state.decks, key = { "d_${it.deck.id}" }) { item ->
                        SavedDeckCard(
                            item = item,
                            onOpen = { onOpenDeck(item.deck.id) },
                            onDelete = { deletingDeck = item.deck }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    deletingQuiz?.let { quiz ->
        ConfirmDeleteDialog(
            title = "Delete quiz?",
            message = "Remove \"${quiz.title}\" and all its questions from offline storage?",
            onConfirm = {
                viewModel.deleteQuiz(quiz)
                deletingQuiz = null
            },
            onDismiss = { deletingQuiz = null }
        )
    }

    deletingDeck?.let { deck ->
        ConfirmDeleteDialog(
            title = "Delete deck?",
            message = "Remove \"${deck.title}\" and all its flashcards from offline storage?",
            onConfirm = {
                viewModel.deleteFlashcardDeck(deck)
                deletingDeck = null
            },
            onDismiss = { deletingDeck = null }
        )
    }
}

@Composable
private fun SavedQuizCard(
    item: QuizWithQuestions,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val score = item.quiz.lastScore
    val total = item.questions.size.coerceAtLeast(item.quiz.totalQuestions)

    StudyCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.quiz.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = item.quiz.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (score != null) {
                        val passed = score * 100 >= total * 60
                        StudyBadge(
                            text = "Score: $score/$total",
                            containerColor = if (passed) semantic.goodContainer else semantic.warningContainer,
                            contentColor = if (passed) semantic.good else semantic.warning
                        )
                    } else {
                        StudyBadge(
                            text = "$total MCQs",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete quiz",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SavedDeckCard(
    item: FlashcardDeckWithCards,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    val progress = if (item.totalCount == 0) 0f else item.knownCount.toFloat() / item.totalCount.toFloat()

    StudyCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.deck.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudyBadge(
                        text = item.deck.subjectName,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    StudyBadge(
                        text = "${item.knownCount}/${item.totalCount} known",
                        containerColor = semantic.goodContainer,
                        contentColor = semantic.good
                    )
                    if (item.againCount > 0) {
                        StudyBadge(
                            text = "${item.againCount} again",
                            containerColor = semantic.warningContainer,
                            contentColor = semantic.warning
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = semantic.good,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete deck",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
