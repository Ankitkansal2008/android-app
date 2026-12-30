package com.studysetu.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.theme.StudyBlueprint
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import java.util.Locale

object StudyShortcutActions {
    const val ACTION_ADD_TASK = "com.studysetu.app.shortcut.ADD_TASK"
    const val ACTION_MARK_ATTENDANCE = "com.studysetu.app.shortcut.MARK_ATTENDANCE"
    const val ACTION_STUDY_TIMER = "com.studysetu.app.shortcut.STUDY_TIMER"
}

/** Smoothly scales a button or card slightly down while pressed. */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
        label = "press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Crisp staggered slide-up + fade-in entrance for list items. */
fun Modifier.blueprintStaggeredEnter(index: Int): Modifier = composed {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val delayMs = (index.coerceAtMost(8) * 35)
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 220, delayMillis = delayMs, easing = FastOutSlowInEasing),
        label = "stagger_alpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = tween(durationMillis = 240, delayMillis = delayMs, easing = FastOutSlowInEasing),
        label = "stagger_offset"
    )
    graphicsLayer {
        this.alpha = alpha
        translationY = offsetY
    }
}

/** Animated count-up for attendance percentages. */
@Composable
fun rememberAnimatedPercent(targetPercent: Float?): Float? {
    val target = targetPercent ?: return null
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "attendance_count_up"
    )
    return animated
}

/** Blueprint drafting shimmer brush used by skeleton loaders and AI generation banners. */
@Composable
fun rememberBlueprintShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "blueprint_shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surface
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shift, 0f),
        end = Offset(shift + 320f, 160f)
    )
}

/** Blueprint-styled skeleton placeholder card (4dp corners, 1dp border, shimmer bars). */
@Composable
fun StudySkeletonCard(modifier: Modifier = Modifier) {
    val shimmer = rememberBlueprintShimmerBrush()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StudyRadius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(StudyBlueprint.borderWidth, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(StudyRadius.bar))
                    .background(shimmer)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(StudyRadius.bar))
                    .background(shimmer)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(StudyRadius.bar))
                    .background(shimmer)
            )
        }
    }
}

/** Vertical group of Blueprint shimmer skeleton cards for loading list screens. */
@Composable
fun StudySkeletonList(
    count: Int = 3,
    label: String = "Loading…",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        repeat(count) {
            StudySkeletonCard()
        }
    }
}

/** Shimmer banner for active AI operations ("Generating quiz…", "Generating study plan…", etc.). */
@Composable
fun StudyAiLoadingBanner(
    label: String,
    subtitle: String = "Preparing response from Gemini",
    modifier: Modifier = Modifier
) {
    val shimmer = rememberBlueprintShimmerBrush()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StudyRadius.card),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(StudyBlueprint.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(StudySpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(StudySpacing.sm))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(StudySpacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(StudyRadius.bar))
                    .background(shimmer)
            )
        }
    }
}

/** Primary Blueprint button that disables and displays an inline spinner while loading. */
@Composable
fun StudyLoadingButton(
    isLoading: Boolean,
    label: String,
    loadingLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val feedback = LocalStudyFeedback.current
    Button(
        onClick = {
            feedback.playTap()
            onClick()
        },
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(StudyRadius.control),
        modifier = modifier
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(Modifier.width(StudySpacing.sm))
            Text(loadingLabel, style = MaterialTheme.typography.labelLarge)
        } else {
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    pm.isIgnoringBatteryOptimizations(context.packageName)
}.getOrDefault(true)

fun openBatteryOptimizationSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val direct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
    } else {
        Intent(Settings.ACTION_SETTINGS)
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    runCatching {
        context.startActivity(direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        runCatching {
            context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}

/** One-time Blueprint prompt encouraging unrestricted battery for reliable reminders. */
@Composable
fun BatteryOptimizationPromptCard(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = StudyTheme.semanticColors
    val feedback = LocalStudyFeedback.current
    StudyCard(
        modifier = modifier,
        containerColor = semantic.warningContainer.copy(alpha = 0.55f),
        borderColor = semantic.warning.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.BatteryAlert,
                contentDescription = null,
                tint = semantic.warning,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "KEEP REMINDERS RELIABLE",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = semantic.warning
            )
        }
        Spacer(Modifier.height(StudySpacing.sm))
        Text(
            text = "Allow unrestricted battery usage so class, exam, and low-attendance alarms fire on time even when the screen is off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(StudySpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
            Button(
                onClick = {
                    feedback.playTap()
                    onOpenSettings()
                },
                shape = RoundedCornerShape(StudyRadius.control)
            ) {
                Text("Open settings", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = {
                    feedback.playTap()
                    onDismiss()
                },
                shape = RoundedCornerShape(StudyRadius.control)
            ) {
                Text("Not now", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
