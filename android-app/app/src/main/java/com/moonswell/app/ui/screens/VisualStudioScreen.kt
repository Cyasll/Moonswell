package com.moonswell.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.system.AppIconManager
import com.moonswell.app.system.PersonalizationStorage
import com.moonswell.app.system.MediaImportFailure
import com.moonswell.app.ui.components.AppBackdropLayer
import com.moonswell.app.system.WallpaperColorExtractor
import com.moonswell.app.ui.components.ChoiceGroup
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.LocalLocalizedResources
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal class MediaActions(
    val pickFont: () -> Unit, val pickWallpaper: () -> Unit, val pickShortcut: () -> Unit,
    val pickFile: () -> Unit, val pickPhoto: () -> Unit,
    val busy: Boolean, val problem: String?, val dismiss: () -> Unit, val fail: (String) -> Unit,
)

/** Register once at screen scope, so changing the open group cannot redirect an activity result. */
@Composable
internal fun rememberMediaSettings(update: UpdateArt): MediaActions {
    val context = LocalContext.current
    val res = LocalLocalizedResources.current ?: androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun <T> read(failure: Int, load: () -> Result<T>, apply: (T) -> Unit) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { load() }
                    .onSuccess(apply)
                    .onFailure { problem = res.getString((it as? MediaImportFailure)?.messageId ?: failure) }
            } finally { busy = false }
        }
    }
    val font = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read(R.string.visual_font_invalid_error,
            { PersonalizationStorage.importFontFromUri(context, uri) }) { file ->
            update { it.copy(fontOption = FontOption.CUSTOM_FILE, customFontPath = file.filePath,
                customFontName = file.displayName) }
        }
    }
    val wallpaper = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) read(R.string.visual_image_read_error,
            { PersonalizationStorage.importWallpaperFromUri(context, uri) }) { file ->
            update { it.copy(wallpaperPath = file.filePath, wallpaperRevision = System.currentTimeMillis()) }
        }
    }
    val shortcut = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) read(R.string.visual_image_read_error,
            { PersonalizationStorage.loadSquareIconBitmap(context, uri) }) { bitmap ->
            if (!AppIconManager.pinCustomImageShortcut(context, "Moonswell", bitmap).getOrDefault(false))
                problem = res.getString(R.string.visual_launcher_no_pin)
        }
    }
    fun cursor(uri: android.net.Uri?) {
        if (uri != null) read(R.string.visual_cursor_format_error,
            { PersonalizationStorage.importCursorIconFromUri(context, uri) }) { file ->
            update { it.copy(phoneCursorStyle = PhoneCursorStyle.CUSTOM_ICON, customCursorPath = file.filePath,
                customCursorName = file.displayName, customCursorHotspotX = file.hotspotXFrac,
                customCursorHotspotY = file.hotspotYFrac, customCursorRevision = System.currentTimeMillis()) }
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), ::cursor)
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), ::cursor)
    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    return MediaActions(
        { font.launch(arrayOf("*/*")) }, { wallpaper.launch(request) }, { shortcut.launch(request) },
        { file.launch(arrayOf("*/*")) }, { photo.launch(request) },
        busy, problem, { problem = null }, { problem = it },
    )
}

