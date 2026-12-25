package com.moonswell.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class ProviderType(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModels: List<String>,
    val modelsDevKey: String,
) {
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModels = listOf("gpt-5", "gpt-4.1", "gpt-4o", "o4-mini", "gpt-4.1-mini"),
        modelsDevKey = "openai",
    ),
    GOOGLE(
        id = "google",
        displayName = "Google AI Studio",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModels = listOf("gemini-2.5-pro", "gemini-2.5-flash", "gemini-pro-latest", "gemini-2.5-flash-lite"),
        modelsDevKey = "google",
    ),
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModels = listOf("claude-sonnet-4-6", "claude-opus-4-8", "claude-haiku-4-5", "claude-3-7-sonnet-latest"),
        modelsDevKey = "anthropic",
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModels = listOf("deepseek-chat", "deepseek-reasoner"),
        modelsDevKey = "deepseek",
    ),
    CUSTOM(
        id = "custom",
        displayName = "自定义",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModels = listOf("gpt-4o-mini"),
        modelsDevKey = "openai",
    );

    fun matchingThemePreset(): ThemePreset = when (this) {
        OPENAI -> ThemePreset.OPENAI_MONO
        GOOGLE -> ThemePreset.GEMINI_PRISM
        ANTHROPIC -> ThemePreset.ANTHROPIC_CLAUDE
        DEEPSEEK -> ThemePreset.DEEPSEEK_OCEAN
        CUSTOM -> ThemePreset.GEMINI_PRISM
    }
}

@Serializable
enum class PermissionTemplate(val id: String, val label: String, val summary: String) {
    STRICT("strict", "严格审核", "逐项确认有风险的操作"),
    @kotlinx.serialization.SerialName("BALANCED")
    ON_DEMAND("on_demand", "按需执行", "敏感或风险不明确的操作需确认"),
    @kotlinx.serialization.SerialName("TURBO")
    FULL_ACCESS("full_access", "完全访问", "启用后不再逐项询问，系统限制和人工接管仍有效");

    /** A default or a deserialized session must never silently enable full access. */
    fun safeDefault() = if (this == FULL_ACCESS) STRICT else this

    companion object {
        fun fromId(id: String?): PermissionTemplate = when (id) {
            null, ON_DEMAND.id -> ON_DEMAND
            else -> STRICT
        }

        // Legacy source aliases for callers of the 1.0.1 policy.
        val BALANCED get() = ON_DEMAND
        val TURBO get() = FULL_ACCESS
    }
}

@Serializable
enum class ToolRiskLevel(val label: String) {
    READ_ONLY("只读"),
    NOTIFY("通知"),
    CONFIG_WRITE("写入"),
    EXTERNAL("外部"),
}

@Serializable
enum class ToolPermissionOverride(val id: String, val label: String) {
    INHERIT("inherit", "默认"),
    ASK("ask", "询问"),
    ALLOW("allow", "允许"),
    DENY("deny", "禁止"),
}

internal fun ProviderType.normalizeModelEndpoint(baseUrl: String): String =
    baseUrl.trim().ifBlank { defaultBaseUrl }.trimEnd('/')

@Serializable
data class ApiKeyCard(
    val id: String,
    val label: String,
    val provider: ProviderType,
    val baseUrl: String = provider.defaultBaseUrl,
    val encryptedApiKey: String,
    val keyHint: String,
    val budgetLimitUsd: Double? = null,
    val spentUsd: Double = 0.0,
    val blockWhenBudgetExceeded: Boolean = true,
    val budgetResetAtMs: Long = 0L,
    val carriedSpendUsd: Double? = null,
    // Rebuilt from the ledger, just for requests since the last budget reset.
    @kotlinx.serialization.Transient val unresolvedSpend: PriceState? = null,
    val availableModels: List<String> = provider.defaultModels,
    val selectedModelId: String = provider.defaultModels.firstOrNull() ?: "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    internal fun sameConnection(other: ApiKeyCard): Boolean =
        id == other.id && provider == other.provider && baseUrl == other.baseUrl && encryptedApiKey == other.encryptedApiKey

    internal fun matchesEndpoint(targetProvider: ProviderType, targetUrl: String): Boolean =
        provider == targetProvider &&
            provider.normalizeModelEndpoint(baseUrl) == targetProvider.normalizeModelEndpoint(targetUrl)

    internal fun reusableEncryptedKey(targetProvider: ProviderType, targetUrl: String): String? =
        encryptedApiKey.takeIf { it.isNotBlank() && matchesEndpoint(targetProvider, targetUrl) }

    val budgetUsageRatio: Float
        get() {
            val limit = budgetLimitUsd ?: return 0f
            if (limit <= 0.0) return 0f
            return (spentUsd / limit).toFloat().coerceIn(0f, 1.5f)
        }

    val isBudgetExceeded: Boolean
        get() = budgetLimitUsd != null && budgetLimitUsd > 0.0 && spentUsd >= budgetLimitUsd
}

