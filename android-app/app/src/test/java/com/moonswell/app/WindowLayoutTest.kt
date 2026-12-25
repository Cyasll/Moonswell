package com.moonswell.app

import com.moonswell.app.ui.components.*
import org.junit.Assert.*
import org.junit.Test

class WindowLayoutTest {
    @Test fun lowerSplitPaneReservesTheRemainingKeyboardStripOnlyForASmallOverlap() {
        // Pixel 9 Pro, Android 16. Moved pane ends at y=1867, Gboard starts at y=1848.
        val remainder = 1867 - 1848
        val dock = 62 * 3
        assertTrue(splitImeLeavesDockVisible(0, remainder, dock))
        assertTrue(splitImeLeavesDockVisible(remainder, 0, dock))
        assertFalse(splitImeLeavesDockVisible(0, 1008, dock))
        assertFalse(splitImeLeavesDockVisible(1008, 0, dock))
        assertFalse(splitImeLeavesDockVisible(remainder, dock, dock))
    }

    @Test fun smallWindowsDoNotSpendChatSpaceOnADuplicateSidebar() {
        assertFalse(appWindow(599, 700, true, null).rail)
        assertTrue(appWindow(600, 500, true, null).rail)
        assertFalse(appWindow(839, 760, true, null).permanent)
        assertTrue(appWindow(840, 760, true, null).permanent)
        assertFalse(appWindow(910, 370, true, null).permanent)
        assertFalse(appWindow(912, 620, false, null).permanent)
    }

    @Test fun separatingHingesNeverBisectActionTargets() {
        val book = Hinge(true, 452, 468)
        val chat = appWindow(910, 680, true, book)
        assertEquals(446, chat.sidebar + 72)
        assertEquals(28, chat.gutter)
        assertEquals(436, chat.chatWidth)
        val settings = appWindow(910, 680, false, book)
        assertEquals(446, settings.width)
        assertFalse(settings.rail)
        val uneven = appWindow(1030, 680, true, Hinge(true, 200, 224))
        assertEquals(230, uneven.start)
        assertEquals(800, uneven.width)
        assertFalse(uneven.permanent)
        val tabletop = appWindow(1040, 790, true, Hinge(false, 390, 400))
        assertEquals(384, tabletop.height)
        assertFalse(tabletop.permanent)
        assertEquals(0, tabletop.top)
        assertEquals(258, appWindow(1000, 770, false, Hinge(false, 250, 252)).top)
    }
}
