package com.moonswell.app.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Shared by the slider and HTTP encoders. A model with no effective parameter has no stops. */
internal object ThinkingParameters {
    private fun encoded(provider: ProviderType, model: String, wire: String): Any? = when (provider) {
        ProviderType.GOOGLE -> buildGeminiThinkingConfig(model, ThinkingLevel.AUTO, wire)
        ProviderType.ANTHROPIC -> buildAnthropicThinkingSpec(model, ThinkingLevel.AUTO, wire)
        else -> resolveOpenAiReasoningEffort(model, ThinkingLevel.AUTO, wire)
    }

    fun supported(provider: ProviderType?, model: String, tiers: List<ThinkingTier>): List<ThinkingTier> {
        if (provider == null || model.isBlank()) return emptyList()
        val baseline = encoded(provider, model, "auto")
        if (encoded(provider, model, "high") == baseline) return emptyList()
        val legacy = provider == ProviderType.OPENAI && listOf("o1", "o3", "o4").any { model.startsWith(it, true) }
        val sent = mutableSetOf<Any?>()
        return tiers.filter { tier ->
            val wire = tier.wireValue.trim().lowercase()
            if (legacy && wire !in setOf("auto", "low", "medium", "high")) return@filter false
            val params = encoded(provider, model, wire)
            if (params == baseline && wire != "auto" && wire !in setOf("off", "none", "0")) return@filter false
            sent.add(params)
        }
    }

    /**
     * Pure Gemini thinkingConfig builder (unit-tested):
     * - Gemini 3 & 4 series use `thinkingLevel` (`minimal`/`low`/`medium`/`high` or custom wire);
     * - Gemini 2.5 series use `thinkingBudget` (never mix both!), supporting `budget:<N>` / numeric / `max`;
     * - Returns null for `AUTO` or non-thinking legacy models so HTTP 400 is never triggered.
     */
    internal fun buildGeminiThinkingConfig(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): JsonObject? {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) return null
        val low = modelId.removePrefix("models/").lowercase()
        val isGen3Or4 = low.startsWith("gemini-3") || low.startsWith("gemini-4")
        val isGen25 = low.startsWith("gemini-2.5") || low.contains("thinking")
        if (!isGen3Or4 && !isGen25) return null

        val isFlashOrLite = low.contains("flash") || low.contains("lite")
        val isOff = wire in listOf("off", "none", "0") || (wire.isEmpty() && level == ThinkingLevel.OFF)
        val explicitBudget = parseBudgetTokens(wire)

