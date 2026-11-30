package com.antigravity.companion.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.antigravity.companion.data.PaletteStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Perceptual OKLCH-based Material 3 ColorScheme generator.
 *
 * Uses Björn Ottosson's OKLab/OKLCH perceptual color space with gamut-safe chroma clamping
 * so any custom Hue (0..360) and Chroma generates a balanced, high-contrast Material 3 palette
 * across Light, Dark, and AMOLED pure-black modes.
 */
object OklchColorEngine {

    fun generateColorScheme(
        seedHue: Float,
        seedChroma: Float,
        style: PaletteStyle,
        darkTheme: Boolean,
        amoledBlack: Boolean = false,
    ): ColorScheme {
        val h = normalizeHue(seedHue)
        val baseC = seedChroma.coerceIn(0f, 0.28f)

        val (primaryC, secondaryHue, secondaryC, tertiaryHue, tertiaryC, neutralC, variantC) = when (style) {
            PaletteStyle.TONAL_SPOT -> StyleSpec(
                primaryC = baseC.coerceAtLeast(0.01f),
                secondaryHue = h,
                secondaryC = (baseC * 0.38f).coerceAtMost(0.075f),
                tertiaryHue = normalizeHue(h + 60f),
                tertiaryC = (baseC * 0.65f).coerceAtMost(0.14f),
                neutralC = (baseC * 0.08f).coerceAtMost(0.016f),
                variantC = (baseC * 0.16f).coerceAtMost(0.032f),
            )
            PaletteStyle.VIBRANT -> StyleSpec(
                primaryC = (baseC * 1.18f).coerceAtMost(0.24f),
                secondaryHue = normalizeHue(h + 22f),
                secondaryC = (baseC * 0.68f).coerceAtMost(0.13f),
                tertiaryHue = normalizeHue(h + 95f),
                tertiaryC = (baseC * 0.92f).coerceAtMost(0.18f),
                neutralC = (baseC * 0.11f).coerceAtMost(0.022f),
                variantC = (baseC * 0.22f).coerceAtMost(0.045f),
            )
            PaletteStyle.EXPRESSIVE -> StyleSpec(
                primaryC = (baseC * 1.12f).coerceAtMost(0.22f),
                secondaryHue = normalizeHue(h - 42f),
                secondaryC = (baseC * 0.56f).coerceAtMost(0.11f),
                tertiaryHue = normalizeHue(h + 132f),
                tertiaryC = (baseC * 0.85f).coerceAtMost(0.17f),
                neutralC = (baseC * 0.10f).coerceAtMost(0.020f),
                variantC = (baseC * 0.20f).coerceAtMost(0.038f),
            )
            PaletteStyle.NEUTRAL -> StyleSpec(
                primaryC = (baseC * 0.18f).coerceAtMost(0.025f),
                secondaryHue = h,
                secondaryC = (baseC * 0.10f).coerceAtMost(0.016f),
                tertiaryHue = normalizeHue(h + 35f),
                tertiaryC = (baseC * 0.22f).coerceAtMost(0.035f),
                neutralC = 0.004f,
                variantC = 0.008f,
            )
        }

        val errHue = 25f
        val errChroma = 0.19f

        return if (darkTheme) {
            val baseSurface = if (amoledBlack) Color.Black else oklch(0.145f, neutralC, h)
            val surfaceLowest = if (amoledBlack) Color.Black else oklch(0.115f, neutralC, h)
            val surfaceLow = if (amoledBlack) oklch(0.125f, neutralC * 0.7f, h) else oklch(0.175f, neutralC, h)
            val surfaceContainer = if (amoledBlack) oklch(0.165f, neutralC * 0.8f, h) else oklch(0.205f, neutralC * 1.1f, h)
            val surfaceHigh = if (amoledBlack) oklch(0.215f, neutralC * 0.9f, h) else oklch(0.245f, neutralC * 1.2f, h)
            val surfaceHighest = if (amoledBlack) oklch(0.265f, neutralC, h) else oklch(0.290f, neutralC * 1.3f, h)

            darkColorScheme(
                primary = oklch(0.81f, primaryC * 0.78f, h),
                onPrimary = oklch(0.23f, primaryC * 0.75f, h),
                primaryContainer = oklch(0.35f, primaryC * 0.85f, h),
                onPrimaryContainer = oklch(0.92f, primaryC * 0.40f, h),
                inversePrimary = oklch(0.48f, primaryC, h),

                secondary = oklch(0.80f, secondaryC, secondaryHue),
                onSecondary = oklch(0.24f, secondaryC, secondaryHue),
                secondaryContainer = oklch(0.33f, secondaryC * 0.9f, secondaryHue),
                onSecondaryContainer = oklch(0.91f, secondaryC * 0.55f, secondaryHue),

                tertiary = oklch(0.82f, tertiaryC * 0.85f, tertiaryHue),
                onTertiary = oklch(0.24f, tertiaryC * 0.8f, tertiaryHue),
                tertiaryContainer = oklch(0.35f, tertiaryC * 0.85f, tertiaryHue),
                onTertiaryContainer = oklch(0.93f, tertiaryC * 0.45f, tertiaryHue),

                background = baseSurface,
                onBackground = oklch(0.92f, neutralC * 0.5f, h),
                surface = baseSurface,
                onSurface = oklch(0.92f, neutralC * 0.5f, h),
                surfaceVariant = oklch(0.30f, variantC, h),
                onSurfaceVariant = oklch(0.80f, variantC * 0.85f, h),
                surfaceTint = oklch(0.81f, primaryC * 0.78f, h),
                inverseSurface = oklch(0.92f, neutralC * 0.5f, h),
                inverseOnSurface = oklch(0.21f, neutralC, h),

                error = oklch(0.80f, errChroma * 0.7f, errHue),
                onError = oklch(0.24f, errChroma * 0.8f, errHue),
                errorContainer = oklch(0.34f, errChroma * 0.85f, errHue),
                onErrorContainer = oklch(0.92f, errChroma * 0.4f, errHue),

                outline = oklch(0.58f, variantC, h),
                outlineVariant = oklch(0.32f, variantC, h),
                scrim = Color.Black,

                surfaceBright = oklch(0.31f, neutralC * 1.1f, h),
                surfaceDim = surfaceLowest,
                surfaceContainerLowest = surfaceLowest,
                surfaceContainerLow = surfaceLow,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceHigh,
                surfaceContainerHighest = surfaceHighest,
            )
        } else {
            lightColorScheme(
                primary = oklch(0.49f, primaryC, h),
                onPrimary = oklch(0.99f, primaryC * 0.08f, h),
                primaryContainer = oklch(0.91f, primaryC * 0.36f, h),
                onPrimaryContainer = oklch(0.23f, primaryC * 0.85f, h),
                inversePrimary = oklch(0.81f, primaryC * 0.78f, h),

                secondary = oklch(0.48f, secondaryC, secondaryHue),
                onSecondary = oklch(0.99f, secondaryC * 0.08f, secondaryHue),
                secondaryContainer = oklch(0.91f, secondaryC * 0.45f, secondaryHue),
                onSecondaryContainer = oklch(0.24f, secondaryC * 0.9f, secondaryHue),

                tertiary = oklch(0.50f, tertiaryC * 0.92f, tertiaryHue),
                onTertiary = oklch(0.99f, tertiaryC * 0.08f, tertiaryHue),
                tertiaryContainer = oklch(0.92f, tertiaryC * 0.42f, tertiaryHue),
                onTertiaryContainer = oklch(0.24f, tertiaryC * 0.85f, tertiaryHue),

                background = oklch(0.985f, neutralC * 0.65f, h),
                onBackground = oklch(0.18f, neutralC, h),
                surface = oklch(0.985f, neutralC * 0.65f, h),
                onSurface = oklch(0.18f, neutralC, h),
                surfaceVariant = oklch(0.91f, variantC, h),
                onSurfaceVariant = oklch(0.39f, variantC * 1.1f, h),
                surfaceTint = oklch(0.49f, primaryC, h),
                inverseSurface = oklch(0.21f, neutralC, h),
                inverseOnSurface = oklch(0.95f, neutralC * 0.5f, h),

                error = oklch(0.51f, errChroma, errHue),
                onError = Color.White,
                errorContainer = oklch(0.92f, errChroma * 0.35f, errHue),
                onErrorContainer = oklch(0.25f, errChroma * 0.85f, errHue),

                outline = oklch(0.55f, variantC, h),
                outlineVariant = oklch(0.84f, variantC * 0.85f, h),
                scrim = Color.Black,

                surfaceBright = oklch(0.99f, neutralC * 0.5f, h),
                surfaceDim = oklch(0.89f, neutralC * 1.1f, h),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = oklch(0.965f, neutralC * 0.85f, h),
                surfaceContainer = oklch(0.945f, neutralC * 1.0f, h),
                surfaceContainerHigh = oklch(0.925f, neutralC * 1.15f, h),
                surfaceContainerHighest = oklch(0.90f, neutralC * 1.3f, h),
            )
        }
    }

