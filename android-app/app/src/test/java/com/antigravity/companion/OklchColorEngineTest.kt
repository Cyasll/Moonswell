package com.antigravity.companion

import androidx.compose.ui.graphics.Color
import com.antigravity.companion.data.PaletteStyle
import com.antigravity.companion.ui.theme.OklchColorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OklchColorEngineTest {

    @Test
    fun amoledDarkSchemeUsesPureBlackSurfaces() {
        val scheme = OklchColorEngine.generateColorScheme(
            seedHue = 268f,
            seedChroma = 0.19f,
            style = PaletteStyle.EXPRESSIVE,
            darkTheme = true,
            amoledBlack = true,
        )
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Black, scheme.surfaceContainerLowest)
    }

    @Test
    fun primaryAndSurfaceMaintainReadableContrastAcrossAllHuesAndStyles() {
        val hues = listOf(0f, 58f, 145f, 210f, 268f, 330f)
        for (style in PaletteStyle.entries) {
            for (dark in listOf(false, true)) {
                for (hue in hues) {
                    val scheme = OklchColorEngine.generateColorScheme(
                        seedHue = hue,
                        seedChroma = 0.18f,
                        style = style,
                        darkTheme = dark,
                    )
                    val primaryContrast = OklchColorEngine.contrastRatio(scheme.primary, scheme.onPrimary)
                    val surfaceContrast = OklchColorEngine.contrastRatio(scheme.surface, scheme.onSurface)
                    assertTrue(
                        "Primary contrast too low ($primaryContrast) for hue=$hue style=$style dark=$dark",
                        primaryContrast >= 4.5,
                    )
                    assertTrue(
                        "Surface contrast too low ($surfaceContrast) for hue=$hue style=$style dark=$dark",
                        surfaceContrast >= 10.0,
                    )
                }
            }
        }
    }

    @Test
    fun normalizeHueHandlesNegativeAndOverflowAngles() {
        assertEquals(350f, OklchColorEngine.normalizeHue(-10f), 0.001f)
        assertEquals(30f, OklchColorEngine.normalizeHue(390f), 0.001f)
        assertEquals(0f, OklchColorEngine.normalizeHue(360f), 0.001f)
    }
}
