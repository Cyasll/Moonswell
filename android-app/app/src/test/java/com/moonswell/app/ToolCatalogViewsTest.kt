package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.harness.ToolCatalogViews
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ToolCatalogViewsTest {
    private fun query(value: String) = buildJsonObject { put("query", value) }
    private fun count(value: JsonObject) = value.getValue("count").jsonPrimitive.int

    @Test fun listingCannotRevealOrProbeConversationBodies() {
        val conversation = ChatSession(
            "s", title = "Work", messages = listOf(ChatMessage("m", MessageRole.USER, "hidden text")),
        )
        val records = listOf(conversation, conversation.copy(id = "trash", trashedAtMs = 1))
        val result = ToolCatalogViews.sessions(records, query("work"))
        assertEquals(1, count(result))
        assertFalse(result.toString().contains("hidden"))
        assertFalse(result.toString().contains("trash"))
        assertEquals(0, count(ToolCatalogViews.sessions(records, query("hidden"))))
    }

    @Test fun directoryCanSearchTagsButCannotRevealOrProbeMemoryBodies() {
        val memory = WorkspaceDocsState(
            memoryCards = listOf(MemoryCard("id", "One", tags = listOf("Test"), content = "private")),
            outgoingLinks = mapOf("id" to listOf("other")),
        )
        val result = ToolCatalogViews.memories(memory, query("test"))
        assertEquals(1, count(result))
        assertTrue(result.toString().contains("other"))
        assertFalse(result.toString().contains("private"))
        assertEquals(0, count(ToolCatalogViews.memories(memory, query("private"))))
    }

    @Test fun pluginInventoryNeverIncludesConnectionMaterial() {
        val sample = ManagedMcpArchive("repo", "example/plugin", "https://example.org/private", "Display",
            localArchiveDir = "/private", archivedFiles = listOf("private.json"),
            termuxBridgeCommand = "private", cloudBridgeCommand = "private", stdioCommand = "private",
            detectedEndpointUrl = "https://example.org?token=private")
        val list = ToolCatalogViews.archives(listOf(sample))
        assertTrue(list.toString().contains("example/plugin"))
        assertFalse(list.toString().contains("private"))
        assertFalse(ToolCatalogViews.archive(sample, "ok").toString().contains("private"))
    }
}
