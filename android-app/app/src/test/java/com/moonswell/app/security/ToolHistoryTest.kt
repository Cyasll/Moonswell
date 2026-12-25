package com.moonswell.app.security

import com.moonswell.app.data.ToolCallRecord
import org.junit.Assert.*
import org.junit.Test

class ToolHistoryTest {
    @Test fun keepOnlyWhitelistedControlsAndOrigin() {
        val raw = """{"x":42,"y":"secret","url":"https://foo:secret@example.org:8443/a?token=secret","query":"secret","body":{"x":"secret"},"action":"secret"}"""
        val record = ToolCallRecord("a","web_fetch_page", raw, "secret", problem = "secret")
        val history = ToolHistory.compact(record)
        assertEquals("""{"x":42,"url":"https://example.org:8443"}""", history.argumentsJson)
        assertEquals(6, history.resultChars)
        assertNull(history.resultText)
        assertFalse(history.toString().contains("secret"))
        assertEquals(history, ToolHistory.compact(history))
    }

    @Test fun opaqueAndOversizeArgumentsAreNotRetained() {
        for (value in listOf("invalid", "[]", "null", """{"x":1,"text":"${"z".repeat(70_000)}"}""")) {
            assertEquals("{}", ToolHistory.arguments(value))
        }
    }
}
