package com.moonswell.app

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.ui.screens.PreferenceSwitch
import com.moonswell.app.ui.theme.LocalHapticsEnabled
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class PreferenceSwitchDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun switches(n: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = buildList {
        if (n == null || n.packageName != runner.targetContext.packageName) return@buildList
        if (n.isClickable && n.isCheckable) add(n)
        for (i in 0 until n.childCount) addAll(switches(n.getChild(i)))
    }

    private fun row(checked: Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 5_000
        do {
            runner.waitForIdleSync()
            val info = switches(runner.testWindowRoot()).singleOrNull()
            if (info != null && info.isChecked == checked) return info
            SystemClock.sleep(48)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Expected a single switch reporting $checked")
    }

    @Test fun labelSwitchAndAccessibilityUseOneActionEvenAtLargeText() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            var enabled by mutableStateOf(false)
            val changes = mutableListOf<Boolean>()
            var px = 0f
            scenario.onActivity { activity ->
                px = activity.resources.displayMetrics.density
                activity.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(px, 2f), LocalHapticsEnabled provides false) {
                        MaterialTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(250.dp)) {
                                    PreferenceSwitch("No round limit", enabled) {
                                        enabled = it
                                        changes.add(it)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val bounds = Rect().also(row(false)::getBoundsInScreen)
            assertTrue(bounds.width() >= (249 * px).roundToInt())
            assertTrue(bounds.height() >= (48 * px).roundToInt())
            fun press(x: Float, cancelled: Boolean = false) {
                val start = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN,
                        if (cancelled) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP)) {
                    scenario.onActivity { host ->
                        val offset = IntArray(2)
                        host.window.decorView.getLocationOnScreen(offset)
                        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x - offset[0],
                            bounds.exactCenterY() - offset[1], 0)
                        event.source = InputDevice.SOURCE_TOUCHSCREEN
                        try { host.dispatchTouchEvent(event) } finally { event.recycle() }
                    }
                    SystemClock.sleep(45)
                }
                runner.waitForIdleSync()
            }
            press(bounds.left + 18 * px, cancelled = true)
            assertTrue(changes.isEmpty())
            press(bounds.left + 18 * px)
            row(true)
            assertEquals(listOf(true), changes)
            press(bounds.right - 20 * px)
            assertTrue(row(false).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            row(true)
            assertEquals(listOf(true, false, true), changes)
        }
    }
}
