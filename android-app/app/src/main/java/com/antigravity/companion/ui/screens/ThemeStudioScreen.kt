package com.antigravity.companion.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.CornerStyle
import com.antigravity.companion.data.DarkModeOption
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.data.PaletteStyle
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.ThemeConfig
import com.antigravity.companion.data.ThemePreset
import com.antigravity.companion.ui.components.ProviderBrandLogo
import com.antigravity.companion.ui.components.ProviderThinkingIndicator
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.providerLivingBorder
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.localizedSubtitle
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalProviderIdentity
import com.antigravity.companion.ui.theme.OklchColorEngine
import com.antigravity.companion.ui.theme.ProviderThemes
import com.antigravity.companion.ui.theme.ProviderVisualIdentity
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    themeConfig: ThemeConfig,
    isDarkTheme: Boolean,
    onUpdateTheme: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    val identity = LocalProviderIdentity.current
    val triggerHaptic = rememberHapticTrigger()
    var bounceDemoCount by remember { mutableIntStateOf(0) }

    val providerBrandPresets = remember {
        listOf(
            ThemePreset.OPENAI_MONO,
            ThemePreset.GEMINI_PRISM,
            ThemePreset.ANTHROPIC_CLAUDE,
            ThemePreset.DEEPSEEK_OCEAN,
        )
    }
    val extraPresets = remember {
        ThemePreset.entries.filter {
            !it.isProviderBrand && (it != ThemePreset.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Title Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    FilledTonalIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.action_back))
                    }
                }
                Text(
                    text = tr(R.string.theme_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        triggerHaptic()
                        onUpdateTheme { ThemeConfig() }
                    },
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr(R.string.action_reset))
                }
            }
        }

        // Live Interactive Provider Preview
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .providerLivingBorder(active = true, cornerRadius = 24.dp, strokeWidth = 1.4.dp),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow.copy(alpha = 0.96f),
                contentColor = scheme.onSurface,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProviderThinkingIndicator(size = 22.dp, identity = identity, active = true)
                            Text(
                                text = when (identity) {
                                    ProviderVisualIdentity.GEMINI -> "Google AI Studio · ${tr(R.string.theme_sub_gemini)}"
                                    ProviderVisualIdentity.OPENAI -> "OpenAI · ${tr(R.string.theme_sub_openai)}"
                                    ProviderVisualIdentity.ANTHROPIC -> "Anthropic · ${tr(R.string.theme_sub_anthropic)}"
                                    ProviderVisualIdentity.DEEPSEEK -> "DeepSeek · ${tr(R.string.theme_sub_deepseek)}"
                                    ProviderVisualIdentity.CUSTOM -> "${tr(R.string.theme_preset_custom)} · OKLCH"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            PaletteDot(scheme.primary, "P")
                            PaletteDot(scheme.secondary, "S")
                            PaletteDot(scheme.tertiary, "T")
                        }
                    }

                    val rotation by animateFloatAsState(
                        targetValue = (bounceDemoCount % 2) * 360f,
                        animationSpec = motion.spatialSpring,
                        label = "demoSpin",
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(pressedScale = 0.94f) { bounceDemoCount++ },
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier
                                    .size(17.dp)
                                    .graphicsLayer { rotationZ = rotation },
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = themeConfig.motionStyle.localizedLabel(),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Provider Signature Themes (Balanced 2x2 Grid)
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
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.theme_provider_style), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }

                    StudioToggleRow(
                        title = tr(R.string.theme_auto_match),
                        checked = themeConfig.autoMatchProviderTheme,
                        onCheckedChange = { v ->
                            triggerHaptic()
                            onUpdateTheme { it.copy(autoMatchProviderTheme = v) }
                        },
                    )

                    providerBrandPresets.chunked(2).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowPresets.forEach { preset ->
                                val selected = !themeConfig.autoMatchProviderTheme && themeConfig.preset == preset
                                val previewScheme = remember(preset, isDarkTheme) {
                                    ProviderThemes.colorSchemeFor(preset, isDarkTheme, false)
                                }
                                val brandProvider = when (preset) {
                                    ThemePreset.OPENAI_MONO -> ProviderType.OPENAI
                                    ThemePreset.ANTHROPIC_CLAUDE -> ProviderType.ANTHROPIC
                                    ThemePreset.DEEPSEEK_OCEAN -> ProviderType.DEEPSEEK
                                    else -> ProviderType.GOOGLE
                                }
                                val cardOnSurface = previewScheme?.onSurface ?: scheme.onSurface
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.94f) {
                                            onUpdateTheme {
                                                it.copy(
                                                    preset = preset,
                                                    autoMatchProviderTheme = false,
                                                    motionStyle = when (preset) {
                                                        ThemePreset.OPENAI_MONO -> MotionStyle.SMOOTH
                                                        else -> it.motionStyle
                                                    },
                                                )
                                            }
                                        },
                                    shape = MaterialTheme.shapes.large,
                                    color = previewScheme?.surfaceContainerLow ?: scheme.surfaceContainerLow,
                                    contentColor = cardOnSurface,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f),
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        ProviderBrandLogo(
                                            provider = brandProvider,
                                            size = 24.dp,
                                            openAiTint = cardOnSurface,
                                        )
                                        Text(
                                            text = preset.localizedLabel(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = cardOnSurface,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                        Text(
                                            text = preset.localizedSubtitle(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = previewScheme?.onSurfaceVariant ?: scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Extra Presets Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(R.string.theme_more_presets), style = MaterialTheme.typography.titleMedium, color = scheme.onBackground)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 8.dp),
                ) {
                    items(extraPresets, key = { it.id }) { preset ->
                        PresetCard(
                            preset = preset,
                            selected = !themeConfig.autoMatchProviderTheme && themeConfig.preset == preset,
                            customHue = themeConfig.customHue,
                            customChroma = themeConfig.customChroma,
                            isDark = isDarkTheme,
                            onClick = {
                                onUpdateTheme { cur ->
                                    if (preset == ThemePreset.CUSTOM) {
                                        cur.copy(preset = ThemePreset.CUSTOM, autoMatchProviderTheme = false)
                                    } else {
                                        cur.copy(
                                            preset = preset,
                                            paletteStyle = preset.defaultStyle,
                                            autoMatchProviderTheme = false,
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        // Custom OKLCH Studio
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ColorLens, contentDescription = null, tint = scheme.primary)
                            Text(tr(R.string.theme_oklch_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        }
                        if (themeConfig.preset != ThemePreset.CUSTOM || themeConfig.autoMatchProviderTheme) {
                            TextButton(
                                onClick = {
                                    triggerHaptic()
                                    onUpdateTheme {
                                        it.copy(
                                            preset = ThemePreset.CUSTOM,
                                            autoMatchProviderTheme = false,
                                            customHue = it.activeHue,
                                            customChroma = it.activeChroma.coerceIn(0.04f, 0.24f),
                                        )
                                    }
                                },
                            ) { Text(tr(R.string.theme_oklch_enable)) }
                        }
                    }

                    AnimatedVisibility(
                        visible = !themeConfig.autoMatchProviderTheme && themeConfig.preset == ThemePreset.CUSTOM,
                        enter = fadeIn(tween(220)) + expandVertically(motion.sizeSpring),
                        exit = fadeOut(tween(150)) + shrinkVertically(motion.sizeSpring),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tr(R.string.theme_hue), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                Text("${themeConfig.customHue.roundToInt()}°", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                            }
                            OklchHueSpectrumBar(chroma = themeConfig.customChroma)
                            Slider(
                                value = themeConfig.customHue,
                                onValueChange = { hue ->
                                    onUpdateTheme { it.copy(preset = ThemePreset.CUSTOM, autoMatchProviderTheme = false, customHue = hue) }
                                },
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(thumbColor = scheme.primary, activeTrackColor = scheme.primary),
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tr(R.string.theme_chroma), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                Text("${(themeConfig.customChroma * 100f / 0.24f).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                            }
                            Slider(
                                value = themeConfig.customChroma,
                                onValueChange = { c ->
                                    onUpdateTheme { it.copy(preset = ThemePreset.CUSTOM, autoMatchProviderTheme = false, customChroma = c) }
                                },
                                valueRange = 0.02f..0.24f,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PaletteStyle.entries.forEach { style ->
                                    val selected = themeConfig.paletteStyle == style
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            triggerHaptic()
                                            onUpdateTheme { it.copy(paletteStyle = style) }
                                        },
                                        label = { Text(style.localizedLabel()) },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = scheme.primaryContainer,
                                            selectedLabelColor = scheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dark Mode & AMOLED & Aurora Backdrop
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(R.string.theme_dark_mode), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DarkModeOption.entries.forEach { opt ->
                            val selected = themeConfig.darkMode == opt
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .bouncyClickable(pressedScale = 0.96f) {
                                        onUpdateTheme { it.copy(darkMode = opt) }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 11.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = when (opt) {
                                            DarkModeOption.SYSTEM -> Icons.Rounded.PhoneAndroid
                                            DarkModeOption.LIGHT -> Icons.Rounded.LightMode
                                            DarkModeOption.DARK -> Icons.Rounded.DarkMode
                                        },
                                        contentDescription = null,
                                        tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Text(
                                        text = opt.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    StudioToggleRow(
                        title = tr(R.string.theme_amoled_black),
                        checked = themeConfig.amoledBlack,
                        onCheckedChange = { v ->
                            triggerHaptic()
                            onUpdateTheme { it.copy(amoledBlack = v) }
                        },
                    )
                    StudioToggleRow(
                        title = tr(R.string.theme_aurora),
                        checked = themeConfig.auroraBackdrop,
                        onCheckedChange = { v ->
                            triggerHaptic()
                            onUpdateTheme { it.copy(auroraBackdrop = v) }
                        },
                    )
                }
            }
        }

        // Corners, Motion Physics & Haptics
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.theme_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CornerStyle.entries.forEach { corner ->
                            val selected = themeConfig.cornerStyle == corner
                            val previewRadius = when (corner) {
                                CornerStyle.EXPRESSIVE -> 12.dp
                                CornerStyle.BALANCED -> 7.dp
                                CornerStyle.MINIMAL -> 3.dp
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .bouncyClickable(pressedScale = 0.96f) {
                                        onUpdateTheme { it.copy(cornerStyle = corner) }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) scheme.secondary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 11.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .border(
                                                2.dp,
                                                if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                                RoundedCornerShape(previewRadius),
                                            ),
                                    )
                                    Text(
                                        corner.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MotionStyle.entries.forEach { mStyle ->
                            val selected = themeConfig.motionStyle == mStyle
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .bouncyClickable(pressedScale = 0.96f) {
                                        onUpdateTheme { it.copy(motionStyle = mStyle) }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Text(
                                    text = mStyle.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }

                    StudioToggleRow(
                        title = tr(R.string.theme_haptics),
                        checked = themeConfig.hapticsEnabled,
                        icon = Icons.Rounded.Vibration,
                        onCheckedChange = { v -> onUpdateTheme { it.copy(hapticsEnabled = v) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: ThemePreset,
    selected: Boolean,
    customHue: Float,
    customChroma: Float,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val hue = if (preset == ThemePreset.CUSTOM) customHue else preset.seedHue
    val chroma = if (preset == ThemePreset.CUSTOM) customChroma else preset.seedChroma
    val previewScheme = remember(preset, hue, chroma, isDark) {
        OklchColorEngine.generateColorScheme(hue, chroma, preset.defaultStyle, isDark)
    }

    Surface(
        modifier = Modifier
            .width(114.dp)
            .bouncyClickable(pressedScale = 0.94f, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.85f) else scheme.surfaceContainer,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(previewScheme.primary, previewScheme.tertiary, previewScheme.secondaryContainer),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier.size(18.dp).clip(CircleShape).background(scheme.surface.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    preset.localizedLabel(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    preset.localizedSubtitle(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun OklchHueSpectrumBar(chroma: Float) {
    val stops = remember(chroma) {
        (0..12).map { idx -> OklchColorEngine.swatchPreview(idx * 30f, chroma.coerceAtLeast(0.10f)) }
    }
    Canvas(
        modifier = Modifier.fillMaxWidth().height(13.dp).clip(CircleShape),
    ) {
        drawRoundRect(
            brush = Brush.horizontalGradient(colors = stops),
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
    }
}

@Composable
private fun PaletteDot(color: Color, label: String) {
    Box(
        modifier = Modifier.size(20.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (OklchColorEngine.relativeLuminance(color) > 0.45) Color.Black else Color.White,
        )
    }
}

@Composable
private fun StudioToggleRow(
    title: String,
    checked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
