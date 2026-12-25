package com.moonswell.app

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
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
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.ThinkingLevelSlider
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.MoonswellMotion
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise the shipped Compose control via Android input and the platform accessibility tree.
 * The empty activity comes from ui-test-manifest. No model, vault or accessibility grant is used. */
@RunWith(AndroidJUnit4::class)
class SliderInputDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val changes = CopyOnWriteArrayList<String>()
    private data class Sample(val style: ArtworkStyle, val count: Int, val selected: Int)
    private val sample = mutableStateOf(Sample(ArtworkStyle.MOONSWELL, 3, 0))

    private fun find(node: AccessibilityNodeInfo?, check: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null || node.packageName != runner.targetContext.packageName) return null
        if (check(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), check)?.let { return it }
        return null
    }

    private fun waitFor(check: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 5_000
        do {
            runner.waitForIdleSync()
            find(runner.testWindowRoot(), check)?.let { if (it.refresh() && check(it)) return it }
            SystemClock.sleep(45)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Expected slider semantics for ${sample.value}, callbacks=$changes")
    }

    private fun slider(index: Int): AccessibilityNodeInfo {
        val count = sample.value.count
        return waitFor {
            val range = it.rangeInfo
            range != null && range.current == index.toFloat() && range.max == (count - 1).toFloat() &&
                !it.stateDescription.isNullOrBlank()
        }
    }

    private fun progress(node: AccessibilityNodeInfo, index: Int) {
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id
        assertTrue(node.actionList.any { it.id == action })
        assertTrue(node.performAction(action, Bundle().apply {
            putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, index.toFloat())
        }))
    }

    private fun ActivityScenario<ComponentActivity>.key(code: Int) {
        onActivity { activity ->
            for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                activity.dispatchKeyEvent(KeyEvent(action, code))
        }
    }

    private fun ActivityScenario<ComponentActivity>.touch(rect: Rect, drag: Boolean, cancel: Boolean) {
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float) {
            onActivity { activity ->
                val offset = IntArray(2)
                activity.window.decorView.getLocationOnScreen(offset)
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x - offset[0],
                    rect.exactCenterY() - offset[1], 0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try { activity.dispatchTouchEvent(event) } finally { event.recycle() }
            }
            SystemClock.sleep(36)
        }
        val end = rect.right - .05f * rect.width()
        send(MotionEvent.ACTION_DOWN, if (drag) rect.left + .05f * rect.width() else end)
        if (drag) {
            send(MotionEvent.ACTION_MOVE, rect.exactCenterX())
            send(MotionEvent.ACTION_MOVE, end)
            runner.waitForIdleSync()
            assertTrue("Dragging must only preview", changes.isEmpty())
        }
        send(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, end)
        runner.waitForIdleSync()
    }

    private fun withSlider(run: ActivityScenario<ComponentActivity>.() -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val inputs by sample
                    val tiers = remember(inputs.count) { List(inputs.count) { level ->
                        ThinkingTier("qa$level", "Tier $level extended", "wire$level")
                    } }
                    MaterialTheme {
                        CompositionLocalProvider(LocalMoonswellMotion provides MoonswellMotion.from(MotionStyle.REDUCED)) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ThinkingLevelSlider(tiers, tiers[inputs.selected], { t, i ->
                                    changes += t.wireValue
                                    sample.value = inputs.copy(selected = i)
                                }, style = inputs.style, modifier = Modifier.width(310.dp))
                            }
                        }
                    }
                }
            }
            run.invoke(scenario)
        }
    }

    @Test fun gesturesCancelAndCommitOnlyOnceOnEveryStyle() = withSlider {
        for (style in ArtworkStyle.entries) {
            for (count in listOf(3, 5, 6, 8)) {
                onActivity { sample.value = Sample(style, count, 0) }
                val rect = Rect().also { slider(0).getBoundsInScreen(it) }
                changes.clear()
                touch(rect, drag = true, cancel = true)
                slider(0)
                assertTrue("Cancellation must preserve the selection", changes.isEmpty())
                touch(rect, drag = true, cancel = false)
                slider(count - 1)
                assertEquals(listOf("wire${count - 1}"), changes)
                progress(slider(count - 1), 0)
                slider(0)
                assertEquals(listOf("wire${count - 1}", "wire0"), changes)
                changes.clear()
                touch(rect, drag = false, cancel = false)
                slider(count - 1)
                assertEquals(listOf("wire${count - 1}"), changes)
            }
        }
    }

    @Test fun platformFocusAndKeyboardMatchTheAccessibleRange() = withSlider {
        for (style in ArtworkStyle.entries) {
            onActivity { sample.value = Sample(style, 5, 0) }
            val node = slider(0)
            if (!node.isFocused) assertTrue("Input focus", node.performAction(AccessibilityNodeInfo.ACTION_FOCUS))
            changes.clear()
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            slider(1)
            key(KeyEvent.KEYCODE_MOVE_END)
            slider(4)
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            slider(4)
            key(KeyEvent.KEYCODE_MOVE_HOME)
            slider(0)
            assertEquals(listOf("wire1", "wire4", "wire0"), changes)
        }
        onActivity { sample.value = Sample(ArtworkStyle.MOONSWELL, 1, 0) }
        // The first radio label already exists in the previous composition. Wait for the
        // fixed-model explanation before checking that no adjustable node remains.
        val fixed = runner.targetContext.getString(R.string.slider_fixed, "Tier 0 extended")
        waitFor { it.text?.toString() == fixed }
        assertNull(find(runner.testWindowRoot()) { it.rangeInfo != null })
    }
}
