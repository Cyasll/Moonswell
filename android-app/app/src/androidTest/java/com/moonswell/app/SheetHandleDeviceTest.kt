package com.moonswell.app

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.ui.components.MoonswellBottomSheet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SheetHandleDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val density = runner.targetContext.resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).roundToInt()
    private fun bounds(n: AccessibilityNodeInfo) = Rect().also(n::getBoundsInScreen)

    private fun handle(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null || n.packageName != runner.targetContext.packageName) return null
        // The scrim and all test rows span the width. Only the handle is compact.
        if (n.isClickable && bounds(n).width() in 1..dp(96)) return n
        for (i in 0 until n.childCount) handle(n.getChild(i))?.let { return it }
        return null
    }

    private fun awaitHandle(): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 5_000
        var last: Rect? = null
        do {
            runner.waitForIdleSync()
            handle(runner.testWindowRoot())?.takeIf { it.refresh() }?.let {
                val r = bounds(it)
                if (r.width() >= dp(48) && r.height() >= dp(48) && r == last) return it
                last = r
            }
            SystemClock.sleep(90)
        } while (SystemClock.elapsedRealtime() < end)
        error("Expected a full sheet handle. Last bounds $last")
    }

    @Test fun clippedRowsLeaveTheEntireHandleAvailableForDismissal() {
        val scroll = ScrollState(0)
        val dismissed = CountDownLatch(1)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        MoonswellBottomSheet(onDismissRequest = { dismissed.countDown() }) {
                            Column(Modifier.fillMaxWidth().clipToBounds().verticalScroll(scroll)) {
                                repeat(20) { i ->
                                    Text("row $i", Modifier.fillMaxWidth().height(96.dp).clickable {})
                                }
                            }
                        }
                    }
                }
            }
            val before = bounds(awaitHandle())
            scenario.onActivity { scroll.dispatchRawDelta(dp(120).toFloat()) }
            assertEquals(dp(120), scroll.value)
            runner.waitForIdleSync()
            val after = awaitHandle()
            assertEquals(before, bounds(after))
            assertTrue(after.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            assertTrue(dismissed.await(5, TimeUnit.SECONDS))
        }
    }
}
