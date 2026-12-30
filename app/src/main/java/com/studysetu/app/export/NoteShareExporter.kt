package com.studysetu.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object NoteShareExporter {

    fun formatNoteText(
        title: String,
        subjectName: String,
        content: String,
        extractedText: String
    ): String {
        val parts = mutableListOf<String>()
        val cleanTitle = title.trim().ifEmpty { "Study Note" }
        parts.add(if (subjectName.isNotBlank()) "$cleanTitle ($subjectName)" else cleanTitle)
        if (content.isNotBlank()) parts.add(content.trim())
        if (extractedText.isNotBlank()) {
            val snippet = extractedText.trim().let {
                if (it.length > 2000) it.take(1999) + "…" else it
            }
            parts.add("Extracted text:\n$snippet")
        }
        parts.add("— Shared from StudySetu")
        return parts.joinToString("\n\n")
    }

    fun shareAsText(context: Context, title: String, formattedText: String): Result<Unit> =
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, formattedText)
            }
            context.startActivity(Intent.createChooser(intent, "Share note as text"))
        }

    fun saveNotePng(
        context: Context,
        title: String,
        subjectName: String,
        content: String,
        isDark: Boolean = false
    ): File {
        val width = 1080
        val pad = 72
        val bodyText = content.trim().ifEmpty { "(No text content)" }.let {
            if (it.length > 1800) it.take(1799) + "…" else it
        }

        val bgColor = Color.parseColor(if (isDark) "#0A204A" else "#F2F6FB")
        val gridColor = Color.parseColor(if (isDark) "#143773" else "#DCE6F4")
        val cardColor = Color.parseColor(if (isDark) "#0E2A5C" else "#FFFFFF")
        val borderColor = Color.parseColor(if (isDark) "#2C4E8E" else "#B7C8E2")
        val textColor = Color.parseColor(if (isDark) "#E8F0FF" else "#0A204A")
        val secondaryColor = Color.parseColor(if (isDark) "#9FB7D8" else "#51648A")
        val accentColor = Color.parseColor(if (isDark) "#6FD3FF" else "#1F6FEB")

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 36f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 26f
            typeface = Typeface.MONOSPACE
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 24f
            typeface = Typeface.MONOSPACE
        }

        val innerWidth = width - pad * 2 - 96
        val titleLayout = StaticLayout.Builder
            .obtain(title.trim().ifEmpty { "Study Note" }.uppercase(), 0, title.trim().ifEmpty { "Study Note" }.length, titlePaint, innerWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        val bodyLayout = StaticLayout.Builder
            .obtain(bodyText, 0, bodyText.length, bodyPaint, innerWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1.15f)
            .build()

        val cardTop = 96
        val contentHeight = 60 + titleLayout.height + 36 + bodyLayout.height + 64
        val height = (cardTop + contentHeight + 130).coerceAtLeast(640)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)

        val gridPaint = Paint().apply {
            color = gridColor
            strokeWidth = 2f
        }
        var x = 0f
        while (x <= width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
            x += 90f
        }
        var y = 0f
        while (y <= height) {
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            y += 90f
        }

        val cardLeft = pad.toFloat()
        val cardRight = (width - pad).toFloat()
        val cardBottom = (cardTop + contentHeight).toFloat()
        canvas.drawRect(cardLeft, cardTop.toFloat(), cardRight, cardBottom, Paint().apply { color = cardColor })
        canvas.drawRect(cardLeft, cardTop.toFloat(), cardRight, cardBottom, Paint().apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        })

        var cursorY = cardTop + 56f
        val textX = cardLeft + 48f
        if (subjectName.isNotBlank()) {
            canvas.drawText(subjectName.uppercase(), textX, cursorY, metaPaint)
            cursorY += 32f
        }
        canvas.save()
        canvas.translate(textX, cursorY)
        titleLayout.draw(canvas)
        canvas.restore()
        cursorY += titleLayout.height + 28f

        canvas.drawLine(textX, cursorY, cardRight - 48f, cursorY, Paint().apply {
            color = borderColor
            strokeWidth = 2f
        })
        cursorY += 28f

        canvas.save()
        canvas.translate(textX, cursorY)
        bodyLayout.draw(canvas)
        canvas.restore()

        canvas.drawText("STUDYSETU · NOTE CARD", cardLeft, height - 48f, footerPaint)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "studysetu-note-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()
        return file
    }

    fun sharePng(context: Context, file: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share note as image"))
    }
}
