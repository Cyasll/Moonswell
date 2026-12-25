package com.moonswell.app

import com.moonswell.app.ui.components.LocalChangePrompt
import org.junit.Assert.*
import org.junit.Test

class LocalChangePromptTest {
    @Test fun cancellationStaleClicksAndDoubleConfirmationNeverReplayAChange() {
        val prompt = LocalChangePrompt()
        var changes = 0
        prompt.ask("key", R.string.delete_key_effect) { changes++ }
        val key = requireNotNull(prompt.pending)
        prompt.finish(key, confirmed = false)
        assertNull(prompt.pending)
        prompt.ask("memory", R.string.delete_memory_effect) { changes += 10 }
        val memory = requireNotNull(prompt.pending)
        prompt.ask("other", R.string.delete_skill_effect) { changes += 100 }
        prompt.finish(key, confirmed = true)
        assertSame(memory, prompt.pending)
        assertEquals(0, changes)
        prompt.finish(memory, confirmed = true)
        prompt.finish(memory, confirmed = true)
        assertNull(prompt.pending)
        assertEquals(10, changes)
    }
}
