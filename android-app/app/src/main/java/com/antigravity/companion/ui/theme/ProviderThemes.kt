package com.antigravity.companion.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.antigravity.companion.data.ThemePreset

enum class ProviderVisualIdentity {
    GEMINI,
    OPENAI,
    ANTHROPIC,
    DEEPSEEK,
    CUSTOM;

    companion object {
        fun fromPreset(preset: ThemePreset): ProviderVisualIdentity = when (preset) {
            ThemePreset.GEMINI_PRISM -> GEMINI
            ThemePreset.OPENAI_MONO -> OPENAI
            ThemePreset.ANTHROPIC_CLAUDE -> ANTHROPIC
            ThemePreset.DEEPSEEK_OCEAN -> DEEPSEEK
            else -> CUSTOM
        }
    }
}

val LocalProviderIdentity = staticCompositionLocalOf { ProviderVisualIdentity.GEMINI }
val LocalSurfaceFrosted = staticCompositionLocalOf { false }

/**
 * Hand-crafted Material 3 color palettes faithful to each AI lab's native Android / Web UI:
 * - OpenAI / ChatGPT / Codex: Crisp monochrome matte (#FFFFFF / #212121 / #0D0D0D)
 * - Anthropic / Claude Code: Warm editorial parchment (#F5F4EE / #1F1E1D) & Terracotta (#D97757)
 * - Google AI Studio / Gemini: Clean Google Material 3 surfaces (#FFFFFF / #F0F4F9 / #131314) & Google Blue (#0B57D0 / #A8C7FA)
 * - DeepSeek: Crisp Ocean Sapphire (#4D6BFE / #2563EB) & Deep Abyss surfaces (#0F1420 / #F7F9FE)
 */
object ProviderThemes {

    // Official Google Gemini 4-color spectrum for active streaming borders & highlights
    val GeminiPrismColors = listOf(
        Color(0xFF3186FF),
        Color(0xFF4C9AFF),
        Color(0xFF00B95C),
        Color(0xFFFBBC04),
        Color(0xFFFC413D),
        Color(0xFF3186FF),
    )

    val DeepSeekBlue = Color(0xFF4D6BFE)
    val DeepSeekOceanColors = listOf(
        Color(0xFF4D6BFE),
        Color(0xFF38BDF8),
        Color(0xFF60A5FA),
        Color(0xFF2563EB),
        Color(0xFF4D6BFE),
    )

    val ClaudeTerracotta = Color(0xFFC96442)
    val ClaudeCoralDark = Color(0xFFD97757)

    fun colorSchemeFor(
        preset: ThemePreset,
        darkTheme: Boolean,
        amoledBlack: Boolean,
    ): ColorScheme? = when (preset) {
        ThemePreset.OPENAI_MONO -> openAiScheme(darkTheme, amoledBlack)
        ThemePreset.ANTHROPIC_CLAUDE -> anthropicClaudeScheme(darkTheme, amoledBlack)
        ThemePreset.GEMINI_PRISM -> geminiPrismScheme(darkTheme, amoledBlack)
        ThemePreset.DEEPSEEK_OCEAN -> deepSeekOceanScheme(darkTheme, amoledBlack)
        else -> null
    }

