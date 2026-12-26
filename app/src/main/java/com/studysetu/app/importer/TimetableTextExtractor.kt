package com.studysetu.app.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

data class TimetableExtractionResult(
    val ocrText: String,
    val imageBase64List: List<String> = emptyList()
)

object TimetableTextExtractor {

    private const val MAX_PDF_PAGES = 5
    private const val MAX_DIMENSION_PX = 2200
    private const val MAX_UPLOAD_DIMENSION_PX = 1600
    private const val MAX_UPLOAD_IMAGES = 2
    private const val JPEG_QUALITY = 85

    suspend fun extractText(context: Context, uri: Uri): String =
        extractWithImages(context, uri).ocrText

    suspend fun extractWithImages(context: Context, uri: Uri): TimetableExtractionResult =
        withContext(Dispatchers.IO) {
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isPdf = mimeType == "application/pdf" ||
                uri.toString().lowercase().endsWith(".pdf")

            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                if (isPdf) {
                    extractFromPdf(context, uri, recognizer)
                } else {
                    extractFromImage(context, uri, recognizer)
                }
            } finally {
                recognizer.close()
            }
        }

    private suspend fun extractFromImage(
        context: Context,
        uri: Uri,
        recognizer: com.google.mlkit.vision.text.TextRecognizer
    ): TimetableExtractionResult {
        val image = InputImage.fromFilePath(context, uri)
        val result = recognizeSuspend(recognizer, image)
        val ocrText = formatAsRows(result)
        val base64 = encodeImageUriToJpegBase64(context, uri)
        return TimetableExtractionResult(
            ocrText = ocrText,
            imageBase64List = listOfNotNull(base64)
        )
    }

    private suspend fun extractFromPdf(
        context: Context,
        uri: Uri,
        recognizer: com.google.mlkit.vision.text.TextRecognizer
    ): TimetableExtractionResult {
        val tempFile = File.createTempFile("timetable_import_", ".pdf", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Could not open the selected PDF file.")

            val fd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pagesText = mutableListOf<String>()
            val encodedImages = mutableListOf<String>()
            fd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = min(renderer.pageCount, MAX_PDF_PAGES)
                    for (pageIndex in 0 until pageCount) {
                        renderer.openPage(pageIndex).use { page ->
                            val scale = min(
                                MAX_DIMENSION_PX.toFloat() / page.width.coerceAtLeast(1),
                                MAX_DIMENSION_PX.toFloat() / page.height.coerceAtLeast(1)
                            ).coerceIn(1.5f, 3.0f)

                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            try {
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                val inputImage = InputImage.fromBitmap(bitmap, 0)
                                val result = recognizeSuspend(recognizer, inputImage)
                                val text = formatAsRows(result)
                                if (text.isNotBlank()) {
                                    if (pageCount > 1) {
                                        pagesText.add("--- Page ${pageIndex + 1} ---\n$text")
                                    } else {
                                        pagesText.add(text)
                                    }
                                }
                                if (encodedImages.size < MAX_UPLOAD_IMAGES) {
                                    encodedImages.add(encodeBitmapToJpegBase64(bitmap))
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            return TimetableExtractionResult(
                ocrText = pagesText.joinToString("\n\n").trim(),
                imageBase64List = encodedImages
            )
        } finally {
            tempFile.delete()
        }
    }

    private fun encodeImageUriToJpegBase64(context: Context, uri: Uri): String? = try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (longest / sample > MAX_UPLOAD_DIMENSION_PX * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null
        try {
            encodeBitmapToJpegBase64(bitmap)
        } finally {
            bitmap.recycle()
        }
    } catch (_: Exception) {
        null
    }

    private fun encodeBitmapToJpegBase64(source: Bitmap): String {
        val longest = max(source.width, source.height)
        val scaled = if (longest > MAX_UPLOAD_DIMENSION_PX) {
            val ratio = MAX_UPLOAD_DIMENSION_PX.toFloat() / longest.toFloat()
            val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }
        return try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled !== source) {
                scaled.recycle()
            }
        }
    }

    /**
     * Groups ML Kit lines into horizontal rows and, when a weekday or time column header row
     * is detected, aligns every subsequent cell to its nearest header column while emitting
     * "<empty>" for blank slots so Gemini parses cell-by-cell instead of shifting columns.
     */
    private fun formatAsRows(visionText: Text): String {
        val linesWithBox = visionText.textBlocks
            .flatMap { it.lines }
            .filter { it.text.isNotBlank() }

        if (linesWithBox.isEmpty() || linesWithBox.any { it.boundingBox == null }) {
            return visionText.text.trim()
        }

        val sorted = linesWithBox.sortedBy { it.boundingBox!!.centerY() }
        val rows = mutableListOf<MutableList<Text.Line>>()

        sorted.forEach { line ->
            val box = line.boundingBox!!
            val row = rows.lastOrNull()
            if (row == null) {
                rows.add(mutableListOf(line))
            } else {
                val avgY = row.map { it.boundingBox!!.centerY() }.average()
                val avgH = row.map { it.boundingBox!!.height() }.average().coerceAtLeast(16.0)
                if (kotlin.math.abs(box.centerY() - avgY) <= avgH * 0.6) {
                    row.add(line)
                } else {
                    rows.add(mutableListOf(line))
                }
            }
        }

        val sortedRows = rows.map { row -> row.sortedBy { it.boundingBox!!.left } }
        val headerRowIndex = sortedRows.indexOfFirst { isColumnHeaderRow(it) }
        if (headerRowIndex == -1) {
            return sortedRows.joinToString("\n") { row ->
                row.joinToString(" | ") { it.text.trim() }
            }.trim()
        }

        val headerLines = sortedRows[headerRowIndex]
        val firstHeaderIsLabel = headerLines.first().text.trim().lowercase().let {
            it.startsWith("time") || it.startsWith("day") || it.startsWith("period") ||
                it.startsWith("slot") || it.startsWith("hour")
        }
        val bodyRows = sortedRows.drop(headerRowIndex + 1)

        // If the corner header cell was blank/missed by OCR, infer the left Time/Day column
        // from body rows starting to the left of the first detected header cell.
        val firstHeaderLeft = headerLines.first().boundingBox!!.left.toDouble()
        val implicitLeftCandidates = if (!firstHeaderIsLabel) {
            bodyRows.mapNotNull { row ->
                val first = row.firstOrNull() ?: return@mapNotNull null
                val box = first.boundingBox!!
                val txt = first.text.trim()
                val looksLikeRowLabel = TIME_TOKEN_REGEX.containsMatchIn(txt) || DAY_TOKEN_REGEX.matches(txt)
                if (looksLikeRowLabel && box.centerX() < firstHeaderLeft) box.centerX().toDouble() else null
            }
        } else {
            emptyList()
        }

        val colLabels = if (implicitLeftCandidates.size >= 2) {
            listOf("Time/Day") + headerLines.map { it.text.trim() }
        } else {
            headerLines.map { it.text.trim() }
        }
        val colCenters = if (implicitLeftCandidates.size >= 2) {
            listOf(implicitLeftCandidates.sorted()[implicitLeftCandidates.size / 2]) +
                headerLines.map { it.boundingBox!!.centerX().toDouble() }
        } else {
            headerLines.map { it.boundingBox!!.centerX().toDouble() }
        }

        val output = mutableListOf<String>()
        sortedRows.forEachIndexed { idx, row ->
            if (idx < headerRowIndex) {
                output.add(row.joinToString(" | ") { it.text.trim() })
            } else if (idx == headerRowIndex) {
                output.add(colLabels.joinToString(" | "))
            } else {
                val joinedRaw = row.joinToString(" | ") { it.text.trim() }
                val looksLikeLegend = LEGEND_LINE_REGEX.containsMatchIn(joinedRaw)
                val rowStartsWithTimeOrDay = row.firstOrNull()?.text?.trim()?.let {
                    TIME_TOKEN_REGEX.containsMatchIn(it) || DAY_TOKEN_REGEX.matches(it)
                } == true
                val span = (colCenters.last() - colCenters.first()).coerceAtLeast(1.0)
                if (looksLikeLegend || (!rowStartsWithTimeOrDay && row.size == 1 &&
                        row.first().boundingBox!!.width() > span * 0.45)
                ) {
                    output.add(joinedRaw)
                } else {
                    val slots = Array(colCenters.size) { mutableListOf<String>() }
                    row.forEach { line ->
                        val cx = line.boundingBox!!.centerX().toDouble()
                        val bestIdx = colCenters.indices.minByOrNull { kotlin.math.abs(colCenters[it] - cx) } ?: 0
                        slots[bestIdx].add(line.text.trim())
                    }
                    val rendered = slots.map { cell ->
                        if (cell.isEmpty()) "<empty>" else cell.joinToString(" ")
                    }
                    output.add(rendered.joinToString(" | "))
                }
            }
        }

        return output.joinToString("\n").trim()
    }

    private val LEGEND_LINE_REGEX = Regex(
        """\b[A-Z]{2,4}\s*[:=\-]\s*(?:Dr\.?|Ms\.?|Mr\.?|Mrs\.?|Prof\.?)\s+[A-Za-z]""",
        RegexOption.IGNORE_CASE
    )

    private fun isColumnHeaderRow(row: List<Text.Line>): Boolean {
        val dayHits = row.count { DAY_TOKEN_REGEX.matches(it.text.trim()) }
        if (dayHits >= 3) return true
        val timeHits = row.count { TIME_TOKEN_REGEX.containsMatchIn(it.text.trim()) }
        return timeHits >= 3
    }

    private val DAY_TOKEN_REGEX = Regex(
        """^(mon|monday|tue|tues|tuesday|wed|wednesday|thu|thur|thurs|thursday|fri|friday|sat|saturday|sun|sunday)\.?$""",
        RegexOption.IGNORE_CASE
    )
    private val TIME_TOKEN_REGEX = Regex("""\b\d{1,2}[:.]\d{2}\b""")

    private suspend fun recognizeSuspend(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): Text = suspendCancellableCoroutine { continuation ->
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
    }
}
