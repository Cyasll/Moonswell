package com.moonswell.app.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import com.moonswell.app.R
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.ChatAttachmentKind
import com.moonswell.app.harness.WireImageAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.roundToInt

internal class AttachmentImportFailure(val messageId: Int) : IllegalStateException()

/**
 * Local attachment storage & multimodal payload builder for Moonswell:
 * - Images -> downscaled JPEG (<= 1280px) stored under `filesDir/attachments/` and sent via native vision APIs;
 * - PDFs -> rendered up to first 4 pages via Android built-in `PdfRenderer` into crisp JPEGs for vision reading;
 * - Text / Code / Markdown / JSON / CSV / XML / HTML / Log files -> extracted UTF-8 text (up to 18,000 chars)
 *   injected cleanly as structured fenced attachments.
 */
object AttachmentStorage {

    private const val DIR_NAME = "attachments"
    private const val MAX_IMAGE_EDGE = 1280
    private const val MAX_PDF_PAGES = 4
    private const val MAX_PDF_PAGE_WIDTH = 1080
    private const val MAX_TEXT_CHARS = 18_000
    private const val MAX_TEXT_FILE_BYTES = 2 * 1024 * 1024L // 2 MB
    private const val MAX_PDF_FILE_BYTES = 18 * 1024 * 1024L // 18 MB

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "jsonl", "csv", "tsv", "xml", "html", "htm",
        "css", "js", "jsx", "ts", "tsx", "kt", "kts", "java", "py", "rb", "go", "rs",
        "c", "cc", "cpp", "h", "hpp", "cs", "swift", "php", "sh", "bash", "zsh",
        "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "gradle", "sql",
        "log", "env", "dockerfile", "makefile", "tex", "svg",
    )

    private fun attachmentsDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    suspend fun importFromUri(context: Context, uri: Uri): Result<ChatAttachment> {
        val created = mutableListOf<File>()
        return try {
            withContext(Dispatchers.IO) {
                Result.success(importAttachment(context, uri, created))
            }
        } catch (failure: Exception) {
            withContext(NonCancellable + Dispatchers.IO) { created.forEach { it.delete() } }
            if (failure is CancellationException) throw failure
            Result.failure(failure)
        }
    }

    private suspend fun importAttachment(context: Context, uri: Uri, created: MutableList<File>): ChatAttachment {
        val cr = context.contentResolver
        val (displayName, queriedSize) = queryFileMeta(context, uri)
        val rawMime = cr.getType(uri).orEmpty().lowercase()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val id = "att_${UUID.randomUUID().toString().take(8)}"
        val dir = attachmentsDir(context)

        return when {
            rawMime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif") -> {
                val bmp = decodeScaledBitmap(context, uri, MAX_IMAGE_EDGE)
                    ?: throw AttachmentImportFailure(R.string.file_unreadable)
                val outFile = File(dir, "${id}.jpg")
                created.add(outFile)
                try {
                    FileOutputStream(outFile).use { check(bmp.compress(Bitmap.CompressFormat.JPEG, 84, it)) }
                } finally {
                    bmp.recycle()
                }
                ChatAttachment(
                    id = id,
                    kind = ChatAttachmentKind.IMAGE,
                    displayName = displayName,
                    mimeType = "image/jpeg",
                    localPath = outFile.absolutePath,
                    sizeBytes = outFile.length(),
                )
            }

            rawMime == "application/pdf" || ext == "pdf" -> {
                if (queriedSize > MAX_PDF_FILE_BYTES) {
                    throw AttachmentImportFailure(R.string.file_pdf_limit)
                }
                val pdfFile = File(dir, "${id}.pdf")
                created.add(pdfFile)
                val importContext = currentCoroutineContext()
                cr.openInputStream(uri)?.use { input ->
                    FileOutputStream(pdfFile).use { output ->
                        copyPdf(input, output, MAX_PDF_FILE_BYTES) { importContext.ensureActive() }
                    }
                } ?: throw AttachmentImportFailure(R.string.file_unreadable)

                val renderedPaths = renderPdfPages(pdfFile, dir, id, created)
                if (renderedPaths.isEmpty()) throw AttachmentImportFailure(R.string.file_unreadable)

                ChatAttachment(
                    id = id,
                    kind = ChatAttachmentKind.PDF,
                    displayName = displayName,
                    mimeType = "application/pdf",
                    localPath = pdfFile.absolutePath,
                    sizeBytes = pdfFile.length(),
                    pageImagePaths = renderedPaths,
                )
            }

            else -> {
                val bytes = cr.openInputStream(uri)?.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_TEXT_FILE_BYTES) {
                            throw AttachmentImportFailure(R.string.file_text_limit)
                        }
                        baos.write(buf, 0, n)
                    }
                    baos.toByteArray()
                } ?: throw AttachmentImportFailure(R.string.file_unreadable)

                val isLikelyText = rawMime.startsWith("text/") ||
                    rawMime.contains("json") ||
                    rawMime.contains("xml") ||
                    rawMime.contains("javascript") ||
                    rawMime.contains("yaml") ||
                    rawMime.contains("csv") ||
                    ext in TEXT_EXTENSIONS ||
                    looksLikeUtf8Text(bytes)

                if (!isLikelyText) throw AttachmentImportFailure(R.string.file_type)

                val outFile = File(dir, "${id}_${sanitizeFileName(displayName)}")
                created.add(outFile)
                outFile.writeBytes(bytes)
                val fullText = String(bytes, Charsets.UTF_8)
                val clipped = if (fullText.length > MAX_TEXT_CHARS) {
                    fullText.take(MAX_TEXT_CHARS) + "\n\n... [文件较长，已截取前 $MAX_TEXT_CHARS 字符，原始共 ${fullText.length} 字符]"
                } else {
                    fullText
                }

                ChatAttachment(
                    id = id,
                    kind = ChatAttachmentKind.TEXT_FILE,
                    displayName = displayName,
                    mimeType = rawMime.ifBlank { "text/plain" },
                    localPath = outFile.absolutePath,
                    sizeBytes = bytes.size.toLong(),
                    extractedText = clipped,
                )
            }
        }
    }

    /**
     * Converts a list of user attachments into:
     * 1. Structured text blocks for TEXT_FILE & PDF summary metadata;
     * 2. Base64 JPEG [WireImageAttachment] list for IMAGE & rendered PDF pages.
     */
    fun toWirePayload(
        attachments: List<ChatAttachment>,
        includeImages: Boolean = true,
    ): Pair<String, List<WireImageAttachment>> {
        if (attachments.isEmpty()) return "" to emptyList()
        val textBlocks = StringBuilder()
        val wireImages = mutableListOf<WireImageAttachment>()

        attachments.forEach { att ->
            when (att.kind) {
                ChatAttachmentKind.IMAGE -> {
                    if (includeImages) {
                        val b64 = encodeFileToBase64(att.localPath)
                        if (b64 != null) {
                            wireImages.add(
                                WireImageAttachment(
                                    mimeType = att.mimeType.ifBlank { "image/jpeg" },
                                    base64Data = b64,
                                    caption = "用户上传图片：${att.displayName}",
                                ),
                            )
                        } else {
                            textBlocks.appendLine("[已上传图片：${att.displayName}（本地缓存已清理）]")
                        }
                    } else {
                        textBlocks.appendLine("[历史消息附带图片：${att.displayName}]")
                    }
                }

                ChatAttachmentKind.PDF -> {
                    val pages = att.pageImagePaths
                    if (includeImages && pages.isNotEmpty()) {
                        textBlocks.appendLine("[用户上传 PDF 文档：${att.displayName}（${formatSize(att.sizeBytes)}），以下附带前 ${pages.size} 页高清页面图像]")
                        pages.forEachIndexed { idx, p ->
                            val b64 = encodeFileToBase64(p)
                            if (b64 != null) {
                                wireImages.add(
                                    WireImageAttachment(
                                        mimeType = "image/jpeg",
                                        base64Data = b64,
                                        caption = "PDF「${att.displayName}」第 ${idx + 1}/${pages.size} 页",
                                    ),
                                )
                            }
                        }
                    } else {
                        textBlocks.appendLine("[历史消息附带 PDF 文档：${att.displayName}（共 ${pages.size} 页预览）]")
                    }
                }

                ChatAttachmentKind.TEXT_FILE -> {
                    val ext = att.displayName.substringAfterLast('.', "").lowercase()
                    val body = att.extractedText.ifBlank {
                        runCatching { File(att.localPath).takeIf { it.exists() }?.readText()?.take(MAX_TEXT_CHARS) }.getOrNull().orEmpty()
                    }
                    textBlocks.appendLine("[用户上传文件：${att.displayName} (${formatSize(att.sizeBytes)})]")
                    textBlocks.appendLine("```$ext")
                    textBlocks.appendLine(body)
                    textBlocks.appendLine("```")
                }
            }
        }
        return textBlocks.toString().trim() to wireImages
    }

    fun loadThumbnail(localPath: String, maxEdge: Int = 220): Bitmap? {
        if (localPath.isBlank()) return null
        val file = File(localPath)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024L -> "${bytes.coerceAtLeast(0L)} B"
        bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    internal fun looksLikeUtf8Text(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sample = bytes.take(2048)
        var suspicious = 0
        for (b in sample) {
            val v = b.toInt() and 0xFF
            if (v == 0) return false
            if (v < 0x09 || (v in 0x0E..0x1F && v != 0x1B)) {
                suspicious++
            }
        }
        return suspicious.toFloat() / sample.size.toFloat() < 0.05f
    }

    internal fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._\\u4e00-\\u9fa5-]"), "_").take(64).ifBlank { "file.txt" }

    private fun encodeFileToBase64(path: String): String? {
        val f = File(path)
        if (!f.exists() || !f.isFile) return null
        return runCatching {
            Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
        }.getOrNull()
    }

    internal fun copyPdf(input: InputStream, output: OutputStream, limit: Long, checkActive: () -> Unit = {}) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var remaining = limit
        while (true) {
            checkActive()
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining + 1).toInt())
            if (n < 0) return
            if (n > remaining) throw AttachmentImportFailure(R.string.file_pdf_limit)
            output.write(buffer, 0, n)
            remaining -= n
        }
    }

    private suspend fun renderPdfPages(pdfFile: File, dir: File, id: String, created: MutableList<File>): List<String> {
        val paths = mutableListOf<String>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                repeat(minOf(renderer.pageCount, MAX_PDF_PAGES)) { index ->
                    currentCoroutineContext().ensureActive()
                    renderer.openPage(index).use { page ->
                        val scale = minOf(2.2f, MAX_PDF_PAGE_WIDTH.toFloat() / page.width, 1600f / page.height)
                        val width = (page.width * scale).roundToInt().coerceAtLeast(1)
                        val height = (page.height * scale).roundToInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val file = File(dir, "${id}_p${index + 1}.jpg")
                            created.add(file)
                            FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it)) }
                            paths.add(file.absolutePath)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        return paths
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) name = c.getString(nIdx).orEmpty()
                    if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
                }
            }
        }
        if (name.isBlank()) {
            name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "attachment" } ?: "attachment"
        }
        return name to size
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= maxEdge) return decoded
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val nw = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
        val nh = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, nw, nh, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private fun computeInSampleSize(w: Int, h: Int, reqMax: Int): Int {
        var sample = 1
        var curW = w
        var curH = h
        while (maxOf(curW, curH) / 2 >= reqMax) {
            sample *= 2
            curW /= 2
            curH /= 2
        }
        return sample.coerceAtLeast(1)
    }
}
