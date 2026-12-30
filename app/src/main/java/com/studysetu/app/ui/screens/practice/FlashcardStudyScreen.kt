package com.studysetu.app.ui.screens.practice

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.studysetu.app.data.local.entity.FlashcardStatus
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyTheme
import androidx.compose.ui.graphics.Color
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun FlashcardStudyScreen(
    deckId: Long,
    viewModel: PracticeViewModel,
    onBack: () -> Unit
) {
    val deckFlow = remember(deckId) { viewModel.observeDeck(deckId) }
    val deckData by deckFlow.collectAsState(initial = null)
    val semantic = StudyTheme.semanticColors

    val data = deckData
    if (data == null) {
        Scaffold(
            topBar = { StudyBackTopBar(title = "Flashcards", onBack = onBack) }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Loading deck…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    var onlyAgain by remember(deckId) { mutableStateOf(false) }
    var cardIndex by remember(deckId) { mutableIntStateOf(0) }
    var isFlipped by remember(deckId) { mutableStateOf(false) }

    val activeCards = if (onlyAgain) {
        data.cards.filter { it.status == FlashcardStatus.AGAIN }
    } else {
        data.cards
    }

    val safeIndex = cardIndex.coerceIn(0, (activeCards.size - 1).coerceAtLeast(0))
    val currentCard = activeCards.getOrNull(safeIndex)
    val knownCount = data.knownCount
    val againCount = data.againCount
    val totalCount = data.totalCount
    val progress = if (totalCount == 0) 0f else knownCount.toFloat() / totalCount.toFloat()

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "flashcardFlip"
    )

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = data.deck.title,
                subtitle = "$knownCount/$totalCount known · Saved offline",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Deck progress bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = semantic.good,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$knownCount known · $againCount again",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeCards.isNotEmpty()) {
                        Text(
                            text = "Card ${safeIndex + 1} of ${activeCards.size}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Filter chips: All vs Again
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyAgain,
                    onClick = {
                        onlyAgain = false
                        cardIndex = 0
                        isFlipped = false
                    },
                    label = { Text("All ($totalCount)") }
                )
                FilterChip(
                    selected = onlyAgain,
                    onClick = {
                        onlyAgain = true
                        cardIndex = 0
                        isFlipped = false
                    },
                    label = { Text("Again ($againCount)") }
                )
            }

            if (currentCard == null) {
                StudyCard(containerColor = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = if (onlyAgain) "No cards marked Again!" else "Deck is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (onlyAgain) {
                                "Great job — switch back to All or restart the deck to practice again."
                            } else {
                                "No flashcards found in this deck."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onlyAgain) {
                                Button(onClick = {
                                    onlyAgain = false
                                    cardIndex = 0
                                    isFlipped = false
                                }) {
                                    Text("View all cards")
                                }
                            }
                            OutlinedButton(onClick = {
                                viewModel.resetFlashcardDeck(deckId)
                                onlyAgain = false
                                cardIndex = 0
                                isFlipped = false
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Reset progress")
                            }
                        }
                    }
                }
            } else {
                // Interactive 3D flip card
                val showingBack = rotation > 90f
                val cardBg = if (showingBack) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
                val borderCol = when (currentCard.status) {
                    FlashcardStatus.KNOWN -> semantic.good.copy(alpha = 0.55f)
                    FlashcardStatus.AGAIN -> semantic.warning.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .graphicsLayer {
                                rotationY = rotation
                                cameraDistance = 12f * density
                            }
                            .clickable { isFlipped = !isFlipped },
                        shape = RoundedCornerShape(4.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, borderCol)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                                .graphicsLayer {
                                    if (showingBack) rotationY = 180f
                                },
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.Start
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudyBadge(
                                    text = if (showingBack) "BACK" else "FRONT",
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                                if (currentCard.status != FlashcardStatus.UNSEEN) {
                                    StudyBadge(
                                        text = if (currentCard.status == FlashcardStatus.KNOWN) "Known" else "Again",
                                        containerColor = if (currentCard.status == FlashcardStatus.KNOWN) semantic.goodContainer else semantic.warningContainer,
                                        contentColor = if (currentCard.status == FlashcardStatus.KNOWN) semantic.good else semantic.warning
                                    )
                                }
                            }

                            Text(
                                text = if (showingBack) currentCard.back else currentCard.front,
                                style = if (showingBack) {
                                    MaterialTheme.typography.bodyLarge
                                } else {
                                    MaterialTheme.typography.headlineSmall
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (showingBack) "Tap to show front" else "Tap to flip",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Known / Again buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.setFlashcardStatus(currentCard.id, FlashcardStatus.AGAIN)
                            isFlipped = false
                            if (!onlyAgain && safeIndex < activeCards.size - 1) {
                                cardIndex = safeIndex + 1
                            } else if (onlyAgain && safeIndex < activeCards.size - 1) {
                                cardIndex = safeIndex + 1
                            } else {
                                cardIndex = 0
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = semantic.warningContainer,
                            contentColor = semantic.warning
                        ),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Again", style = MaterialTheme.typography.titleSmall)
                    }

                    FilledTonalButton(
                        onClick = {
                            viewModel.setFlashcardStatus(currentCard.id, FlashcardStatus.KNOWN)
                            isFlipped = false
                            if (!onlyAgain && safeIndex < activeCards.size - 1) {
                                cardIndex = safeIndex + 1
                            } else if (!onlyAgain) {
                                cardIndex = 0
                            } else {
                                // Current card leaves the "Again" list
                                cardIndex = safeIndex.coerceAtMost((activeCards.size - 2).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = semantic.goodContainer,
                            contentColor = semantic.good
                        ),
                        contentPadding = PaddingValues(vertical = 14.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Known", style = MaterialTheme.typography.titleSmall)
                    }
                }

                // Prev / Reset / Next strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            isFlipped = false
                            cardIndex = if (safeIndex > 0) safeIndex - 1 else activeCards.lastIndex
                        },
                        enabled = activeCards.size > 1
                    ) {
                        Text("Prev")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.resetFlashcardDeck(deckId)
                            isFlipped = false
                            cardIndex = 0
                        }
                    ) {
                        Text("Reset")
                    }
                    OutlinedButton(
                        onClick = {
                            isFlipped = false
                            cardIndex = (safeIndex + 1) % activeCards.size
                        },
                        enabled = activeCards.size > 1
                    ) {
                        Text("Next")
                    }
                }
            }
        }
    }
}