@Composable
internal fun FontAndIconSettings(v: VisualBrandingConfig, media: MediaActions, update: UpdateArt) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val fontUnavailable by produceState(false, v.customFontPath) {
        value = v.customFontPath.isNotBlank() && withContext(Dispatchers.IO) {
            runCatching { android.graphics.Typeface.createFromFile(v.customFontPath) }
                .getOrNull().let { it == null || it == android.graphics.Typeface.DEFAULT }
        }
    }
    Text(tr(R.string.visual_typography_title), style = MaterialTheme.typography.titleMedium)
    Column(Modifier.fillMaxWidth().background(c.surface, MaterialTheme.shapes.medium).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("月涌  Moonswell", style = MaterialTheme.typography.headlineSmall)
        Text(tr(R.string.visual_typography_sample), style = MaterialTheme.typography.bodyMedium)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FontOption.entries.forEach { font ->
            val local = font == FontOption.CUSTOM_FILE
            val label = if (local && v.customFontName.isNotBlank()) v.customFontName else font.localizedLabel()
            FilterChip(shape = MaterialTheme.shapes.small, selected = v.fontOption == font,
                enabled = !local || !media.busy,
                onClick = {
                    if (local && (v.customFontPath.isBlank() || fontUnavailable)) media.pickFont()
                    else update { it.copy(fontOption = font) }
                }, label = { Text(label) })
        }
    }
    if (fontUnavailable) Text(tr(R.string.appearance_font_missing), style = MaterialTheme.typography.bodyMedium, color = c.error)
    if (v.customFontPath.isNotBlank()) OutlinedButton(shape = MaterialTheme.shapes.medium, enabled = !media.busy, onClick = media.pickFont) {
        Text(tr(R.string.visual_import_font))
    }
    PreferenceSlider(tr(R.string.visual_font_scale), v.fontScale, "${(v.fontScale * 100).roundToInt()}%",
        .85f..1.20f, steps = 6) { scale -> update { it.copy(fontScale = scale) } }
    SettingsDivider()
    Text(tr(R.string.visual_app_icon_title), style = MaterialTheme.typography.titleMedium)
    val failure = tr(R.string.visual_switch_failed)
    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppIconOption.entries.forEach { icon ->
            val active = v.appIcon == icon
            Column(Modifier.widthIn(min = 86.dp).weight(1f).semantics { selected = active }.bouncyClickable {
                if (!active) AppIconManager.applyLauncherIcon(context, icon)
                    .onSuccess { update { it.copy(appIcon = icon) } }
                    .onFailure { media.fail(failure) }
            }.background(if (active) c.primaryContainer else c.surface, MaterialTheme.shapes.medium).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(
                    listOf(Color(icon.previewBgStart), Color(icon.previewBgEnd)))), contentAlignment = Alignment.Center) {
                    Image(painterResource(when (icon) {
                        AppIconOption.AURORA -> R.drawable.ic_brand_moonswell
                        AppIconOption.OBSIDIAN -> R.drawable.ic_logo_obsidian_fg
                        AppIconOption.MINT -> R.drawable.ic_logo_mint_fg
                        AppIconOption.AMBER -> R.drawable.ic_logo_amber_fg
                        AppIconOption.ROSE -> R.drawable.ic_logo_rose_fg
                        AppIconOption.MINIMAL -> R.drawable.ic_logo_minimal_fg
                    }), null, Modifier.size(if (icon == AppIconOption.AURORA) 36.dp else 48.dp))
                    if (active) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.BottomEnd)
                        .background(c.primary, CircleShape).padding(3.dp).size(13.dp), tint = c.onPrimary)
                }
                Text(icon.localizedLabel(), color = if (active) c.onPrimaryContainer else c.onSurface,
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
    FilledTonalButton(shape = MaterialTheme.shapes.medium, enabled = !media.busy, onClick = media.pickShortcut) { Text(tr(R.string.visual_pin_custom_icon)) }
}

