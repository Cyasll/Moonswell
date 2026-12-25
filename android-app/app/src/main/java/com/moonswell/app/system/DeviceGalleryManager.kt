package com.moonswell.app.system

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.media.ExifInterface
import androidx.core.graphics.scale
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import androidx.core.content.ContextCompat
import com.moonswell.app.harness.WireImageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class GalleryMediaItem(
    val id: Long,
    val type: String, // "image" or "video"
    val displayName: String,
    val album: String,
    val takenAtMs: Long,
    val durationSec: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val locationHint: String? = null,
) {
    val mediaLink: String
        get() = "moonswell-media://$type/$id"

    val formattedDate: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(takenAtMs))
}

data class GalleryMatches(val text: String, val candidates: Set<String>)

/** A location filter with no matches must never expand a search to unrelated photos. */
internal fun List<GalleryMediaItem>.atLocation(keyword: String): List<GalleryMediaItem> {
    val query = keyword.trim()
    if (query.isEmpty()) return this
    return mapNotNull { item ->
        when {
            item.locationHint?.contains(query, ignoreCase = true) == true -> item
            item.album.contains(query, ignoreCase = true) || item.displayName.contains(query, ignoreCase = true) ->
                item.copy(locationHint = null)
            else -> null
        }
    }
}

/**
 * On-device MediaStore gallery search, EXIF GPS reverse-geocoding, thumbnail extraction for
 * multimodal Vision models, and system Gallery deep-linking — governed by Moonswell Core MCP.
 */
object DeviceGalleryManager {

    private val json = Json { prettyPrint = false }
    private val geocodeCache = LinkedHashMap<String, String>()

