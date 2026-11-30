package com.antigravity.companion.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AppShortcut
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.AppIconOption
import com.antigravity.companion.data.FontOption
import com.antigravity.companion.data.PhoneCursorStyle
import com.antigravity.companion.data.ThemeConfig
import com.antigravity.companion.data.ThemePreset
import com.antigravity.companion.data.ThinkingThumbStyle
import com.antigravity.companion.data.VisualBrandingConfig
import com.antigravity.companion.data.WallpaperStyle
import com.antigravity.companion.system.AppIconManager
import com.antigravity.companion.system.PersonalizationStorage
import com.antigravity.companion.system.WallpaperColorExtractor
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.LocalLocalizedResources
import com.antigravity.companion.ui.i18n.localizedDesc
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualStudioScreen(
    visual: VisualBrandingConfig,
    onUpdateVisual: ((VisualBrandingConfig) -> VisualBrandingConfig) -> Unit,
    onApplyExtractedSeed: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val localizedRes = LocalLocalizedResources.current ?: context.resources
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    val triggerHaptic = rememberHapticTrigger()

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        PersonalizationStorage.importFontFromUri(context, uri)
            .onSuccess { imported ->
                onUpdateVisual {
                    it.copy(
                        fontOption = FontOption.CUSTOM_FILE,
                        customFontPath = imported.filePath,
                        customFontName = imported.displayName,
                    )
                }
                Toast.makeText(context, localizedRes.getString(R.string.plugins_imported_toast, imported.displayName), Toast.LENGTH_SHORT).show()
            }
            .onFailure { err ->
                Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_import_failed), Toast.LENGTH_LONG).show()
            }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        PersonalizationStorage.importWallpaperFromUri(context, uri)
            .onSuccess { imported ->
                onUpdateVisual {
                    it.copy(
                        wallpaperPath = imported.filePath,
                        wallpaperRevision = System.currentTimeMillis(),
                    )
                }
                Toast.makeText(context, localizedRes.getString(R.string.visual_wallpaper_updated), Toast.LENGTH_SHORT).show()
            }
            .onFailure { err ->
                Toast.makeText(context, err.message ?: localizedRes.getString(R.string.visual_set_failed), Toast.LENGTH_LONG).show()
            }
    }

    val customShortcutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        PersonalizationStorage.loadSquareIconBitmap(context, uri)
            .mapCatching { bmp ->
                val pinned = AppIconManager.pinCustomImageShortcut(context, "Moonswell", bmp).getOrThrow()
                if (!pinned) error(localizedRes.getString(R.string.visual_launcher_no_pin))
            }
            .onSuccess {
                Toast.makeText(context, localizedRes.getString(R.string.visual_shortcut_requested), Toast.LENGTH_SHORT).show()
            }
            .onFailure { err ->
                Toast.makeText(context, err.message ?: localizedRes.getString(R.string.visual_create_failed), Toast.LENGTH_LONG).show()
            }
    }

    fun handleImportedCursor(uri: android.net.Uri?) {
        if (uri == null) return
        PersonalizationStorage.importCursorIconFromUri(context, uri)
            .onSuccess { imported ->
                onUpdateVisual {
                    it.copy(
                        phoneCursorStyle = PhoneCursorStyle.CUSTOM_ICON,
                        customCursorPath = imported.filePath,
                        customCursorName = imported.displayName,
                        customCursorHotspotX = imported.hotspotXFrac,
                        customCursorHotspotY = imported.hotspotYFrac,
                        customCursorRevision = System.currentTimeMillis(),
                    )
                }
                Toast.makeText(
                    context,
                    localizedRes.getString(R.string.visual_cursor_applied_toast, imported.formatLabel, imported.displayName),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .onFailure { err ->
                Toast.makeText(context, err.message ?: localizedRes.getString(R.string.visual_cursor_import_failed), Toast.LENGTH_LONG).show()
            }
    }

    val customCursorFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> handleImportedCursor(uri) }

    val customCursorPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> handleImportedCursor(uri) }

    val wallpaperPreview = remember(visual.wallpaperPath, visual.wallpaperRevision) {
        PersonalizationStorage.loadWallpaperBitmap(visual.wallpaperPath)
    }
    val customCursorPreview = remember(visual.customCursorPath, visual.customCursorRevision) {
        PersonalizationStorage.loadCursorBitmap(visual.customCursorPath)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.action_back))
                }
                Text(
                    text = tr(R.string.visual_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                )
            }
        }

        // Section 1: Typography
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(motion.sizeSpring),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.FontDownload, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.visual_typography_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerLow,
                        contentColor = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Moonswell", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(tr(R.string.visual_typography_sample), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FontOption.entries.forEach { option ->
                            val selected = visual.fontOption == option
                            val isCustom = option == FontOption.CUSTOM_FILE
                            val label = if (isCustom && visual.customFontName.isNotBlank()) visual.customFontName else option.localizedLabel()
                            Surface(
                                modifier = Modifier.bouncyClickable(pressedScale = 0.95f) {
                                    if (isCustom && visual.customFontPath.isBlank()) {
                                        fontPickerLauncher.launch(arrayOf("*/*"))
                                    } else {
                                        onUpdateVisual { it.copy(fontOption = option) }
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            triggerHaptic()
                            fontPickerLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(tr(R.string.visual_import_font))
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tr(R.string.visual_font_scale), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                        Text("${(visual.fontScale * 100f).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                    }
                    Slider(
                        value = visual.fontScale,
                        onValueChange = { scale -> onUpdateVisual { it.copy(fontScale = scale) } },
                        valueRange = 0.85f..1.20f,
                        steps = 6,
                    )
                }
            }
        }

        // Section 2: Wallpaper Backdrop & Fusion Mode
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(motion.sizeSpring),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.visual_wallpaper_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }

                    AnimatedVisibility(visible = wallpaperPreview != null) {
                        wallpaperPreview?.let { bmp ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(MaterialTheme.shapes.medium),
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = tr(R.string.visual_wallpaper_preview_cd),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(scheme.background.copy(alpha = visual.wallpaperScrimAlpha * 0.65f)),
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                            .bouncyClickable(pressedScale = 0.94f) {
                                                val seed = WallpaperColorExtractor.extractFromBitmap(bmp)
                                                onApplyExtractedSeed { cur ->
                                                    cur.copy(
                                                        preset = ThemePreset.CUSTOM,
                                                        customHue = seed.hue,
                                                        customChroma = seed.chroma,
                                                    )
                                                }
                                                Toast.makeText(context, localizedRes.getString(R.string.visual_wallpaper_synced_toast), Toast.LENGTH_SHORT).show()
                                            },
                                        shape = CircleShape,
                                        color = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(Icons.Rounded.Colorize, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(15.dp))
                                            Text(tr(R.string.visual_extract_color), style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer)
                                        }
                                    }
                                }

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WallpaperStyle.entries.forEach { wStyle ->
                                        val sel = visual.wallpaperStyle == wStyle
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .bouncyClickable(pressedScale = 0.95f) {
                                                    onUpdateVisual { it.copy(wallpaperStyle = wStyle) }
                                                },
                                            shape = MaterialTheme.shapes.medium,
                                            color = if (sel) scheme.primaryContainer else scheme.surfaceContainerLow,
                                            contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                            border = BorderStroke(
                                                if (sel) 1.5.dp else 1.dp,
                                                if (sel) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                            ),
                                        ) {
                                            Text(
                                                text = wStyle.localizedLabel(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                                            )
                                        }
                                    }
                                }

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(tr(R.string.visual_blur), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text("${visual.wallpaperBlurDp.roundToInt()} dp", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                                }
                                Slider(
                                    value = visual.wallpaperBlurDp,
                                    onValueChange = { v -> onUpdateVisual { it.copy(wallpaperBlurDp = v) } },
                                    valueRange = 0f..28f,
                                )

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(tr(R.string.visual_scrim), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text("${(visual.wallpaperScrimAlpha * 100f).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                                }
                                Slider(
                                    value = visual.wallpaperScrimAlpha,
                                    onValueChange = { v -> onUpdateVisual { it.copy(wallpaperScrimAlpha = v) } },
                                    valueRange = 0.20f..0.88f,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                triggerHaptic()
                                wallpaperPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(tr(if (wallpaperPreview != null) R.string.visual_wallpaper_change else R.string.visual_wallpaper_pick))
                        }

                        if (wallpaperPreview != null) {
                            OutlinedButton(
                                onClick = {
                                    triggerHaptic()
                                    PersonalizationStorage.deleteWallpaper(visual.wallpaperPath)
                                    onUpdateVisual {
                                        it.copy(wallpaperPath = "", wallpaperRevision = System.currentTimeMillis())
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.visual_clear), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Moonswell App Icon Switcher
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AppShortcut, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.visual_app_icon_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }

                    AppIconOption.entries.chunked(3).forEach { rowIcons ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowIcons.forEach { iconOpt ->
                                val selected = visual.appIcon == iconOpt
                                val localizedIconLabel = iconOpt.localizedLabel()
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.94f) {
                                            AppIconManager.applyLauncherIcon(context, iconOpt)
                                                .onSuccess {
                                                    onUpdateVisual { it.copy(appIcon = iconOpt) }
                                                    Toast.makeText(context, localizedRes.getString(R.string.visual_icon_switched_toast, localizedIconLabel), Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(context, err.message ?: localizedRes.getString(R.string.visual_switch_failed), Toast.LENGTH_LONG).show()
                                                }
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f)
                                    else scheme.surfaceContainerLow,
                                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    border = BorderStroke(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(MaterialTheme.shapes.medium)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            Color(iconOpt.previewBgStart),
                                                            Color(iconOpt.previewBgEnd),
                                                        ),
                                                    ),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Image(
                                                painter = painterResource(when (iconOpt) {
                                                    AppIconOption.AURORA -> R.drawable.ic_brand_moonflow
                                                    AppIconOption.OBSIDIAN -> R.drawable.ic_logo_obsidian_fg
                                                    AppIconOption.MINT -> R.drawable.ic_logo_mint_fg
                                                    AppIconOption.AMBER -> R.drawable.ic_logo_amber_fg
                                                    AppIconOption.ROSE -> R.drawable.ic_logo_rose_fg
                                                    AppIconOption.MINIMAL -> R.drawable.ic_logo_minimal_fg
                                                }),
                                                contentDescription = null,
                                                modifier = if (iconOpt == AppIconOption.AURORA) Modifier.size(34.dp) else Modifier.fillMaxSize(),
                                            )
                                            if (selected) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(3.dp)
                                                        .size(15.dp)
                                                        .clip(CircleShape)
                                                        .background(scheme.primary),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = scheme.onPrimary,
                                                        modifier = Modifier.size(10.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = localizedIconLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            triggerHaptic()
                            customShortcutPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(tr(R.string.visual_pin_custom_icon))
                    }
                }
            }
        }

        // Section 4: Phone Use Cursor Style & Custom Icon
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(motion.sizeSpring),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer,
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = scheme.primary)
                        Column {
                            Text(tr(R.string.cursor_section_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(
                                text = tr(R.string.cursor_section_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    val cursorRows = PhoneCursorStyle.entries.chunked(2)
                    cursorRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { style ->
                                val selected = visual.phoneCursorStyle == style
                                val localizedStyleLabel = style.localizedLabel()
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.94f) {
                                            triggerHaptic()
                                            if (style == PhoneCursorStyle.CUSTOM_ICON && customCursorPreview == null) {
                                                customCursorFilePicker.launch(arrayOf("*/*"))
                                            } else {
                                                onUpdateVisual { it.copy(phoneCursorStyle = style) }
                                                Toast.makeText(context, localizedStyleLabel, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f)
                                    else scheme.surfaceContainerLow,
                                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    border = BorderStroke(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp, horizontal = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(scheme.surfaceContainerHighest),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when (style) {
                                                PhoneCursorStyle.MOONFLOW_DROPLET -> {
                                                    Canvas(modifier = Modifier.size(32.dp)) {
                                                        val w = size.width
                                                        val h = size.height
                                                        val drop = Path().apply {
                                                            moveTo(w * 0.14f, h * 0.14f)
                                                            cubicTo(w * 0.38f, h * 0.10f, w * 0.68f, h * 0.14f, w * 0.80f, h * 0.30f)
                                                            cubicTo(w * 0.94f, h * 0.48f, w * 0.90f, h * 0.74f, w * 0.72f, h * 0.86f)
                                                            cubicTo(w * 0.54f, h * 0.96f, w * 0.28f, h * 0.88f, w * 0.18f, h * 0.68f)
                                                            cubicTo(w * 0.10f, h * 0.50f, w * 0.08f, h * 0.26f, w * 0.14f, h * 0.14f)
                                                            close()
                                                        }
                                                        drawPath(drop, color = Color.White)
                                                        drawPath(
                                                            drop,
                                                            color = scheme.primary,
                                                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                                        )
                                                        val ox = w * 0.21f
                                                        val oy = h * 0.21f
                                                        val s = w * 0.64f / 108f
                                                        val crescent = Path().apply {
                                                            moveTo(ox + 58f * s, oy + 23f * s)
                                                            cubicTo(ox + 37f * s, oy + 24f * s, ox + 23f * s, oy + 39f * s, ox + 25f * s, oy + 57f * s)
                                                            cubicTo(ox + 27f * s, oy + 68f * s, ox + 35f * s, oy + 74f * s, ox + 47f * s, oy + 73f * s)
                                                            cubicTo(ox + 37f * s, oy + 65f * s, ox + 34f * s, oy + 54f * s, ox + 37f * s, oy + 42f * s)
                                                            cubicTo(ox + 40f * s, oy + 32f * s, ox + 48f * s, oy + 26f * s, ox + 58f * s, oy + 23f * s)
                                                            close()
                                                        }
                                                        val wave = Path().apply {
                                                            moveTo(ox + 26f * s, oy + 62f * s)
                                                            cubicTo(ox + 33f * s, oy + 73f * s, ox + 45f * s, oy + 77f * s, ox + 54f * s, oy + 67f * s)
                                                            cubicTo(ox + 61f * s, oy + 59f * s, ox + 68f * s, oy + 51f * s, ox + 77f * s, oy + 55f * s)
                                                            cubicTo(ox + 85f * s, oy + 59f * s, ox + 86f * s, oy + 71f * s, ox + 78f * s, oy + 76f * s)
                                                            cubicTo(ox + 72f * s, oy + 79f * s, ox + 65f * s, oy + 75f * s, ox + 66f * s, oy + 69f * s)
                                                            cubicTo(ox + 69f * s, oy + 73f * s, ox + 75f * s, oy + 73f * s, ox + 77f * s, oy + 69f * s)
                                                            cubicTo(ox + 79f * s, oy + 65f * s, ox + 76f * s, oy + 61f * s, ox + 72f * s, oy + 62f * s)
                                                            cubicTo(ox + 66f * s, oy + 64f * s, ox + 62f * s, oy + 73f * s, ox + 53f * s, oy + 80f * s)
                                                            cubicTo(ox + 42f * s, oy + 87f * s, ox + 30f * s, oy + 78f * s, ox + 26f * s, oy + 62f * s)
                                                            close()
                                                        }
                                                        drawPath(crescent, color = scheme.primary)
                                                        drawPath(wave, color = scheme.tertiary)
                                                    }
                                                }
                                                PhoneCursorStyle.LUMINOUS_ORB -> {
                                                    Canvas(modifier = Modifier.size(28.dp)) {
                                                        val c = Offset(size.width * 0.5f, size.height * 0.5f)
                                                        drawCircle(scheme.primary.copy(alpha = 0.25f), radius = size.minDimension * 0.46f, center = c)
                                                        drawCircle(Color.White, radius = size.minDimension * 0.30f, center = c)
                                                        drawCircle(scheme.primary, radius = size.minDimension * 0.30f, center = c, style = Stroke(2.dp.toPx()))
                                                        drawCircle(scheme.primary, radius = size.minDimension * 0.12f, center = c)
                                                    }
                                                }
                                                PhoneCursorStyle.MOONFLOW_CREST -> {
                                                    com.antigravity.companion.ui.components.MoonflowGlyphMark(size = 30.dp)
                                                }
                                                PhoneCursorStyle.CUSTOM_ICON -> {
                                                    if (customCursorPreview != null) {
                                                        Image(
                                                            bitmap = customCursorPreview.asImageBitmap(),
                                                            contentDescription = null,
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier.size(34.dp),
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.Rounded.UploadFile,
                                                            contentDescription = null,
                                                            tint = scheme.primary,
                                                            modifier = Modifier.size(22.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = localizedStyleLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (style == PhoneCursorStyle.CUSTOM_ICON && visual.customCursorName.isNotBlank()) {
                                                visual.customCursorName
                                            } else {
                                                style.localizedDesc()
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.76f) else scheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                customCursorFilePicker.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.weight(1.25f),
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tr(R.string.cursor_import_ico),
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                triggerHaptic()
                                customCursorPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tr(R.string.cursor_import_png),
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        // Section 5: Thinking Level Capsule Thumb Body Style (Lunar Phase Morph vs Solid Orb)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer,
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = scheme.primary)
                        Column {
                            Text(tr(R.string.thinking_thumb_section_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(
                                text = tr(R.string.thinking_thumb_section_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ThinkingThumbStyle.entries.forEach { style ->
                            val selected = visual.thinkingThumbStyle == style
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .bouncyClickable(pressedScale = 0.95f) {
                                        triggerHaptic()
                                        onUpdateVisual { it.copy(thinkingThumbStyle = style) }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f) else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.8.dp else 1.dp,
                                    if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(scheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (style == ThinkingThumbStyle.LUNAR_PHASE) Icons.Rounded.DarkMode else Icons.Rounded.Circle,
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                    Text(
                                        text = style.localizedLabel(),
                                        style = MaterialTheme.typography.labelLarge,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = style.localizedDesc(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.76f) else scheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
