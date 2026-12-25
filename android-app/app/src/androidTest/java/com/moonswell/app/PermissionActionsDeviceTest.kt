package com.moonswell.app

import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.ui.i18n.LocalLocalizedResources
import com.moonswell.app.ui.screens.PermissionActions
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class PermissionActionsDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun nodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = buildList {
        if (root == null || root.packageName != runner.targetContext.packageName) return@buildList
        add(root)
        for (i in 0 until root.childCount) addAll(nodes(root.getChild(i)))
    }

    @Test fun largeTextWrapsTheActionsWithoutMakingHistoryScrollSideways() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            val clicks = mutableListOf<String>()
            var scale = 0f
            scenario.onActivity { host ->
                scale = host.resources.displayMetrics.density
                val config = Configuration(host.resources.configuration).apply { setLocale(Locale.US) }
                val resources = host.createConfigurationContext(config).resources
                host.setContent {
                    CompositionLocalProvider(
                        LocalDensity provides Density(scale, 2f),
                        LocalLocalizedResources provides resources,
                    ) {
                        MaterialTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Box(Modifier.width(244.dp)) {
                                    PermissionActions(true, true,
                                        refresh = { clicks.add("refresh") },
                                        revoke = { clicks.add("revoke") },
                                        history = { clicks.add("history") },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val until = SystemClock.elapsedRealtime() + 5_000
            var all: List<AccessibilityNodeInfo>
            do {
                runner.waitForIdleSync()
                all = nodes(runner.testWindowRoot())
                if (all.count { it.isClickable } == 3 && all.any { it.text?.toString() == "History" }) break
                SystemClock.sleep(48)
            } while (SystemClock.elapsedRealtime() < until)
            assertFalse(all.any { it.isScrollable })
            val buttons = all.filter { it.isClickable }
            assertEquals(3, buttons.size)
            val rects = buttons.map { Rect().also(it::getBoundsInScreen) }
            val min = (48 * scale).roundToInt()
            rects.forEachIndexed { i, rect ->
                assertTrue(rect.toString(), rect.height() >= min && rect.width() >= min)
                assertTrue(rects.take(i).none { Rect.intersects(it, rect) })
            }
            val last = buttons.single { node -> nodes(node).any { it.text?.toString() == "History" } }
            assertTrue(last.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            runner.waitForIdleSync()
            scenario.onActivity { assertEquals(listOf("history"), clicks) }
        }
    }
}
