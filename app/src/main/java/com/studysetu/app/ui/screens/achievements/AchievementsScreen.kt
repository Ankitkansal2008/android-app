package com.studysetu.app.ui.screens.achievements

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyLoadingState
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.util.GamificationSummary
import kotlinx.coroutines.launch

@Composable
fun AchievementsScreen(
    repository: StudyRepository,
    onBack: () -> Unit
) {
    val feedback = LocalStudyFeedback.current
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<GamificationSummary?>(null) }

    suspend fun refresh() {
        summary = repository.computeGamificationSummary()
    }

    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = "Achievements",
                subtitle = summary?.let { "Level ${it.level} · ${it.xp} XP · ${it.unlockedCount}/${it.badges.size} badges" }
                    ?: "XP, badges & streak freeze",
                onBack = onBack
            )
        }
    ) { padding ->
        val data = summary
        if (data == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(StudySpacing.md)
            ) {
                StudyLoadingState("Calculating XP & badges…")
            }
            return@Scaffold
        }

        val semantic = StudyTheme.semanticColors
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.md)
        ) {
            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "LEVEL ${data.level}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${data.xp} total XP · ${data.xpIntoLevel}/${data.xpForNextLevel} to Level ${data.level + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "XP Level",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { data.levelProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Square
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Earn XP from focus sessions, tasks, chapters, quizzes, notes & attendance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = "Streak freeze",
                            tint = if (data.freezeAvailable) MaterialTheme.colorScheme.primary else semantic.warning,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "STREAK FREEZE",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    data.freezeActiveForStreak -> "Freeze protected yesterday — study today to keep your ${data.streakDays}-day streak!"
                                    data.freezeAvailable -> "Ready: 1 missed day automatically keeps your study streak alive."
                                    else -> "Used on a missed day. Restore a freeze anytime for your next break."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudyBadge(
                            text = if (data.freezeAvailable) "READY" else "USED",
                            containerColor = if (data.freezeAvailable) semantic.goodContainer else semantic.warningContainer,
                            contentColor = if (data.freezeAvailable) semantic.good else semantic.warning
                        )
                    }
                    if (!data.freezeAvailable) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                feedback.playSuccess()
                                repository.setStreakFreezeAvailable(true)
                                repository.setStreakFreezeUsedEpochDay(0L)
                                scope.launch { refresh() }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Refill streak freeze")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "BADGES (${data.unlockedCount}/${data.badges.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            items(data.badges, key = { it.id }) { badge ->
                StudyCard(
                    containerColor = if (badge.unlocked) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    borderColor = if (badge.unlocked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (badge.unlocked) Icons.Rounded.Verified else Icons.Rounded.Lock,
                            contentDescription = if (badge.unlocked) "Unlocked badge" else "Locked badge",
                            tint = if (badge.unlocked) semantic.good else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = badge.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = badge.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudyBadge(
                            text = "+${badge.xpReward} XP",
                            containerColor = if (badge.unlocked) semantic.goodContainer else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (badge.unlocked) semantic.good else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(StudySpacing.md)) }
        }
    }
}
