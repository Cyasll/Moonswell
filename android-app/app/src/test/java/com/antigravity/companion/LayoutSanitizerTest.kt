package com.antigravity.companion

import com.antigravity.companion.data.DockTabId
import com.antigravity.companion.data.LayoutConfig
import com.antigravity.companion.data.LayoutSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutSanitizerTest {

    @Test
    fun requiredDockTabsCanNeverBeHidden() {
        val cfg = LayoutConfig(
            hiddenDockTabs = setOf(DockTabId.WORKSPACE, DockTabId.STATS, DockTabId.PLUGINS, DockTabId.SETTINGS),
        )
        assertTrue(DockTabId.WORKSPACE in cfg.visibleDockTabs)
        assertTrue(DockTabId.SETTINGS in cfg.visibleDockTabs)
        assertFalse(DockTabId.STATS in cfg.visibleDockTabs)
        assertFalse(DockTabId.PLUGINS in cfg.visibleDockTabs)
    }

    @Test
    fun dockOrderRoundTripPreservesOrderAndFillsMissingTabs() {
        val encoded = LayoutSanitizer.encodeDockOrder(listOf(DockTabId.SETTINGS, DockTabId.STATS, DockTabId.KEYS))
        val decoded = LayoutSanitizer.decodeDockOrder(encoded)
        assertEquals(DockTabId.SETTINGS, decoded[0])
        assertEquals(DockTabId.STATS, decoded[1])
        assertEquals(DockTabId.KEYS, decoded[2])
        assertEquals(DockTabId.entries.size, decoded.size)
    }

    @Test
    fun moveItemReordersByTargetIndexAndIgnoresOutOfBounds() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), LayoutSanitizer.moveItem(list, 1, 0))
        assertEquals(listOf("b", "c", "d", "a"), LayoutSanitizer.moveItem(list, 0, 3))
        assertEquals(list, LayoutSanitizer.moveItem(list, 0, -1))
        assertEquals(list, LayoutSanitizer.moveItem(list, 2, 10))
        assertEquals(list, LayoutSanitizer.moveItem(list, 1, 1))
    }
}
