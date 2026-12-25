package com.moonswell.app.harness

import com.moonswell.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TaskRecoveryTest {
    private val task = TaskSummary("turn","a",TaskPhase.VERIFY,"phone_tap_text",2,1,"m","device",3,1400,0.0,"restart","question")
    private val chat = ChatSession("a",messages = listOf(ChatMessage("question", MessageRole.USER)))

    @Test fun draftMayOnlyResumeTheExactInterruptedConversationTip() {
        assertTrue(task.canContinue(chat))
        assertTrue(task.canContinue(chat.copy(messages = chat.messages + ChatMessage("turn", MessageRole.ASSISTANT))))
        assertFalse(task.canContinue(chat.copy(id = "new_branch")))
        assertFalse(task.canContinue(chat.copy(isReadOnly = true)))
        assertFalse(task.canContinue(chat.copy(trashedAtMs = 7L)))
        assertFalse(task.canContinue(chat.copy(messages = chat.messages + ChatMessage("later",MessageRole.USER))))
        assertFalse(task.copy(phase = TaskPhase.APPROVAL).canContinue(chat))
        assertFalse(task.copy(phase = TaskPhase.COMPLETE).canContinue(chat))
        assertFalse(task.copy(anchor = "").canContinue(chat))
    }

    @Test fun onlyAnUnansweredQuestionInTheCorrectSessionOffersInlineRecovery() {
        assertTrue(task.interruptedAt(chat))
        assertFalse(task.interruptedAt(chat.copy(id = "another")))
        assertFalse(task.interruptedAt(chat.copy(isReadOnly = true)))
        assertFalse(task.interruptedAt(chat.copy(trashedAtMs = 1L)))
        assertFalse(task.interruptedAt(chat.copy(messages = emptyList())))
        assertFalse(task.interruptedAt(chat.copy(messages = chat.messages + ChatMessage("turn", MessageRole.ASSISTANT))))
        assertFalse(task.interruptedAt(chat.copy(messages = chat.messages + ChatMessage("after", MessageRole.USER))))
        assertFalse(task.interruptedAt(chat.copy(messages = listOf(ChatMessage("question", MessageRole.ASSISTANT)))))
        assertFalse(task.copy(reason = "uncertain").interruptedAt(chat))
        assertFalse(task.copy(phase = TaskPhase.COMPLETE).interruptedAt(chat))
        assertFalse(task.copy(phase = TaskPhase.APPROVAL).interruptedAt(chat))
    }

    @Test fun aLockedPhoneStopsBeforeTheNextPaidRequest() = runBlocking {
        val task = TurnControl("screen", ExecutionLimits(unlimited = true))
        task.beforeRequest(1)
        var locked = false
        task.phoneCheckpoint = { if (locked) throw kotlinx.coroutines.CancellationException("locked") }
        task.beforeRequest(2)
        locked = true
        task.pause(HoldReason.USER)
        task.resume()
        val error = runCatching { task.beforeRequest(3) }.exceptionOrNull()
        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertEquals(2, task.round)
    }

    @Test fun timeLimitIncludesPausesAndDoesNotWrapLargeInputs() = runBlocking {
        var clock = 100L
        val control = TurnControl("time", ExecutionLimits(minutes = 1)) { clock }
        assertEquals(60_000L, control.remainingMs())
        control.pause(HoldReason.USER)
        clock += 61_000_000_000
        control.resume()
        val error = runCatching { control.awaitReady() }.exceptionOrNull()
        assertEquals("time", (error as RequestLimit).kind)
        assertEquals(0L, control.remainingMs())
        assertNull(TurnControl("unlimited",ExecutionLimits()).remainingMs())
        assertTrue(TurnControl("max", ExecutionLimits(minutes = Int.MAX_VALUE)).remainingMs()!! > Int.MAX_VALUE)
    }
}
