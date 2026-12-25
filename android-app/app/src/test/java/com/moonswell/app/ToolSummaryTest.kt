package com.moonswell.app

import com.moonswell.app.data.ToolCallRecord
import com.moonswell.app.ui.screens.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolSummaryTest {
    @Test fun onlyCompletedToolsContributeOneOutcomeEach() {
        val ok = ToolCallRecord("1", "local", "{}")
        val error = ok.copy(isError = true)
        val tools = listOf(ok, error, error.copy(deniedByUser = true),
            error.copy(needsVerification = true), error.copy(running = true), error.copy(awaitingApproval = true))
        assertEquals(ToolSummary(6, 1, 1, 1), summarizeTools(tools))
        assertEquals(ToolSummary(0, 0, 0, 0), summarizeTools(emptyList()))
        assertEquals(ToolSummary(300, 0, 0, 0), summarizeTools(List(300) { ok }))
    }

    @Test fun durationsRoundBeforeMinuteAndHourBoundaries() {
        assertEquals(0L, roundedSeconds(0))
        assertEquals(59L, roundedSeconds(59_499))
        assertEquals(60L, roundedSeconds(59_500))
        assertEquals(126L, roundedSeconds(125_600))
        assertEquals(3600L, roundedSeconds(3_599_600))
        assertEquals(9_223_372_036_854_776L, roundedSeconds(Long.MAX_VALUE))
    }
}
