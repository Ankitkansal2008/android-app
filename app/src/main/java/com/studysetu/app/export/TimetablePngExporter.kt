package com.studysetu.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.util.Formatters
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Renders the user's Mon-Sat weekly timetable to a crisp PNG bitmap and shares it
 * via the Android share sheet using FileProvider.
 */
object TimetablePngExporter {

    private const val SHARED_DIR = "shared"
    const val DEFAULT_FILE_NAME = "studysetu-timetable.png"

    private const val CANVAS_WIDTH = 1600
    private const val PADDING = 48f
    private const val HEADER_HEIGHT = 128f
    private const val DAY_HEADER_HEIGHT = 58f
    private const val TIME_GUTTER_WIDTH = 108f
    private const val HOUR_ROW_HEIGHT = 112f
    private const val FOOTER_HEIGHT = 56f

    private data class ExportPalette(
        val background: Int,
        val cardSurface: Int,
        val gridLine: Int,
        val titleText: Int,
        val secondaryText: Int,
        val headerBg: Int,
        val blocks: List<BlockColors>
    )

    private data class BlockColors(
        val container: Int,
        val content: Int,
        val accent: Int
    )

    private val lightPalette = ExportPalette(
        background = Color.parseColor("#F7F9F8"),
        cardSurface = Color.parseColor("#FFFFFF"),
        gridLine = Color.parseColor("#DDE5E2"),
        titleText = Color.parseColor("#162120"),
        secondaryText = Color.parseColor("#546461"),
        headerBg = Color.parseColor("#E8F2F1"),
        blocks = listOf(
            BlockColors(Color.parseColor("#D8ECEB"), Color.parseColor("#0A3636"), Color.parseColor("#1A6B6B")),
            BlockColors(Color.parseColor("#E8EEED"), Color.parseColor("#1F2B2A"), Color.parseColor("#4A5756")),
            BlockColors(Color.parseColor("#CFE6E5"), Color.parseColor("#0A3636"), Color.parseColor("#1A6B6B")),
            BlockColors(Color.parseColor("#F0F4F3"), Color.parseColor("#1F2B2A"), Color.parseColor("#5C6665"))
        )
    )

    private val darkPalette = ExportPalette(
        background = Color.parseColor("#101515"),
        cardSurface = Color.parseColor("#171E1E"),
        gridLine = Color.parseColor("#273332"),
        titleText = Color.parseColor("#E3EBE9"),
        secondaryText = Color.parseColor("#A2B0AE"),
        headerBg = Color.parseColor("#1D2727"),
        blocks = listOf(
            BlockColors(Color.parseColor("#164A4A"), Color.parseColor("#D0ECEB"), Color.parseColor("#79C4C2")),
            BlockColors(Color.parseColor("#232E2D"), Color.parseColor("#DDE6E4"), Color.parseColor("#9EB0AE")),
            BlockColors(Color.parseColor("#1A3D3D"), Color.parseColor("#D0ECEB"), Color.parseColor("#79C4C2")),
            BlockColors(Color.parseColor("#1D2625"), Color.parseColor("#D9E2E0"), Color.parseColor("#8C9E9C"))
        )
    )

    fun computeHourBounds(entries: List<TimetableWithSubject>): Pair<Int, Int> {
        if (entries.isEmpty()) return 8 to 17
        val earliestHour = entries.minOf { it.entry.startMinutes / 60 }.coerceIn(0, 22)
        val latestHour = entries.maxOf { (it.entry.endMinutes + 59) / 60 }.coerceIn(earliestHour + 1, 24)
        return min(8, earliestHour) to max(17, latestHour).coerceAtMost(24)
    }

    fun renderTimetableBitmap(
        entries: List<TimetableWithSubject>,
        isDarkTheme: Boolean = false
    ): Bitmap {
        val palette = if (isDarkTheme) darkPalette else lightPalette
        val (startHour, endHour) = computeHourBounds(entries)
        val totalHours = (endHour - startHour).coerceAtLeast(1)
        val gridWidth = CANVAS_WIDTH - (PADDING * 2) - TIME_GUTTER_WIDTH
        val dayColWidth = gridWidth / 6f
        val gridHeight = totalHours * HOUR_ROW_HEIGHT
        val canvasHeight = (PADDING + HEADER_HEIGHT + DAY_HEADER_HEIGHT + gridHeight + FOOTER_HEIGHT + PADDING).toInt()

        val bitmap = Bitmap.createBitmap(CANVAS_WIDTH, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background
        canvas.drawColor(palette.background)

        val gridLeft = PADDING + TIME_GUTTER_WIDTH
        val gridTop = PADDING + HEADER_HEIGHT + DAY_HEADER_HEIGHT
        val gridRight = gridLeft + gridWidth
        val gridBottom = gridTop + gridHeight

        // Card backdrop behind the whole table
        val cardRect = RectF(PADDING, PADDING + HEADER_HEIGHT, CANVAS_WIDTH - PADDING, gridBottom)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.cardSurface }
        canvas.drawRoundRect(cardRect, 20f, 20f, cardPaint)

        // Header text
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.titleText
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondaryText
            textSize = 24f
            typeface = Typeface.DEFAULT
        }
        canvas.drawText("StudySetu · Weekly Timetable", PADDING, PADDING + 52f, titlePaint)
        val subtitleText = buildString {
            append("Mon – Sat · ")
            append(entries.size)
            append(if (entries.size == 1) " class" else " classes")
            val subjectCount = entries.map { it.entry.subjectId }.distinct().size
            if (subjectCount > 0) {
                append(" · $subjectCount ")
                append(if (subjectCount == 1) "subject" else "subjects")
            }
        }
        canvas.drawText(subtitleText, PADDING, PADDING + 92f, subtitlePaint)

