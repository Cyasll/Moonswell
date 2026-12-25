package com.moonswell.app

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.ui.components.ChoiceGroup
import com.moonswell.app.ui.components.FloatingNavDock
import com.moonswell.app.ui.components.NavDockDestination
import com.moonswell.app.ui.screens.DocumentCardLayout
import com.moonswell.app.ui.screens.DocumentHeading
import com.moonswell.app.ui.theme.LocalHapticsEnabled
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class NavigationStyleDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    // Compose exposes text and icons as children. The enclosing tab owns the geometry
    // and the selected tab is no longer reported as clickable by accessibility.
    private fun find(
        node: AccessibilityNodeInfo?, name: String, owner: AccessibilityNodeInfo? = null,
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        val target = if (node.isClickable || node.isSelected) node else owner
        if (node.text?.toString() == name || node.contentDescription?.toString() == name) return target
        for (i in 0 until node.childCount) find(node.getChild(i), name, target)?.let { return it }
        return null
    }

    private fun action(name: String, selected: Boolean? = null): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5000
        do {
            runner.waitForIdleSync()
            val n = find(runner.testWindowRoot(), name)
            if (n != null && (selected == null || selected == n.isSelected)) return n
            SystemClock.sleep(40)
        } while (SystemClock.uptimeMillis() < deadline)
        error("No matching action: $name ($selected)")
    }

    private fun bounds(name: String) = Rect().also(action(name)::getBoundsInScreen)

    // Read one tree for the whole dock. Accessibility can cache a child from an
    // earlier animation frame even after the selected state has changed.
    private fun settledDock(tabs: List<String>, selected: String): List<Rect> {
        val deadline = SystemClock.uptimeMillis() + 5000
        var previous = emptyList<Rect>()
        var stableSince = 0L
        do {
            runner.waitForIdleSync()
            val root = runner.testWindowRoot()
            val current = tabs.mapNotNull { name ->
                val tab = find(root, name) ?: return@mapNotNull null
                if (!tab.refresh() || tab.isSelected != (name == selected)) return@mapNotNull null
                Rect().also(tab::getBoundsInScreen)
            }
            val now = SystemClock.uptimeMillis()
            if (current != previous || current.size != tabs.size) {
                previous = current
                stableSince = now
            } else if (now - stableSince >= 160L) return current
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Dock did not settle on $selected. Last bounds $previous")
    }

    @Test fun memoryAndDocumentHeadingsShareAnActionEdge() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                host.setContent {
                    MaterialTheme {
                        Column(Modifier.fillMaxSize().statusBarsPadding().padding(14.dp)) {
                            DocumentHeading(Icons.Rounded.Memory, "记忆卡片", "新建记忆", "3 张卡片 · 1 条关联") {}
                            DocumentHeading(Icons.Rounded.Description, "指令文档 (2)", "新建指令") {}
                        }
                    }
                }
            }
            val a = bounds("新建记忆")
            val b = bounds("新建指令")
            assertTrue(abs(a.right - b.right) <= 1)
            assertTrue(a.bottom <= b.top)
        }
    }

    @Test fun narrowInstructionRowsPutBothActionsBelowTheFileName() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            var px = 1f
            scenario.onActivity { host ->
                px = host.resources.displayMetrics.density
                host.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(px, 1.5f)) {
                        MaterialTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(280.dp)) {
                                    DocumentCardLayout(summary = {
                                        Text("AGENTS_CUSTOM.md", Modifier.fillMaxWidth().clickable {})
                                    }) {
                                        IconButton(onClick = {}, modifier = Modifier.size(48.dp)) { Text("A") }
                                        IconButton(onClick = {}, modifier = Modifier.size(48.dp)) { Text("B") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val title = bounds("AGENTS_CUSTOM.md")
            val star = bounds("A")
            val delete = bounds("B")
            assertTrue(title.bottom <= star.top && title.bottom <= delete.top)
            assertTrue(star.right <= delete.left && abs(delete.right - title.right) <= 1)
            assertTrue(star.width() >= 48 * px - 1 && delete.width() >= 48 * px - 1)
        }
    }

    @Test fun largeLabelsWrapWithoutLosingSelectionOrTouchArea() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            val labels = listOf("Skills", "MCP tools", "Memory & instructions")
            var px = 1f
            scenario.onActivity { host ->
                px = host.resources.displayMetrics.density
                host.setContent {
                    var index by remember { mutableIntStateOf(0) }
                    CompositionLocalProvider(LocalDensity provides Density(px, 1.7f)) {
                        MaterialTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(252.dp)) { ChoiceGroup(labels, index) { index = it } }
                            }
                        }
                    }
                }
            }
            val rects = labels.map(::bounds)
            assertTrue(rects.all { it.height() >= 48 * px - 1 })
            assertTrue(rects.zipWithNext().all { (a, b) -> a.bottom <= b.top })
            assertTrue(action(labels.last(), false).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            action(labels.last(), true)
            action(labels.first(), false)
        }
    }

    @Test fun switchingTabsKeepsTheBarCentredAndOnlyExpandsTheSelectedItem() {
        val tabs = listOf("对话", "用量", "插件", "密钥", "设置")
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            var px = 1f
            scenario.onActivity { host ->
                px = host.resources.displayMetrics.density
                host.setContent {
                    var current by remember { mutableStateOf(tabs.first()) }
                    CompositionLocalProvider(LocalHapticsEnabled provides false, LocalDensity provides Density(px, 1f)) {
                        MaterialTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                FloatingNavDock(tabs.map {
                                    NavDockDestination(it, it, Icons.Rounded.Memory, Icons.Rounded.Description)
                                }, current, applyNavigationBarsPadding = false) { current = it.route }
                            }
                        }
                    }
                }
            }
            val initial = settledDock(tabs, tabs.first())
            assertTrue(action(tabs.last(), false).performAction(AccessibilityNodeInfo.ACTION_CLICK))
            action(tabs.last(), true)
            val changed = settledDock(tabs, tabs.last())
            assertTrue(changed.all { it.width() >= 48 * px - 1 && it.height() >= 48 * px - 1 })
            assertTrue("Overlapping actions: $changed", changed.zipWithNext().all { (a, b) -> a.right <= b.left })
            assertTrue(abs(initial.first().left - changed.first().left) <= 1)
            assertTrue(abs(initial.last().right - changed.last().right) <= 1)
            if (initial.first().width() > initial.last().width()) {
                assertTrue(changed.last().width() > changed.first().width())
            }
        }
    }
}