    fun hasGalleryPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val img = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED
            val partial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                false
            }
            return img || vid || partial
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requiredGalleryPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 34) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }

    fun buildContentUri(mediaType: String, mediaId: Long): Uri =
        if (mediaType.equals("video", ignoreCase = true)) {
            ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, mediaId)
        } else {
            ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId)
        }

    /**
     * Parses flexible date strings ("2025-08-15", "2025-08", "2025") into inclusive epoch millis.
     */
    internal fun parseDateRangeMillis(
        startDate: String?,
        endDate: String?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long?, Long?> {
        val startMs = parseFlexibleDate(startDate, isEnd = false, zoneId = zoneId)
        val endMs = parseFlexibleDate(endDate, isEnd = true, zoneId = zoneId)
        require(startDate.isNullOrBlank() || startMs != null)
        require(endDate.isNullOrBlank() || endMs != null)
        require(startMs == null || endMs == null || startMs <= endMs)
        return startMs to endMs
    }

    private fun parseFlexibleDate(raw: String?, isEnd: Boolean, zoneId: ZoneId): Long? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // YYYY-MM-DD
        runCatching {
            val d = LocalDate.parse(clean)
            return if (isEnd) {
                d.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            } else {
                d.atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        // YYYY-MM
        if (clean.matches(Regex("^\\d{4}-\\d{1,2}$"))) {
            val parts = clean.split("-")
            val ym = runCatching { YearMonth.of(parts[0].toInt(), parts[1].toInt()) }.getOrNull()
            if (ym != null) {
                val d = if (isEnd) ym.atEndOfMonth() else ym.atDay(1)
                return if (isEnd) {
                    d.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                } else {
                    d.atStartOfDay(zoneId).toInstant().toEpochMilli()
                }
            }
        }
        // YYYY
        if (clean.matches(Regex("^\\d{4}$"))) {
            val year = clean.toIntOrNull() ?: return null
            val d = if (isEnd) LocalDate.of(year, 12, 31) else LocalDate.of(year, 1, 1)
            return if (isEnd) {
                d.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            } else {
                d.atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    suspend fun searchMedia(
        context: Context,
        startDate: String? = null,
        endDate: String? = null,
        mediaType: String = "all", // "all", "image", "video"
        albumQuery: String? = null,
        locationQuery: String? = null,
        limit: Int = 24,
        stillAllowed: () -> Boolean,
    ): Result<GalleryMatches> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasGalleryPermission(context)) {
                error("尚未开启手机相册读取权限，请先在「会话权限菜单 → 手机系统权限」或「插件 → Moonswell Core」中授权相册照片与视频权限。")
            }
            check(stillAllowed())
            val (startMs, endMs) = parseDateRangeMillis(startDate, endDate)
            val normType = mediaType.trim().lowercase()
            val albumFilter = albumQuery?.trim()?.lowercase().orEmpty()
            val locFilter = locationQuery?.trim()?.lowercase().orEmpty()
            if (locFilter.isNotEmpty() && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                error(context.getString(com.moonswell.app.R.string.release_photo_location))
            }
            require(normType in setOf("image", "all", "video", "photo") && limit > 0)
            val safeLimit = limit.coerceAtMost(50)

            val rawItems = mutableListOf<GalleryMediaItem>()
            if (normType == "all" || normType == "image" || normType == "photo") {
                rawItems.addAll(queryImages(context, startMs, endMs, albumFilter, maxScan = 180))
            }
            if (normType == "all" || normType == "video") {
                rawItems.addAll(queryVideos(context, startMs, endMs, albumFilter, maxScan = 120))
            }

            val sorted = rawItems.sortedByDescending { it.takenAtMs }

            // Enrich top candidates with EXIF GPS reverse-geocoded place names (cached by ~1km grid)
            val maxExifScan = if (locFilter.isNotEmpty()) 45 else 24
            var geocodeLookups = 0
            val enriched = sorted.take(maxExifScan).map { item ->
                currentCoroutineContext().ensureActive()
                if (locFilter.isNotEmpty() && item.type == "image" && geocodeLookups < 12) {
                    check(stillAllowed())
                    val loc = extractLocationHint(context, item.id) { geocodeLookups++ }
                    if (loc != null) item.copy(locationHint = loc) else item
                } else {
                    item
                }
            } + sorted.drop(maxExifScan)

            currentCoroutineContext().ensureActive()
            check(stillAllowed())
            val finalFiltered = enriched.atLocation(locFilter)
            val chosen = finalFiltered.take(safeLimit)
            val payload = buildJsonObject {
                put("total_found", finalFiltered.size)
                put("returned", chosen.size)
                put("hint", "只使用本轮检索返回的 media_ref。可在最终回复中用 [描述](media_link) 链接对应的照片或视频。")
                put(
                    "items",
                    buildJsonArray {
                        chosen.forEach { item ->
                            add(
                                buildJsonObject {
                                    put("media_ref", "${item.type}:${item.id}")
                                    put("media_link", item.mediaLink)
                                    put("type", item.type)
                                    put("date", item.formattedDate)
                                    put("album", item.album)
                                    put("file_name", item.displayName)
                                    if (item.durationSec > 0) put("duration_sec", item.durationSec)
                                    if (item.width > 0 && item.height > 0) put("resolution", "${item.width}x${item.height}")
                                    item.locationHint?.let { put("location", it) }
                                },
                            )
                        }
                    },
                )
            }
            GalleryMatches(json.encodeToString(payload), chosen.mapTo(mutableSetOf()) { "${it.type}:${it.id}" })
        }
    }

    /**
     * Loads lightweight <=512px JPEG thumbnails (including video keyframes) so multimodal Vision
     * models can inspect actual photo/video contents to accurately match semantic queries.
     */
    suspend fun inspectMediaThumbnails(
        context: Context,
        rawRefs: List<String>,
        stillAllowed: () -> Boolean,
    ): Result<Pair<String, List<WireImageAttachment>>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasGalleryPermission(context)) {
                error("尚未开启手机相册读取权限，请先授权相册照片与视频权限。")
            }
            val parsedRefs = rawRefs.mapNotNull { parseMediaRef(it) }.distinct().take(6)
            require(parsedRefs.isNotEmpty()) { "请提供至少一个有效的媒体 ID（例如 image:12345 或 video:67890）" }

            val attachments = mutableListOf<WireImageAttachment>()
            val inspectedJson = buildJsonArray {
                parsedRefs.forEach { (type, id) ->
                    currentCoroutineContext().ensureActive()
                    check(stillAllowed())
                    val summary = loadMediaSummary(context, type, id)
                    val bmp = loadPreviewBitmap(context, type, id, maxEdge = 512)
                    if (bmp != null) {
                        val b64 = compressToBase64Jpeg(bmp, quality = 74)
                        bmp.recycle()
                        val label = buildString {
                            append("media_ref=$type:$id")
                            append(", media_link=moonswell-media://$type/$id")
                            summary?.let {
                                append(", date=${it.formattedDate}, album=${it.album}")
                                if (it.durationSec > 0) append(", duration=${it.durationSec}s")
                            }
                        }
                        attachments.add(
                            WireImageAttachment(
                                mimeType = "image/jpeg",
                                base64Data = b64,
                                caption = label,
                            ),
                        )
                        add(
                            buildJsonObject {
                                put("media_ref", "$type:$id")
                                put("media_link", "moonswell-media://$type/$id")
                                put("loaded", true)
                                summary?.let {
                                    put("date", it.formattedDate)
                                    put("album", it.album)
                                    put("file_name", it.displayName)
                                    if (it.durationSec > 0) put("duration_sec", it.durationSec)
                                }
                            },
                        )
                    } else {
                        add(
                            buildJsonObject {
                                put("media_ref", "$type:$id")
                                put("loaded", false)
                                put("error", "无法读取缩略图或文件不存在")
                            },
                        )
                    }
                }
            }

            val summaryText = json.encodeToString(
                buildJsonObject {
                    put("inspected_count", attachments.size)
                    put("items", inspectedJson)
                    put("note", "已将上述 ${attachments.size} 张缩略图附加到接下来的视觉上下文中，请结合画面内容精准筛选，并用 [名称](moonswell-media://image/<id>) 或 [名称](moonswell-media://video/<id>) 返回命中的照片与视频。")
                },
            )
            summaryText to attachments
        }
    }

    private val mediaRef = Regex("""(?:(?:moonswell|moonflow)-media://(image|video)/|(image|video):)?([0-9]{1,19})""")

    internal fun parseMediaRef(raw: String): Pair<String, Long>? {
        val match = mediaRef.matchEntire(raw.trim().lowercase()) ?: return null
        val id = match.groupValues[3].toLongOrNull()?.takeIf { it > 0L } ?: return null
        val kind = match.groups[1]?.value ?: match.groups[2]?.value ?: "image"
        return kind to id
    }

    suspend fun loadPreviewBitmap(
        context: Context,
        mediaType: String,
        mediaId: Long,
        maxEdge: Int = 420,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val uri = buildContentUri(mediaType, mediaId)
        // Fast native hardware thumbnailer (API 29+) works cleanly for both images and videos
        val nativeThumb = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(maxEdge, maxEdge), null)
        }.getOrNull()
        if (nativeThumb != null) return@withContext scaleDownIfNeeded(nativeThumb, maxEdge)

        if (mediaType.equals("video", ignoreCase = true)) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                val frame = mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let { scaleDownIfNeeded(it, maxEdge) }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        } else {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)?.let { bmp -> scaleDownIfNeeded(bmp, maxEdge) }
                }
            }.getOrNull()
        }
    }

    suspend fun loadMediaSummary(
        context: Context,
        mediaType: String,
        mediaId: Long,
    ): GalleryMediaItem? = withContext(Dispatchers.IO) {
        val isVideo = mediaType.equals("video", ignoreCase = true)
        val uri = buildContentUri(mediaType, mediaId)
        val projection = if (isVideo) {
            arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DATE_TAKEN,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
            )
        } else {
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
            )
        }
        runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                val name = c.getString(1).orEmpty()
                val album = c.getString(2).orEmpty().ifBlank { "相册" }
                val dateTaken = c.getLong(3)
                val dateAddedSec = c.getLong(4)
                val ts = if (dateTaken > 0L) dateTaken else dateAddedSec * 1000L
                if (isVideo) {
                    val durMs = c.getLong(5)
                    val w = c.getInt(6)
                    val h = c.getInt(7)
                    GalleryMediaItem(mediaId, "video", name, album, ts, (durMs / 1000L).toInt(), w, h)
                } else {
                    val w = c.getInt(5)
                    val h = c.getInt(6)
                    GalleryMediaItem(mediaId, "image", name, album, ts, 0, w, h)
                }
            }
        }.getOrNull()
    }

    fun openMediaInGallery(context: Context, mediaType: String, mediaId: Long): Boolean {
        val uri = buildContentUri(mediaType, mediaId)
        val mime = if (mediaType.equals("video", ignoreCase = true)) "video/*" else "image/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun queryImages(
        context: Context,
        startMs: Long?,
        endMs: Long?,
        albumFilter: String,
        maxScan: Int,
    ): List<GalleryMediaItem> {
        val out = mutableListOf<GalleryMediaItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { c ->
                while (c.moveToNext() && out.size < maxScan) {
                    val id = c.getLong(0)
                    val name = c.getString(1).orEmpty()
                    val album = c.getString(2).orEmpty().ifBlank { "相册" }
                    val taken = c.getLong(3)
                    val added = c.getLong(4) * 1000L
                    val ts = if (taken > 0L) taken else added
                    if (startMs != null && ts < startMs) continue
                    if (endMs != null && ts > endMs) continue
                    if (albumFilter.isNotEmpty() &&
                        !album.lowercase().contains(albumFilter) &&
                        !name.lowercase().contains(albumFilter)
                    ) {
                        continue
                    }
                    out.add(
                        GalleryMediaItem(
                            id = id,
                            type = "image",
                            displayName = name,
                            album = album,
                            takenAtMs = ts,
                            width = c.getInt(5),
                            height = c.getInt(6),
                        ),
                    )
                }
            }
        }
        return out
    }

    private fun queryVideos(
        context: Context,
        startMs: Long?,
        endMs: Long?,
        albumFilter: String,
        maxScan: Int,
    ): List<GalleryMediaItem> {
        val out = mutableListOf<GalleryMediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_TAKEN} DESC, ${MediaStore.Video.Media.DATE_ADDED} DESC"
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { c ->
                while (c.moveToNext() && out.size < maxScan) {
                    val id = c.getLong(0)
                    val name = c.getString(1).orEmpty()
                    val album = c.getString(2).orEmpty().ifBlank { "视频" }
                    val taken = c.getLong(3)
                    val added = c.getLong(4) * 1000L
                    val ts = if (taken > 0L) taken else added
                    if (startMs != null && ts < startMs) continue
                    if (endMs != null && ts > endMs) continue
                    if (albumFilter.isNotEmpty() &&
                        !album.lowercase().contains(albumFilter) &&
                        !name.lowercase().contains(albumFilter)
                    ) {
                        continue
                    }
                    out.add(
                        GalleryMediaItem(
                            id = id,
                            type = "video",
                            displayName = name,
                            album = album,
                            takenAtMs = ts,
                            durationSec = (c.getLong(5) / 1000L).toInt(),
                            width = c.getInt(6),
                            height = c.getInt(7),
                        ),
                    )
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private suspend fun extractLocationHint(
        context: Context,
        imageId: Long,
        onGeocodeLookup: () -> Unit,
    ): String? {
        val baseUri = buildContentUri("image", imageId)
        val uri = if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { MediaStore.setRequireOriginal(baseUri) }.getOrDefault(baseUri)
        } else {
            return null
        }
        val latLong = FloatArray(2)
        val hasGps = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getLatLong(latLong)
            } ?: false
        }.getOrDefault(false)
        if (!hasGps) return null

        val lat = latLong[0].toDouble()
        val lon = latLong[1].toDouble()
        val bucketKey = "${(lat * 100).roundToInt()},${(lon * 100).roundToInt()}"
        synchronized(geocodeCache) {
            geocodeCache[bucketKey]?.let { return it }
        }
        if (!Geocoder.isPresent()) return null

        onGeocodeLookup()
        val geocoder = Geocoder(context, Locale.getDefault())
        val resolved = withTimeoutOrNull(1800L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(lat, lon, 1) { addresses ->
                            val addr = addresses.firstOrNull()
                            val label = listOfNotNull(addr?.adminArea, addr?.locality, addr?.subLocality)
                                .distinct()
                                .joinToString(" ")
                                .ifBlank { addr?.countryName }
                            if (cont.isActive) cont.resume(label)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                runCatching {
                    val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                    listOfNotNull(addr?.adminArea, addr?.locality, addr?.subLocality)
                        .distinct()
                        .joinToString(" ")
                        .ifBlank { addr?.countryName }
                }.getOrNull()
            }
        } ?: return null

        synchronized(geocodeCache) {
            if (geocodeCache.size > 120) geocodeCache.clear()
            geocodeCache[bucketKey] = resolved
        }
        return resolved
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(bmp.width, bmp.height)
        if (maxDim <= maxEdge || maxDim <= 0) return bmp
        val ratio = maxEdge.toFloat() / maxDim.toFloat()
        val targetW = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = bmp.scale(targetW, targetH)
        if (scaled != bmp) bmp.recycle()
        return scaled
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val maxDim = maxOf(width, height)
        while (maxDim / sample > maxEdge * 2) {
            sample *= 2
        }
        return sample
    }

    private fun compressToBase64Jpeg(bmp: Bitmap, quality: Int): String {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
