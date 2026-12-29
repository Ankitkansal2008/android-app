package com.studysetu.app.notes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.max

data class StoredAttachment(
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long
)

data class RenderedPdfPage(
    val bitmap: Bitmap,
    val pageIndex: Int,
    val pageCount: Int
)

object NoteAttachmentStorage {
    private const val ATTACHMENTS_DIR = "note_attachments"
    private const val MAX_GEMINI_IMAGES = 3
    private const val MAX_GEMINI_DIMENSION_PX = 1600
    private const val GEMINI_JPEG_QUALITY = 82
    const val MAX_ATTACHMENT_BYTES = 25L * 1024L * 1024L // 25 MB safety cap

    val PICKER_MIME_TYPES: Array<String> = arrayOf(
        "application/pdf",
        "image/*",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )

    fun isImageMime(mimeType: String): Boolean =
        mimeType.lowercase(Locale.ENGLISH).startsWith("image/")

    fun isPdfMime(mimeType: String): Boolean =
        mimeType.equals("application/pdf", ignoreCase = true)

    fun isPptMime(mimeType: String, displayName: String = ""): Boolean {
        val m = mimeType.lowercase(Locale.ENGLISH)
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        return m.contains("powerpoint") || m.contains("presentationml") || ext == "ppt" || ext == "pptx"
    }

    fun isWordMime(mimeType: String, displayName: String = ""): Boolean {
        val m = mimeType.lowercase(Locale.ENGLISH)
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        return m == "application/msword" || m.contains("wordprocessingml") || ext == "doc" || ext == "docx"
    }

    fun isSupportedMime(mimeType: String, displayName: String = ""): Boolean =
        isImageMime(mimeType) || isPdfMime(mimeType) || isPptMime(mimeType, displayName) || isWordMime(mimeType, displayName)

    fun fileKindLabel(mimeType: String, displayName: String = ""): String {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        return when {
            isImageMime(mimeType) -> "Image"
            isPdfMime(mimeType) || ext == "pdf" -> "PDF"
            ext == "pptx" || mimeType.contains("presentationml", ignoreCase = true) -> "PPTX"
            ext == "ppt" || mimeType.contains("powerpoint", ignoreCase = true) -> "PPT"
            ext == "docx" || mimeType.contains("wordprocessingml", ignoreCase = true) -> "DOCX"
            ext == "doc" || mimeType.equals("application/msword", ignoreCase = true) -> "DOC"
            else -> "File"
        }
    }

    fun resolveMimeType(reportedMime: String?, displayName: String): String {
        val cleanReported = reportedMime?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
        if (cleanReported.isNotEmpty() && cleanReported != "application/octet-stream") {
            return cleanReported
        }
        return when (displayName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "doc" -> "application/msword"
            else -> cleanReported
        }
    }

