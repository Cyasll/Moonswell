package com.moonswell.app.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.moonswell.app.R
import com.moonswell.app.data.VisualBrandingConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class ImportedFontResult(
    val filePath: String,
    val displayName: String,
)

data class ImportedWallpaperResult(
    val filePath: String,
    val previewBitmap: Bitmap,
)

data class ImportedCursorResult(
    val filePath: String,
    val displayName: String,
    val previewBitmap: Bitmap,
    val hotspotXFrac: Float = 0.5f,
    val hotspotYFrac: Float = 0.5f,
    val formatLabel: String = "PNG",
)

data class IcoDirEntry(
    val width: Int,
    val height: Int,
    val hotspotX: Int,
    val hotspotY: Int,
    val bitCount: Int,
    val bytesInRes: Int,
    val imageOffset: Int,
    val isCursor: Boolean,
)

/**
 * Pure Kotlin zero-dependency Windows `.ico` / `.cur` binary icon container decoder:
 * - Supports multi-resolution ICO & CUR files, automatically selecting the crispest frame;
 * - Decodes both PNG-in-ICO/CUR and uncompressed 32-bit BGRA / 24-bit BGR BMP DIB frames + 1-bit AND masks;
 * - Preserves normalized cursor click hotspot `(hotspotXFrac, hotspotYFrac)` from `.cur` files!
 */
object IcoCurDecoder {

    private val PNG_SIG = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    fun isIcoOrCur(bytes: ByteArray): Boolean {
        if (bytes.size < 22) return false
        val reserved = readU16LE(bytes, 0)
        val type = readU16LE(bytes, 2)
        val count = readU16LE(bytes, 4)
        return reserved == 0 && (type == 1 || type == 2) && count in 1..128
    }

    fun parseDirectory(bytes: ByteArray): List<IcoDirEntry> {
        if (!isIcoOrCur(bytes)) return emptyList()
        val type = readU16LE(bytes, 2)
        val isCursor = type == 2
        val count = readU16LE(bytes, 4)
        val out = mutableListOf<IcoDirEntry>()
        for (i in 0 until count) {
            val base = 6 + i * 16
            if (base + 16 > bytes.size) break
            val rawW = bytes[base].toInt() and 0xFF
            val rawH = bytes[base + 1].toInt() and 0xFF
            val w = if (rawW == 0) 256 else rawW
            val h = if (rawH == 0) 256 else rawH
            val planeOrHotX = readU16LE(bytes, base + 4)
            val bppOrHotY = readU16LE(bytes, base + 6)
            val size = readU32LE(bytes, base + 8)
            val offset = readU32LE(bytes, base + 12)
            if (size <= 0 || offset < 6 || offset.toLong() + size.toLong() > bytes.size.toLong()) continue
            out.add(
                IcoDirEntry(
                    width = w,
                    height = h,
                    hotspotX = if (isCursor) planeOrHotX else w / 2,
                    hotspotY = if (isCursor) bppOrHotY else h / 2,
                    bitCount = if (isCursor) 32 else bppOrHotY,
                    bytesInRes = size,
                    imageOffset = offset,
                    isCursor = isCursor,
                ),
            )
        }
        return out
    }

    fun selectBestEntry(entries: List<IcoDirEntry>): IcoDirEntry? =
        entries.maxWithOrNull(
            compareBy<IcoDirEntry> { it.width * it.height }
                .thenBy { it.bitCount }
                .thenBy { it.bytesInRes },
        )

