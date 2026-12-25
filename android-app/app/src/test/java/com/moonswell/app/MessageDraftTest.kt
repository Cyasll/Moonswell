package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.harness.MentionDirectiveParser
import com.moonswell.app.harness.MentionOption
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class MessageDraftTest {
    private val parser = MentionDirectiveParser
    private val web = parser.localized(parser.BUILTIN_CAPABILITIES, "en").first { it.id == "web_search" }
    private val memory = parser.localized(parser.BUILTIN_CAPABILITIES, "en").first { it.id == "memory" }
    private val attachment = ChatAttachment("a", ChatAttachmentKind.IMAGE, "pic.png", "image/png", "pic.png")

    private fun sent(text: String, vararg resolved: MentionOption): ChatMessage {
        val result = parser.submittedText(text, resolved.toList())
        val message = ChatMessage("id", MessageRole.USER, result.content, mentionIds = result.chipIds,
            mentionPrefix = result.prefix, attachments = listOf(attachment))
        return Json.decodeFromString(ChatMessage.serializer(), Json.encodeToString(ChatMessage.serializer(), message))
    }

    @Test fun typedAliasHasNoSecondChipAndCanBeRemovedByEditing() {
        val message = sent("@検索 qa", web)
        assertEquals(SessionDraft("@検索 qa", emptyList(), listOf(attachment)), parser.draftFor(message))
        assertEquals("qa", sent("qa").content)
        assertTrue(parser.draftFor(message.copy(mentionIds = listOf(web.id))).mentionIds.isEmpty())
    }

    @Test fun chipsRetainOriginalLabelsInHistoryAndIdsAfterLocaleChange() {
        val message = sent("  look up @Memory notes  ", web, memory, web)
        assertEquals("@Web look up @Memory notes", message.content)
        val current = parser.localized(parser.BUILTIN_CAPABILITIES, "ko")
        val recovered = parser.draftFor(message, current)
        assertEquals(SessionDraft("look up @Memory notes", listOf(web.id), listOf(attachment)), recovered)
        val remaining = parser.resolveTurnDirectives(emptyList(), recovered.text, emptyList(), emptyList(), current)
        assertEquals(listOf("memory"), remaining.first.map { it.id })
        assertFalse(remaining.second.contains("web_search"))
    }

    @Test fun chipOnlyMessageAndTagWithSpacesRecoverWithoutRemovingPartOfTheText() {
        val document = web.copy(id = "doc:My notes", tag = "@doc:My notes")
        val message = sent("", document, memory)
        assertEquals("@doc:My notes @Memory", message.content)
        assertEquals(SessionDraft("", listOf(document.id, memory.id), listOf(attachment)), parser.draftFor(message))
        assertEquals("@Webster sample", parser.draftFor(sent("sample", web).copy(content = "@Webster sample")).text)
    }

    @Test fun revokedChipLeavesTextVisibleWithoutAnActiveCapability() {
        val message = sent("hello", web)
        val draft = parser.draftFor(message, listOf(memory))
        assertEquals(SessionDraft("@Web hello", emptyList(), listOf(attachment)), draft)
        val resolved = parser.resolveTurnDirectives(emptyList(), draft.text, emptyList(), emptyList(), listOf(memory))
        assertTrue(resolved.first.isEmpty())
        assertTrue(resolved.second.isEmpty())
    }
}
