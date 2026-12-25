package com.moonswell.app.system

import org.junit.Assert.*
import org.junit.Test

class RimProfileTest {
    @Test fun alphaDecaysFromTheVeryFirstPixelToTransparentContent() {
        val ramp = (0..200).map { RimProfile.opacity(it / 10f) }
        assertEquals(255, ramp.first())
        assertTrue(ramp.zipWithNext().all { (a, b) -> a >= b })
        assertTrue(ramp[20] in 148..168)
        assertTrue(ramp[60] in 38..55)
        assertTrue(ramp.drop(140).all { it == 0 })
    }

    @Test fun allSidesAndCornersRespectTheFrameEvenWithOddDimensionsAndPadding() {
        for ((w, h) in listOf(359 to 335, 426 to 952, 951 to 427, 201 to 99)) {
            for (r in listOf(0f, 15f, 20f, 23f, 42f)) {
                val stride = (w + 3) / 4 * 4
                val data = RimProfile.mask(w, h, stride, FloatArray(4) { r })
                fun alpha(x: Int, y: Int) = data[y * stride + x].toInt() and 255
                for (i in 0..20) {
                    val value = RimProfile.opacity(i + .5f)
                    assertEquals(value, alpha(i, h / 2))
                    assertEquals(value, alpha(w - 1 - i, h / 2))
                    assertEquals(value, alpha(w / 2, i))
                    assertEquals(value, alpha(w / 2, h - 1 - i))
                }
                assertEquals(0, alpha(w / 2, h / 2))
                for (i in 0..45) {
                    assertEquals(alpha(i, i), alpha(w - 1 - i, h - 1 - i))
                    assertEquals(alpha(i, i), alpha(w - 1 - i, i))
                    assertEquals(alpha(i, i), alpha(i, h - 1 - i))
                }
            }
        }
    }

    @Test fun unequalCornersKeepTheirClockwiseOrder() {
        val data = RimProfile.mask(128, 100, 128, floatArrayOf(0f, 12f, 24f, 36f))
        val samples = listOf(10 to 10, 117 to 10, 117 to 89, 10 to 89)
            .map { (x, y) -> data[y * 128 + x].toInt() and 255 }
        assertTrue(samples.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun breathIsContinuousAndNeverFlashesOrDisappears() {
        val curve = (0L..4800L step 16L).map { RimProfile.pulse(it) }
        assertEquals(curve.first(), curve.last())
        assertEquals(.90f, curve.min(), .0001f)
        assertEquals(1f, curve.max(), .0001f)
        assertTrue(curve.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < .002f })
    }
}
