package com.antigravity.companion

import com.antigravity.companion.system.WallpaperColorExtractor
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperColorExtractorTest {

    @Test
    fun extractsVibrantGreenHueFromEmeraldWallpaperPixels() {
        // #10B981 emerald green pixels mixed with dark neutral backdrop
        val pixels = IntArray(100) { idx ->
            if (idx % 3 == 0) 0xFF10B981.toInt() else 0xFF111827.toInt()
        }
        val seed = WallpaperColorExtractor.extractFromArgbPixels(pixels)
        assertTrue("Expected emerald hue near 155-175 deg, got ${seed.hue}", seed.hue in 140f..185f)
        assertTrue("Expected vivid chroma >= 0.08, got ${seed.chroma}", seed.chroma >= 0.08f)
    }

    @Test
    fun extractsBlueVioletHueFromAuroraPixels() {
        val pixels = IntArray(80) { 0xFF6366F1.toInt() } // Indigo
        val seed = WallpaperColorExtractor.extractFromArgbPixels(pixels)
        assertTrue("Expected indigo hue near 255-285 deg, got ${seed.hue}", seed.hue in 245f..295f)
    }

    @Test
    fun fallsBackGracefullyOnGrayscaleImage() {
        val pixels = IntArray(64) { 0xFF808080.toInt() }
        val seed = WallpaperColorExtractor.extractFromArgbPixels(pixels)
        assertTrue(seed.hue in 0f..360f)
        assertTrue(seed.chroma <= 0.10f)
    }
}
