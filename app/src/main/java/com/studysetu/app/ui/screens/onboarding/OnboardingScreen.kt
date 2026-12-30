package com.studysetu.app.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.studysetu.app.BuildConfig
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyBlueprint
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.blueprintBackground
import kotlinx.coroutines.launch
import java.util.Locale

data class OnboardingSlide(
    val tag: String,
    val title: String,
    val description: String,
    val highlights: List<String>,
    val icon: ImageVector
)

val defaultOnboardingSlides = listOf(
    OnboardingSlide(
        tag = "01 / PLANNER",
        title = "Plan your semester offline",
        description = "Keep subjects, Mon–Sat timetable, exams, tasks, notes, internal marks, and SGPA/CGPA in one calm workspace — no login required.",
        highlights = listOf("Works 100% offline", "Home widget & quick shortcuts", "JSON backup anytime"),
        icon = Icons.Rounded.School
    ),
    OnboardingSlide(
        tag = "02 / ATTENDANCE",
        title = "Track skips with math",
        description = "Mark Present or Absent once per subject per day. Set your target % (default 75%) to see safe skips or how many classes you must attend.",
        highlights = listOf("One mark per date", "Daily low-attendance alerts", "Quick mark from notification"),
        icon = Icons.Rounded.FactCheck
    ),
    OnboardingSlide(
        tag = "03 / AI TOOLS",
        title = "Import, plan & practise",
        description = "Scan timetable photos/PDFs, generate day-by-day study plans, make MCQs or flashcards from your notes, and ask doubts saved offline.",
        highlights = listOf("On-device OCR + Gemini", "25 free daily AI calls", "Or add your own key in Settings"),
        icon = Icons.Rounded.AutoAwesome
    ),
    OnboardingSlide(
        tag = "04 / SYNC",
        title = "Optional cloud sync",
        description = "Everything stays on your phone by default. Sign in with email anytime in Settings to back up and sync across devices with Row Level Security.",
        highlights = listOf("Private by default", "Last-write-wins sync", "Sign out without losing data"),
        icon = Icons.Rounded.CloudDone
    )
)

@Composable
fun OnboardingScreen(
    onFinished: (notificationsGranted: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    slides: List<OnboardingSlide> = defaultOnboardingSlides,
    needsNotificationExplanation: Boolean = true
) {
    val feedback = LocalStudyFeedback.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { slides.size })
    var showPermissionStep by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) feedback.playSuccess() else feedback.playTap()
        onFinished(granted)
    }

    fun advanceToFinish() {
        feedback.playTap()
        if (needsNotificationExplanation) {
            showPermissionStep = true
        } else {
            onFinished(true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .blueprintBackground()
            .safeDrawingPadding()
            .padding(StudySpacing.md)
    ) {
        AnimatedContent(
            targetState = showPermissionStep,
            transitionSpec = {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            },
            label = "onboarding_stage"
        ) { onPermissionPage ->
            if (!onPermissionPage) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudyBadge(
                            text = "STUDYSETU · V${BuildConfig.VERSION_NAME.substringBefore('.')}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(onClick = { advanceToFinish() }) {
                            Text("Skip", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { page ->
                        val slide = slides[page]
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = StudySpacing.lg),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(StudyRadius.card),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(StudyBlueprint.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = slide.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(StudySpacing.lg))
                            Text(
                                text = slide.tag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(StudySpacing.sm))
                            Text(
                                text = slide.title.uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(StudySpacing.md))
                            Text(
                                text = slide.description,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(StudySpacing.lg))
                            StudyCard {
                                Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                                    slide.highlights.forEach { bullet ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(RoundedCornerShape(StudyRadius.bar))
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                            Text(
                                                text = bullet,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Blueprint step indicator + Next / Get started button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = StudySpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                            repeat(slides.size) { index ->
                                val active = pagerState.currentPage == index
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .size(width = if (active) 28.dp else 10.dp, height = 6.dp)
                                        .clip(RoundedCornerShape(StudyRadius.bar))
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }
                        }

                        val isLast = pagerState.currentPage == slides.lastIndex
                        Button(
                            onClick = {
                                if (isLast) {
                                    advanceToFinish()
                                } else {
                                    feedback.playTap()
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(StudyRadius.control)
                        ) {
                            Text(
                                text = if (isLast) "Get started" else "Next",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            } else {
                // Notification permission explanation page
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(StudyRadius.card),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(StudyBlueprint.borderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(StudySpacing.lg))
                    Text(
                        text = "NOTIFICATIONS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(StudySpacing.sm))
                    Text(
                        text = "NEVER MISS A CLASS",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(StudySpacing.md))
                    Text(
                        text = "Allow notifications so StudySetu can send offline reminders before classes, a day before exams, on task due dates, and when attendance drops below your target.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(StudySpacing.lg))
                    StudyCard {
                        Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                            Text("15 min before classes (customisable)", style = MaterialTheme.typography.labelMedium)
                            Text("Exam & assignment due alerts", style = MaterialTheme.typography.labelMedium)
                            Text("Quick Present / Absent action buttons", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(Modifier.height(StudySpacing.lg))
                    Button(
                        onClick = {
                            feedback.playTap()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                feedback.playSuccess()
                                onFinished(true)
                            }
                        },
                        shape = RoundedCornerShape(StudyRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow notifications", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(StudySpacing.sm))
                    OutlinedButton(
                        onClick = {
                            feedback.playTap()
                            onFinished(false)
                        },
                        shape = RoundedCornerShape(StudyRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Not now", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
