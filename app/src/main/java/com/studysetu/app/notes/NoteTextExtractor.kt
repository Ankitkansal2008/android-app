package com.studysetu.app.notes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.Inflater
import java.util.zip.ZipInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

data class NoteExtractionOutcome(
    val text: String,
    val method: String,
    val pageCount: Int = 0
)

/**
 * On-device text extractor for uploaded study notes:
 * - Images: ML Kit Text Recognition (Latin script)
 * - PDF: lightweight Flate/BT-ET embedded text extraction with PdfRenderer + ML Kit OCR fallback
 * - DOCX / PPTX: unzip XML and extract paragraph text runs
 * - DOC / PPT (legacy binary): best-effort printable text run extraction
 */
object NoteTextExtractor {
    const val MAX_EXTRACTED_CHARS = 20_000
    private const val MAX_PDF_OCR_PAGES = 6
    private const val MAX_OCR_DIMENSION_PX = 1800
    private const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MIN_EMBEDDED_PDF_CHARS = 24

    suspend fun extractFromStoredFile(
        context: Context,
        localPath: String,
        mimeType: String,
        displayName: String
    ): NoteExtractionOutcome = withContext(Dispatchers.IO) {
        val file = File(localPath)
        if (!file.exists()) return@withContext NoteExtractionOutcome("", "missing")

        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        when {
            NoteAttachmentStorage.isImageMime(mimeType) -> {
                val text = runCatching { extractFromImageFile(localPath) }.getOrDefault("")
                NoteExtractionOutcome(capText(text), "ocr")
            }
            NoteAttachmentStorage.isPdfMime(mimeType) || ext == "pdf" -> {
                extractFromPdfFile(file)
            }
            ext == "pptx" || mimeType.contains("presentationml", ignoreCase = true) -> {
                val text = runCatching {
                    file.inputStream().use { extractTextFromPptxStream(it) }
                }.getOrDefault("")
                NoteExtractionOutcome(capText(text), "pptx-xml")
            }
            ext == "docx" || mimeType.contains("wordprocessingml", ignoreCase = true) -> {
                val text = runCatching {
                    file.inputStream().use { extractTextFromDocxStream(it) }
                }.getOrDefault("")
                NoteExtractionOutcome(capText(text), "docx-xml")
            }
            ext == "ppt" || ext == "doc" ||
                mimeType.equals("application/msword", ignoreCase = true) ||
                mimeType.equals("application/vnd.ms-powerpoint", ignoreCase = true) -> {
                val text = runCatching {
                    extractTextFromLegacyOfficeBytes(file.readBytes())
                }.getOrDefault("")
                NoteExtractionOutcome(capText(text), "legacy-text")
            }
            else -> NoteExtractionOutcome("", "unsupported")
        }
    }