    fun decodeToBitmapWithHotspot(bytes: ByteArray): Triple<Bitmap, Float, Float>? {
        val entries = parseDirectory(bytes)
        val best = selectBestEntry(entries) ?: return null
        val off = best.imageOffset
        val len = best.bytesInRes

        val bmp: Bitmap? = if (hasPngSignature(bytes, off, len)) {
            BitmapFactory.decodeByteArray(bytes, off, len)
        } else {
            decodeDibFrame(bytes, off, len)
        }
        if (bmp == null) return null

        val hxFrac = if (best.isCursor && best.width > 0) {
            (best.hotspotX.toFloat() / best.width.toFloat()).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        val hyFrac = if (best.isCursor && best.height > 0) {
            (best.hotspotY.toFloat() / best.height.toFloat()).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        return Triple(bmp, hxFrac, hyFrac)
    }

    internal fun decodeDibPixels(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ): Triple<IntArray, Int, Int>? {
        if (length < 40 || offset + 40 > bytes.size) return null
        val headerSize = readU32LE(bytes, offset)
        if (headerSize < 40 || offset + headerSize > bytes.size) return null
        val w = readI32LE(bytes, offset + 4)
        val rawH = readI32LE(bytes, offset + 8)
        val bitCount = readU16LE(bytes, offset + 14)
        val compression = readU32LE(bytes, offset + 16)
        if (w <= 0 || w > 512 || rawH == 0 || compression != 0) return null

        val topDown = rawH < 0
        val h = (abs(rawH) / 2).coerceIn(1, 512)
        val xorStart = offset + headerSize
        val pixels = IntArray(w * h)

        return when (bitCount) {
            32 -> {
                val xorSize = w * h * 4
                if (xorStart + xorSize > bytes.size) return null
                var hasAnyAlpha = false
                for (row in 0 until h) {
                    val dstY = if (topDown) row else (h - 1 - row)
                    val rowOff = xorStart + row * w * 4
                    for (x in 0 until w) {
                        val p = rowOff + x * 4
                        val b = bytes[p].toInt() and 0xFF
                        val g = bytes[p + 1].toInt() and 0xFF
                        val r = bytes[p + 2].toInt() and 0xFF
                        val a = bytes[p + 3].toInt() and 0xFF
                        if (a != 0) hasAnyAlpha = true
                        pixels[dstY * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                if (!hasAnyAlpha) {
                    applyAndMask(bytes, xorStart + xorSize, w, h, topDown, pixels)
                }
                Triple(pixels, w, h)
            }
            24 -> {
                val rowStride = ((w * 3 + 3) / 4) * 4
                val xorSize = rowStride * h
                if (xorStart + xorSize > bytes.size) return null
                for (row in 0 until h) {
                    val dstY = if (topDown) row else (h - 1 - row)
                    val rowOff = xorStart + row * rowStride
                    for (x in 0 until w) {
                        val p = rowOff + x * 3
                        val b = bytes[p].toInt() and 0xFF
                        val g = bytes[p + 1].toInt() and 0xFF
                        val r = bytes[p + 2].toInt() and 0xFF
                        pixels[dstY * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                applyAndMask(bytes, xorStart + xorSize, w, h, topDown, pixels)
                Triple(pixels, w, h)
            }
            else -> null
        }
    }

    private fun decodeDibFrame(bytes: ByteArray, offset: Int, length: Int): Bitmap? {
        val (pixels, w, h) = decodeDibPixels(bytes, offset, length) ?: return null
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applyAndMask(
        bytes: ByteArray,
        andStart: Int,
        w: Int,
        h: Int,
        topDown: Boolean,
        pixels: IntArray,
    ) {
        val maskStride = ((w + 31) / 32) * 4
        if (andStart + maskStride * h > bytes.size) {
            for (i in pixels.indices) pixels[i] = pixels[i] or (0xFF shl 24)
            return
        }
        for (row in 0 until h) {
            val dstY = if (topDown) row else (h - 1 - row)
            val rowOff = andStart + row * maskStride
            for (x in 0 until w) {
                val byteVal = bytes[rowOff + (x / 8)].toInt() and 0xFF
                val maskBit = (byteVal ushr (7 - (x % 8))) and 1
                val idx = dstY * w + x
                val rgb = pixels[idx] and 0x00FFFFFF
                pixels[idx] = if (maskBit == 1) rgb else ((0xFF shl 24) or rgb)
            }
        }
    }

    private fun hasPngSignature(bytes: ByteArray, offset: Int, len: Int): Boolean {
        if (len < PNG_SIG.size || offset + PNG_SIG.size > bytes.size) return false
        for (i in PNG_SIG.indices) {
            if (bytes[offset + i] != PNG_SIG[i]) return false
        }
        return true
    }

    private fun readU16LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun readU32LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun readI32LE(b: ByteArray, off: Int): Int = readU32LE(b, off)
}

internal class MediaImportFailure(val messageId: Int) : IllegalArgumentException()

object PersonalizationStorage {
    // Use a distinct file until the new preference has been durably written. A new path
    // also invalidates Android's typeface cache on a second import with the same extension.
    internal fun stageAsset(dir: File, prefix: String, suffix: String, write: (File) -> Unit): File {
        dir.mkdirs()
        val candidate = File.createTempFile("${prefix}_", ".$suffix", dir)
        var ready = false
        try {
            write(candidate)
            check(candidate.length() > 0L)
            ready = true
            return candidate
        } finally {
            if (!ready) candidate.delete()
        }
    }

    /** Limit cleanup to our own copies, including the fixed filenames used in 1.0.2. */
    internal fun releaseReplaced(files: File, previous: VisualBrandingConfig, current: VisualBrandingConfig) {
        fun release(old: String, next: String, dir: String, pattern: String) {
            if (old.isBlank() || old == next) return
            val file = File(old)
            if (file.parentFile == File(files, dir) && file.name.matches(Regex(pattern))) {
                runCatching { file.delete() }
            }
        }
        release(previous.customFontPath, current.customFontPath, "fonts", "user_font(_-?[0-9]+)?[.](ttf|ttc|otf)")
        release(previous.wallpaperPath, current.wallpaperPath, "wallpapers", "backdrop(_-?[0-9]+)?[.]jpg")
        release(previous.customCursorPath, current.customCursorPath, "cursors", "phone_cursor(_-?[0-9]+)?[.]png")
    }


    fun importFontFromUri(context: Context, uri: Uri): Result<ImportedFontResult> = runCatching {
        val rawName = queryDisplayName(context, uri) ?: "custom_font.ttf"
        val ext = rawName.substringAfterLast('.', "ttf").lowercase()
        if (ext !in listOf("ttf", "otf", "ttc")) throw MediaImportFailure(R.string.visual_font_format_error)
        val target = stageAsset(File(context.filesDir, "fonts"), "user_font", ext) { file ->
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            } ?: throw MediaImportFailure(R.string.visual_font_read_error)
            val font = runCatching { Typeface.createFromFile(file) }.getOrNull()
            if (font == null || font == Typeface.DEFAULT) throw MediaImportFailure(R.string.visual_font_invalid_error)
        }
        ImportedFontResult(
            filePath = target.absolutePath,
            displayName = rawName.substringBeforeLast('.'),
        )
    }

    fun importWallpaperFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1440,
    ): Result<ImportedWallpaperResult> = runCatching {
        val bitmap = decodeScaledBitmap(context, uri, maxDimension)
            ?: error(context.getString(R.string.visual_image_read_error))

        val outFile = stageAsset(File(context.filesDir, "wallpapers"), "backdrop", "jpg") { file ->
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output))
            }
        }
        ImportedWallpaperResult(filePath = outFile.absolutePath, previewBitmap = bitmap)
    }

    fun loadSquareIconBitmap(context: Context, uri: Uri, sizePx: Int = 320): Result<Bitmap> = runCatching {
        val raw = decodeScaledBitmap(context, uri, sizePx * 2)
            ?: error(context.getString(R.string.visual_image_read_error))
        fitSquarePreservingAlpha(raw, sizePx)
    }

    /**
     * Imports a user-selected custom Phone Use cursor icon:
     * 1. Prioritizes native `.ico` / `.cur` icon files (decoding multi-frame ICO/CUR + preserving `.cur` hotspot);
     * 2. Falls back smoothly to transparent `.png` / `.webp` / photo images.
     */
    fun importCursorIconFromUri(
        context: Context,
        uri: Uri,
        sizePx: Int = 128,
    ): Result<ImportedCursorResult> = runCatching {
        val displayName = queryDisplayName(context, uri) ?: "custom_cursor.png"
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val data = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (data.size() + count > 8 * 1024 * 1024) throw MediaImportFailure(R.string.visual_cursor_size_error)
                data.write(buffer, 0, count)
            }
            if (data.size() == 0) throw MediaImportFailure(R.string.visual_cursor_size_error)
            data.toByteArray()
        } ?: throw MediaImportFailure(R.string.visual_cursor_read_error)

        val decodedTriple: Triple<Bitmap, Float, Float>?
        val formatLabel: String

        if (ext in listOf("ico", "cur") || IcoCurDecoder.isIcoOrCur(rawBytes)) {
            decodedTriple = IcoCurDecoder.decodeToBitmapWithHotspot(rawBytes)
                ?: throw MediaImportFailure(R.string.visual_cursor_decode_error)
            formatLabel = if (ext == "cur" || (rawBytes.size >= 4 && rawBytes[2].toInt() == 2)) "CUR" else "ICO"
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val largest = max(bounds.outWidth, bounds.outHeight)
            if (largest <= 0) throw MediaImportFailure(R.string.visual_cursor_format_error)
            val options = BitmapFactory.Options()
            while (largest / options.inSampleSize > sizePx * 2) options.inSampleSize *= 2
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, options)
                ?: throw MediaImportFailure(R.string.visual_cursor_format_error)
            decodedTriple = Triple(bmp, 0.5f, 0.5f)
            formatLabel = if (ext.isNotBlank()) ext.uppercase() else "PNG"
        }

        val (rawBmp, hxFrac, hyFrac) = decodedTriple
        val fitted = fitSquarePreservingAlpha(rawBmp, sizePx)
        val hasTransparency = formatLabel in listOf("ICO", "CUR") || checkHasTransparentCorners(fitted)
        val finalBmp = if (hasTransparency) {
            fitted.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val path = android.graphics.Path().apply {
                addCircle(sizePx * 0.5f, sizePx * 0.5f, sizePx * 0.49f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(path)
            canvas.drawBitmap(fitted, 0f, 0f, paint)
            out
        }
        if (finalBmp != fitted) fitted.recycle()

        val outFile = stageAsset(File(context.filesDir, "cursors"), "phone_cursor", "png") { file ->
            FileOutputStream(file).use { output ->
                check(finalBmp.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        }
        ImportedCursorResult(
            filePath = outFile.absolutePath,
            displayName = displayName,
            previewBitmap = finalBmp,
            hotspotXFrac = hxFrac,
            hotspotYFrac = hyFrac,
            formatLabel = formatLabel,
        )
    }

    fun loadCursorBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun fitSquarePreservingAlpha(raw: Bitmap, sizePx: Int): Bitmap {
        val w = raw.width.coerceAtLeast(1)
        val h = raw.height.coerceAtLeast(1)
        if (w == sizePx && h == sizePx) return raw
        val scale = sizePx.toFloat() / max(w, h).toFloat()
        val dw = (w * scale).roundToInt().coerceAtLeast(1)
        val dh = (h * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, dw, dh, true)
        if (scaled != raw) raw.recycle()
        if (dw == sizePx && dh == sizePx) return scaled
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val left = (sizePx - dw) / 2f
        val top = (sizePx - dh) / 2f
        canvas.drawBitmap(scaled, left, top, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
        scaled.recycle()
        return out
    }

    private fun checkHasTransparentCorners(bmp: Bitmap): Boolean {
        if (!bmp.hasAlpha()) return false
        val w = bmp.width - 1
        val h = bmp.height - 1
        if (w <= 0 || h <= 0) return false
        val corners = listOf(bmp.getPixel(0, 0), bmp.getPixel(w, 0), bmp.getPixel(0, h), bmp.getPixel(w, h))
        return corners.any { android.graphics.Color.alpha(it) < 220 }
    }

    fun loadWallpaperBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val largest = max(decoded.width, decoded.height)
        if (largest <= maxDim) return decoded
        val scale = maxDim.toFloat() / largest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
