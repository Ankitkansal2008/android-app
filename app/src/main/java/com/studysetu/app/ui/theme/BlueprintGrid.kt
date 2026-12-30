package com.studysetu.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * Draws the StudySetu v16 Blueprint drafting grid (60dp cells, 1dp lines) behind content.
 * Light: #DCE6F4 lines over #F2F6FB.
 * Dark:  #143773 lines over #0A204A.
 */
@Composable
fun Modifier.blueprintBackground(
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    gridColor: Color = StudyTheme.gridLineColor,
    cellSize: Dp = StudyBlueprint.gridCellSize,
    strokeWidth: Dp = StudyBlueprint.gridLineWidth
): Modifier = drawBehind {
    drawRect(color = backgroundColor)
    val stepPx = cellSize.toPx()
    val strokePx = strokeWidth.toPx()
    if (stepPx <= 0f) return@drawBehind

    var x = 0f
    while (x <= size.width) {
        drawLine(
            color = gridColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = strokePx
        )
        x += stepPx
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(
            color = gridColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = strokePx
        )
        y += stepPx
    }
}