    fun sanitizeExtension(mimeType: String, displayName: String): String {
        val fromName = displayName.substringAfterLast('.', "")
            .lowercase(Locale.ENGLISH)
            .filter { it.isLetterOrDigit() }
            .take(5)
        if (fromName.isNotEmpty()) return fromName
        return when {
            isPdfMime(mimeType) -> "pdf"
            mimeType.contains("presentationml", ignoreCase = true) -> "pptx"
            mimeType.contains("powerpoint", ignoreCase = true) -> "ppt"
            mimeType.contains("wordprocessingml", ignoreCase = true) -> "docx"
            mimeType.equals("application/msword", ignoreCase = true) -> "doc"
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            isImageMime(mimeType) -> "jpg"
            else -> "bin"
        }
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> "${(safe + 512L) / 1024L} KB"
            else -> String.format(Locale.ENGLISH, "%.1f MB", safe / (1024.0 * 1024.0))
        }
    }

    suspend fun copyUriToAppStorage(
        context: Context,
        uri: Uri
    ): Result<StoredAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(context, uri)
                .ifBlank { "attachment_${System.currentTimeMillis()}" }
            val mimeType = resolveMimeType(resolver.getType(uri), displayName)
            require(isSupportedMime(mimeType, displayName)) {
                "Supported files: PDF, image, PPT/PPTX, or DOC/DOCX."
            }

            val dir = File(context.filesDir, ATTACHMENTS_DIR).apply { mkdirs() }
            val ext = sanitizeExtension(mimeType, displayName)
            val destFile = File(dir, "${UUID.randomUUID()}.$ext")

            var totalBytes = 0L
            try {
                val input = resolver.openInputStream(uri)
                    ?: error("Could not open the selected file.")
                input.use { src ->
                    destFile.outputStream().use { dst ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = src.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_ATTACHMENT_BYTES) {
                                error("Attachment exceeds the 25 MB limit.")
                            }
                            dst.write(buffer, 0, read)
                        }
                    }
                }
            } catch (e: Exception) {
                destFile.delete()
                throw e
            }

            StoredAttachment(
                displayName = displayName,
                mimeType = mimeType,
                localPath = destFile.absolutePath,
                sizeBytes = totalBytes
            )
        }
    }

    fun deleteFileQuietly(localPath: String) {
        if (localPath.isBlank()) return
        runCatching {
            val file = File(localPath)
            if (file.exists()) file.delete()
        }
    }

    suspend fun decodeImageBitmap(
        localPath: String,
        maxDimensionPx: Int = 1400
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localPath, bounds)
            val longest = max(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return@runCatching null
            var sample = 1
            while (longest / sample > maxDimensionPx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(localPath, opts)
        }.getOrNull()
    }

    suspend fun renderPdfPage(
        localPath: String,
        pageIndex: Int,
        maxWidthPx: Int = 1400
    ): RenderedPdfPage? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(localPath)
            if (!file.exists()) return@runCatching null
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    if (count <= 0) return@runCatching null
                    val safeIndex = pageIndex.coerceIn(0, count - 1)
                    renderer.openPage(safeIndex).use { page ->
                        val scale = (maxWidthPx.toFloat() / page.width.coerceAtLeast(1)).coerceIn(0.5f, 3f)
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        RenderedPdfPage(
                            bitmap = bitmap,
                            pageIndex = safeIndex,
                            pageCount = count
                        )
                    }
                }
            }
        }.getOrNull()
    }

    /**
     * Converts attached images and PDF pages (up to [maxImages] total) to JPEG base64
     * pairs `(mimeType, base64)` ready for Gemini multimodal `inlineData` parts.
     */
    suspend fun loadImagesForGemini(
        attachments: List<NoteAttachmentEntity>,
        maxImages: Int = MAX_GEMINI_IMAGES
    ): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Pair<String, String>>()
        for (att in attachments) {
            if (result.size >= maxImages) break
            val file = File(att.localPath)
            if (!file.exists()) continue

            if (isImageMime(att.mimeType)) {
                val bmp = decodeImageBitmap(att.localPath, MAX_GEMINI_DIMENSION_PX) ?: continue
                try {
                    result.add("image/jpeg" to encodeBitmapToJpegBase64(bmp))
                } finally {
                    bmp.recycle()
                }
            } else if (isPdfMime(att.mimeType)) {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            var pageIdx = 0
                            while (pageIdx < renderer.pageCount && result.size < maxImages) {
                                renderer.openPage(pageIdx).use { page ->
                                    val scale = (MAX_GEMINI_DIMENSION_PX.toFloat() / max(page.width, page.height).coerceAtLeast(1))
                                        .coerceIn(0.5f, 2.5f)
                                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                    try {
                                        bmp.eraseColor(Color.WHITE)
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        result.add("image/jpeg" to encodeBitmapToJpegBase64(bmp))
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                                pageIdx++
                            }
                        }
                    }
                }
            }
        }
        result
    }

    private fun encodeBitmapToJpegBase64(source: Bitmap): String {
        val longest = max(source.width, source.height)
        val scaled = if (longest > MAX_GEMINI_DIMENSION_PX) {
            val ratio = MAX_GEMINI_DIMENSION_PX.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * ratio).toInt().coerceAtLeast(1),
                (source.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        return try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, GEMINI_JPEG_QUALITY, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx).orEmpty().trim()
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty().trim()
    }
}
