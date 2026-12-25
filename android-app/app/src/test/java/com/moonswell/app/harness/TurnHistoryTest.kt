package com.moonswell.app.harness

import com.moonswell.app.data.ToolCallRecord
import org.junit.Assert.*
import org.junit.Test

class TurnHistoryTest {
    @Test fun hundredsOfRoundsKeepPairsAndDropOldImagesAndTrees() {
        val history = mutableListOf(WireMessage("user","Original objective"))
        val window = TurnHistory(history.size)
        val records = mutableListOf<ToolCallRecord>()
        repeat(315) { i ->
            val id = "tool$i"
            val call = WireToolCall(id,"phone_ui_tree","{}")
            records.add(ToolCallRecord(id,call.name,"{}"))
            history.add(WireMessage("assistant", toolCalls = listOf(call)))
            history.add(WireMessage("tool","""{"elements":"snapshot$i"}""",toolCallId = id, toolName = call.name))
            history.add(WireMessage("user",images = listOf(WireImageAttachment("image/jpeg","photo$i"))))
            window.trim(history, records)
            assertTrue(history.size <= 68)
        }
        assertEquals("Original objective",history.first().content)
        assertTrue(history[1].content.contains("phone_ui_tree/completed="))
        assertEquals(2,history.sumOf { it.images.size })
        assertEquals(3,history.count { it.content.contains("snapshot") })
        assertEquals("photo314",history.last().images.single().base64Data)
        history.forEachIndexed { index, msg ->
            if (msg.role == "tool") assertEquals(history[index-1].toolCalls.single().id, msg.toolCallId)
        }
    }
}