@Composable
internal fun WallpaperSettings(v: VisualBrandingConfig, media: MediaActions, update: UpdateArt, change: UpdateTheme, isDark: Boolean) {
    val c = MaterialTheme.colorScheme
    val hasFile = v.wallpaperPath.isNotBlank()
    var loading by remember(v.wallpaperPath, v.wallpaperRevision) { mutableStateOf(hasFile) }
    val image by produceState<Bitmap?>(null, v.wallpaperPath, v.wallpaperRevision) {
        value = if (hasFile) withContext(Dispatchers.IO) { PersonalizationStorage.loadWallpaperBitmap(v.wallpaperPath) } else null
        loading = false
    }
    Text(tr(R.string.visual_wallpaper_title), style = MaterialTheme.typography.titleMedium)
    if (hasFile) {
        Box(Modifier.fillMaxWidth().height(154.dp).clip(MaterialTheme.shapes.medium)
            .background(c.background), contentAlignment = Alignment.Center) {
            val photo = image
            when {
                loading -> LinearProgressIndicator()
                photo == null -> Text(tr(R.string.appearance_wallpaper_missing), Modifier.padding(14.dp), color = c.error)
                else -> {
                    val label = tr(R.string.visual_wallpaper_preview_cd)
                    AppBackdropLayer(v, auroraEnabled = false, isDark = isDark, preview = photo,
                        modifier = Modifier.semantics { contentDescription = label })
                    Surface(shape = MaterialTheme.shapes.medium, color = c.surface.copy(alpha = .86f)) {
                        Text(tr(R.string.appearance_sample), Modifier.padding(12.dp), color = c.onSurface)
                    }
                }
            }
        }
    }
    if (hasFile && !loading && image != null) {
        ChoiceGroup(WallpaperStyle.entries.map { it.localizedLabel() }, v.wallpaperStyle.ordinal) { index ->
            update { it.copy(wallpaperStyle = WallpaperStyle.entries[index]) }
        }
        PreferenceSlider(tr(R.string.visual_blur), v.wallpaperBlurDp, "${v.wallpaperBlurDp.roundToInt()} dp", 0f..36f) { value ->
            update { it.copy(wallpaperBlurDp = value) }
        }
        PreferenceSlider(tr(R.string.visual_scrim), v.wallpaperScrimAlpha, "${(v.wallpaperScrimAlpha * 100).roundToInt()}%",
            0.15f..0.90f) { value -> update { it.copy(wallpaperScrimAlpha = value) } }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(shape = MaterialTheme.shapes.medium, enabled = !media.busy, onClick = media.pickWallpaper) {
            Text(tr(if (hasFile) R.string.visual_wallpaper_change else R.string.visual_wallpaper_pick))
        }
        if (hasFile) {
            image?.let { photo ->
                FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = {
                    val seed = WallpaperColorExtractor.extractFromBitmap(photo)
                    change { it.copy(preset = ThemePreset.CUSTOM, customHue = seed.hue,
                        customChroma = seed.chroma, autoMatchProviderTheme = false) }
                }) { Text(tr(R.string.visual_extract_color)) }
            }
            TextButton(enabled = !media.busy, onClick = {
                update { it.copy(wallpaperPath = "", wallpaperRevision = System.currentTimeMillis()) }
            }) { Text(tr(R.string.visual_clear)) }
        }
    }
}

@Composable
internal fun CursorSettings(v: VisualBrandingConfig, media: MediaActions, update: UpdateArt) {
    var loading by remember(v.customCursorPath, v.customCursorRevision) { mutableStateOf(v.customCursorPath.isNotEmpty()) }
    val image by produceState<Bitmap?>(null, v.customCursorPath, v.customCursorRevision) {
        value = withContext(Dispatchers.IO) { PersonalizationStorage.loadCursorBitmap(v.customCursorPath) }
        loading = false
    }
    Text(tr(R.string.phone_custom), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PhoneCursorStyle.entries.filter { it != PhoneCursorStyle.MOONSWELL_DROPLET }.forEach { style ->
            val custom = style == PhoneCursorStyle.CUSTOM_ICON
            if (!custom || image != null) FilterChip(shape = MaterialTheme.shapes.small, selected = style == v.phoneCursorStyle,
                onClick = { update { it.copy(phoneCursorStyle = style) } },
                label = { Text(if (custom && v.customCursorName.isNotBlank()) v.customCursorName else style.localizedLabel()) })
        }
    }
    if (v.phoneCursorStyle == PhoneCursorStyle.CUSTOM_ICON) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (image == null) Text(tr(R.string.appearance_cursor_missing),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        image?.let { icon ->
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                .padding(10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(86.dp)) {
                    Image(icon.asImageBitmap(), tr(R.string.cursor_custom), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    Canvas(Modifier.fillMaxSize()) {
                        val hotspot = Offset(size.width * v.customCursorHotspotX, size.height * v.customCursorHotspotY)
                        drawCircle(Color.White, 6.dp.toPx(), hotspot)
                        drawCircle(Color(0xFFB7274B), 4.dp.toPx(), hotspot)
                    }
                }
            }
            PreferenceSlider(tr(R.string.appearance_x), v.customCursorHotspotX,
                "${(v.customCursorHotspotX * 100).roundToInt()}%", 0f..1f) { x -> update { it.copy(customCursorHotspotX = x) } }
            PreferenceSlider(tr(R.string.appearance_y), v.customCursorHotspotY,
                "${(v.customCursorHotspotY * 100).roundToInt()}%", 0f..1f) { y -> update { it.copy(customCursorHotspotY = y) } }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = media.pickFile, enabled = !media.busy) { Text(tr(R.string.cursor_import_ico)) }
        OutlinedButton(shape = MaterialTheme.shapes.medium, onClick = media.pickPhoto, enabled = !media.busy) { Text(tr(R.string.cursor_import_png)) }
    }
}
