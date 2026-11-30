package com.antigravity.companion.harness

import com.antigravity.companion.data.ChatMessage
import com.antigravity.companion.data.ContextBreakdown
import com.antigravity.companion.data.MessageRole
import com.antigravity.companion.data.SkillEntry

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

    fun buildContextBreakdown(
        baseSystemPrompt: String,
        enabledSkills: List<SkillEntry>,
        toolSchemasJson: List<String>,
        messages: List<ChatMessage>,
        compactedSummary: String,
        contextWindow: Int,
    ): ContextBreakdown {
        val sysTokens = estimate(baseSystemPrompt) + estimate(compactedSummary)
        val skillsText = enabledSkills.joinToString("\n") { "- ${it.name}: ${it.description}" }
        val skillsTokens = if (enabledSkills.isEmpty()) 0 else estimate(skillsText) + 16
        val mcpTokens = toolSchemasJson.sumOf { estimate(it) + 12 }

        var historyTokens = 0
        var toolTokens = 0
        for (msg in messages) {
            when (msg.role) {
                MessageRole.TOOL -> toolTokens += estimate(msg.content) + 10
                else -> {
                    historyTokens += estimate(msg.content) + 8
                    for (tc in msg.toolCalls) {
                        toolTokens += estimate(tc.name) + estimate(tc.argumentsJson) + estimate(tc.resultText.orEmpty()) + 12
                    }
                }
            }
        }

        return ContextBreakdown(
            systemTokens = sysTokens,
            skillsTokens = skillsTokens,
            mcpSchemaTokens = mcpTokens,
            historyTokens = historyTokens,
            toolOutputTokens = toolTokens,
            contextWindow = contextWindow.coerceAtLeast(4_096),
        )
    }

    fun formatCompactCount(tokens: Int): String = when {
        tokens >= 1_000_000 -> String.format("%.2fM", tokens / 1_000_000.0)
        tokens >= 1_000 -> String.format("%.1fk", tokens / 1_000.0)
        else -> tokens.toString()
    }
}