        // Day header background strip
        val headerStripRect = RectF(PADDING, PADDING + HEADER_HEIGHT, CANVAS_WIDTH - PADDING, gridTop)
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.headerBg }
        canvas.drawRoundRect(headerStripRect, 20f, 20f, headerBgPaint)
        // Flatten bottom corners of header strip
        canvas.drawRect(PADDING, gridTop - 20f, CANVAS_WIDTH - PADDING, gridTop, headerBgPaint)

        val dayLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.titleText
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        for (day in 1..6) {
            val colCenterX = gridLeft + ((day - 1) + 0.5f) * dayColWidth
            canvas.drawText(Formatters.dayShortLabel(day), colCenterX, PADDING + HEADER_HEIGHT + 38f, dayLabelPaint)
        }

        // Grid lines and hour labels
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.gridLine
            strokeWidth = 2f
        }
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondaryText
            textSize = 20f
            textAlign = Paint.Align.RIGHT
        }
        for (h in 0..totalHours) {
            val y = gridTop + h * HOUR_ROW_HEIGHT
            canvas.drawLine(PADDING, y, gridRight, y, linePaint)
            if (h < totalHours) {
                val label = formatHourShort(startHour + h)
                canvas.drawText(label, gridLeft - 14f, y + 24f, hourPaint)
            }
        }
        for (d in 0..6) {
            val x = gridLeft + d * dayColWidth
            canvas.drawLine(x, PADDING + HEADER_HEIGHT, x, gridBottom, linePaint)
        }

        // Outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.gridLine
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(cardRect, 20f, 20f, borderPaint)

        // Class blocks
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val subjectTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT
        }

        entries.forEach { item ->
            val dayIdx = item.entry.dayOfWeek - 1
            if (dayIdx !in 0..5) return@forEach
            val startOffsetHours = (item.entry.startMinutes / 60f) - startHour
            val endOffsetHours = (item.entry.endMinutes / 60f) - startHour
            val top = gridTop + (startOffsetHours * HOUR_ROW_HEIGHT).coerceAtLeast(0f) + 4f
            val bottom = (gridTop + endOffsetHours * HOUR_ROW_HEIGHT - 4f).coerceAtMost(gridBottom - 4f)
            if (bottom <= top + 12f) return@forEach

            val left = gridLeft + dayIdx * dayColWidth + 5f
            val right = left + dayColWidth - 10f
            val blockRect = RectF(left, top, right, bottom)
            val blockColors = palette.blocks[abs(item.entry.subjectId.toInt()) % palette.blocks.size]

            fillPaint.color = blockColors.container
            canvas.drawRoundRect(blockRect, 12f, 12f, fillPaint)

            // Left accent stripe
            accentPaint.color = blockColors.accent
            val stripeRect = RectF(left, top, left + 7f, bottom)
            canvas.drawRoundRect(stripeRect, 6f, 6f, accentPaint)

            val textX = left + 16f
            val availableWidth = (right - textX - 8f).coerceAtLeast(24f)
            val blockHeight = bottom - top

            subjectTextPaint.color = blockColors.content
            val subjectLine = TextUtils.ellipsize(
                item.subjectName,
                subjectTextPaint,
                availableWidth,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(subjectLine, textX, top + 28f, subjectTextPaint)

            metaTextPaint.color = blockColors.content
            metaTextPaint.alpha = 215
            if (blockHeight >= 60f) {
                val timeStr = Formatters.formatTimeRange(item.entry.startMinutes, item.entry.endMinutes)
                val timeLine = TextUtils.ellipsize(
                    timeStr,
                    metaTextPaint,
                    availableWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(timeLine, textX, top + 52f, metaTextPaint)
            }
            if (blockHeight >= 86f && item.entry.room.isNotBlank()) {
                val roomLine = TextUtils.ellipsize(
                    item.entry.room,
                    metaTextPaint,
                    availableWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(roomLine, textX, top + 74f, metaTextPaint)
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondaryText
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Exported from StudySetu · Offline College Study Planner",
            CANVAS_WIDTH / 2f,
            gridBottom + 38f,
            footerPaint
        )

        return bitmap
    }

    fun saveTimetablePng(
        context: Context,
        entries: List<TimetableWithSubject>,
        isDarkTheme: Boolean = false,
        fileName: String = DEFAULT_FILE_NAME
    ): File {
        val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
        val file = File(dir, fileName)
        val bitmap = renderTimetableBitmap(entries, isDarkTheme)
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    fun shareSavedTimetablePng(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "StudySetu Weekly Timetable")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share timetable as PNG"))
    }

    fun shareTimetablePng(
        context: Context,
        entries: List<TimetableWithSubject>,
        isDarkTheme: Boolean = false
    ): Result<File> = runCatching {
        val file = saveTimetablePng(context, entries, isDarkTheme)
        shareSavedTimetablePng(context, file).getOrThrow()
        file
    }

    private fun formatHourShort(hour24: Int): String {
        val h = hour24 % 24
        return when {
            h == 0 -> "12 AM"
            h < 12 -> "$h AM"
            h == 12 -> "12 PM"
            else -> "${h - 12} PM"
        }
    }
}
