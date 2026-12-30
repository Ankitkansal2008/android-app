package com.studysetu.app.ui.screens.analytics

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyBlueprint
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.util.AttendanceTrendPoint
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.QuizScoreBar
import com.studysetu.app.util.StudyToolsCalculators
import com.studysetu.app.util.SubjectStudyBar
import com.studysetu.app.util.SubjectSyllabusProgress
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = "Analytics",
                subtitle = "Study hours, attendance, syllabus & quizzes",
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
            // 2x2 KPI Summary Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KpiTile(
                            label = "Total focus",
                            value = StudyToolsCalculators.formatFocusTotal(state.totalFocusMinutes),
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            label = "Attendance",
                            value = Formatters.formatPercent(state.latestAttendancePercent),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KpiTile(
                            label = "Chapters done",
                            value = if (state.overallSyllabus.totalCount == 0) {
                                "0"
                            } else {
                                "${state.overallSyllabus.doneCount}/${state.overallSyllabus.totalCount}"
                            },
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            label = "Avg quiz",
                            value = Formatters.formatPercent(state.avgQuizPercent),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 1. Study Hours per Subject (Horizontal Bar Chart)
            item {
                StudyHoursChartCard(
                    bars = state.studyBySubject,
                    totalMinutes = state.totalFocusMinutes
                )
            }

            // 2. Attendance Trend (Line + Area Chart with Target Line)
            item {
                AttendanceTrendChartCard(
                    points = state.attendanceTrend,
                    targetPercent = state.overallTargetPercent
                )
            }

            // 3. Chapters Completed (Donut + Subject Bars)
            item {
                ChaptersCompletedCard(
                    done = state.overallSyllabus.doneCount,
                    total = state.overallSyllabus.totalCount,
                    percentage = state.overallSyllabus.percentage,
                    bySubject = state.syllabusBySubject
                )
            }

            // 4. Quiz Scores (Vertical Column Chart)
            item {
                QuizScoresChartCard(
                    scores = state.quizScores,
                    avgPercent = state.avgQuizPercent
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun KpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    StudyCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StudyHoursChartCard(
    bars: List<SubjectStudyBar>,
    totalMinutes: Int
) {
    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "STUDY HOURS PER SUBJECT",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            StudyBadge(
                text = StudyToolsCalculators.formatFocusTotal(totalMinutes),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(12.dp))
        if (bars.isEmpty()) {
            EmptyChartHint("Complete Pomodoro sessions in the Study tab to see hours per subject.")
        } else {
            val maxMinutes = bars.maxOf { it.totalMinutes }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                bars.forEach { bar ->
                    var animateBars by remember { mutableStateOf(false) }
                    LaunchedEffect(bar.totalMinutes) { animateBars = true }
                    val targetFraction = (bar.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                    val fraction by animateFloatAsState(if (animateBars) targetFraction else 0f, tween(520, easing = FastOutSlowInEasing), label = "study_bar")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = bar.subjectName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = StudyToolsCalculators.formatFocusTotal(bar.totalMinutes),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Butt
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceTrendChartCard(
    points: List<AttendanceTrendPoint>,
    targetPercent: Int
) {
    val semantic = StudyTheme.semanticColors
    val lineColor = MaterialTheme.colorScheme.primary
    val targetColor = semantic.warning
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ATTENDANCE TREND",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            StudyBadge(
                text = "Target $targetPercent%",
                containerColor = semantic.warningContainer,
                contentColor = semantic.warning
            )
        }
        Spacer(Modifier.height(12.dp))
        if (points.isEmpty()) {
            EmptyChartHint("Mark daily attendance to visualize your cumulative trend over time.")
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .padding(vertical = 4.dp)
            ) {
                val w = size.width
                val h = size.height
                val leftPad = 8.dp.toPx()
                val rightPad = 8.dp.toPx()
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
                val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

                // Horizontal gridlines (0, 50, 100)
                listOf(0f, 50f, 100f).forEach { pct ->
                    val y = topPad + plotH * (1f - pct / 100f)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftPad, y),
                        end = Offset(leftPad + plotW, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Dashed target line
                val targetY = topPad + plotH * (1f - targetPercent.coerceIn(0, 100) / 100f)
                drawLine(
                    color = targetColor,
                    start = Offset(leftPad, targetY),
                    end = Offset(leftPad + plotW, targetY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                )

                val coords = points.mapIndexed { idx, p ->
                    val x = if (points.size == 1) {
                        leftPad + plotW / 2f
                    } else {
                        leftPad + (idx.toFloat() / (points.size - 1).toFloat()) * plotW
                    }
                    val y = topPad + plotH * (1f - p.cumulativePercent.coerceIn(0f, 100f) / 100f)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val areaPath = Path().apply {
                        moveTo(coords.first().x, topPad + plotH)
                        coords.forEach { lineTo(it.x, it.y) }
                        lineTo(coords.last().x, topPad + plotH)
                        close()
                    }
                    drawPath(path = areaPath, color = lineColor.copy(alpha = 0.14f))

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        coords.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }

                coords.forEach { pt ->
                    drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Formatters.formatShortDate(points.first().dateEpochDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Latest: ${Formatters.formatPercent(points.last().cumulativePercent)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = Formatters.formatShortDate(points.last().dateEpochDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChaptersCompletedCard(
    done: Int,
    total: Int,
    percentage: Float?,
    bySubject: List<SubjectSyllabusProgress>
) {
    val semantic = StudyTheme.semanticColors
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val activeSubjects = bySubject.filter { it.totalCount > 0 }

    StudyCard {
        Text(
            text = "CHAPTERS COMPLETED",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(12.dp))
        if (total == 0) {
            EmptyChartHint("Add chapters in Study → Syllabus to track completion progress.")
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    var revealDonut by remember { mutableStateOf(false) }
                    LaunchedEffect(percentage) { revealDonut = true }
                    val donutReveal by animateFloatAsState(if (revealDonut) 1f else 0f, tween(560, easing = FastOutSlowInEasing), label = "donut_reveal")
                    Canvas(modifier = Modifier.size(84.dp)) {
                        val stroke = 10.dp.toPx()
                        drawArc(
                            color = track,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                        )
                        drawArc(
                            color = if ((percentage ?: 0f) >= 100f) semantic.good else primary,
                            startAngle = -90f,
                            sweepAngle = ((percentage ?: 0f) / 100f).coerceIn(0f, 1f) * 360f * donutReveal,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Butt)
                        )
                    }
                    Text(
                        text = "${(percentage ?: 0f).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeSubjects.forEach { subj ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = subj.subject.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${subj.doneCount}/${subj.totalCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ((subj.percentage ?: 0f) / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = if ((subj.percentage ?: 0f) >= 100f) semantic.good else primary,
                                trackColor = track,
                                strokeCap = StrokeCap.Butt
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$done of $total total chapters completed",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuizScoresChartCard(
    scores: List<QuizScoreBar>,
    avgPercent: Float?
) {
    val semantic = StudyTheme.semanticColors
    val goodColor = semantic.good
    val warnColor = semantic.warning
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    StudyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "QUIZ SCORES",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (avgPercent != null) {
                StudyBadge(
                    text = "Avg ${Formatters.formatPercent(avgPercent)}",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (scores.isEmpty()) {
            EmptyChartHint("Take an AI quiz to see your score history charted here.")
        } else {
            var revealQuiz by remember { mutableStateOf(false) }
            LaunchedEffect(scores.size) { revealQuiz = true }
            val chartReveal by animateFloatAsState(if (revealQuiz) 1f else 0f, tween(520, easing = FastOutSlowInEasing), label = "quiz_reveal")
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                val count = scores.size
                val slotW = size.width / count.toFloat()
                val barW = (slotW * 0.56f).coerceAtMost(40.dp.toPx())
                val h = size.height

                scores.forEachIndexed { idx, item ->
                    val left = idx * slotW + (slotW - barW) / 2f
                    // Track bar
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Score bar
                    val fillH = (item.percent / 100f).coerceIn(0f, 1f) * h * chartReveal
                    val color = if (item.percent >= 60f) goodColor else warnColor
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, h - fillH),
                        size = Size(barW, fillH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                scores.forEach { item ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${item.score}/${item.total}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.label.take(6),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChartHint(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(StudyBlueprint.borderWidth, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
