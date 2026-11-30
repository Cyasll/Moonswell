package com.antigravity.companion.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.antigravity.companion.data.FontOption
import com.antigravity.companion.data.VisualBrandingConfig
import java.io.File

fun resolveFontFamily(visual: VisualBrandingConfig): FontFamily = when (visual.fontOption) {
    FontOption.SYSTEM -> FontFamily.Default
    FontOption.SANS -> FontFamily.SansSerif
    FontOption.SERIF -> FontFamily.Serif
    FontOption.MONO -> FontFamily.Monospace
    FontOption.CUSTOM_FILE -> {
        val path = visual.customFontPath
        val file = if (path.isNotBlank()) File(path) else null
        if (file != null && file.exists()) {
            runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrDefault(FontFamily.SansSerif)
        } else {
            FontFamily.SansSerif
        }
    }
}

fun buildAntigravityTypography(
    visual: VisualBrandingConfig,
    identity: ProviderVisualIdentity = ProviderVisualIdentity.GEMINI,
): Typography {
    val bodyFamily = resolveFontFamily(visual)
    // Claude theme uses editorial Serif for display/headline greetings unless user overrides font
    val headingFamily = if (identity == ProviderVisualIdentity.ANTHROPIC && visual.fontOption == FontOption.SYSTEM) {
        FontFamily.Serif
    } else {
        bodyFamily
    }
    val scale = visual.fontScale.coerceIn(0.85f, 1.20f)
    fun Float.s() = (this * scale).sp

    return Typography(
        displaySmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 32f.s(),
            lineHeight = 38f.s(),
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26f.s(),
            lineHeight = 32f.s(),
            letterSpacing = (-0.25).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22f.s(),
            lineHeight = 28f.s(),
        ),
        titleLarge = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19f.s(),
            lineHeight = 25f.s(),
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16f.s(),
            lineHeight = 22f.s(),
            letterSpacing = 0.1.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14f.s(),
            lineHeight = 20f.s(),
            letterSpacing = 0.1.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15f.s(),
            lineHeight = 22.5f.s(),
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5f.s(),
            lineHeight = 20f.s(),
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5f.s(),
            lineHeight = 18f.s(),
            letterSpacing = 0.1.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12f.s(),
            lineHeight = 16f.s(),
            letterSpacing = 0.25.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11f.s(),
            lineHeight = 14f.s(),
            letterSpacing = 0.3.sp,
        ),
    )
}