@Serializable
data class ModelPricing(
    val modelId: String,
    val providerId: String,
    val displayName: String,
    val inputPerMillion: Double,
    val outputPerMillion: Double,
    val cacheReadPerMillion: Double = inputPerMillion * 0.25,
    val cacheWritePerMillion: Double = inputPerMillion * 1.25,
    val contextWindow: Int = 128_000,
    val maxOutput: Int = 16_384,
    val supportsReasoning: Boolean = false,
    val supportsTools: Boolean = true,
    val isCustomOverride: Boolean = false,
    val cardId: String? = null,
)

@Serializable
data class PricingCatalogSnapshot(
    val updatedAtMs: Long = 0L,
    val source: String = "builtin-offline",
    val models: Map<String, ModelPricing> = emptyMap(),
    val aliases: Map<String, String> = emptyMap(),
)

@Serializable
data class SkillEntry(
    val id: String,
    val name: String,
    val description: String,
    val bodyMarkdown: String,
    val sourceLabel: String = "内置",
    val enabled: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class ToolCategory(val id: String, val label: String) {
    ALL("all", "全部"),
    WEB("web", "联网"),
    DEVICE("device", "设备"),
    GALLERY("gallery", "相册"),
    APPS("apps", "应用"),
    PHONE_USE("phone_use", "操控"),
    AGENT("agent", "协同"),
    NOTIFY("notify", "通知"),
    PLUGIN("plugin", "插件"),
}

@Serializable
data class McpToolInfo(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = """{"type":"object","properties":{}}""",
    val riskLevel: ToolRiskLevel = ToolRiskLevel.EXTERNAL,
    val requiredAndroidPermission: String? = null,
    val category: ToolCategory = ToolCategory.PLUGIN,
)

@Serializable
data class McpServerConfig(
    val id: String,
    val name: String,
    val url: String,
    val encryptedBearerToken: String = "",
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val archiveId: String? = null,
    val discoveredTools: List<McpToolInfo> = emptyList(),
    val disabledTools: Set<String> = emptySet(),
    val lastSyncMs: Long? = null,
    val lastError: String? = null,
) {
    internal fun sameDiscoveryTarget(other: McpServerConfig): Boolean =
        !isBuiltIn && !other.isBuiltIn && id == other.id && url == other.url &&
            encryptedBearerToken == other.encryptedBearerToken && archiveId == other.archiveId
}

@Serializable
enum class McpArchiveRuntime(val label: String) {
    REMOTE_HTTP("远端 HTTP"),
    DECLARATIVE_HTTP("声明式 HTTP"),
    NODE_STDIO("Node stdio"),
    PYTHON_STDIO("Python stdio"),
    UNKNOWN("源码归档"),
}

@Serializable
data class DeclarativeHttpToolSpec(
    val name: String,
    val description: String = "",
    val method: String = "GET",
    val urlTemplate: String,
    val headers: Map<String, String> = emptyMap(),
    val inputSchemaJson: String = """{"type":"object","properties":{}}""",
)

@Serializable
data class ManagedMcpArchive(
    val id: String,
    val repoFullName: String,
    val repoUrl: String,
    val displayName: String,
    val description: String = "",
    val runtime: McpArchiveRuntime = McpArchiveRuntime.UNKNOWN,
    val localArchiveDir: String,
    val archivedFiles: List<String> = emptyList(),
    val detectedEndpointUrl: String? = null,
    val stdioCommand: String? = null,
    val requiredEnvVars: List<String> = emptyList(),
    val termuxBridgeCommand: String? = null,
    val cloudBridgeCommand: String? = null,
    val localPort: Int = 8787,
    val linkedServerId: String? = null,
    val declarativeTools: List<DeclarativeHttpToolSpec> = emptyList(),
    val installedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class MessageRole { USER, ASSISTANT, TOOL }

@Serializable
data class ToolCallRecord(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val resultText: String? = null,
    val isError: Boolean = false,
    val durationMs: Long = 0L,
    val running: Boolean = false,
    val awaitingApproval: Boolean = false,
    val deniedByUser: Boolean = false,
    val source: String = "",
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
    val needsVerification: Boolean = false,
    val resultChars: Int = 0,
    val problem: String = "",
)

@Serializable
data class TurnUsageStats(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cacheReadTokens: Int = 0,
    val cacheWriteTokens: Int = 0,
    val reasoningTokens: Int = 0,
    val costUsd: Double = 0.0,
    val pendingPricing: Boolean = false,
    val subscription: Boolean = false,
    val unknownTokens: Boolean = false,
    val unknownCost: Boolean = false,
) {
    val totalInputTokens: Int
        get() = inputTokens + cacheReadTokens + cacheWriteTokens

    val totalTokens: Int
        get() = totalInputTokens + outputTokens

    val cacheHitRate: Float
        get() {
            val denom = inputTokens + cacheReadTokens
            if (denom <= 0) return 0f
            return (cacheReadTokens.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
        }
}

@Serializable
data class UsageRecord(
    val id: String,
    val timestampMs: Long,
    val cardId: String,
    val cardLabel: String,
    val provider: ProviderType,
    val modelId: String,
    val sessionId: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val cacheReadTokens: Int = 0,
    val cacheWriteTokens: Int = 0,
    val costUsd: Double = 0.0,
    val reasoningTokens: Int = 0,
    val turnId: String = "",
    val attempt: Int = 0,
    val round: Int = 0,
    val durationMs: Long = 0,
    val source: CallSource = CallSource.API,
    val billing: Billing = Billing.API,
    val state: RequestState = RequestState.COMPLETED,
    val measurement: Measurement = Measurement.LEGACY,
    val priceState: PriceState = if (costUsd > 0.0) PriceState.ESTIMATED else PriceState.PENDING,
    val priceVersionMs: Long = 0,
    val priceSource: String = "",
    val equivalentUsd: Double? = null,
    val legacyCostUsd: Double? = null,
    val parentTurnId: String? = null,
) {
    val totalTokens: Int
        get() = inputTokens + outputTokens + cacheReadTokens + cacheWriteTokens
}

@Serializable
enum class ChatAttachmentKind(val label: String) {
    IMAGE("图片"),
    PDF("PDF 文档"),
    TEXT_FILE("文件"),
}

@Serializable
data class ChatAttachment(
    val id: String,
    val kind: ChatAttachmentKind,
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long = 0L,
    val extractedText: String = "",
    val pageImagePaths: List<String> = emptyList(),
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String = "",
    val turnId: String? = null,
    val elapsedMs: Long = 0L,
    val recipientId: String? = null,
    val computerThread: String? = null,
    val computerCursor: String? = null,
    val mentionIds: List<String> = emptyList(),
    val thinking: String = "",
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
    val usage: TurnUsageStats? = null,
    val modelId: String? = null,
    val provider: ProviderType? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val approvedMedia: Set<String> = emptySet(),
    // The exact localized prefix generated for chips. Typed @mentions always stay in content.
    val mentionPrefix: String = "",
)

@Serializable
enum class ThinkingLevel(
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    AUTO("自动", "自动", "由模型按问题复杂度自动决定思考深度"),
    OFF("关闭", "关", "极速直出，尽量跳过思考过程以降低延迟"),
    LOW("轻度", "低", "轻量推理，兼顾响应速度与准确度"),
    MEDIUM("均衡", "中", "标准深度推理，适合多步骤工具协同"),
    HIGH("深度", "高", "最大推理预算，适合复杂规划与数理推导"),
}

@Serializable
data class ThinkingTier(
    val id: String,
    val label: String,
    val wireValue: String,
    val description: String = "",
)

/**
 * Dynamic per-provider / per-model thinking tier catalog + user custom override serialization.
 * Supports 2..8 arbitrary stops (e.g. OpenAI `none/low/medium/high/xhigh/max`,
 * Google Gemini 3/4 vs 2.5, Anthropic Claude adaptive/budget, or user-added custom values).
 */
object ThinkingTierCatalog {
    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun profileKeyFor(provider: ProviderType?, modelId: String): String {
        val low = modelId.removePrefix("models/").lowercase()
        return when (provider) {
            ProviderType.OPENAI -> "openai"
            ProviderType.GOOGLE -> if (low.startsWith("gemini-2.5")) "google_g25" else "google_g3"
            ProviderType.ANTHROPIC -> "anthropic"
            ProviderType.DEEPSEEK -> "deepseek"
            ProviderType.CUSTOM, null -> "custom"
        }
    }

    fun defaultTiersFor(provider: ProviderType?, modelId: String): List<ThinkingTier> =
        when (profileKeyFor(provider, modelId)) {
            "openai" -> listOf(
                ThinkingTier("off", "关闭", "none", "关闭推理链，最低延迟直出"),
                ThinkingTier("low", "低", "low", "轻量推理，适合日常快速问答"),
                ThinkingTier("medium", "中", "medium", "标准深度推理，兼顾速度与质量"),
                ThinkingTier("high", "高", "high", "深度推理，适合复杂代码与分析"),
                ThinkingTier("xhigh", "超高", "xhigh", "扩展高预算推理，攻坚长链难题"),
                ThinkingTier("max", "极限", "max", "满额最大推理预算，全深度思考"),
            )
            "google_g25" -> listOf(
                ThinkingTier("off", "关闭", "off", "跳过思考预算以降低延迟"),
                ThinkingTier("auto", "自动", "auto", "由模型动态分配思考预算"),
                ThinkingTier("low", "轻度", "budget:2048", "2,048 tokens 轻度推理"),
                ThinkingTier("medium", "均衡", "budget:8192", "8,192 tokens 均衡推理"),
                ThinkingTier("high", "深度", "budget:16384", "16,384 tokens 深度推理"),
                ThinkingTier("max", "极限", "budget:32768", "32,768 tokens 最大思考预算"),
            )
            "google_g3" -> listOf(
                ThinkingTier("off", "关闭", "off", "极速直出，尽量跳过思考"),
                ThinkingTier("auto", "自动", "auto", "由模型自动决定推理深度"),
                ThinkingTier("minimal", "极简", "minimal", "轻度梳理关键步骤"),
                ThinkingTier("medium", "均衡", "medium", "标准深度逻辑推演与工具协同"),
                ThinkingTier("high", "深度", "high", "完整长程推理与多步验证"),
            )
            "anthropic" -> listOf(
                ThinkingTier("off", "关闭", "off", "不开启 Extended Thinking"),
                ThinkingTier("auto", "自动", "auto", "默认自适应推理"),
                ThinkingTier("low", "轻度", "low", "轻度思考预算（2k）"),
                ThinkingTier("medium", "均衡", "medium", "均衡链式推理（8k）"),
                ThinkingTier("high", "深度", "high", "深度分析与规划（16k）"),
                ThinkingTier("max", "极限", "max", "最大扩展推理预算（32k）"),
            )
            "deepseek" -> listOf(
                ThinkingTier("off", "关闭", "off", "由模型决定（DeepSeek-Chat 直出）"),
                ThinkingTier("auto", "自动", "auto", "随模型默认（Reasoner 自动深度推理）"),
                ThinkingTier("low", "轻度", "low", "兼容中转低档推理参数"),
                ThinkingTier("medium", "均衡", "medium", "兼容中转均衡推理参数"),
                ThinkingTier("high", "深度", "high", "兼容中转深度推理参数"),
            )
            else -> listOf(
                ThinkingTier("off", "关闭", "off", "极速直出，跳过深度思考"),
                ThinkingTier("auto", "自动", "auto", "由模型自动决定深度"),
                ThinkingTier("low", "轻度", "low", "轻量推理，兼顾响应速度"),
                ThinkingTier("medium", "均衡", "medium", "标准深度推理"),
                ThinkingTier("high", "深度", "high", "高预算深度推理"),
                ThinkingTier("max", "极限", "max", "最大推理预算"),
            )
        }

    fun configuredTiers(
        provider: ProviderType?,
        modelId: String,
        customMap: Map<String, List<ThinkingTier>>,
    ): List<ThinkingTier> {
        val custom = customMap[profileKeyFor(provider, modelId)].orEmpty()
            .filter { it.id.isNotBlank() && it.label.isNotBlank() && it.wireValue.isNotBlank() }
            .distinctBy { it.id.lowercase() }.distinctBy { it.wireValue.trim().lowercase() }.take(8)
        return custom.ifEmpty { defaultTiersFor(provider, modelId) }
    }

    fun resolveTiers(
        provider: ProviderType?,
        modelId: String,
        customMap: Map<String, List<ThinkingTier>>,
    ): List<ThinkingTier> = ThinkingParameters.supported(provider, modelId, configuredTiers(provider, modelId, customMap))

    fun resolveActiveTier(
        tiers: List<ThinkingTier>,
        selectedWire: String,
        fallbackLevel: ThinkingLevel,
    ): ThinkingTier {
        if (tiers.isEmpty()) {
            return ThinkingTier("auto", ThinkingLevel.AUTO.label, "auto", ThinkingLevel.AUTO.description)
        }
        val clean = selectedWire.trim()
        if (clean.isNotEmpty()) {
            tiers.firstOrNull { it.wireValue.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true) }
                ?.let { return it }
        }
        val fallbackId = when (fallbackLevel) {
            ThinkingLevel.OFF -> "off"
            ThinkingLevel.AUTO -> "auto"
            ThinkingLevel.LOW -> "low"
            ThinkingLevel.MEDIUM -> "medium"
            ThinkingLevel.HIGH -> "high"
        }
        tiers.firstOrNull {
            it.id.equals(fallbackId, ignoreCase = true) || it.wireValue.equals(fallbackId, ignoreCase = true)
        }?.let { return it }
        return when (fallbackLevel) {
            ThinkingLevel.OFF -> tiers.first()
            ThinkingLevel.HIGH -> tiers.last()
            ThinkingLevel.AUTO -> tiers.getOrElse(1) { tiers.first() }
            ThinkingLevel.LOW -> tiers.getOrElse((tiers.size / 3).coerceIn(0, tiers.lastIndex)) { tiers.first() }
            ThinkingLevel.MEDIUM -> tiers.getOrElse((tiers.size / 2).coerceIn(0, tiers.lastIndex)) { tiers.first() }
        }
    }

    fun effectiveRequest(
        provider: ProviderType, modelId: String, customJson: String, session: ChatSession,
    ): Pair<ThinkingLevel, String> {
        val tiers = resolveTiers(provider, modelId, decodeCustomMap(customJson))
        if (tiers.isEmpty()) return ThinkingLevel.AUTO to ""
        val tier = resolveActiveTier(tiers, session.thinkingTierWire, session.thinkingLevel)
        return toLegacyLevel(tier, tiers.indexOf(tier), tiers.size) to tier.wireValue
    }

    fun toLegacyLevel(tier: ThinkingTier, index: Int, total: Int): ThinkingLevel {
        val w = tier.wireValue.trim().lowercase()
        val id = tier.id.trim().lowercase()
        return when {
            w in listOf("off", "none", "0") || id == "off" -> ThinkingLevel.OFF
            w == "auto" || id == "auto" -> ThinkingLevel.AUTO
            w in listOf("minimal", "low") || id in listOf("minimal", "low") -> ThinkingLevel.LOW
            w == "medium" || id == "medium" -> ThinkingLevel.MEDIUM
            w in listOf("high", "xhigh", "max", "ultra") || id in listOf("high", "xhigh", "max") -> ThinkingLevel.HIGH
            total <= 1 -> ThinkingLevel.AUTO
            index == 0 -> ThinkingLevel.OFF
            index == total - 1 -> ThinkingLevel.HIGH
            index.toFloat() / (total - 1).toFloat() < 0.4f -> ThinkingLevel.LOW
            index.toFloat() / (total - 1).toFloat() < 0.75f -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.HIGH
        }
    }

    fun decodeCustomMap(rawJson: String): Map<String, List<ThinkingTier>> {
        if (rawJson.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<ThinkingTier>>>(rawJson)
        }.getOrDefault(emptyMap())
    }

    fun encodeCustomMap(map: Map<String, List<ThinkingTier>>): String =
        if (map.isEmpty()) "" else json.encodeToString(kotlinx.serialization.serializer(), map)
}

@Serializable
enum class SubSessionStatus(val label: String) {
    NONE(""),
    RUNNING("执行中"),
    COMPLETED("已完成"),
    FAILED("已中断"),
}

@Serializable
data class ChatSession(
    val id: String,
    val title: String = "新会话",
    val groupName: String = "",
    val folderId: String? = null,
    val archived: Boolean = false,
    val trashedAtMs: Long? = null,
    // A branch is a peer of its root. A subtask has a parent and is read-only.
    val branchRootId: String? = null,
    val forkMessageId: String? = null,
    val forkedAtMs: Long = 0L,
    val lastOpenedMs: Long = 0L,
    val draft: SessionDraft = SessionDraft(),
    val scroll: ReadingPosition? = null,
    val execution: ExecutionLimits = ExecutionLimits(),
    val remoteDeviceId: String? = null,
    val remoteThreadId: String? = null,
    val remotePendingTurn: String? = null,
    val remoteAccountId: String? = null,
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val parentSessionId: String? = null,
    val isSubSession: Boolean = false,
    val isReadOnly: Boolean = false,
    val subSessionStatus: SubSessionStatus = SubSessionStatus.NONE,
    val attachedAgentDocNames: List<String> = emptyList(),
    val boundCardId: String? = null,
    val boundModelId: String = "",
    val thinkingLevel: ThinkingLevel = ThinkingLevel.AUTO,
    val thinkingTierWire: String = "",
    val permissionTemplate: PermissionTemplate = PermissionTemplate.STRICT,
    /** null only exists on the wire for a pre-1.0.2 session, never means "all". */
    val coreTools: Set<String>? = null,
    val permissionRevision: Long = 0L,
    val migratedPermissions: Boolean = false,
    val sessionApprovedTools: Set<String> = emptySet(),
    val toolPermissionOverrides: Map<String, ToolPermissionOverride> = emptyMap(),
    val messages: List<ChatMessage> = emptyList(),
    val totalCostUsd: Double = 0.0,
    val totalInputTokens: Int = 0,
    val totalCacheReadTokens: Int = 0,
    val totalOutputTokens: Int = 0,
    val compactedSummary: String = "",
    val compactedThroughId: String? = null,
    // Older sessions predate the distinction between a suggested title and a user-supplied one.
    val automaticTitle: Boolean? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val sessionCacheHitRate: Float
        get() {
            val denom = totalInputTokens + totalCacheReadTokens
            if (denom <= 0) return 0f
            return (totalCacheReadTokens.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
        }
}

data class ContextBreakdown(
    val systemTokens: Int = 0,
    val skillsTokens: Int = 0,
    val mcpSchemaTokens: Int = 0,
    val historyTokens: Int = 0,
    val toolOutputTokens: Int = 0,
    val contextWindow: Int = 128_000,
    val memoryTokens: Int = 0,
    val attachmentTokens: Int = 0,
    val imageParts: Int = 0,
    val assumedWindow: Boolean = false,
) {
    val usedTokens: Int
        get() = systemTokens + skillsTokens + mcpSchemaTokens + historyTokens + toolOutputTokens + memoryTokens + attachmentTokens

    /** Geometry is bounded, but the label must reveal overflows and unknown limits. */
    val usageRatio: Float
        get() = if (contextWindow <= 0) 0f else (usedTokens.toFloat() / contextWindow.toFloat()).coerceIn(0f, 1f)

    val estimatedPercent: Int?
        get() = if (contextWindow <= 0) null
        else ((usedTokens * 100L + contextWindow / 2L) / contextWindow).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
}