    /**
     * Pure JVM-testable DOCX extractor: reads `word/document.xml` (plus header/footer if present)
     * from a ZIP stream and extracts `<w:t>` runs respecting `<w:p>` and `<w:br>` breaks.
     */
    fun extractTextFromDocxStream(input: InputStream): String {
        val parts = linkedMapOf<String, String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.lowercase(Locale.ENGLISH)
                if (!entry.isDirectory && name == "word/document.xml") {
                    parts[name] = readZipEntryText(zip)
                }
                zip.closeEntry()
            }
        }
        val documentXml = parts["word/document.xml"] ?: return ""
        return normalizeExtractedText(
            extractXmlTextRuns(
                xml = documentXml,
                textTagLocalName = "t",
                breakTagsLocalNames = setOf("p", "br", "cr", "tr")
            )
        )
    }

    /**
     * Pure JVM-testable PPTX extractor: reads `ppt/slides/slideN.xml` in numeric slide order
     * and extracts `<a:t>` runs respecting `<a:p>` and `<a:br>` breaks.
     */
    fun extractTextFromPptxStream(input: InputStream): String {
        val slideRegex = Regex("""^ppt/slides/slide(\d+)\.xml$""", RegexOption.IGNORE_CASE)
        val slides = sortedMapOf<Int, String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val match = slideRegex.matchEntire(entry.name)
                if (!entry.isDirectory && match != null) {
                    val number = match.groupValues[1].toIntOrNull() ?: 0
                    slides[number] = readZipEntryText(zip)
                }
                zip.closeEntry()
            }
        }
        if (slides.isEmpty()) return ""
        val blocks = mutableListOf<String>()
        slides.forEach { (num, xml) ->
            val slideText = normalizeExtractedText(
                extractXmlTextRuns(
                    xml = xml,
                    textTagLocalName = "t",
                    breakTagsLocalNames = setOf("p", "br")
                )
            )
            if (slideText.isNotBlank()) {
                if (slides.size > 1) {
                    blocks.add("--- Slide $num ---\n$slideText")
                } else {
                    blocks.add(slideText)
                }
            }
        }
        return normalizeExtractedText(blocks.joinToString("\n\n"))
    }

    /**
     * Extracts text runs from Office Open XML (handles any namespace prefix such as `w:t` or `a:t`)
     * without requiring Android XmlPullParser, making it 100% deterministic in JVM unit tests too.
     */
    internal fun extractXmlTextRuns(
        xml: String,
        textTagLocalName: String,
        breakTagsLocalNames: Set<String>
    ): String {
        val out = StringBuilder()
        var pos = 0
        var inTextTag = false
        val len = xml.length

        while (pos < len) {
            val lt = xml.indexOf('<', pos)
            if (lt == -1) {
                if (inTextTag) out.append(decodeXmlEntities(xml.substring(pos)))
                break
            }
            if (inTextTag && lt > pos) {
                out.append(decodeXmlEntities(xml.substring(pos, lt)))
            }
            val gt = xml.indexOf('>', lt + 1)
            if (gt == -1) break

            val rawTag = xml.substring(lt + 1, gt).trim()
            if (rawTag.startsWith("?") || rawTag.startsWith("!")) {
                pos = gt + 1
                continue
            }

            val isClosing = rawTag.startsWith("/")
            val isSelfClosing = rawTag.endsWith("/")
            val cleaned = rawTag.removePrefix("/").removeSuffix("/").trim()
            val fullName = cleaned.substringBefore(' ').substringBefore('\t').substringBefore('\n')
            val localName = fullName.substringAfter(':', fullName)

            when {
                localName.equals(textTagLocalName, ignoreCase = true) && !isSelfClosing -> {
                    inTextTag = !isClosing
                }
                localName.lowercase(Locale.ENGLISH) in breakTagsLocalNames -> {
                    if (isClosing || isSelfClosing) {
                        if (out.isNotEmpty() && out.last() != '\n') {
                            out.append('\n')
                        }
                    }
                }
                localName.equals("tab", ignoreCase = true) -> {
                    out.append(' ')
                }
            }
            pos = gt + 1
        }
        return out.toString()
    }

    /**
     * Pure JVM-testable lightweight PDF text extractor: scans uncompressed and FlateDecode
     * content streams for BT/ET literal strings `(text) Tj` and `[(text)] TJ`.
     */
    fun extractEmbeddedTextFromPdfBytes(bytes: ByteArray): String {
        val latin1 = String(bytes, Charsets.ISO_8859_1)
        val collected = StringBuilder()
        val streamMarker = "stream"
        val endStreamMarker = "endstream"
        var searchFrom = 0

        while (searchFrom < latin1.length && collected.length < MAX_EXTRACTED_CHARS * 2) {
            val sIdx = latin1.indexOf(streamMarker, searchFrom)
            if (sIdx == -1) break
            // Avoid matching "endstream"
            if (sIdx >= 3 && latin1.substring(sIdx - 3, sIdx) == "end") {
                searchFrom = sIdx + streamMarker.length
                continue
            }
            var dataStart = sIdx + streamMarker.length
            if (dataStart < latin1.length && latin1[dataStart] == '\r') dataStart++
            if (dataStart < latin1.length && latin1[dataStart] == '\n') dataStart++
            else {
                searchFrom = sIdx + streamMarker.length
                continue
            }

            val eIdx = latin1.indexOf(endStreamMarker, dataStart)
            if (eIdx == -1) break

            var dataEnd = eIdx
            if (dataEnd > dataStart && latin1[dataEnd - 1] == '\n') dataEnd--
            if (dataEnd > dataStart && latin1[dataEnd - 1] == '\r') dataEnd--

            val dictWindowStart = (sIdx - 400).coerceAtLeast(0)
            val dictSlice = latin1.substring(dictWindowStart, sIdx)
            val rawChunk = bytes.copyOfRange(dataStart, dataEnd)
            val contentBytes = if (dictSlice.contains("/FlateDecode", ignoreCase = true)) {
                tryInflate(rawChunk) ?: ByteArray(0)
            } else {
                rawChunk
            }
            if (contentBytes.isNotEmpty()) {
                val contentText = String(contentBytes, Charsets.ISO_8859_1)
                if (contentText.contains("BT") && contentText.contains("ET")) {
                    val extracted = parsePdfTextOperators(contentText)
                    if (extracted.isNotBlank()) {
                        collected.append(extracted).append('\n')
                    }
                }
            }
            searchFrom = eIdx + endStreamMarker.length
        }
        return normalizeExtractedText(collected.toString())
    }

    /**
     * Best-effort extractor for legacy binary `.doc` / `.ppt` files (printable ASCII & UTF-16LE runs).
     */
    fun extractTextFromLegacyOfficeBytes(bytes: ByteArray): String {
        val runs = mutableListOf<String>()
        // Printable UTF-16LE runs often contain the actual text in OLE2 Office docs
        val u16 = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                u16.append(lo.toChar())
            } else if (hi == 0 && (lo == 10 || lo == 13 || lo == 9)) {
                u16.append(if (lo == 9) ' ' else '\n')
            } else {
                if (u16.length >= 16) runs.add(u16.toString().trim())
                u16.setLength(0)
            }
            i += 2
        }
        if (u16.length >= 16) runs.add(u16.toString().trim())

        val combined = if (runs.isNotEmpty()) {
            runs.joinToString("\n")
        } else {
            val ascii = StringBuilder()
            val out = mutableListOf<String>()
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                if (c in 32..126) {
                    ascii.append(c.toChar())
                } else {
                    if (ascii.length >= 16) out.add(ascii.toString().trim())
                    ascii.setLength(0)
                }
            }
            if (ascii.length >= 16) out.add(ascii.toString().trim())
            out.joinToString("\n")
        }
        return normalizeExtractedText(combined)
    }

    private suspend fun extractFromPdfFile(file: File): NoteExtractionOutcome {
        val embedded = runCatching {
            if (file.length() <= 15L * 1024L * 1024L) {
                extractEmbeddedTextFromPdfBytes(file.readBytes())
            } else {
                ""
            }
        }.getOrDefault("")

        val pageCount = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)

        if (embedded.length >= MIN_EMBEDDED_PDF_CHARS) {
            return NoteExtractionOutcome(
                text = capText(embedded),
                method = "pdf-text",
                pageCount = pageCount
            )
        }

        // Fall back to on-device ML Kit OCR for scanned/image PDFs
        val ocr = runCatching { extractPdfWithOcr(file) }.getOrDefault("")
        val chosen = if (ocr.length >= embedded.length) ocr else embedded
        return NoteExtractionOutcome(
            text = capText(chosen),
            method = if (ocr.isNotBlank()) "pdf-ocr" else "pdf-empty",
            pageCount = pageCount
        )
    }

    private suspend fun extractFromImageFile(localPath: String): String {
        val bitmap = NoteAttachmentStorage.decodeImageBitmap(localPath, MAX_OCR_DIMENSION_PX)
            ?: return ""
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val result = recognizeSuspend(recognizer, InputImage.fromBitmap(bitmap, 0))
            normalizeExtractedText(result.text)
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }

    private suspend fun extractPdfWithOcr(file: File): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val pagesText = mutableListOf<String>()
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = min(renderer.pageCount, MAX_PDF_OCR_PAGES)
                    for (idx in 0 until count) {
                        renderer.openPage(idx).use { page ->
                            val scale = min(
                                MAX_OCR_DIMENSION_PX.toFloat() / page.width.coerceAtLeast(1),
                                MAX_OCR_DIMENSION_PX.toFloat() / page.height.coerceAtLeast(1)
                            ).coerceIn(1.0f, 2.5f)
                            val w = (page.width * scale).toInt().coerceAtLeast(1)
                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val recognized = recognizeSuspend(recognizer, InputImage.fromBitmap(bmp, 0))
                                val text = normalizeExtractedText(recognized.text)
                                if (text.isNotBlank()) {
                                    pagesText.add(if (count > 1) "--- Page ${idx + 1} ---\n$text" else text)
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }
            normalizeExtractedText(pagesText.joinToString("\n\n"))
        } finally {
            recognizer.close()
        }
    }

    private fun parsePdfTextOperators(content: String): String {
        val out = StringBuilder()
        var pos = 0
        while (pos < content.length) {
            val bt = content.indexOf("BT", pos)
            if (bt == -1) break
            val et = content.indexOf("ET", bt + 2)
            if (et == -1) break
            val block = content.substring(bt + 2, et)
            var i = 0
            while (i < block.length) {
                val ch = block[i]
                if (ch == '(') {
                    val (decoded, next) = readPdfLiteralString(block, i)
                    if (decoded.isNotEmpty()) out.append(decoded)
                    i = next
                    continue
                }
                if (ch == 'T' && i + 1 < block.length) {
                    when (block[i + 1]) {
                        'd', 'D', '*' -> {
                            if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
                        }
                        'j', 'J' -> {
                            if (out.isNotEmpty() && out.last() != ' ' && out.last() != '\n') out.append(' ')
                        }
                    }
                }
                i++
            }
            if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
            pos = et + 2
        }
        return out.toString()
    }

    private fun readPdfLiteralString(src: String, startParen: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var depth = 0
        var i = startParen
        while (i < src.length) {
            val c = src[i]
            if (c == '\\' && i + 1 < src.length) {
                val next = src[i + 1]
                when (next) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\n'); i += 2 }
                    't' -> { sb.append(' '); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    in '0'..'7' -> {
                        val octEnd = (i + 4).coerceAtMost(src.length)
                        val octStr = src.substring(i + 1, octEnd).takeWhile { it in '0'..'7' }
                        sb.append(octStr.toInt(8).toChar())
                        i += 1 + octStr.length
                    }
                    '\r', '\n' -> i += 2
                    else -> { sb.append(next); i += 2 }
                }
                continue
            }
            if (c == '(') {
                depth++
                if (depth > 1) sb.append(c)
            } else if (c == ')') {
                depth--
                if (depth == 0) return sb.toString() to (i + 1)
                sb.append(c)
            } else {
                sb.append(c)
            }
            i++
        }
        return sb.toString() to src.length
    }

    private fun tryInflate(input: ByteArray): ByteArray? = try {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (!inflater.finished() && out.size() < MAX_ZIP_ENTRY_BYTES) {
            val count = inflater.inflate(buf)
            if (count == 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) break
            } else {
                out.write(buf, 0, count)
            }
        }
        inflater.end()
        out.toByteArray()
    } catch (_: Exception) {
        null
    }

    private fun readZipEntryText(zip: ZipInputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (out.size() < MAX_ZIP_ENTRY_BYTES) {
            val read = zip.read(buf)
            if (read <= 0) break
            out.write(buf, 0, read)
        }
        return out.toString(Charset.forName("UTF-8").name())
    }

    private fun decodeXmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var result = text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
        result = Regex("&#(\\d+);").replace(result) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        result = Regex("&#x([0-9a-fA-F]+);").replace(result) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        return result
    }

    fun normalizeExtractedText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trim().replace(Regex("\\s{2,}"), " ") }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun capText(text: String): String =
        if (text.length <= MAX_EXTRACTED_CHARS) text
        else text.take(MAX_EXTRACTED_CHARS).trimEnd() + "\n…"

    private suspend fun recognizeSuspend(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): com.google.mlkit.vision.text.Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { text ->
                if (cont.isActive) cont.resume(text)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }
}