        return if (isGen3Or4) {
            val apiLevel = when {
                isOff -> if (isFlashOrLite) "minimal" else "low"
                wire in listOf("minimal", "low", "medium", "high") -> wire
                wire in listOf("xhigh", "max", "ultra") -> "high"
                explicitBudget != null -> when {
                    explicitBudget <= 0 -> if (isFlashOrLite) "minimal" else "low"
                    explicitBudget <= 2048 -> "low"
                    explicitBudget <= 8192 -> "medium"
                    else -> "high"
                }
                wire.isNotEmpty() -> wire
                level == ThinkingLevel.LOW -> "low"
                level == ThinkingLevel.MEDIUM -> "medium"
                level == ThinkingLevel.HIGH -> "high"
                else -> return null
            }
            buildJsonObject {
                put("thinkingLevel", apiLevel)
                put("includeThoughts", !isOff)
            }
        } else {
            val budget = when {
                isOff -> if (isFlashOrLite) 0 else 128 // Gemini 2.5 Pro minimum is 128
                explicitBudget != null -> explicitBudget.coerceIn(if (isFlashOrLite) 0 else 128, 65536)
                wire == "minimal" -> 1024
                wire == "low" -> 2048
                wire == "medium" -> 8192
                wire == "high" -> 16384
                wire in listOf("xhigh", "max", "ultra") -> 32768
                level == ThinkingLevel.LOW -> 1024
                level == ThinkingLevel.MEDIUM -> 4096
                level == ThinkingLevel.HIGH -> 16384
                else -> return null
            }
            buildJsonObject {
                put("thinkingBudget", budget)
                put("includeThoughts", !isOff)
            }
        }
    }

    /**
     * Pure OpenAI / OpenAI-compatible `reasoning_effort` mapper:
     * Supports standard & extended reasoning tiers (`none`, `minimal`, `low`, `medium`, `high`, `xhigh`, `max`)
     * as well as any user-defined custom tier string for relays/new GPT models.
     */
    internal fun resolveOpenAiReasoningEffort(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): String? {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) return null
        val low = modelId.lowercase()
        // DeepSeek native endpoint selects reasoning via model id (deepseek-reasoner vs deepseek-chat), not reasoning_effort
        if (low.startsWith("deepseek")) return null
        val isReasoning = low.startsWith("o1") || low.startsWith("o3") || low.startsWith("o4") ||
            low.startsWith("gpt-5") || low.startsWith("gpt-6") || low.contains("reason") ||
            low.contains("r1") || low.contains("qwq") || low.contains("thinking") ||
            low.contains("grok-3-mini") || low.contains("grok-4")
        if (!isReasoning) return null
        val isLegacyO = low.startsWith("o1") || low.startsWith("o3") || low.startsWith("o4")
        if (wire.isNotEmpty()) {
            return when (wire) {
                "off", "none", "0" -> if (isLegacyO) "low" else "none"
                "minimal", "low", "medium", "high", "xhigh", "max" -> wire
                else -> if (wire.startsWith("budget:")) "high" else wire
            }
        }
        return when (level) {
            ThinkingLevel.OFF -> if (isLegacyO) "low" else "minimal"
            ThinkingLevel.LOW -> "low"
            ThinkingLevel.MEDIUM -> "medium"
            ThinkingLevel.HIGH -> "high"
            ThinkingLevel.AUTO -> null
        }
    }

    internal data class AnthropicThinkingSpec(
        val thinkingObj: JsonObject? = null,
        val outputConfigObj: JsonObject? = null,
        val maxTokens: Int = 4096,
    )

    /** Pure Anthropic thinking & effort mapper guaranteeing `max_tokens > budget_tokens`, supporting `max` & `budget:<N>`. */
    internal fun buildAnthropicThinkingSpec(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): AnthropicThinkingSpec {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) {
            return AnthropicThinkingSpec(maxTokens = 4096)
        }
        val low = modelId.lowercase()
        val isAdaptive = low.contains("-5") || low.contains("fable") ||
            low.contains("4-6") || low.contains("4-7") || low.contains("4-8") ||
            low.contains("4.6") || low.contains("4.7")
        val supportsExtended = isAdaptive || low.contains("3-7") || low.contains("3.7") ||
            low.contains("claude-4") || low.contains("sonnet-4") || low.contains("opus-4") || low.contains("haiku-4")
        if (!supportsExtended) return AnthropicThinkingSpec(maxTokens = 4096)

        val isOff = wire in listOf("off", "none", "0") || (wire.isEmpty() && level == ThinkingLevel.OFF)
        if (isOff) {
            return if (isAdaptive) {
                AnthropicThinkingSpec(
                    outputConfigObj = buildJsonObject { put("effort", "low") },
                    maxTokens = 4096,
                )
            } else {
                AnthropicThinkingSpec(maxTokens = 4096)
            }
        }

        val explicitBudget = parseBudgetTokens(wire)
        return if (isAdaptive && explicitBudget == null) {
            val effort = when {
                wire in listOf("minimal", "low") -> "low"
                wire == "medium" -> "medium"
                wire == "high" -> "high"
                wire in listOf("xhigh", "max", "ultra") -> "max"
                wire.isNotEmpty() -> wire
                level == ThinkingLevel.LOW -> "low"
                level == ThinkingLevel.MEDIUM -> "medium"
                level == ThinkingLevel.HIGH -> "high"
                else -> "medium"
            }
            val maxTok = when (effort) {
                "max" -> 32768
                "high" -> 16384
                else -> 8192
            }
            AnthropicThinkingSpec(
                thinkingObj = buildJsonObject { put("type", "adaptive") },
                outputConfigObj = buildJsonObject { put("effort", effort) },
                maxTokens = maxTok,
            )
        } else {
            val budget = when {
                explicitBudget != null -> explicitBudget.coerceIn(1024, 65536)
                wire in listOf("minimal", "low") -> 2048
                wire == "medium" -> 8192
                wire == "high" -> 16384
                wire in listOf("xhigh", "max", "ultra") -> 32768
                level == ThinkingLevel.LOW -> 1536
                level == ThinkingLevel.MEDIUM -> 4096
                level == ThinkingLevel.HIGH -> 10240
                else -> 4096
            }
            AnthropicThinkingSpec(
                thinkingObj = buildJsonObject {
                    put("type", "enabled")
                    put("budget_tokens", budget)
                },
                maxTokens = budget + 4096,
            )
        }
    }

    private fun parseBudgetTokens(wire: String): Int? {
        if (wire.isEmpty()) return null
        val cleaned = wire.removePrefix("budget:").trim()
        return cleaned.toIntOrNull()?.takeIf { it >= 0 }
    }
}
