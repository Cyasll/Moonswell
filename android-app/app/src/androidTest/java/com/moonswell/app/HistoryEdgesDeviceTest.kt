package com.moonswell.app

import android.graphics.Bitmap
import android.graphics.Color as Pixel
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.moonswell.app.ui.screens.historyEdges
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class HistoryEdgesDeviceTest {
    @Test fun plainAndTransparentEdgesRevealTheBackdropWithoutChangingTheMiddle() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            val placed = CountDownLatch(1)
            lateinit var window: Window
            lateinit var bounds: Rect
            scenario.onActivity { activity ->
                window = activity.window
                activity.setContent {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Row(Modifier.size(240.dp, 180.dp).background(Color.Blue)
                            .onGloballyPositioned {
                                val box = it.boundsInWindow()
                                bounds = Rect(box.left.roundToInt(), box.top.roundToInt(),
                                    box.right.roundToInt(), box.bottom.roundToInt())
                                placed.countDown()
                            }) {
                            for (compact in listOf(false, true)) {
                                for (base in listOf(Color.Blue, Color.Unspecified)) {
                                    Box(Modifier.weight(1f).fillMaxHeight()
                                        .historyEdges(compact, base).background(Color.Red))
                                }
                            }
                        }
                    }
                }
            }
            assertTrue(placed.await(5, TimeUnit.SECONDS))
            val bitmap = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
            try {
                val deadline = SystemClock.elapsedRealtime() + 5_000
                val w = bitmap.width
                val h = bitmap.height
                val centers = listOf(w / 8, 3 * w / 8, 5 * w / 8, 7 * w / 8)
                val firstCenter = centers.first()
                var frameReady: Boolean
                var status: Int
                var firstSample: Int? = null
                do {
                    val done = CountDownLatch(1)
                    status = PixelCopy.ERROR_UNKNOWN
                    PixelCopy.request(window, Rect(bounds), bitmap, {
                        status = it
                        done.countDown()
                    }, Handler(Looper.getMainLooper()))
                    assertTrue(done.await(3, TimeUnit.SECONDS))
                    // A white launch frame also has a red channel of 255. Wait for the red
                    // swatches in all four centers without using the edges under test.
                    if (status == PixelCopy.SUCCESS && firstSample == null) {
                        firstSample = bitmap.getPixel(firstCenter, h / 2)
                    }
                    frameReady = status == PixelCopy.SUCCESS && centers.all {
                        val color = bitmap.getPixel(it, h / 2)
                        Pixel.red(color) > 245 && Pixel.green(color) < 10 && Pixel.blue(color) < 10
                    }
                    if (frameReady) break
                    SystemClock.sleep(60)
                } while (SystemClock.elapsedRealtime() < deadline)
                assertTrue("PixelCopy status=$status, center=${bitmap.getPixel(firstCenter, h / 2)}", frameReady)
                android.util.Log.d("HistoryEdgesTest", "first center sample=$firstSample")
                for (x in centers) {
                    for (y in listOf(0, h - 1)) {
                        val color = bitmap.getPixel(x, y)
                        assertTrue("edge $x,$y = $color", Pixel.blue(color) > 220 && Pixel.red(color) < 40)
                    }
                    for (y in listOf(h / 8, h / 2, h * 7 / 8)) {
                        assertTrue(Pixel.red(bitmap.getPixel(x, y)) > 245)
                        assertTrue(Pixel.blue(bitmap.getPixel(x, y)) < 10)
                    }
                }
                for ((flat, mask) in centers.chunked(2)) {
                    for (y in 0 until h) {
                        val a = bitmap.getPixel(flat, y)
                        val b = bitmap.getPixel(mask, y)
                        assertEquals(Pixel.red(a).toDouble(), Pixel.red(b).toDouble(), 5.0)
                        assertEquals(Pixel.blue(a).toDouble(), Pixel.blue(b).toDouble(), 5.0)
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
    }
}
