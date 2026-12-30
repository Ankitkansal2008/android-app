package com.studysetu.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.studysetu.app.data.local.model.OverallAttendanceSummary
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.util.Formatters
import com.studysetu.app.util.StudyCalculators
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

object AttendanceReportExporter {

    private fun csvEscape(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun buildCsv(
        summaries: List<SubjectAttendanceSummary>,
        overall: OverallAttendanceSummary,
        overallTargetPercent: Int,
        today: LocalDate = LocalDate.now()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("StudySetu Attendance Report,$today")
        sb.appendLine("Subject,Present,Total,Percentage,Target %,Status,Advice")
        summaries.forEach { summary ->
            val pct = summary.percentage?.let { String.format(Locale.ENGLISH, "%.1f%%", it) } ?: "N/A"
            val target = summary.targetPercentage
            val status = StudyCalculators.attendanceStatus(summary.percentage, target).name
            val advice = StudyCalculators.attendanceAdvice(
                summary.presentCount,
                summary.totalCount,
                target
            )
            sb.append(csvEscape(summary.subjectName)).append(',')
            sb.append(summary.presentCount).append(',')
            sb.append(summary.totalCount).append(',')
            sb.append(csvEscape(pct)).append(',')
            sb.append(target).append(',')
            sb.append(status).append(',')
            sb.appendLine(csvEscape(advice))
        }
        val overallPct = overall.percentage?.let { String.format(Locale.ENGLISH, "%.1f%%", it) } ?: "N/A"
        val overallStatus = StudyCalculators.attendanceStatus(overall.percentage, overallTargetPercent).name
        val overallAdvice = StudyCalculators.attendanceAdvice(
            overall.presentCount,
            overall.totalCount,
            overallTargetPercent
        )
        sb.appendLine()
        sb.append("OVERALL,")
        sb.append(overall.presentCount).append(',')
        sb.append(overall.totalCount).append(',')
        sb.append(csvEscape(overallPct)).append(',')
        sb.append(overallTargetPercent).append(',')
        sb.append(overallStatus).append(',')
        sb.appendLine(csvEscape(overallAdvice))
        return sb.toString()
    }

    fun saveCsv(
        context: Context,
        summaries: List<SubjectAttendanceSummary>,
        overall: OverallAttendanceSummary,
        overallTargetPercent: Int,
        today: LocalDate = LocalDate.now()
    ): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "studysetu-attendance-$today.csv")
        file.writeText(buildCsv(summaries, overall, overallTargetPercent, today), Charsets.UTF_8)
        return file
    }

    fun savePdf(
        context: Context,
        summaries: List<SubjectAttendanceSummary>,
        overall: OverallAttendanceSummary,
        overallTargetPercent: Int,
        today: LocalDate = LocalDate.now()
    ): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "studysetu-attendance-$today.pdf")

        val doc = PdfDocument()
        val pageWidth = 595 // A4 @ 72dpi
        val pageHeight = 842
        val margin = 40f

        val bgPaint = Paint().apply { color = Color.parseColor("#F2F6FB") }
        val gridPaint = Paint().apply {
            color = Color.parseColor("#DCE6F4")
            strokeWidth = 0.7f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A204A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#51648A")
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        val cardPaint = Paint().apply { color = Color.WHITE }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#B7C8E2")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F6FEB")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A204A")
            textSize = 10.5f
        }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas

        fun drawBackdrop() {
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
            var x = 0f
            while (x <= pageWidth) {
                canvas.drawLine(x, 0f, x, pageHeight.toFloat(), gridPaint)
                x += 36f
            }
            var y = 0f
            while (y <= pageHeight) {
                canvas.drawLine(0f, y, pageWidth.toFloat(), y, gridPaint)
                y += 36f
            }
        }

        drawBackdrop()
        canvas.drawText("STUDYSETU · ATTENDANCE REPORT", margin, 62f, titlePaint)
        canvas.drawText("Generated: $today  |  Overall target: $overallTargetPercent%", margin, 80f, subPaint)

        val overallPctText = Formatters.formatPercent(overall.percentage)
        val overallAdvice = StudyCalculators.attendanceAdvice(
            overall.presentCount,
            overall.totalCount,
            overallTargetPercent
        )
        canvas.drawRect(margin, 98f, pageWidth - margin, 148f, cardPaint)
        canvas.drawRect(margin, 98f, pageWidth - margin, 148f, borderPaint)
        canvas.drawText("OVERALL: $overallPctText (${overall.presentCount}/${overall.totalCount})", margin + 12f, 120f, headerPaint)
        canvas.drawText(overallAdvice, margin + 12f, 138f, cellPaint)

        var y = 176f
        canvas.drawText("SUBJECT", margin, y, headerPaint)
        canvas.drawText("ATTENDED", 280f, y, headerPaint)
        canvas.drawText("%", 360f, y, headerPaint)
        canvas.drawText("TARGET", 420f, y, headerPaint)
        canvas.drawText("STATUS", 490f, y, headerPaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
        y += 18f

        summaries.forEach { summary ->
            if (y > pageHeight - 60f) {
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                drawBackdrop()
                y = 60f
            }
            val pct = Formatters.formatPercent(summary.percentage)
            val status = StudyCalculators.attendanceStatus(summary.percentage, summary.targetPercentage).name
            val label = if (summary.subjectName.length > 34) {
                summary.subjectName.take(33) + "…"
            } else summary.subjectName
            canvas.drawText(label, margin, y, cellPaint)
            canvas.drawText("${summary.presentCount}/${summary.totalCount}", 280f, y, cellPaint)
            canvas.drawText(pct, 360f, y, cellPaint)
            canvas.drawText("${summary.targetPercentage}%", 420f, y, cellPaint)
            canvas.drawText(status, 490f, y, cellPaint)
            y += 18f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    fun shareExportFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String
    ): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