    /**
     * Converts OKLCH (L in 0..1, C >= 0, H in degrees 0..360) to a gamut-safe sRGB [Color].
     * Uses binary search on chroma to preserve exact lightness and hue when out-of-gamut.
     */
    fun oklch(lightness: Float, chroma: Float, hueDegrees: Float): Color {
        val l = lightness.coerceIn(0f, 1f)
        val cMax = chroma.coerceAtLeast(0f)
        val rad = normalizeHue(hueDegrees) * (PI / 180.0)
        val cosH = cos(rad)
        val sinH = sin(rad)

        var rgb = oklabToLinearSrgb(l.toDouble(), cMax * cosH, cMax * sinH)
        if (!isInGamut(rgb)) {
            var lo = 0.0
            var hi = cMax.toDouble()
            repeat(12) {
                val mid = (lo + hi) * 0.5
                val candidate = oklabToLinearSrgb(l.toDouble(), mid * cosH, mid * sinH)
                if (isInGamut(candidate)) {
                    lo = mid
                    rgb = candidate
                } else {
                    hi = mid
                }
            }
            rgb = oklabToLinearSrgb(l.toDouble(), lo * cosH, lo * sinH)
        }

        return Color(
            red = linearToSrgb(rgb.r).coerceIn(0f, 1f),
            green = linearToSrgb(rgb.g).coerceIn(0f, 1f),
            blue = linearToSrgb(rgb.b).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    fun swatchPreview(hue: Float, chroma: Float): Color = oklch(0.62f, chroma.coerceIn(0f, 0.24f), hue)

    fun normalizeHue(hue: Float): Float {
        val mod = hue % 360f
        return if (mod < 0f) mod + 360f else mod
    }

    private fun oklabToLinearSrgb(l: Double, a: Double, b: Double): LinearRgb {
        val l_ = l + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l - 0.0894841775 * a - 1.2914855480 * b

        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_

        return LinearRgb(
            r = +4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3,
            g = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3,
            b = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3,
        )
    }

    private fun isInGamut(rgb: LinearRgb): Boolean {
        val eps = -0.0005
        val hi = 1.0005
        return rgb.r in eps..hi && rgb.g in eps..hi && rgb.b in eps..hi
    }

    private fun linearToSrgb(x: Double): Float {
        val clamped = x.coerceIn(0.0, 1.0)
        return if (clamped <= 0.0031308) {
            (12.92 * clamped).toFloat()
        } else {
            (1.055 * clamped.pow(1.0 / 2.4) - 0.055).toFloat()
        }
    }

    /** Relative WCAG luminance helper used by tests and contrast checks. */
    fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double =
            if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    private data class LinearRgb(val r: Double, val g: Double, val b: Double)

    private data class StyleSpec(
        val primaryC: Float,
        val secondaryHue: Float,
        val secondaryC: Float,
        val tertiaryHue: Float,
        val tertiaryC: Float,
        val neutralC: Float,
        val variantC: Float,
    )
}
