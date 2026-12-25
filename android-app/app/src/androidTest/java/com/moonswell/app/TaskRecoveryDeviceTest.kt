package com.moonswell.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.data.ChatMessage
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.MessageRole
import com.moonswell.app.harness.TaskJournal
import com.moonswell.app.harness.TaskPhase
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskRecoveryDeviceTest {
    @Test fun openingChatAfterProcessDeathOnlySurfacesItsOwnUnansweredRequest() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "recovery-fixture-${UUID.randomUUID()}.db"
        val chat = ChatSession("original", messages = listOf(ChatMessage("question", MessageRole.USER)))
        try {
            TaskJournal(context, name).use { log ->
                log.begin("first", chat.id, "local", "test", "question")
                log.update("first", TaskPhase.APPROVAL, 3, 120, 0.0, step = "device_status")
                assertNull(log.interrupted(chat))
                // A newer entry in a separate branch can share the original user message.
                log.begin("second", "copy", "local", "test", "question")
                log.update("second", TaskPhase.COMPLETE, 1, 10, 0.0)
            }
            TaskJournal(context, name).use { log ->
                val pending = requireNotNull(log.interrupted(chat))
                assertEquals("first", pending.id)
                assertEquals(TaskPhase.VERIFY, pending.phase)
                assertEquals("restart", pending.reason)
                assertEquals("device_status", pending.step)
                assertEquals(0, pending.completed)
                assertNull(log.interrupted(chat.copy(id = "copy")))
                assertNull(log.interrupted(chat.copy(messages = listOf(ChatMessage("later", MessageRole.USER)))))
                assertEquals(pending, log.interrupted(chat))
                assertTrue(log.audit(chat.id).isEmpty())
                log.clear(chat.id)
                assertNull(log.interrupted(chat))
                assertEquals("second", log.recent().single().id)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
