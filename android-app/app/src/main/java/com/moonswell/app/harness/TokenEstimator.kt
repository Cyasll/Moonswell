package com.moonswell.app.harness

import com.moonswell.app.data.ChatAttachmentKind
import com.moonswell.app.data.ChatMessage
import com.moonswell.app.data.ContextBreakdown
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.SkillEntry

/**
 * Lightweight CJK/Latin-aware token estimator for real-time Context Composition HUD breakdowns.
 */
object TokenEstimator {

    fun estimate(text: String): Int {
        if (text.isEmpty()) return 0
        var cjkChars = 0
        var otherChars = 0
        for (ch in text) {
            if (ch.code >= 0x2E80) cjkChars++ else otherChars++
        }
        // Typical BPE tokenizers: ~1.4-1.6 chars/token for CJK, ~3.8-4.0 chars/token for ASCII/Latin
        return ((cjkChars / 1.5) + (otherChars / 3.8)).toInt().coerceAtLeast(1)
    }

    /** Match the wire history. Older file captions remain, their image data does not. */
    internal fun imageHistory(messages: List<ChatMessage>) = messages.indices.reversed().asSequence()
        .filter { messages[it].role == MessageRole.USER && messages[it].attachments.isNotEmpty() }
        .take(2).toSet()

    fun buildContextBreakdown(
        baseSystemPrompt: String,
        enabledSkills: List<SkillEntry>,
        toolSchemasJson: List<String>,
        messages: List<ChatMessage>,
        compactedSummary: String,
        contextWindow: Int,
        memory: String = "",
        assumedWindow: Boolean = false,
    ): ContextBreakdown {
        val sysTokens = estimate(baseSystemPrompt) + estimate(compactedSummary)
        val skillsText = enabledSkills.joinToString("\n") { "- ${it.name}: ${it.description}" }
        val skillsTokens = if (enabledSkills.isEmpty()) 0 else estimate(skillsText) + 16
        val mcpTokens = toolSchemasJson.sumOf { estimate(it) + 12 }

        var historyTokens = 0
        var toolTokens = 0
        var attachments = 0
        var imageParts = 0
        val images = imageHistory(messages)
        for ((index, msg) in messages.withIndex()) {
            when (msg.role) {
                MessageRole.USER -> {
                    historyTokens += estimate(msg.content) + 8
                    for (file in msg.attachments) {
                        attachments += estimate(file.displayName) + 10
                        when (file.kind) {
                            ChatAttachmentKind.TEXT_FILE -> attachments += estimate(file.extractedText)
                            ChatAttachmentKind.IMAGE -> if (index in images) imageParts++
                            ChatAttachmentKind.PDF -> if (index in images) imageParts += file.pageImagePaths.size
                        }
                    }
                }
                MessageRole.ASSISTANT -> {
                    if (msg.content.isNotBlank()) historyTokens += estimate(msg.content) + 8
                    // Only an interrupted turn can send a compact trace. The stored raw tool
                    // arguments and results are for local inspection and won't be sent again.
                    toolTokens += estimate(msg.interruptionTrace())
                }
                MessageRole.TOOL -> Unit
            }
        }

        return ContextBreakdown(
            systemTokens = sysTokens,
            skillsTokens = skillsTokens,
            mcpSchemaTokens = mcpTokens,
            historyTokens = historyTokens,
            toolOutputTokens = toolTokens,
            contextWindow = contextWindow.coerceAtLeast(1),
            memoryTokens = estimate(memory),
            attachmentTokens = attachments,
            imageParts = imageParts,
            assumedWindow = assumedWindow,
        )
    }

    fun formatCompactCount(tokens: Int): String = formatCompactCount(tokens.toLong())

    fun formatCompactCount(tokens: Long): String = when {
        tokens >= 1_000_000_000 -> String.format(java.util.Locale.US, "%.2fB", tokens / 1_000_000_000.0)
        tokens >= 1_000_000 -> String.format(java.util.Locale.US, "%.2fM", tokens / 1_000_000.0)
        tokens >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", tokens / 1_000.0)
        else -> tokens.toString()
    }
}