    private fun openAiScheme(dark: Boolean, amoled: Boolean): ColorScheme = if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF212121)
        val lowest = if (amoled) Color.Black else Color(0xFF171717)
        val low = if (amoled) Color(0xFF0C0C0C) else Color(0xFF1A1A1A)
        val container = if (amoled) Color(0xFF141414) else Color(0xFF262626)
        val high = if (amoled) Color(0xFF1E1E1E) else Color(0xFF2F2F2F)
        val highest = if (amoled) Color(0xFF282828) else Color(0xFF3A3A3A)
        darkColorScheme(
            primary = Color(0xFFFFFFFF),
            onPrimary = Color(0xFF0D0D0D),
            primaryContainer = Color(0xFF343434),
            onPrimaryContainer = Color(0xFFFAFAFA),
            inversePrimary = Color(0xFF0D0D0D),
            secondary = Color(0xFFD4D4D4),
            onSecondary = Color(0xFF171717),
            secondaryContainer = Color(0xFF2E2E2E),
            onSecondaryContainer = Color(0xFFECECEC),
            tertiary = Color(0xFF10A37F),
            onTertiary = Color(0xFF03231B),
            tertiaryContainer = Color(0xFF153B31),
            onTertiaryContainer = Color(0xFFA7F3D0),
            background = bg,
            onBackground = Color(0xFFECECEC),
            surface = bg,
            onSurface = Color(0xFFECECEC),
            surfaceVariant = Color(0xFF2F2F2F),
            onSurfaceVariant = Color(0xFFB4B4B4),
            surfaceTint = Color.White,
            inverseSurface = Color(0xFFFAFAFA),
            inverseOnSurface = Color(0xFF171717),
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A),
            errorContainer = Color(0xFF5C1919),
            onErrorContainer = Color(0xFFFECACA),
            outline = Color(0xFF525252),
            outlineVariant = Color(0xFF383838),
            scrim = Color.Black,
            surfaceBright = Color(0xFF3A3A3A),
            surfaceDim = lowest,
            surfaceContainerLowest = lowest,
            surfaceContainerLow = low,
            surfaceContainer = container,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0D0D0D),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFEAEAEA),
            onPrimaryContainer = Color(0xFF0D0D0D),
            inversePrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF3F3F46),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFF1F1F1),
            onSecondaryContainer = Color(0xFF18181B),
            tertiary = Color(0xFF10A37F),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFD1FAE5),
            onTertiaryContainer = Color(0xFF064E3B),
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF0D0D0D),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0D0D0D),
            surfaceVariant = Color(0xFFF4F4F4),
            onSurfaceVariant = Color(0xFF5D5D5D),
            surfaceTint = Color(0xFF0D0D0D),
            inverseSurface = Color(0xFF171717),
            inverseOnSurface = Color(0xFFFAFAFA),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
            outline = Color(0xFF8E8E8E),
            outlineVariant = Color(0xFFE5E5E5),
            scrim = Color.Black,
            surfaceBright = Color.White,
            surfaceDim = Color(0xFFE8E8E8),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF9F9F9),
            surfaceContainer = Color(0xFFF4F4F4),
            surfaceContainerHigh = Color(0xFFECECEC),
            surfaceContainerHighest = Color(0xFFE3E3E3),
        )
    }

    private fun anthropicClaudeScheme(dark: Boolean, amoled: Boolean): ColorScheme = if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF1F1E1D)
        val lowest = if (amoled) Color.Black else Color(0xFF181716)
        val low = if (amoled) Color(0xFF100F0E) else Color(0xFF262523)
        val container = if (amoled) Color(0xFF171615) else Color(0xFF2B2A27)
        val high = if (amoled) Color(0xFF21201E) else Color(0xFF33322E)
        val highest = if (amoled) Color(0xFF2B2926) else Color(0xFF3E3C37)
        darkColorScheme(
            primary = ClaudeCoralDark,
            onPrimary = Color(0xFF230E07),
            primaryContainer = Color(0xFF47261B),
            onPrimaryContainer = Color(0xFFFFDFD4),
            inversePrimary = ClaudeTerracotta,
            secondary = Color(0xFFD6C7B2),
            onSecondary = Color(0xFF2B241B),
            secondaryContainer = Color(0xFF3A3631),
            onSecondaryContainer = Color(0xFFF3ECE2),
            tertiary = Color(0xFFE0A458),
            onTertiary = Color(0xFF2E1E06),
            tertiaryContainer = Color(0xFF4A3516),
            onTertiaryContainer = Color(0xFFFBE7C6),
            background = bg,
            onBackground = Color(0xFFF8F6F0),
            surface = bg,
            onSurface = Color(0xFFF8F6F0),
            surfaceVariant = Color(0xFF33322E),
            onSurfaceVariant = Color(0xFFB3B0A6),
            surfaceTint = ClaudeCoralDark,
            inverseSurface = Color(0xFFF8F6F0),
            inverseOnSurface = Color(0xFF1F1E1D),
            error = Color(0xFFE06C65),
            onError = Color(0xFF3B0D0B),
            errorContainer = Color(0xFF5A1D1B),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = Color(0xFF6B6860),
            outlineVariant = Color(0xFF3D3B36),
            scrim = Color.Black,
            surfaceBright = Color(0xFF403E39),
            surfaceDim = lowest,
            surfaceContainerLowest = lowest,
            surfaceContainerLow = low,
            surfaceContainer = container,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFB55331),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF6E2D8),
            onPrimaryContainer = Color(0xFF4D1E0E),
            inversePrimary = ClaudeCoralDark,
            secondary = Color(0xFF62605A),
            onSecondary = Color(0xFFFAF9F5),
            secondaryContainer = Color(0xFFEBE8DE),
            onSecondaryContainer = Color(0xFF1F1E1C),
            tertiary = Color(0xFF8C6239),
            onTertiary = Color(0xFFFAF9F5),
            tertiaryContainer = Color(0xFFF1E6D6),
            onTertiaryContainer = Color(0xFF38240E),
            background = Color(0xFFF5F4EE),
            onBackground = Color(0xFF1C1B19),
            surface = Color(0xFFF5F4EE),
            onSurface = Color(0xFF1C1B19),
            surfaceVariant = Color(0xFFEAE7DD),
            onSurfaceVariant = Color(0xFF62605A),
            surfaceTint = ClaudeTerracotta,
            inverseSurface = Color(0xFF232220),
            inverseOnSurface = Color(0xFFFAF9F5),
            error = Color(0xFFB53333),
            onError = Color.White,
            errorContainer = Color(0xFFFCE2E2),
            onErrorContainer = Color(0xFF5E1414),
            outline = Color(0xFF96938A),
            outlineVariant = Color(0xFFE1DDD2),
            scrim = Color.Black,
            surfaceBright = Color(0xFFFFFFFF),
            surfaceDim = Color(0xFFE6E3D8),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFAF9F5),
            surfaceContainer = Color(0xFFF1EFE7),
            surfaceContainerHigh = Color(0xFFE9E6DC),
            surfaceContainerHighest = Color(0xFFE1DDD2),
        )
    }

    private fun geminiPrismScheme(dark: Boolean, amoled: Boolean): ColorScheme = if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF131314)
        val lowest = if (amoled) Color.Black else Color(0xFF0E0E0F)
        val low = if (amoled) Color(0xFF0F1012) else Color(0xFF1B1C1D)
        val container = if (amoled) Color(0xFF161719) else Color(0xFF1E1F20)
        val high = if (amoled) Color(0xFF1F2124) else Color(0xFF282A2C)
        val highest = if (amoled) Color(0xFF2A2C30) else Color(0xFF333537)
        darkColorScheme(
            primary = Color(0xFFA8C7FA),
            onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF0842A0),
            onPrimaryContainer = Color(0xFFD3E3FD),
            inversePrimary = Color(0xFF0B57D0),
            secondary = Color(0xFF7FCFFF),
            onSecondary = Color(0xFF003355),
            secondaryContainer = Color(0xFF004A77),
            onSecondaryContainer = Color(0xFFC2E7FF),
            tertiary = Color(0xFF6DD58C),
            onTertiary = Color(0xFF0A3818),
            tertiaryContainer = Color(0xFF0F5223),
            onTertiaryContainer = Color(0xFFC4EED0),
            background = bg,
            onBackground = Color(0xFFE3E3E3),
            surface = bg,
            onSurface = Color(0xFFE3E3E3),
            surfaceVariant = Color(0xFF282A2C),
            onSurfaceVariant = Color(0xFFC4C7C5),
            surfaceTint = Color(0xFFA8C7FA),
            inverseSurface = Color(0xFFE3E3E3),
            inverseOnSurface = Color(0xFF1E1F20),
            error = Color(0xFFF2B8B5),
            onError = Color(0xFF601410),
            errorContainer = Color(0xFF8C1D18),
            onErrorContainer = Color(0xFFF9DEDC),
            outline = Color(0xFF8E918F),
            outlineVariant = Color(0xFF444746),
            scrim = Color.Black,
            surfaceBright = Color(0xFF37393B),
            surfaceDim = lowest,
            surfaceContainerLowest = lowest,
            surfaceContainerLow = low,
            surfaceContainer = container,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0B57D0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD),
            onPrimaryContainer = Color(0xFF041E49),
            inversePrimary = Color(0xFFA8C7FA),
            secondary = Color(0xFF00639B),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFC2E7FF),
            onSecondaryContainer = Color(0xFF001D35),
            tertiary = Color(0xFF146C2E),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFC4EED0),
            onTertiaryContainer = Color(0xFF072711),
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF1F1F1F),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1F1F1F),
            surfaceVariant = Color(0xFFE9EEF6),
            onSurfaceVariant = Color(0xFF444746),
            surfaceTint = Color(0xFF0B57D0),
            inverseSurface = Color(0xFF303030),
            inverseOnSurface = Color(0xFFF2F2F2),
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = Color(0xFFF9DEDC),
            onErrorContainer = Color(0xFF410E0B),
            outline = Color(0xFF747775),
            outlineVariant = Color(0xFFDDE3EA),
            scrim = Color.Black,
            surfaceBright = Color.White,
            surfaceDim = Color(0xFFDDE3EA),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF8FAFD),
            surfaceContainer = Color(0xFFF0F4F9),
            surfaceContainerHigh = Color(0xFFE9EEF6),
            surfaceContainerHighest = Color(0xFFDDE3EA),
        )
    }

    private fun deepSeekOceanScheme(dark: Boolean, amoled: Boolean): ColorScheme = if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF0E1320)
        val lowest = if (amoled) Color.Black else Color(0xFF090D16)
        val low = if (amoled) Color(0xFF0A0E17) else Color(0xFF141B2D)
        val container = if (amoled) Color(0xFF111726) else Color(0xFF1A2236)
        val high = if (amoled) Color(0xFF182034) else Color(0xFF222C45)
        val highest = if (amoled) Color(0xFF212B44) else Color(0xFF2B3755)
        darkColorScheme(
            primary = Color(0xFF93B4FF),
            onPrimary = Color(0xFF07215C),
            primaryContainer = Color(0xFF1E3A8A),
            onPrimaryContainer = Color(0xFFDBEAFE),
            inversePrimary = Color(0xFF3355E6),
            secondary = Color(0xFF7DD3FC),
            onSecondary = Color(0xFF042D47),
            secondaryContainer = Color(0xFF0C4A6E),
            onSecondaryContainer = Color(0xFFE0F2FE),
            tertiary = Color(0xFF5EEAD4),
            onTertiary = Color(0xFF042F2E),
            tertiaryContainer = Color(0xFF115E59),
            onTertiaryContainer = Color(0xFFCCFBF1),
            background = bg,
            onBackground = Color(0xFFE8EEF9),
            surface = bg,
            onSurface = Color(0xFFE8EEF9),
            surfaceVariant = Color(0xFF222C45),
            onSurfaceVariant = Color(0xFFB4C0D8),
            surfaceTint = Color(0xFF93B4FF),
            inverseSurface = Color(0xFFE8EEF9),
            inverseOnSurface = Color(0xFF141B2D),
            error = Color(0xFFFCA5A5),
            onError = Color(0xFF5C0E0E),
            errorContainer = Color(0xFF7F1D1D),
            onErrorContainer = Color(0xFFFEE2E2),
            outline = Color(0xFF64748B),
            outlineVariant = Color(0xFF334155),
            scrim = Color.Black,
            surfaceBright = Color(0xFF2F3C5C),
            surfaceDim = lowest,
            surfaceContainerLowest = lowest,
            surfaceContainerLow = low,
            surfaceContainer = container,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF3355E6),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDEE7FF),
            onPrimaryContainer = Color(0xFF0B2066),
            inversePrimary = Color(0xFF93B4FF),
            secondary = Color(0xFF0284C7),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0F2FE),
            onSecondaryContainer = Color(0xFF07314F),
            tertiary = Color(0xFF0F766E),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFCCFBF1),
            onTertiaryContainer = Color(0xFF063A35),
            background = Color(0xFFF8FAFF),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFF8FAFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE8EEFA),
            onSurfaceVariant = Color(0xFF475569),
            surfaceTint = Color(0xFF3355E6),
            inverseSurface = Color(0xFF1E293B),
            inverseOnSurface = Color(0xFFF8FAFC),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
            outline = Color(0xFF7B8BA6),
            outlineVariant = Color(0xFFD6E0F2),
            scrim = Color.Black,
            surfaceBright = Color.White,
            surfaceDim = Color(0xFFDCE5F5),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF3F6FD),
            surfaceContainer = Color(0xFFECF1FB),
            surfaceContainerHigh = Color(0xFFE3EAF8),
            surfaceContainerHighest = Color(0xFFD8E2F4),
        )
    }
}
