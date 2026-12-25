package com.moonswell.app.ui.screens

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.ChoiceGroup
import com.moonswell.app.ui.components.ValueSlider
import com.moonswell.app.ui.components.ProviderBrandLogo
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.OklchColorEngine
import com.moonswell.app.ui.theme.ProviderThemes
import kotlin.math.roundToInt

@Composable
internal fun ColorSettings(theme: ThemeConfig, dark: Boolean, update: UpdateTheme) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(c.surface, MaterialTheme.shapes.medium).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Moonswell", style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.appearance_sample), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(c.primary, c.secondary, c.tertiary).forEach { color ->
                Spacer(Modifier.size(width = 40.dp, height = 12.dp).background(color, CircleShape))
            }
        }
    }
    Text(tr(R.string.theme_dark_mode), style = MaterialTheme.typography.titleMedium)
    ChoiceGroup(DarkModeOption.entries.map { it.localizedLabel() }, theme.darkMode.ordinal,
        icons = DarkModeOption.entries.map {
            when (it) {
                DarkModeOption.SYSTEM -> Icons.Rounded.PhoneAndroid
                DarkModeOption.LIGHT -> Icons.Rounded.LightMode
                DarkModeOption.DARK -> Icons.Rounded.DarkMode
            }
        }) { index -> update { it.copy(darkMode = DarkModeOption.entries[index]) } }
    PreferenceSwitch(tr(R.string.theme_amoled_black), theme.amoledBlack) { v -> update { it.copy(amoledBlack = v) } }
    PreferenceSwitch(tr(R.string.theme_aurora), theme.auroraBackdrop) { v -> update { it.copy(auroraBackdrop = v) } }
    SettingsDivider()
    PreferenceSwitch(tr(R.string.theme_auto_match), theme.autoMatchProviderTheme) { v ->
        update { it.copy(autoMatchProviderTheme = v) }
    }
    val presets = remember { ThemePreset.entries.filter { it != ThemePreset.DYNAMIC || Build.VERSION.SDK_INT >= 31 } }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEach { preset ->
            val active = !theme.autoMatchProviderTheme && theme.preset == preset
            val provider = when (preset) {
                ThemePreset.OPENAI_MONO -> ProviderType.OPENAI
                ThemePreset.GEMINI_PRISM -> ProviderType.GOOGLE
                ThemePreset.ANTHROPIC_CLAUDE -> ProviderType.ANTHROPIC
                ThemePreset.DEEPSEEK_OCEAN -> ProviderType.DEEPSEEK
                else -> null
            }
            val sample = remember(dark, preset, theme.customHue, theme.customChroma) {
                ProviderThemes.colorSchemeFor(preset, dark, false)?.primary ?:
                    if (preset == ThemePreset.CUSTOM) OklchColorEngine.swatchPreview(theme.customHue, theme.customChroma)
                    else OklchColorEngine.swatchPreview(preset.seedHue, preset.seedChroma)
            }
            Row(Modifier.widthIn(min = 148.dp).weight(1f).semantics { selected = active }
                .bouncyClickable {
                    update { cur -> cur.copy(preset = preset, autoMatchProviderTheme = false,
                        paletteStyle = if (preset == ThemePreset.CUSTOM || provider != null) cur.paletteStyle else preset.defaultStyle) }
                }.background(if (active) c.primaryContainer else c.surface, MaterialTheme.shapes.medium)
                .heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (provider == null) Box(Modifier.size(22.dp).background(sample, CircleShape))
                else ProviderBrandLogo(provider, size = 22.dp, openAiTint = if (active) c.onPrimaryContainer else c.onSurface)
                Text(preset.localizedLabel(), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = if (active) c.onPrimaryContainer else c.onSurface)
                if (active) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = c.onPrimaryContainer)
            }
        }
    }
    if (!theme.autoMatchProviderTheme && theme.preset == ThemePreset.CUSTOM) {
        Text(tr(R.string.theme_oklch_title), style = MaterialTheme.typography.titleMedium)
        OklchHueSpectrumBar(theme.customChroma)
        PreferenceSlider(tr(R.string.theme_hue), theme.customHue, "${theme.customHue.roundToInt()}°", 0f..360f) { v ->
            update { it.copy(customHue = v) }
        }
        PreferenceSlider(tr(R.string.theme_chroma), theme.customChroma, "${(theme.customChroma / .0024f).roundToInt()}%",
            0.02f..0.24f) { v -> update { it.copy(customChroma = v) } }
        ChoiceGroup(PaletteStyle.entries.map { it.localizedLabel() }, theme.paletteStyle.ordinal) { index ->
            update { it.copy(paletteStyle = PaletteStyle.entries[index]) }
        }
    }
    SettingsDivider()
    Text(tr(R.string.appearance_shape), style = MaterialTheme.typography.titleMedium)
    ChoiceGroup(CornerStyle.entries.map { it.localizedLabel() }, theme.cornerStyle.ordinal) { i ->
        update { it.copy(cornerStyle = CornerStyle.entries[i]) }
    }
    TextButton(onClick = {
        update { old -> ThemeConfig(motionStyle = old.motionStyle, hapticsEnabled = old.hapticsEnabled) }
    }) { Text(tr(R.string.appearance_color_reset)) }
}

@Composable
internal fun PreferenceSlider(label: String, current: Float, value: String, bounds: ClosedFloatingPointRange<Float>,
    steps: Int = 0, change: (Float) -> Unit) {
    Column {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        ValueSlider(label, value, current, bounds, steps, change)
    }
}

@Composable
internal fun MotionSettings(theme: ThemeConfig, update: UpdateTheme) {
    val c = MaterialTheme.colorScheme
    val motion = LocalMoonswellMotion.current
    var right by remember { mutableStateOf(false) }
    val position by animateFloatAsState(if (right) 1f else 0f, motion.spatialSpring, label = "motion-demo")
    ChoiceGroup(MotionStyle.entries.map { it.localizedLabel() }, theme.motionStyle.ordinal) { index ->
        update { it.copy(motionStyle = MotionStyle.entries[index]) }
    }
    PreferenceSwitch(tr(R.string.theme_haptics), theme.hapticsEnabled) { active ->
        update { it.copy(hapticsEnabled = active) }
    }
    Row(Modifier.fillMaxWidth().bouncyClickable { right = !right }
        .background(c.surface, MaterialTheme.shapes.medium).heightIn(min = 60.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.PlayArrow, null, tint = c.primary)
        Text(tr(R.string.appearance_try), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        BoxWithConstraints(Modifier.width(80.dp).height(32.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(5.dp).background(c.surfaceContainerHighest, CircleShape))
            val travel = maxWidth - 22.dp
            Box(Modifier.offset { IntOffset((travel * position.coerceIn(0f, 1f)).roundToPx(), 0) }
                .size(22.dp).background(c.primary, CircleShape))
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
