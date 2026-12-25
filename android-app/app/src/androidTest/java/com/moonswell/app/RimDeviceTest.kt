package com.moonswell.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.system.PhonePhase
import com.moonswell.app.system.PhoneRim
import com.moonswell.app.system.RimProfile
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Software Canvas regression checks. Insets, display cutouts and touch dispatch use device tests. */
@RunWith(AndroidJUnit4::class)
class RimDeviceTest {
    private val corners = floatArrayOf(28f, 32f, 44f, 18f)

    private fun render(w: Int, h: Int, density: Float, body: (Bitmap, Canvas, PhoneRim) -> Unit) {
        val bitmap = Bitmap.createBitmap((w * density).roundToInt(), (h * density).roundToInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rim = PhoneRim(density)
        canvas.scale(density, density)
        rim.bounds(bitmap.width / density, bitmap.height / density, corners)
        try { body(bitmap, canvas, rim) } finally { bitmap.recycle() }
    }

    @Test fun allCornersAndTheSweepSeamAreContinuousOnBothAxes() {
        for (density in listOf(1f, 1.5f, 2.625f, 3f)) for ((w, h) in listOf(360 to 640, 640 to 360)) {
            render(w, h, density) { image, canvas, rim ->
                rim.paint(canvas, PhonePhase.ACTIVE, 1L, true, false)
                val width = image.width
                val height = image.height
                val inset = (1.5f * density).roundToInt()
                fun alpha(x: Int, y: Int) = Color.alpha(image.getPixel(x, y))
                assertEquals(0, alpha(width / 2, height / 2))
                val depth = (RimProfile.DEPTH * density).roundToInt() + 1
                for (edge in listOf<(Int) -> Int>(
                    { alpha(it, height / 2) }, { alpha(width - 1 - it, height / 2) },
                    { alpha(width / 2, it) }, { alpha(width / 2, height - 1 - it) },
                )) {
                    assertTrue("Gap at outer edge", edge(0) > 140)
                    // Scaling one mask cell per dp used to repeat the same alpha on 3 px.
                    for (i in 1..(3f * density).toInt()) {
                        assertTrue("Flat band at pixel $i, density $density", edge(i) < edge(i - 1))
                    }
                    assertTrue("No soft transition", edge((5f * density).roundToInt()) in 15..90)
                    for (i in 1..depth) assertTrue("Unexpected bright band at $i", edge(i) <= edge(i - 1) + 2)
                    assertEquals(0, edge(depth))
                }
                val above = image.getPixel(width - 1 - inset, height / 2 - 2)
                val below = image.getPixel(width - 1 - inset, height / 2 + 2)
                for (shift in listOf(0, 8, 16)) {
                    assertTrue(abs(((above shr shift) and 255) - ((below shr shift) and 255)) <= 6)
                }
                corners.forEachIndexed { i, radius ->
                    val r = radius * density
                    val cx = if (i == 0 || i == 3) r else width - r
                    val cy = if (i < 2) r else height - r
                    val centerline = r - 1.5f * density
                    for (angle in 0..90) {
                        val radians = Math.toRadians((180 + 90 * i + angle).toDouble())
                        val x = (cx + cos(radians) * centerline).toInt()
                        val y = (cy + sin(radians) * centerline).toInt()
                        assertTrue("Corner $i at $angle°, $density", alpha(x, y) > 80)
                    }
                }
            }
        }
    }

    @Test fun previewCornersFollowAllThreeAppearanceStylesAfterResize() {
        render(358, 335, 3f) { image, canvas, rim ->
            for (radius in listOf(23f, 20f, 15f, 23f)) {
                image.eraseColor(Color.TRANSPARENT)
                rim.bounds(358f, 335f, FloatArray(4) { radius })
                rim.paint(canvas, PhonePhase.ACTIVE, 0L, true, false)
                val x = ((radius - (radius - 1) / kotlin.math.sqrt(2f)) * 3f).roundToInt()
                assertTrue(Color.alpha(image.getPixel(x, x)) > 100)
                assertEquals(0, Color.alpha(image.getPixel(0, 0)))
            }
        }
    }

    @Test fun approvalHandoffPauseAndReducedMotionFreezeTheGradient() = render(320, 580, 1f) { image, canvas, rim ->
        fun sample(time: Long, phase: PhonePhase, reduced: Boolean, dark: Boolean = false): List<Int> {
            image.eraseColor(Color.TRANSPARENT)
            rim.paint(canvas, phase, time, reduced, dark)
            return (60..520 step 4).map { image.getPixel(2, it) }
        }
        val start = sample(1L, PhonePhase.ACTIVE, false)
        val running = sample(121L, PhonePhase.ACTIVE, false)
        assertNotEquals(start, running)
        assertEquals(running, sample(250L, PhonePhase.ACTIVE, true))
        assertEquals(running, sample(8000L, PhonePhase.ACTIVE, true))
        for (phase in PhonePhase.entries.filter { it != PhonePhase.ACTIVE }) {
            val still = sample(9000L, phase, false)
            assertEquals(still, sample(9900L, phase, false))
            assertTrue(Color.alpha(still.first()) < Color.alpha(start.first()))
        }
        assertTrue(Color.alpha(sample(10000L, PhonePhase.ACTIVE, true, true).first()) < Color.alpha(start.first()))
    }

    @Test fun theCenterIsUntouchedOnLightDarkTextAndPatternedSurfaces() {
        for ((w, h) in listOf(360 to 740, 740 to 360)) render(w, h, 3f) { image, canvas, rim ->
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
            for (scene in 0..3) {
                image.eraseColor(if (scene == 1) Color.BLACK else Color.WHITE)
                if (scene == 2) {
                    for (y in 0..h step 20) for (x in 0..w step 20) {
                        val v = ((x * 9 + y * 4) / 20) % 16
                        ink.color = Color.rgb(50 + v * 10, 77 + v * 9, 119 + v * 7)
                        canvas.drawRect(x.toFloat(), y.toFloat(), x + 20f, y + 20f, ink)
                    }
                } else if (scene == 3) {
                    ink.color = Color.DKGRAY
                    for (y in 11..h step 14) canvas.drawText("Moonswell 12:36  月涌  ".repeat(10), 0f, y.toFloat(), ink)
                }
                val pixels = IntArray((image.width - 300) * (image.height - 300))
                fun center() = pixels.apply {
                    image.getPixels(this, 0, image.width - 300, 150, 150, image.width - 300, image.height - 300)
                }.contentHashCode()
                val original = center()
                rim.paint(canvas, PhonePhase.ACTIVE, 1L, true, scene == 1)
                assertEquals(original, center())
                if (InstrumentationRegistry.getArguments().getString("captureRim") == "1") {
                    val folder = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
                    File(folder, "rim-$w-$scene.png").outputStream().use {
                        assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                }
            }
        }
    }
}
