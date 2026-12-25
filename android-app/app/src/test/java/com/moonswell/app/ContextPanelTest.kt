package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import org.junit.Assert.*
import org.junit.Test

class ContextPanelTest {
    @Test fun capacityUsesTheWholeWindowAndDoesNotHideOverflow() {
        val b = com.moonswell.app.data.ContextBreakdown(contextWindow = 128_000, historyTokens = 15_360)
        assertEquals(12, b.estimatedPercent)
        assertEquals(.12f, b.usageRatio, .0001f)
        assertEquals(0, b.copy(historyTokens = 0).estimatedPercent)
        assertEquals(99, b.copy(historyTokens = 126_720).estimatedPercent)
        assertEquals(125, b.copy(historyTokens = 160_000).estimatedPercent)
        assertEquals(1f, b.copy(historyTokens = 160_000).usageRatio, 0f)
        assertNull(b.copy(contextWindow = 0).estimatedPercent)
        assertNull(b.copy(contextWindow = -1).estimatedPercent)
    }

    private fun estimate(messages: List<ChatMessage>) = TokenEstimator.buildContextBreakdown(
        "system", emptyList(), emptyList(), messages, "", 2048, memory = "personal notes",
    )

    @Test fun textImagesAndPdfMatchOnlyTheHistoryThatWillBeAttached() {
        val image = ChatAttachment("i", ChatAttachmentKind.IMAGE, "img", "image/png", "")
        val pdf = image.copy(id = "p", kind = ChatAttachmentKind.PDF, pageImagePaths = listOf("1", "2"))
        val txt = image.copy(id = "t", kind = ChatAttachmentKind.TEXT_FILE, extractedText = "hello".repeat(3000))
        val items = listOf(image, pdf, txt).map { ChatMessage(it.id, MessageRole.USER, attachments = listOf(it)) }
        val b = estimate(items)
        assertEquals(2, b.imageParts)
        assertEquals(2048, b.contextWindow)
        assertTrue(b.attachmentTokens >= TokenEstimator.estimate(txt.extractedText))
        assertEquals(TokenEstimator.estimate("personal notes"), b.memoryTokens)
        assertEquals(1f, b.usageRatio, 0f)
        assertEquals(b.memoryTokens + b.attachmentTokens + b.systemTokens + b.historyTokens, b.usedTokens)
        val session = ChatSession(id = "test", messages = items, compactedThroughId = "p")
        assertEquals(0, estimate(session.contextMessages).imageParts)
        assertEquals(2, estimate(session.copy(compactedThroughId = "missing").contextMessages).imageParts)
    }

    @Test fun storedToolArgumentsAndResultsDontInflateNextPrompt() {
        val call = ToolCallRecord("tool", "demo", "argument".repeat(2000), "pass".repeat(2000))
        val m = ChatMessage("test", MessageRole.ASSISTANT, "done", toolCalls = listOf(call))
        assertEquals(0, estimate(listOf(m)).toolOutputTokens)
        assertTrue(estimate(listOf(m.copy(content = "执行已中断"))).toolOutputTokens in 1..100)
    }

    @Test fun legacyAppInstructionsDoNotAdvertiseHiddenToolsOrRewriteEditedText() {
        val docs = WorkspaceDocsRepository
        val shipped = AgentDocFile(docs.DEFAULT_PRIMARY_AGENTS_DOC, docs.LEGACY_DEFAULT_AGENTS_MD + "\n", true, 0)
        val prompt = docs.instructionText(shipped) + toolInstructions(setOf("phone_request_user_handoff"))
        listOf("phone_ui_tree", "phone_screenshot", "memory_upsert", "web_search", "subsession_spawn")
            .forEach { assertFalse(it, prompt.contains(it)) }
        assertTrue(prompt.contains("phone_request_user_handoff"))
        val custom = shipped.copy(content = shipped.content + "仅处理我的项目")
        assertEquals(custom.content, docs.instructionText(custom))
        assertEquals(shipped.content.trim(), docs.instructionText(shipped.copy(name = "my-agents.md")))
    }

    @Test fun instructionsAndExplicitRequestsFollowAdvertisedTools() {
        fun catalogue(tools: Set<String>) = MentionDirectiveParser.availableCatalog(emptyList(), emptyList(), tools, true)
        assertTrue(catalogue(emptySet()).isEmpty())
        assertTrue(toolInstructions(emptySet()).isEmpty())
        val allowed = setOf("phone_tap", "web_search", "subsession_spawn", "memory_read")
        val options = catalogue(allowed)
        assertEquals(setOf("web_search", "phone_use", "memory"), options.map { it.id }.toSet())
        val full = options.joinToString { it.directiveText } + toolInstructions(allowed)
        listOf("phone_ui_tree", "phone_screenshot", "phone_request_user_handoff", "device_launch_app",
            "memory_upsert", "gallery_", "web_fetch_page", "ui_after").forEach { assertFalse(it, full.contains(it)) }
    }
}
