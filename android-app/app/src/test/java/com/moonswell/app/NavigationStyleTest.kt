package com.moonswell.app

import androidx.compose.ui.unit.dp
import com.moonswell.app.data.ThemePreset
import com.moonswell.app.ui.components.*
import com.moonswell.app.ui.theme.OklchColorEngine
import com.moonswell.app.ui.theme.ProviderThemes
import org.junit.Assert.*
import org.junit.Test

class NavigationStyleTest {
    @Test fun monochromePillStaysDistinctWithoutWeakeningTextContrast() {
        for (dark in listOf(true, false)) for (amoled in listOf(true, false)) {
            val scheme = ProviderThemes.colorSchemeFor(ThemePreset.OPENAI_MONO, dark, amoled)!!
            val fill = dockSelectionColor(scheme)
            assertTrue(OklchColorEngine.contrastRatio(fill, scheme.surfaceContainerHigh) >= 1.25f)
            assertTrue(OklchColorEngine.contrastRatio(fill, scheme.onSurface) >= 4.5f)
        }
    }

    @Test fun fiveDestinationsStayCompactAndKeepTheirTouchAreaWhenTheWindowNarrows() {
        val labels = listOf(28.dp, 27.dp, 27.dp, 26.dp, 27.dp)
        val base = dockTarget * 5 + 20.dp
        assertEquals(38.dp, dockExpansion(406.dp, labels, 18.dp, false))
        assertEquals(0.dp, dockExpansion(406.dp, labels, 18.dp, true))
        assertEquals(0.dp, dockExpansion(406.dp, labels, 37.dp, false))
        for (width in 240..500) {
            val extra = dockExpansion(width.dp, labels, 18.dp, false)
            assertTrue(extra == 0.dp || base + extra <= width.dp)
        }
        assertEquals(48.dp, dockTarget)
        assertEquals(62.dp, dockHeight)
    }

    @Test fun longLabelsWrapAsWholeTargetsAndDoNotMoveTheIndicatorIntoAnotherRow() {
        assertEquals(3, choiceColumns(330.dp, listOf(65.dp, 97.dp, 115.dp)))
        assertEquals(1, choiceColumns(245.dp, listOf(65.dp, 97.dp, 115.dp)))
        assertEquals(2, choiceColumns(245.dp, listOf(77.dp, 89.dp, 98.dp, 91.dp)))
        assertEquals(1, choiceColumns(165.dp, listOf(77.dp, 89.dp, 98.dp, 91.dp)))
    }
}
