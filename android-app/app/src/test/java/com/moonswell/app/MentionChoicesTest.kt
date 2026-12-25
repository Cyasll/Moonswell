package com.moonswell.app

import com.moonswell.app.harness.MentionDirectiveParser
import com.moonswell.app.ui.screens.MentionChoices
import org.junit.Assert.*
import org.junit.Test

class MentionChoicesTest {
    private val options = MentionDirectiveParser.BUILTIN_CAPABILITIES
    private fun choices(input: String, selected: List<String> = emptyList()) = MentionChoices(
        options, selected, MentionDirectiveParser.extractTrailingMentionQuery(input),
    )

    @Test fun anEmailOrUnmatchedWordDoesNotGetErasedWhenOpeningToolsManually() {
        for (line in listOf("contact@example.invalid", "Ask @nonexistent_test", "normal text")) {
            val menu = choices(line)
            assertFalse(menu.hasQuery)
            assertEquals(options, menu.options)
            assertEquals(line, menu.afterPick(line))
        }
    }

    @Test fun aChoiceReplacesOnlyTheActiveQueryAndCannotSelectAnExistingChip() {
        val message = "Keep @ui here and add @Phone"
        val menu = choices(message)
        assertTrue(menu.hasQuery)
        assertTrue(menu.options.any { it.id == "phone_use" })
        assertEquals("Keep @ui here and add ", menu.afterPick(message))
        val filtered = choices(message, listOf("phone_use"))
        assertFalse(filtered.options.any { it.id == "phone_use" })
        assertFalse(filtered.hasQuery)
        assertEquals(message, filtered.afterPick(message))
        assertTrue(choices("@", options.map { it.id }).options.isEmpty())
        assertEquals("", choices("@").afterPick("@"))
    }
}
