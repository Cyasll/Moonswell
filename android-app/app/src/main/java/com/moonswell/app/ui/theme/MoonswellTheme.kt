package com.moonswell.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.moonswell.app.data.DarkModeOption
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.ThemeConfig
import com.moonswell.app.data.ThemePreset
import com.moonswell.app.data.VisualBrandingConfig
import com.moonswell.app.data.WallpaperStyle

/** Secondary text directly over a wallpaper needs a stronger foreground than labels on cards. */
internal val LocalBackdropLabel = compositionLocalOf { Color.Unspecified }

@Composable
fun resolveDarkTheme(config: ThemeConfig): Boolean = when (config.darkMode) {
    DarkModeOption.SYSTEM -> isSystemInDarkTheme()
    DarkModeOption.LIGHT -> false
    DarkModeOption.DARK -> true
}

fun resolveEffectivePreset(config: ThemeConfig, activeProvider: ProviderType?): ThemePreset {
    if (config.autoMatchProviderTheme && activeProvider != null && activeProvider != ProviderType.CUSTOM) {
        return activeProvider.matchingThemePreset()
    }
    return config.preset
}

@Composable
fun MoonswellTheme(
    config: ThemeConfig,
    visual: VisualBrandingConfig = VisualBrandingConfig(),
    activeProvider: ProviderType? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = resolveDarkTheme(config)
    val effectivePreset = resolveEffectivePreset(config, activeProvider)
    val identity = ProviderVisualIdentity.fromPreset(effectivePreset)
    val motion = MoonswellMotion.from(config.motionStyle)
    val shapes = shapesForStyle(config.cornerStyle)
    val typography = remember(visual.fontOption, visual.customFontPath, visual.fontScale, identity) {
        buildMoonswellTypography(visual, identity)
    }
    val frosted = visual.wallpaperPath.isNotBlank() && visual.wallpaperStyle == WallpaperStyle.FROSTED_GLASS

    val targetScheme: ColorScheme = ProviderThemes.colorSchemeFor(
        preset = effectivePreset,
        darkTheme = darkTheme,
        amoledBlack = config.amoledBlack,
    ) ?: if (
        effectivePreset == ThemePreset.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (darkTheme && config.amoledBlack) {
            dynamic.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0C),
                surfaceContainer = Color(0xFF121216),
                surfaceContainerHigh = Color(0xFF1A1A20),
                surfaceContainerHighest = Color(0xFF22222A),
            )
        } else {
            dynamic
        }
    } else {
        OklchColorEngine.generateColorScheme(
            seedHue = config.activeHue,
            seedChroma = config.activeChroma,
            style = config.paletteStyle,
            darkTheme = darkTheme,
            amoledBlack = config.amoledBlack,
        )
    }

    val animatedScheme = targetScheme.animateAll(motion.colorDurationMs)

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = typography,
        shapes = shapes,
    ) {
        // Explicitly provide LocalContentColor so translucent Surfaces never inherit Compose default Color.Black in dark mode
        CompositionLocalProvider(
            LocalContentColor provides animatedScheme.onBackground,
            LocalMoonswellMotion provides motion,
            LocalHapticsEnabled provides config.hapticsEnabled,
            LocalProviderIdentity provides identity,
            LocalSurfaceFrosted provides frosted,
            LocalBackdropLabel provides if (visual.wallpaperPath.isBlank()) animatedScheme.onSurfaceVariant
                else lerp(animatedScheme.onSurfaceVariant, animatedScheme.onSurface, .60f),
            content = content,
        )
    }
}

@Composable
private fun ColorScheme.animateAll(durationMs: Int): ColorScheme {
    val spec = tween<Color>(durationMillis = durationMs, easing = FastOutSlowInEasing)

    @Composable
    fun Color.smooth(): Color {
        val c by animateColorAsState(targetValue = this, animationSpec = spec, label = "themeColor")
        return c
    }

    return copy(
        primary = primary.smooth(),
        onPrimary = onPrimary.smooth(),
        primaryContainer = primaryContainer.smooth(),
        onPrimaryContainer = onPrimaryContainer.smooth(),
        inversePrimary = inversePrimary.smooth(),
        secondary = secondary.smooth(),
        onSecondary = onSecondary.smooth(),
        secondaryContainer = secondaryContainer.smooth(),
        onSecondaryContainer = onSecondaryContainer.smooth(),
        tertiary = tertiary.smooth(),
        onTertiary = onTertiary.smooth(),
        tertiaryContainer = tertiaryContainer.smooth(),
        onTertiaryContainer = onTertiaryContainer.smooth(),
        background = background.smooth(),
        onBackground = onBackground.smooth(),
        surface = surface.smooth(),
        onSurface = onSurface.smooth(),
        surfaceVariant = surfaceVariant.smooth(),
        onSurfaceVariant = onSurfaceVariant.smooth(),
        surfaceTint = surfaceTint.smooth(),
        inverseSurface = inverseSurface.smooth(),
        inverseOnSurface = inverseOnSurface.smooth(),
        error = error.smooth(),
        onError = onError.smooth(),
        errorContainer = errorContainer.smooth(),
        onErrorContainer = onErrorContainer.smooth(),
        outline = outline.smooth(),
        outlineVariant = outlineVariant.smooth(),
        surfaceBright = surfaceBright.smooth(),
        surfaceDim = surfaceDim.smooth(),
        surfaceContainerLowest = surfaceContainerLowest.smooth(),
        surfaceContainerLow = surfaceContainerLow.smooth(),
        surfaceContainer = surfaceContainer.smooth(),
        surfaceContainerHigh = surfaceContainerHigh.smooth(),
        surfaceContainerHighest = surfaceContainerHighest.smooth(),
    )
}
