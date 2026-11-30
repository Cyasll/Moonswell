package com.antigravity.companion.harness

import android.content.Context
import com.antigravity.companion.data.ApiKeyCard
import com.antigravity.companion.data.ChatAttachment
import com.antigravity.companion.data.ChatMessage
import com.antigravity.companion.data.ChatSession
import com.antigravity.companion.data.ContextBreakdown
import com.antigravity.companion.data.McpArchiveRuntime
import com.antigravity.companion.data.McpServerConfig
import com.antigravity.companion.data.MemoryCategory
import com.antigravity.companion.data.MessageRole
import com.antigravity.companion.data.ModelPricingRepository
import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.PricingCalculator
import com.antigravity.companion.data.SkillEntry
import com.antigravity.companion.data.SubSessionStatus
import com.antigravity.companion.data.ToolCallRecord
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.data.TurnUsageStats
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.data.WorkspaceDocsRepository
import com.antigravity.companion.system.AppNotificationManager
import com.antigravity.companion.system.AttachmentStorage
import com.antigravity.companion.system.DeviceControlManager
import com.antigravity.companion.system.DeviceGalleryManager
import com.antigravity.companion.system.MoonflowAccessibilityService
import com.antigravity.companion.system.ApprovedPhoneWindow
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.withContext
import com.antigravity.companion.ui.components.GenerativeUiParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import com.antigravity.companion.data.AppSettingsRepository
import com.antigravity.companion.data.ThinkingTierCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.R
import java.time.LocalDate
import java.util.UUID

enum class ToolApprovalDecision {
    ALLOW_ONCE,
    ALLOW_SESSION,
    DENY,
}

enum class ToolPermissionOutcome {
    ALLOW,
    ASK,
    DENY,
}

data class PendingToolApproval(
    val id: String = "apr_${UUID.randomUUID().toString().take(8)}",
    val record: ToolCallRecord,
    val recipient: String? = null,
    val returnToExternalApp: Boolean = false,
    val deferred: CompletableDeferred<ToolApprovalDecision>,
)

data class ToolExecOutput(
    val text: String,
    val attachedImages: List<WireImageAttachment> = emptyList(),
)

sealed interface HarnessEvent {
    data class ThinkingDelta(val delta: String) : HarnessEvent
    data class TextDelta(val delta: String) : HarnessEvent
    data class ApprovalRequired(val pending: PendingToolApproval) : HarnessEvent
    data class ToolStarted(val record: ToolCallRecord) : HarnessEvent
    data class ToolFinished(val record: ToolCallRecord) : HarnessEvent
    data class UsageUpdated(val usage: TurnUsageStats) : HarnessEvent
    data class Finished(val finalMessage: ChatMessage) : HarnessEvent
    data class Failed(val message: String) : HarnessEvent
}

/**
 * Pure permission gate policy evaluated before every Agent tool invocation.
 * Priority: Sensitive Phone Use Screen Hard Guard > Per-tool session override > Session approved set > Template policy.
 */
object ToolPermissionPolicy {
    val READ_ONLY_BUILTIN_TOOLS: Set<String> = setOf(
        "web_search",
        "web_fetch_page",
        "ui_generative_render",
        "skill_list",
        "skill_read",
        "agents_md_list",
        "agents_md_read",
        "memory_list",
        "memory_read",
        "session_list_all",
        "pricing_sync_online",
        "device_status",
        "device_list_apps",
        "mcp_list_managed_archives",
        "phone_wait",
        "phone_request_user_handoff",
    )

    val PHONE_ACTUATOR_TOOLS: Set<String> = setOf(
        "phone_tap",
        "phone_tap_text",
        "phone_swipe",
        "phone_type_text",
        "phone_global_action",
    )

    private val AUTOMATIC_PHONE_USE_TOOLS = PHONE_ACTUATOR_TOOLS + setOf(
        "device_launch_app",
        "phone_ui_tree",
        "phone_screenshot",
        "phone_wait",
        "phone_request_user_handoff",
    )

    fun usesAutomaticPhoneUse(template: PermissionTemplate, toolName: String, subSessionDepth: Int): Boolean =
        template == PermissionTemplate.TURBO && subSessionDepth == 0 && toolName in AUTOMATIC_PHONE_USE_TOOLS

    fun evaluate(
        template: PermissionTemplate,
        toolName: String,
        sessionApprovedTools: Set<String>,
        overrides: Map<String, ToolPermissionOverride> = emptyMap(),
        forceAskForSensitiveScreen: Boolean = false,
    ): ToolPermissionOutcome {
        if (forceAskForSensitiveScreen && toolName in PHONE_ACTUATOR_TOOLS) {
            return if (overrides[toolName] == ToolPermissionOverride.DENY) {
                ToolPermissionOutcome.DENY
            } else {
                ToolPermissionOutcome.ASK
            }
        }
        when (overrides[toolName]) {
            ToolPermissionOverride.DENY -> return ToolPermissionOutcome.DENY
            ToolPermissionOverride.ALLOW -> return ToolPermissionOutcome.ALLOW
            ToolPermissionOverride.ASK -> return ToolPermissionOutcome.ASK
            ToolPermissionOverride.INHERIT, null -> Unit
        }
        if (toolName in sessionApprovedTools) return ToolPermissionOutcome.ALLOW
        return when (template) {
            PermissionTemplate.TURBO -> ToolPermissionOutcome.ALLOW
            PermissionTemplate.BALANCED -> {
                if (toolName in READ_ONLY_BUILTIN_TOOLS) ToolPermissionOutcome.ALLOW else ToolPermissionOutcome.ASK
            }
            PermissionTemplate.STRICT -> ToolPermissionOutcome.ASK
        }
    }

    fun forRecipient(
        policy: ToolPermissionOutcome,
        restricted: Boolean,
        hasGrant: Boolean,
        override: ToolPermissionOverride?,
        automaticPhoneUse: Boolean = false,
    ): ToolPermissionOutcome =
        when {
            automaticPhoneUse || policy == ToolPermissionOutcome.DENY -> policy
            restricted && !hasGrant -> ToolPermissionOutcome.ASK
            restricted && override != ToolPermissionOverride.ASK -> ToolPermissionOutcome.ALLOW
            else -> policy
        }

    fun requiresApproval(
        template: PermissionTemplate,
        toolName: String,
        sessionApprovedTools: Set<String>,
        overrides: Map<String, ToolPermissionOverride> = emptyMap(),
        forceAskForSensitiveScreen: Boolean = false,
    ): Boolean = evaluate(template, toolName, sessionApprovedTools, overrides, forceAskForSensitiveScreen) == ToolPermissionOutcome.ASK
}

interface AgentBackend {
    val backendName: String
    val isPreviewStub: Boolean

    fun runTurn(
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        explicitDirectives: String = "",
        userAttachments: List<com.antigravity.companion.data.ChatAttachment> = emptyList(),
    ): Flow<HarnessEvent>
}

class AcpPreviewBackend : AgentBackend {
    override val backendName: String = "Antigravity ACP (Preview)"
    override val isPreviewStub: Boolean = true

    override fun runTurn(
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        explicitDirectives: String,
        userAttachments: List<com.antigravity.companion.data.ChatAttachment>,
    ): Flow<HarnessEvent> = flow {
        emit(HarnessEvent.Failed("Antigravity ACP 处于 Preview 状态，当前请使用 API Key 模式。"))
    }
}

class DirectApiHarnessBackend(
    private val appContext: Context,
    private val vault: VaultRepository,
    private val pricingRepo: ModelPricingRepository,
    private val docsRepo: WorkspaceDocsRepository = WorkspaceDocsRepository(appContext),
) : AgentBackend {

    override val backendName: String = "Moonswell Direct API"
    override val isPreviewStub: Boolean = false

    private val json = Json { ignoreUnknownKeys = true }
    private val settings = AppSettingsRepository(appContext)

    companion object {
        const val MAX_TOOL_ROUNDS = 24
        const val MAX_PHONE_USE_ROUNDS = 28
        const val MAX_SUBSESSION_ROUNDS = 6

        private val compactJson = Json { ignoreUnknownKeys = true }

        /**
         * Keeps long-horizon multi-step Phone Use conversations lightweight and fast:
         * - Retains full Base64 images only for the latest [keepLastImages] vision messages;
         * - Strips verbose `ui_after` node arrays from tool responses older than the latest [keepLastUiAfterTools],
         *   while keeping `action_result` and `status` intact.
         */
        fun compactInFlightHistory(
            history: List<WireMessage>,
            keepLastImages: Int = 2,
            keepLastUiAfterTools: Int = 3,
        ): List<WireMessage> {
            val imageIndices = history.indices.filter { history[it].images.isNotEmpty() }
            val keepImgSet = imageIndices.takeLast(keepLastImages.coerceAtLeast(1)).toSet()

            val uiToolIndices = history.indices.filter { idx ->
                val m = history[idx]
                m.role == "tool" && m.content.contains("\"ui_after\"")
            }
            val keepUiSet = uiToolIndices.takeLast(keepLastUiAfterTools.coerceAtLeast(1)).toSet()

            return history.mapIndexed { idx, msg ->
                var out = msg
                if (msg.images.isNotEmpty() && idx !in keepImgSet) {
                    val note = "[较早的 ${msg.images.size} 张视觉图像已自动压缩以节省长程上下文]"
                    out = out.copy(
                        content = if (out.content.isBlank()) note else "${out.content}\n$note",
                        images = emptyList(),
                    )
                }
                if (out.role == "tool" && idx in uiToolIndices && idx !in keepUiSet) {
                    val compacted = runCatching {
                        val obj = compactJson.parseToJsonElement(out.content).jsonObject
                        val actionRes = obj["action_result"]?.jsonPrimitive?.contentOrNull
                        val status = obj["status"]?.jsonPrimitive?.contentOrNull
                        buildJsonObject {
                            status?.let { put("status", it) }
                            actionRes?.let { put("action_result", it) }
                            put("ui_after_compacted", true)
                        }.toString()
                    }.getOrNull()
                    if (compacted != null) {
                        out = out.copy(content = compacted)
                    }
                }
                out
            }
        }

        internal fun isTransientStreamError(exc: Throwable): Boolean {
            if (exc is kotlinx.coroutines.CancellationException) return false
            if (exc is java.io.IOException) return true
            val msg = exc.message.orEmpty()
            return msg.contains("HTTP 429") ||
                msg.contains("HTTP 500") ||
                msg.contains("HTTP 502") ||
                msg.contains("HTTP 503") ||
                msg.contains("HTTP 504") ||
                msg.contains("timeout", ignoreCase = true) ||
                msg.contains("reset by peer", ignoreCase = true) ||
                msg.contains("unexpected end of stream", ignoreCase = true)
        }

        /**
         * Single-Gate Unified MCP Registry Collector:
         * ALL Agent tools — including built-in Moonswell Core capabilities — MUST be registered
         * and enabled inside an MCP server entry to be visible or callable by the model.
         */
        fun collectRegisteredTools(mcpServers: List<McpServerConfig>): List<WireToolDef> {
            val list = mutableListOf<WireToolDef>()
            mcpServers.filter { it.enabled }.forEach { srv ->
                srv.discoveredTools
                    .filter { it.name !in srv.disabledTools }
                    .forEach { t ->
                        val wireName = if (srv.isBuiltIn) t.name else "mcp__${srv.id}__${t.name}"
                        val descPrefix = if (srv.isBuiltIn) "" else "[MCP: ${srv.name}] "
                        list.add(
                            WireToolDef(
                                name = wireName,
                                description = "$descPrefix${t.description}",
                                parametersSchemaJson = t.inputSchemaJson,
                            ),
                        )
                    }
            }
            return list
        }

        /** Back-compat accessor derived strictly from the default Moonswell Core MCP registration. */
        val BUILTIN_TOOL_DEFS: List<WireToolDef>
            get() = collectRegisteredTools(listOf(VaultRepository.defaultCoreMcpServer()))
    }

    fun buildSystemPrompt(
        enabledSkills: List<SkillEntry>,
        compactedSummary: String,
        attachedAgentDocNames: List<String> = emptyList(),
        isSubSession: Boolean = false,
        generativeUiEnabled: Boolean = true,
        phoneUseEnabled: Boolean = true,
        explicitDirectives: String = "",
    ): String = buildString {
        val today = runCatching { LocalDate.now().toString() }.getOrDefault("2026-11-26")
        if (isSubSession) {
            appendLine("You are a focused Moonswell Read-Only Sub-Agent spawned by the main conversation to complete one delegated subtask concisely and accurately.")
        } else {
            appendLine("You are Moonswell, a crisp, helpful AI assistant running natively on Android 15.")
        }
        appendLine("Current local device date: $today.")
        appendLine("Respond in the user's language (default Chinese when the user speaks Chinese).")
        appendLine("Use rich Markdown formatting cleanly: headings, tables, fenced code blocks, GitHub callouts (`> [!TIP]` / `> [!IMPORTANT]` / `> [!WARNING]`), and LaTeX math (`\$...\$` inline, `\$\$...\$\$` display).")
        appendLine("Use registered Moonswell Core MCP tools proactively: web search (`web_search`, `web_fetch_page`), sub-session delegation (`subsession_spawn`), cross-session lookup (`session_list_all`, `session_read_messages`), self-authored skills (`skill_create_or_update`), `Agents.md` & `Memory.md` maintenance, gallery vision search, device controls, and Phone Use.")
        appendLine("When presenting photos or videos found from the user's phone gallery, ALWAYS include clickable Moonswell media links using `[描述](moonswell-media://image/<id>)` or `[描述](moonswell-media://video/<id>)` so Moonswell renders live preview cards that jump directly into the system gallery.")

        if (generativeUiEnabled) {
            appendLine()
            appendLine(GenerativeUiParser.SYSTEM_PROMPT_GUIDE)
        }

        if (phoneUseEnabled) {
            appendLine(
                """
                |
                |## Phone Use 5-Step Efficiency & Manual-Handoff SOP
                |1. Direct Entry: NEVER swipe around the launcher searching for icons — call `device_launch_app` directly (it automatically returns `ui_after` when Accessibility is active!).
                |2. Text-Tree First: Start with `phone_ui_tree` or direct `phone_tap_text(query)` (instant, low tokens). Use `phone_screenshot` ONLY when UI tree lacks labels (canvas, game, pure icon, image ad).
                |3. Zero Redundant Reads: `phone_tap`, `phone_tap_text`, `phone_swipe`, `phone_type_text`, `phone_global_action`, and `device_launch_app` automatically return `ui_after`. Plan your next step directly from `ui_after` without calling `phone_ui_tree` again!
                |4. Smart Recovery: If a screen is loading or transitioning, call `phone_wait`. If 2 taps fail to change the screen, take 1 `phone_screenshot` or navigate `back`. Keep executing tool steps until the user's goal is truly complete!
                |5. Non-Destructive Manual Handoff: Whenever the screen requires user password, SMS OTP, CAPTCHA, login, biometric/payment confirmation, or `sensitive_screen` is true, DO NOT give up or abort the turn — call `phone_request_user_handoff(instruction, reason)`! Moonswell pauses cleanly, prompts the user on-screen, and resumes with fresh `ui_after` once the user taps Continue. Only stop immediately if a tool returns `status: "aborted_by_user"` or an explicit Kill Switch interruption reason (then report that exact reason clearly).
                """.trimMargin(),
            )
        }

        // Mount primary AGENTS.md + session-attached Agents.md + Memory.md
        val workspaceBlock = docsRepo.buildPromptInjection(attachedAgentDocNames)
        if (workspaceBlock.isNotBlank()) {
            append(workspaceBlock)
        }

        if (enabledSkills.isNotEmpty()) {
            appendLine("\n## Enabled Skills (call `skill_read` when relevant)")
            enabledSkills.forEach { s ->
                appendLine("- `${s.name}`: ${s.description}")
            }
        }
        if (compactedSummary.isNotBlank()) {
            appendLine("\n## Earlier Conversation Summary")
            appendLine(compactedSummary)
        }
        if (explicitDirectives.isNotBlank()) {
            append(explicitDirectives)
        }
    }

    fun collectActiveTools(enabledMcpServers: List<McpServerConfig>): List<WireToolDef> =
        collectRegisteredTools(enabledMcpServers)

    fun estimateContext(
        session: ChatSession,
        modelId: String,
        enabledSkills: List<SkillEntry>,
        enabledMcpServers: List<McpServerConfig>,
    ): ContextBreakdown {
        val pricing = pricingRepo.lookup(modelId)
        val activeNames = collectActiveTools(enabledMcpServers).map { it.name }.toSet()
        val baseSystem = buildSystemPrompt(
            enabledSkills = emptyList(),
            compactedSummary = "",
            attachedAgentDocNames = session.attachedAgentDocNames,
            isSubSession = session.isSubSession,
            generativeUiEnabled = "ui_generative_render" in activeNames,
            phoneUseEnabled = activeNames.any { it.startsWith("phone_") },
        )
        val tools = collectActiveTools(enabledMcpServers)
        return TokenEstimator.buildContextBreakdown(
            baseSystemPrompt = baseSystem,
            enabledSkills = enabledSkills,
            toolSchemasJson = tools.map { "${it.name}:${it.description}:${it.parametersSchemaJson}" },
            messages = session.messages,
            compactedSummary = session.compactedSummary,
            contextWindow = pricing?.contextWindow ?: 128_000,
        )
    }

    override fun runTurn(
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        explicitDirectives: String,
        userAttachments: List<ChatAttachment>,
    ): Flow<HarnessEvent> = runTurnInternal(
        session = session,
        userText = userText,
        card = card,
        modelId = modelId,
        subSessionDepth = if (session.isSubSession) 1 else 0,
        explicitDirectives = explicitDirectives,
        userAttachments = userAttachments,
    )

    private fun runTurnInternal(
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        subSessionDepth: Int,
        explicitDirectives: String = "",
        userAttachments: List<ChatAttachment> = emptyList(),
    ): Flow<HarnessEvent> = flow {
        val (effectiveLevel, effectiveWire) = ThinkingTierCatalog.effectiveRequest(
            card.provider, modelId, settings.state.first().workspace.customThinkingTiersJson, session,
        )
        val apiKey = vault.decryptApiKey(card)
        if (apiKey.isBlank()) {
            emit(HarnessEvent.Failed("当前密钥缺少有效 API Key，请在「密钥」页检查配置。"))
            return@flow
        }
        if (card.blockWhenBudgetExceeded && card.isBudgetExceeded) {
            emit(
                HarnessEvent.Failed(
                    "「${card.label}」已达预算上限 ($${String.format("%.2f", card.budgetLimitUsd ?: 0.0)})。",
                ),
            )
            return@flow
        }

        fun systemPromptFor(snapshot: VaultSnapshot, toolNames: Set<String>) = buildSystemPrompt(
            enabledSkills = snapshot.skills.filter { it.enabled },
            compactedSummary = session.compactedSummary,
            attachedAgentDocNames = session.attachedAgentDocNames,
            isSubSession = subSessionDepth > 0,
            generativeUiEnabled = "ui_generative_render" in toolNames,
            phoneUseEnabled = toolNames.any { it.startsWith("phone_") },
            explicitDirectives = explicitDirectives,
        )

        val (attTextBlock, attImages) = AttachmentStorage.toWirePayload(userAttachments, includeImages = true)
        val composedUserContent = buildString {
            val base = userText.trim()
            if (base.isNotEmpty()) append(base)
            if (attTextBlock.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(attTextBlock)
            }
            if (isEmpty() && attImages.isNotEmpty()) {
                append("请分析我上传的附件内容。")
            }
        }
        val wireMessages = buildWireHistory(session.messages) + WireMessage(
            role = "user",
            content = composedUserContent,
            images = attImages,
        )
        val mutableHistory = wireMessages.toMutableList()
        val sessionApproved = session.sessionApprovedTools.toMutableSet()
        val toolOverrides = session.toolPermissionOverrides.toMutableMap()

        val accText = StringBuilder()
        val accThinking = StringBuilder()
        val allToolRecords = mutableListOf<ToolCallRecord>()

        var sumInput = 0
        var sumOutput = 0
        var sumCacheRead = 0
        var sumCacheWrite = 0
        var sumReasoning = 0
        var sumCost = 0.0

        var usedPhoneUseInTurn = explicitDirectives.contains("PhoneUse", ignoreCase = true) ||
            userText.contains("@PhoneUse", ignoreCase = true)
        var emptyRecoveries = 0
        var lastRoundRanTools = false
        var interruptedByKillSwitch = false

        try {
            var round = 0
            while (true) {
                val currentMaxRounds = when {
                    subSessionDepth > 0 -> MAX_SUBSESSION_ROUNDS
                    usedPhoneUseInTurn -> MAX_PHONE_USE_ROUNDS
                    else -> MAX_TOOL_ROUNDS
                }
                if (round >= currentMaxRounds) break
                round++
                lastRoundRanTools = false

                val roundSnapshot = vault.state.value
                // Child sub-sessions cannot recursively spawn more sub-sessions (depth limit = 1)
                val activeTools = collectActiveTools(roundSnapshot.mcpServers).let { list ->
                    if (subSessionDepth > 0) list.filterNot { it.name == "subsession_spawn" } else list
                }
                val activeToolNames = activeTools.map { it.name }.toSet()
                val systemPrompt = systemPromptFor(roundSnapshot, activeToolNames)

                val roundText = StringBuilder()
                val roundToolCalls = mutableListOf<WireToolCall>()
                val roundThinkingBlocks = mutableListOf<WireThinkingBlock>()
                val responseReasoning = mutableListOf<JsonObject>()
                var roundUsage: RawTokenUsage? = null
                var roundFinishReason: String? = null

                val requestMessages = if (mutableHistory.size > 6) {
                    compactInFlightHistory(mutableHistory)
                } else {
                    mutableHistory
                }

                // Resilient streaming with up to 2 automatic retries on transient network / 429 / 5xx blips
                var streamAttempt = 0
                while (true) {
                    try {
                        ProviderApiClient.streamTurn(
                            card = card,
                            apiKey = apiKey,
                            modelId = modelId,
                            systemPrompt = systemPrompt,
                            messages = requestMessages,
                            tools = activeTools,
                            thinkingLevel = effectiveLevel,
                            thinkingTierWire = effectiveWire,
                        ).collect { chunk ->
                            when (chunk) {
                                is StreamChunk.ThinkingDelta -> {
                                    accThinking.append(chunk.text)
                                    emit(HarnessEvent.ThinkingDelta(chunk.text))
                                }
                                is StreamChunk.ResponseReasoning -> responseReasoning.add(chunk.item)
                                is StreamChunk.ThinkingBlockReady -> {
                                    roundThinkingBlocks.add(chunk.block)
                                }
                                is StreamChunk.TextDelta -> {
                                    roundText.append(chunk.text)
                                    accText.append(chunk.text)
                                    emit(HarnessEvent.TextDelta(chunk.text))
                                }
                                is StreamChunk.ToolCallReady -> roundToolCalls.add(chunk.call)
                                is StreamChunk.FinishReason -> roundFinishReason = chunk.reason
                                is StreamChunk.UsageReport -> roundUsage = chunk.usage
                            }
                        }
                        break
                    } catch (exc: Exception) {
                        if (exc is CancellationException) throw exc
                        val canRetry = streamAttempt < 2 &&
                            roundText.isEmpty() &&
                            roundToolCalls.isEmpty() &&
                            !MoonflowAccessibilityService.isAbortedForActiveTurn() &&
                            isTransientStreamError(exc)
                        if (!canRetry) throw exc
                        streamAttempt++
                        delay(streamAttempt * 900L)
                    }
                }

                val pricing = pricingRepo.lookup(modelId)
                val usage = roundUsage ?: RawTokenUsage(
                    inputTokens = TokenEstimator.estimate(systemPrompt) +
                        requestMessages.sumOf { TokenEstimator.estimate(it.content) },
                    outputTokens = TokenEstimator.estimate(roundText.toString()),
                )
                val roundCost = PricingCalculator.calculateTurnCostUsd(
                    pricing = pricing,
                    inputTokens = usage.inputTokens,
                    outputTokens = usage.outputTokens,
                    cacheReadTokens = usage.cacheReadTokens,
                    cacheWriteTokens = usage.cacheWriteTokens,
                )

                val roundTurnStats = TurnUsageStats(
                    inputTokens = usage.inputTokens,
                    outputTokens = usage.outputTokens,
                    cacheReadTokens = usage.cacheReadTokens,
                    cacheWriteTokens = usage.cacheWriteTokens,
                    reasoningTokens = usage.reasoningTokens,
                    costUsd = roundCost,
                )
                if (roundTurnStats.totalTokens > 0 || roundTurnStats.costUsd > 0.0) {
                    vault.recordTurnUsage(
                        card = card,
                        modelId = modelId,
                        sessionId = session.id,
                        usage = roundTurnStats,
                    )
                }

                sumInput += usage.inputTokens
                sumOutput += usage.outputTokens
                sumCacheRead += usage.cacheReadTokens
                sumCacheWrite += usage.cacheWriteTokens
                sumReasoning += usage.reasoningTokens
                sumCost += roundCost

                val aggUsage = TurnUsageStats(
                    inputTokens = sumInput,
                    outputTokens = sumOutput,
                    cacheReadTokens = sumCacheRead,
                    cacheWriteTokens = sumCacheWrite,
                    reasoningTokens = sumReasoning,
                    costUsd = sumCost,
                )
                emit(HarnessEvent.UsageUpdated(aggUsage))

                if (roundToolCalls.isEmpty()) {
                    // Recover cleanly from Gemini MALFORMED_FUNCTION_CALL or silent empty post-tool rounds
                    // instead of abruptly ending long-horizon Phone Use sessions!
                    val isMalformedOrSilent = roundFinishReason.equals("MALFORMED_FUNCTION_CALL", ignoreCase = true) ||
                        (round > 1 && roundText.isBlank())
                    if (isMalformedOrSilent && emptyRecoveries < 2 && !MoonflowAccessibilityService.isAbortedForActiveTurn()) {
                        emptyRecoveries++
                        mutableHistory.add(
                            WireMessage(
                                role = "user",
                                content = "上一轮模型返回为空或工具调用格式异常（finishReason=${roundFinishReason ?: "empty"}）。请继续发出下一步有效工具调用，或若任务已经完成请直接向用户清晰总结结果。",
                            ),
                        )
                        continue
                    }
                    break
                }

                lastRoundRanTools = true
                if (roundToolCalls.any { it.name.startsWith("phone_") || it.name == "device_launch_app" }) {
                    usedPhoneUseInTurn = true
                }

                mutableHistory.add(
                    WireMessage(
                        role = "assistant",
                        content = roundText.toString(),
                        toolCalls = roundToolCalls,
                        thinkingBlocks = roundThinkingBlocks,
                        responseReasoning = responseReasoning,
                    ),
                )

                val roundAttachedImages = mutableListOf<WireImageAttachment>()

                // Fast-path: execute concurrent auto-allowed read-only tools in parallel (cuts multi-search/fetch latency by 50–70%!)
                // Exclude interactive `phone_request_user_handoff` from parallel batching so UI prompts run cleanly in sequence.
                val canRunAllParallel = roundToolCalls.size > 1 && roundToolCalls.all { tc ->
                    tc.name in activeToolNames &&
                        !ReleasePrivacy.protectedTool(tc.name) &&
                        tc.name in ToolPermissionPolicy.READ_ONLY_BUILTIN_TOOLS &&
                        ToolPermissionPolicy.evaluate(
                            template = session.permissionTemplate,
                            toolName = tc.name,
                            sessionApprovedTools = sessionApproved,
                            overrides = toolOverrides,
                            forceAskForSensitiveScreen = false,
                        ) == ToolPermissionOutcome.ALLOW
                }

                if (canRunAllParallel) {
                    val startedList = roundToolCalls.map { tc ->
                        ToolCallRecord(id = tc.id, name = tc.name, argumentsJson = tc.argumentsJson, running = true).also {
                            emit(HarnessEvent.ToolStarted(it))
                        }
                    }
                    val parallelResults = coroutineScope {
                        roundToolCalls.mapIndexed { idx, tc ->
                            async {
                                val t0 = System.currentTimeMillis()
                                val res = executeTool(
                                    call = tc,
                                    currentSession = session,
                                    card = card,
                                    modelId = modelId,
                                    roundSnapshot = roundSnapshot,
                                    subSessionDepth = subSessionDepth,
                                )
                                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                                Triple(startedList[idx], res, elapsed)
                            }
                        }.awaitAll()
                    }
                    parallelResults.forEachIndexed { idx, (started, execResult, elapsed) ->
                        val tc = roundToolCalls[idx]
                        val payload = execResult.getOrNull()
                        if (payload != null && payload.attachedImages.isNotEmpty()) {
                            roundAttachedImages.addAll(payload.attachedImages)
                        }
                        val finished = started.copy(
                            resultText = payload?.text ?: (execResult.exceptionOrNull()?.message ?: "工具执行失败"),
                            isError = execResult.isFailure,
                            durationMs = elapsed,
                            running = false,
                            awaitingApproval = false,
                        )
                        allToolRecords.add(finished)
                        emit(HarnessEvent.ToolFinished(finished))
                        mutableHistory.add(
                            WireMessage(
                                role = "tool",
                                content = finished.resultText.orEmpty(),
                                toolCallId = tc.id,
                                toolName = tc.name,
                            ),
                        )
                    }
                } else for (tc in roundToolCalls) {
                    if (MoonflowAccessibilityService.isAbortedForActiveTurn()) {
                        interruptedByKillSwitch = true
                        break
                    }

                    val baseRecord = ToolCallRecord(
                        id = tc.id,
                        name = tc.name,
                        argumentsJson = tc.argumentsJson,
                    )

                    if (tc.name !in activeToolNames || !isToolRegistered(vault.state.value, tc.name)) {
                        val blocked = baseRecord.copy(
                            resultText = "工具未在插件中心登记或已关闭 (${tc.name})",
                            isError = true,
                            deniedByUser = true,
                        )
                        allToolRecords.add(blocked)
                        emit(HarnessEvent.ToolFinished(blocked))
                        mutableHistory.add(
                            WireMessage(
                                role = "tool",
                                content = "Tool ${tc.name} is not registered or is disabled in Plugins.",
                                toolCallId = tc.id,
                                toolName = tc.name,
                            ),
                        )
                        continue
                    }

                    // Non-destructive on-screen Manual Handoff when a Phone Use actuator meets a sensitive screen
                    // (password / payment / OTP / CAPTCHA): pause cleanly on top of the active app instead of aborting!
                    val sensitiveState = MoonflowAccessibilityService.lastSensitiveScreen
                    val sensitiveForceAsk = sensitiveState.isSensitive &&
                        tc.name in ToolPermissionPolicy.PHONE_ACTUATOR_TOOLS

                    // Child sub-sessions inherit parent's approved policy, but cannot pop up interactive approval loops
                    // for unapproved high-risk tools — they gracefully decline unapproved writes instead.
                    val originalOutcome = ToolPermissionPolicy.evaluate(
                        template = session.permissionTemplate,
                        toolName = tc.name,
                        sessionApprovedTools = sessionApproved,
                        overrides = toolOverrides,
                        forceAskForSensitiveScreen = sensitiveForceAsk,
                    )

                    val restricted = ReleasePrivacy.protectedTool(tc.name)
                    val server = roundSnapshot.mcpServers.firstOrNull { tc.name.startsWith("mcp__${it.id}__") }
                    val archive = server?.archiveId?.let { id -> roundSnapshot.mcpArchives.find { it.id == id } }
                    val destinations = when (tc.name) {
                        "web_fetch_page" -> listOfNotNull(runCatching { json.parseToJsonElement(tc.argumentsJson).jsonObject["url"]?.jsonPrimitive?.contentOrNull }.getOrNull())
                        "web_search" -> listOfNotNull(
                            when (vault.state.value.webSearchProvider) {
                                "tavily" -> "https://api.tavily.com"
                                "brave" -> "https://api.search.brave.com"
                                else -> null
                            },
                            "https://www.bing.com", "https://html.duckduckgo.com", "https://news.google.com",
                        )
                        "pricing_sync_online" -> listOf("https://models.dev")
                        "mcp_install_from_github" -> listOf("https://api.github.com", "https://raw.githubusercontent.com")
                        else -> listOfNotNull(archive?.declarativeTools?.find { tc.name.endsWith("__" + it.name) }?.urlTemplate ?: server?.url)
                    }
                    val operationTarget = destinations.joinToString("|")
                    val recipient = (listOf(card.baseUrl) + destinations).map(ReleasePrivacy::recipient)
                        .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                    val scopedGrant = ReleasePrivacy.hasToolGrant(session.id, card.baseUrl, tc.name, operationTarget)
                    val override = toolOverrides[tc.name]
                    val automaticPhoneUse = ToolPermissionPolicy.usesAutomaticPhoneUse(
                        session.permissionTemplate, tc.name, subSessionDepth,
                    )
                    val outcome = ToolPermissionPolicy.forRecipient(
                        originalOutcome, restricted, scopedGrant, override, automaticPhoneUse,
                    )
                    if (outcome == ToolPermissionOutcome.DENY) {
                        val denied = baseRecord.copy(
                            resultText = "已被当前会话权限策略禁止 (${tc.name})",
                            isError = true,
                            deniedByUser = true,
                        )
                        allToolRecords.add(denied)
                        emit(HarnessEvent.ToolFinished(denied))
                        mutableHistory.add(
                            WireMessage(
                                role = "tool",
                                content = "Tool ${tc.name} is blocked by session permission policy.",
                                toolCallId = tc.id,
                                toolName = tc.name,
                            ),
                        )
                        continue
                    }

                    val directHandoff = automaticPhoneUse && sensitiveForceAsk && override != ToolPermissionOverride.ASK
                    val requiresReview = outcome == ToolPermissionOutcome.ASK && !directHandoff
                    val reviewTarget = if (requiresReview && tc.name.startsWith("phone_")) {
                        MoonflowAccessibilityService.foregroundPackage()?.takeIf { it != appContext.packageName }
                    } else null

                    if (requiresReview) {
                        if (subSessionDepth > 0) {
                            val blocked = baseRecord.copy(
                                resultText = "只读子会话不可未经主会话授权直接执行受限工具 (${tc.name})",
                                isError = true,
                                deniedByUser = true,
                            )
                            allToolRecords.add(blocked)
                            emit(HarnessEvent.ToolFinished(blocked))
                            mutableHistory.add(
                                WireMessage(
                                    role = "tool",
                                    content = "Sub-session cannot run unapproved tool ${tc.name}. Return findings to parent.",
                                    toolCallId = tc.id,
                                    toolName = tc.name,
                                ),
                            )
                            continue
                        }

                        val awaitingRecord = baseRecord.copy(running = false, awaitingApproval = true)
                        emit(HarnessEvent.ToolStarted(awaitingRecord))

                        val deferred = CompletableDeferred<ToolApprovalDecision>()
                        emit(HarnessEvent.ApprovalRequired(PendingToolApproval(
                            record = awaitingRecord,
                            recipient = recipient.takeIf { restricted },
                            returnToExternalApp = reviewTarget != null,
                            deferred = deferred,
                        )))

                        when (deferred.await()) {
                            ToolApprovalDecision.DENY -> {
                                val denied = awaitingRecord.copy(
                                    resultText = "用户已拒绝执行工具 (${tc.name})",
                                    isError = true,
                                    running = false,
                                    awaitingApproval = false,
                                    deniedByUser = true,
                                )
                                allToolRecords.add(denied)
                                emit(HarnessEvent.ToolFinished(denied))
                                mutableHistory.add(
                                    WireMessage(
                                        role = "tool",
                                        content = "Permission denied by user for tool ${tc.name}.",
                                        toolCallId = tc.id,
                                        toolName = tc.name,
                                    ),
                                )
                                continue
                            }
                            ToolApprovalDecision.ALLOW_SESSION -> {
                                if (restricted) {
                                    ReleasePrivacy.allowTool(session.id, card.baseUrl, tc.name, operationTarget)
                                } else {
                                    sessionApproved.add(tc.name)
                                    toolOverrides[tc.name] = ToolPermissionOverride.ALLOW
                                    vault.approveToolForSession(session.id, tc.name)
                                }
                            }
                            ToolApprovalDecision.ALLOW_ONCE -> Unit
                        }
                        if (reviewTarget != null && !MoonflowAccessibilityService.awaitApprovedApp(reviewTarget)) {
                            error(appContext.getString(R.string.release_return_target))
                        }
                    }

                    if (sensitiveForceAsk && subSessionDepth == 0 && toolOverrides[tc.name] != ToolPermissionOverride.DENY) {
                        val handoffStarted = baseRecord.copy(running = true, awaitingApproval = false)
                        emit(HarnessEvent.ToolStarted(handoffStarted))
                        val t0 = System.currentTimeMillis()
                        val handoffResult = MoonflowAccessibilityService.performUserHandoff(
                            instruction = appContext.getString(R.string.release_manual),
                            reason = sensitiveState.category,
                            provider = card.provider,
                        )
                        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        val finished = handoffStarted.copy(
                            resultText = handoffResult.getOrNull() ?: (handoffResult.exceptionOrNull()?.message ?: "人工接管中断"),
                            isError = handoffResult.isFailure,
                            durationMs = elapsed,
                            running = false,
                            awaitingApproval = false,
                        )
                        allToolRecords.add(finished)
                        emit(HarnessEvent.ToolFinished(finished))
                        mutableHistory.add(
                            WireMessage(
                                role = "tool",
                                content = finished.resultText.orEmpty(),
                                toolCallId = tc.id,
                                toolName = tc.name,
                            ),
                        )
                        continue
                    }

                    val started = baseRecord.copy(running = true, awaitingApproval = false)
                    emit(HarnessEvent.ToolStarted(started))

                    val t0 = System.currentTimeMillis()
                    val approvedWindow = reviewTarget?.let(::ApprovedPhoneWindow) ?: EmptyCoroutineContext
                    val execResult = withContext(approvedWindow) {
                        executeTool(
                            call = tc,
                            currentSession = session,
                            card = card,
                            modelId = modelId,
                            roundSnapshot = roundSnapshot,
                            subSessionDepth = subSessionDepth,
                        )
                    }
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

                    val captured = execResult.getOrNull()
                    val needsHandoff = (tc.name.startsWith("phone_") || tc.name == "device_launch_app") &&
                        tc.name != "phone_request_user_handoff" && MoonflowAccessibilityService.lastSensitiveScreen.isSensitive
                    val resultPayload = if (needsHandoff && subSessionDepth == 0) {
                        val reason = MoonflowAccessibilityService.lastSensitiveScreen
                        MoonflowAccessibilityService.performUserHandoff(
                            appContext.getString(R.string.release_manual),
                            reason.category, card.provider,
                        ).getOrNull()?.let { ToolExecOutput(it) }
                    } else captured
                    if (resultPayload != null && resultPayload.attachedImages.isNotEmpty()) {
                        roundAttachedImages.addAll(resultPayload.attachedImages)
                    }

                    val finished = started.copy(
                        resultText = resultPayload?.text ?: (execResult.exceptionOrNull()?.message ?: "工具执行失败"),
                        isError = execResult.isFailure,
                        durationMs = elapsed,
                        running = false,
                        awaitingApproval = false,
                    )
                    allToolRecords.add(finished)
                    emit(HarnessEvent.ToolFinished(finished))

                    mutableHistory.add(
                        WireMessage(
                            role = "tool",
                            content = finished.resultText.orEmpty(),
                            toolCallId = tc.id,
                            toolName = tc.name,
                        ),
                    )
                }

                if (interruptedByKillSwitch || MoonflowAccessibilityService.isAbortedForActiveTurn()) {
                    val reason = MoonflowAccessibilityService.lastInterruptReason
                        ?: "当前轮次 Phone Use 已被用户紧急停止"
                    if (accText.isNotEmpty() && !accText.endsWith("\n")) accText.append("\n\n")
                    val notice = "> [!WARNING]\n> **Phone Use 已中断**：$reason"
                    accText.append(notice)
                    emit(HarnessEvent.TextDelta(notice))
                    break
                }

                if (roundAttachedImages.isNotEmpty()) {
                    mutableHistory.add(
                        WireMessage(
                            role = "user",
                            content = "以下是刚刚通过视觉工具读取的图像（共 ${roundAttachedImages.size} 张）。请结合画面内容准确回应。",
                            images = roundAttachedImages,
                        ),
                    )
                }

                if (accText.isNotEmpty() && !accText.endsWith("\n")) {
                    accText.append("\n\n")
                    emit(HarnessEvent.TextDelta("\n\n"))
                }
            }

            // If we hit the round ceiling right after running tools, perform 1 clean final wrap-up turn
            // (with tools disabled) so the Agent always reports progress clearly instead of vanishing silently!
            if (lastRoundRanTools && !interruptedByKillSwitch && !MoonflowAccessibilityService.isAbortedForActiveTurn()) {
                mutableHistory.add(
                    WireMessage(
                        role = "user",
                        content = "已达到单轮最大工具步数上限，请基于刚才已完成的全部步骤向用户简明汇报当前进度与结果，若还差最后几步请告知用户发送「继续」即可衔接完成。",
                    ),
                )
                val wrapMessages = compactInFlightHistory(mutableHistory)
                runCatching {
                    ProviderApiClient.streamTurn(
                        card = card,
                        apiKey = apiKey,
                        modelId = modelId,
                        systemPrompt = systemPromptFor(vault.state.value, emptySet()),
                        messages = wrapMessages,
                        tools = emptyList(),
                        thinkingLevel = effectiveLevel,
                        thinkingTierWire = effectiveWire,
                    ).collect { chunk ->
                        when (chunk) {
                            is StreamChunk.ThinkingDelta -> {
                                accThinking.append(chunk.text)
                                emit(HarnessEvent.ThinkingDelta(chunk.text))
                            }
                            is StreamChunk.TextDelta -> {
                                accText.append(chunk.text)
                                emit(HarnessEvent.TextDelta(chunk.text))
                            }
                            else -> Unit
                        }
                    }
                }
            }

            val finalUsage = TurnUsageStats(
                inputTokens = sumInput,
                outputTokens = sumOutput,
                cacheReadTokens = sumCacheRead,
                cacheWriteTokens = sumCacheWrite,
                reasoningTokens = sumReasoning,
                costUsd = sumCost,
            )

            val assistantMsg = ChatMessage(
                id = "msg_${UUID.randomUUID().toString().take(10)}",
                role = MessageRole.ASSISTANT,
                content = accText.toString().trim(),
                thinking = accThinking.toString().trim(),
                toolCalls = allToolRecords,
                usage = finalUsage,
                modelId = modelId,
                provider = card.provider,
            )
            emit(HarnessEvent.Finished(assistantMsg))
        } catch (exc: Exception) {
            if (exc is CancellationException) throw exc
            emit(HarnessEvent.Failed(exc.message ?: "请求异常"))
        }
    }

    suspend fun compactSessionLocally(session: ChatSession): ChatSession {
        if (session.messages.size <= 4) return session
        val toArchive = session.messages.dropLast(4)
        val kept = session.messages.takeLast(4)
        val summaryLines = buildString {
            if (session.compactedSummary.isNotBlank()) {
                appendLine(session.compactedSummary)
            }
            toArchive.forEach { m ->
                val prefix = if (m.role == MessageRole.USER) "用户" else "助手"
                val snippet = m.content.replace("\n", " ").take(120)
                if (snippet.isNotBlank()) appendLine("- $prefix: $snippet")
            }
        }.trim().takeLast(2400)

        return session.copy(
            messages = kept,
            compactedSummary = summaryLines,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    private fun isToolRegistered(snapshot: VaultSnapshot, name: String): Boolean =
        collectActiveTools(snapshot.mcpServers).any { it.name == name }

    private suspend fun executeTool(
        call: WireToolCall,
        currentSession: ChatSession,
        card: ApiKeyCard,
        modelId: String,
        roundSnapshot: VaultSnapshot,
        subSessionDepth: Int,
    ): Result<ToolExecOutput> {
        val liveSnapshot = vault.state.value
        if (!isToolRegistered(liveSnapshot, call.name)) {
            return Result.failure(IllegalStateException("Tool is disabled or unavailable: ${call.name}"))
        }
        val args = runCatching {
            json.parseToJsonElement(call.argumentsJson.ifBlank { "{}" }).jsonObject
        }.getOrDefault(JsonObject(emptyMap()))

        return when {
            // --- Web Search & Page Fetch ---
            call.name == "web_search" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val topic = args["topic"]?.jsonPrimitive?.contentOrNull ?: "auto"
                val maxResults = args["max_results"]?.jsonPrimitive?.intOrNull ?: 6
                val snap = vault.state.value
                val optKey = vault.decryptWebSearchApiKey()
                WebSearchEngine.search(
                    query = query,
                    topic = topic,
                    maxResults = maxResults,
                    optionalProvider = snap.webSearchProvider,
                    optionalApiKey = optKey,
                ).map { ToolExecOutput(it) }
            }

            call.name == "web_fetch_page" -> {
                val url = args["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val focusQuery = args["focus_query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val maxChars = args["max_chars"]?.jsonPrimitive?.intOrNull ?: 3500
                WebSearchEngine.fetchPage(url = url, focusQuery = focusQuery, maxChars = maxChars).map { ToolExecOutput(it) }
            }

            // --- Generative UI Schema Helper ---
            call.name == "ui_generative_render" -> {
                Result.success(ToolExecOutput(GenerativeUiParser.SYSTEM_PROMPT_GUIDE))
            }

            // --- Read-Only Sub-Session Delegation & Cross-Session Access ---
            call.name == "subsession_spawn" -> runCatching {
                if (subSessionDepth > 0) error("子会话不支持再次递归派发子会话")
                val taskTitle = args["task_title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    .ifBlank { "子任务" }
                val instruction = args["instruction"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(instruction.isNotBlank()) { "缺少 instruction 指令参数" }
                val subModel = args["model_id"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() } ?: modelId

                // Create persistent read-only child session visible in Session Manager
                val child = vault.createSubSession(
                    parent = currentSession,
                    taskTitle = taskTitle,
                    modelId = subModel,
                    initialPrompt = instruction,
                ) ?: error(appContext.getString(com.antigravity.companion.R.string.vault_save_failed))

                var finalAssistantMsg: ChatMessage? = null
                var failReason: String? = null

                runTurnInternal(
                    session = child,
                    userText = instruction,
                    card = card,
                    modelId = subModel,
                    subSessionDepth = subSessionDepth + 1,
                ).collect { ev ->
                    when (ev) {
                        is HarnessEvent.Finished -> finalAssistantMsg = ev.finalMessage
                        is HarnessEvent.Failed -> failReason = ev.message
                        else -> Unit
                    }
                }

                val msg = finalAssistantMsg
                if (msg != null) {
                    val u = msg.usage
                    vault.updateSession(child.id) { s ->
                        s.copy(
                            messages = s.messages + msg,
                            subSessionStatus = SubSessionStatus.COMPLETED,
                            totalCostUsd = s.totalCostUsd + (u?.costUsd ?: 0.0),
                            totalInputTokens = s.totalInputTokens + (u?.inputTokens ?: 0),
                            totalCacheReadTokens = s.totalCacheReadTokens + (u?.cacheReadTokens ?: 0),
                            totalOutputTokens = s.totalOutputTokens + (u?.outputTokens ?: 0),
                        )
                    }
                    val out = buildJsonObject {
                        put("sub_session_id", child.id)
                        put("title", child.title)
                        put("status", "completed")
                        put("read_only_for_user", true)
                        put("summary", msg.content.take(4000))
                    }
                    ToolExecOutput(json.encodeToString(out))
                } else {
                    vault.updateSubSessionStatus(child.id, SubSessionStatus.FAILED)
                    error("子会话执行中断：${failReason ?: "未知原因"}")
                }
            }

            call.name == "session_list_all" -> runCatching {
                val groupFilter = args["group"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
                val tagFilter = args["tag"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
                val qFilter = args["query"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
                val matched = vault.state.value.sessions.filter { s ->
                    (groupFilter.isEmpty() || s.groupName.lowercase().contains(groupFilter)) &&
                        (tagFilter.isEmpty() || s.tags.any { it.lowercase().contains(tagFilter) }) &&
                        (qFilter.isEmpty() || s.title.lowercase().contains(qFilter) || s.messages.any { it.content.lowercase().contains(qFilter) })
                }.take(30)
                val out = buildJsonObject {
                    put("count", matched.size)
                    put(
                        "sessions",
                        buildJsonArray {
                            matched.forEach { s ->
                                add(
                                    buildJsonObject {
                                        put("session_id", s.id)
                                        put("title", s.title)
                                        if (s.groupName.isNotBlank()) put("group", s.groupName)
                                        if (s.tags.isNotEmpty()) put("tags", s.tags.joinToString(", "))
                                        put("is_sub_session", s.isSubSession)
                                        put("message_count", s.messages.size)
                                        val lastPreview = s.messages.lastOrNull()?.content?.replace("\n", " ")?.take(90).orEmpty()
                                        if (lastPreview.isNotBlank()) put("last_message_preview", lastPreview)
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "session_read_messages" -> runCatching {
                val targetId = args["session_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: 12).coerceIn(1, 30)
                val target = vault.state.value.sessions.firstOrNull { it.id == targetId }
                    ?: error("未找到会话 ID: $targetId")
                val recent = target.messages.takeLast(limit)
                val out = buildJsonObject {
                    put("session_id", target.id)
                    put("title", target.title)
                    if (target.groupName.isNotBlank()) put("group", target.groupName)
                    put(
                        "messages",
                        buildJsonArray {
                            recent.forEach { m ->
                                add(
                                    buildJsonObject {
                                        put("role", m.role.name.lowercase())
                                        put("content", m.content.take(900))
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            // --- Phone Use Native Accessibility Controls ---
            call.name == "phone_ui_tree" -> {
                val maxNodes = (args["max_nodes"]?.jsonPrimitive?.intOrNull ?: 55).coerceIn(10, 100)
                MoonflowAccessibilityService.dumpUiTree(card.provider, maxNodes).map { ToolExecOutput(it) }
            }

            call.name == "phone_screenshot" -> {
                MoonflowAccessibilityService.captureScreenForVision(card.provider).map { (summary, img) ->
                    ToolExecOutput(text = summary, attachedImages = listOf(img))
                }
            }

            call.name == "phone_tap_text" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val occurrence = args["occurrence"]?.jsonPrimitive?.intOrNull ?: 1
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performTapByText(query, occurrence, card.provider, includeUiAfter)
                    .map { ToolExecOutput(it) }
            }

            call.name == "phone_tap" -> {
                val x = args["x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 x 坐标"))
                val y = args["y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 y 坐标"))
                val label = args["label"]?.jsonPrimitive?.contentOrNull
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performTap(x, y, label, card.provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_swipe" -> {
                val sx = args["start_x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 start_x"))
                val sy = args["start_y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 start_y"))
                val ex = args["end_x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 end_x"))
                val ey = args["end_y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 end_y"))
                val dur = (args["duration_ms"]?.jsonPrimitive?.intOrNull ?: 380).toLong()
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performSwipe(sx, sy, ex, ey, dur, card.provider, includeUiAfter)
                    .map { ToolExecOutput(it) }
            }

            call.name == "phone_type_text" -> {
                val text = args["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performTypeText(text, card.provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_global_action" -> {
                val action = args["action"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performGlobal(action, card.provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_wait" -> {
                val waitMs = (args["wait_ms"]?.jsonPrimitive?.intOrNull ?: 1200).toLong()
                val includeUiAfter = args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true
                MoonflowAccessibilityService.performWait(waitMs, card.provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_request_user_handoff" -> {
                val instruction = args["instruction"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val reason = args["reason"]?.jsonPrimitive?.contentOrNull ?: "other"
                MoonflowAccessibilityService.performUserHandoff(instruction, reason, card.provider)
                    .map { ToolExecOutput(it) }
            }

            // --- Device Hardware & System Controls ---
            call.name == "device_flashlight" -> {
                val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                DeviceControlManager.setFlashlight(appContext, enabled).map { ToolExecOutput(it) }
            }

            call.name == "device_connectivity_panel" -> {
                val panel = args["panel"]?.jsonPrimitive?.contentOrNull ?: "internet"
                DeviceControlManager.openConnectivityPanel(appContext, panel).map { ToolExecOutput(it) }
            }

            call.name == "device_status" -> {
                DeviceControlManager.getDeviceStatus(appContext).map { ToolExecOutput(it) }
            }

            // --- Installed Apps ---
            call.name == "device_list_apps" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull
                val limit = args["limit"]?.jsonPrimitive?.intOrNull ?: 30
                DeviceControlManager.listInstalledApps(appContext, query, limit).map { ToolExecOutput(it) }
            }

            call.name == "device_launch_app" -> {
                val target = args["target"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val launchRes = DeviceControlManager.launchApp(appContext, target)
                launchRes.map { launchMsg ->
                    if (MoonflowAccessibilityService.isEnabled() && !MoonflowAccessibilityService.isAbortedForActiveTurn()) {
                        val uiAfter = MoonflowAccessibilityService.captureUiAfterAppLaunch(card.provider)
                        if (uiAfter != null) {
                            val combined = buildJsonObject {
                                put("action_result", launchMsg)
                                put("ui_after", uiAfter)
                            }
                            ToolExecOutput(json.encodeToString(combined))
                        } else {
                            ToolExecOutput(launchMsg)
                        }
                    } else {
                        ToolExecOutput(launchMsg)
                    }
                }
            }

            // --- Gallery Photo & Video Semantic Search + Vision Inspection ---
            call.name == "gallery_search_media" -> {
                val startDate = args["start_date"]?.jsonPrimitive?.contentOrNull
                val endDate = args["end_date"]?.jsonPrimitive?.contentOrNull
                val mediaType = args["media_type"]?.jsonPrimitive?.contentOrNull ?: "all"
                val album = args["album"]?.jsonPrimitive?.contentOrNull
                val location = args["location"]?.jsonPrimitive?.contentOrNull
                val limit = args["limit"]?.jsonPrimitive?.intOrNull ?: 24
                DeviceGalleryManager.searchMedia(
                    context = appContext,
                    startDate = startDate,
                    endDate = endDate,
                    mediaType = mediaType,
                    albumQuery = album,
                    locationQuery = location,
                    limit = limit,
                ).map { ToolExecOutput(it) }
            }

            call.name == "gallery_inspect_media" -> {
                val refs = (args["media_refs"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                DeviceGalleryManager.inspectMediaThumbnails(appContext, refs).map { (summary, imgs) ->
                    ToolExecOutput(text = summary, attachedImages = imgs)
                }
            }

            // --- Notifications ---
            call.name == "send_test_notification" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Moonswell 通知" }
                    ?: "Moonswell 通知"
                val body = args["body"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Agent 测试通知" }
                    ?: "Agent 测试通知"
                val high = (args["priority"]?.jsonPrimitive?.contentOrNull ?: "high") != "normal"
                AppNotificationManager.showTaskNotification(appContext, title, body, high)
                    .map { id -> ToolExecOutput("通知已送达（id=$id，标题：「$title」）。") }
            }

            // --- Self-Authored Skills ---
            call.name == "skill_list" -> runCatching {
                val all = vault.state.value.skills
                val out = buildJsonObject {
                    put("count", all.size)
                    put(
                        "skills",
                        buildJsonArray {
                            all.forEach { s ->
                                add(
                                    buildJsonObject {
                                        put("name", s.name)
                                        put("description", s.description)
                                        put("source", s.sourceLabel)
                                        put("enabled", s.enabled)
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "skill_read" -> runCatching {
                val targetName = args["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val found = liveSnapshot.skills.firstOrNull { it.enabled && it.name.equals(targetName, ignoreCase = true) }
                    ?: error("未找到已启用的 Skill: $targetName")
                ToolExecOutput("# ${found.name}\n${found.bodyMarkdown}")
            }

            call.name == "skill_create_or_update" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val desc = args["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val body = args["body_markdown"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                require(name.isNotBlank() && body.isNotBlank()) { "缺少 Skill 名称或正文" }

                val existing = vault.state.value.skills.firstOrNull { it.name.equals(name, ignoreCase = true) }
                val entry = SkillEntry(
                    id = existing?.id ?: "skill_agent_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    description = desc.ifBlank { "Agent 自主创建的技能" },
                    bodyMarkdown = body,
                    sourceLabel = "Agent 自建",
                    enabled = enabled,
                    updatedAtMs = System.currentTimeMillis(),
                )
                vault.addOrUpdateSkill(entry)
                ToolExecOutput("已保存 Agent 自建 Skill「${entry.name}」（状态：${if (enabled) "已启用" else "已停用"}），可在插件页随时审阅与管理。")
            }

            // --- Multi Agents.md & Long-Term Memory.md ---
            call.name == "agents_md_list" -> runCatching {
                val docs = docsRepo.listAgentDocs()
                val out = buildJsonObject {
                    put("count", docs.size)
                    put(
                        "documents",
                        buildJsonArray {
                            docs.forEach { d ->
                                add(
                                    buildJsonObject {
                                        put("name", d.name)
                                        put("is_primary", d.isPrimary)
                                        put("length", d.content.length)
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "agents_md_read" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC }
                    ?: WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC
                val doc = docsRepo.readAgentDoc(name) ?: error("未找到规范文档：$name")
                ToolExecOutput("# ${doc.name}" + (if (doc.isPrimary) " (Primary)" else "") + "\n\n" + doc.content)
            }

            call.name == "agents_md_write" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC }
                    ?: WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val setPrimary = args["set_as_primary"]?.jsonPrimitive?.booleanOrNull ?: false
                require(content.isNotBlank()) { "Agents.md 内容不能为空" }
                val saved = docsRepo.writeAgentDoc(name, content, setPrimary)
                ToolExecOutput("已更新规范文档「${saved.name}」" + (if (saved.isPrimary) "（当前为主挂载规范）" else "") + "。")
            }

            call.name == "memory_list" -> runCatching {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val catRaw = args["category"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val cat = if (catRaw.isNotEmpty()) MemoryCategory.fromId(catRaw) else null
                val cards = docsRepo.listMemoryCards(query = query, category = cat)
                val stateSnap = docsRepo.state.value
                val out = buildJsonObject {
                    put("count", cards.size)
                    put(
                        "cards",
                        buildJsonArray {
                            cards.forEach { c ->
                                add(
                                    buildJsonObject {
                                        put("id", c.id)
                                        put("title", c.title)
                                        put("category", c.category.id)
                                        put("pinned", c.pinned)
                                        put("tags", buildJsonArray { c.tags.forEach { add(JsonPrimitive(it)) } })
                                        put("links", buildJsonArray { stateSnap.outgoingLinks[c.id].orEmpty().forEach { add(JsonPrimitive(it)) } })
                                        put("backlinks", buildJsonArray { stateSnap.backlinks[c.id].orEmpty().forEach { add(JsonPrimitive(it)) } })
                                        put("preview", c.content.trim().take(120))
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "memory_read" -> runCatching {
                val targetId = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val includeLinked = args["include_linked"]?.jsonPrimitive?.booleanOrNull ?: true
                if (targetId.isBlank()) {
                    ToolExecOutput(docsRepo.readMemory())
                } else {
                    val result = docsRepo.readMemoryCardWithNeighbors(targetId, includeLinked)
                        ?: error("未找到记忆卡片：$targetId（可先调用 memory_list 查看现有卡片 ID）")
                    ToolExecOutput(result)
                }
            }

            call.name == "memory_upsert" -> runCatching {
                val id = args["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                val title = args["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(title.isNotBlank()) { "记忆卡片标题不能为空" }
                require(content.isNotBlank()) { "记忆卡片内容不能为空" }
                val catRaw = args["category"]?.jsonPrimitive?.contentOrNull
                val category = if (!catRaw.isNullOrBlank()) MemoryCategory.fromId(catRaw) else MemoryCategory.inferFromTitle(title)
                val tags = (args["tags"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                val links = (args["links"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                val pinned = args["pinned"]?.jsonPrimitive?.booleanOrNull
                val saved = docsRepo.upsertMemoryCard(
                    id = id,
                    title = title,
                    category = category,
                    tags = tags,
                    content = content,
                    linkedIds = links,
                    pinned = pinned,
                )
                val outLinks = docsRepo.state.value.outgoingLinks[saved.id].orEmpty()
                ToolExecOutput("已保存记忆卡片 [${saved.id}]「${saved.title}」（分类：${saved.category.label}，关联 ${outLinks.size} 张卡片）。")
            }

            call.name == "memory_link" -> runCatching {
                val src = args["source_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val dst = args["target_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val action = args["action"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() ?: "link"
                require(src.isNotBlank() && dst.isNotBlank()) { "source_id 与 target_id 不能为空" }
                val unlink = action in listOf("unlink", "remove", "delete")
                val (sCard, dCard) = docsRepo.linkMemoryCards(src, dst, unlink = unlink)
                if (unlink) {
                    ToolExecOutput("已解除记忆卡片 [${sCard.id}]「${sCard.title}」与 [${dCard.id}]「${dCard.title}」之间的关联。")
                } else {
                    ToolExecOutput("已建立双向记忆关联：[${sCard.id}]「${sCard.title}」↔ [${dCard.id}]「${dCard.title}」。")
                }
            }

            call.name == "memory_delete" -> runCatching {
                val targetId = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(targetId.isNotBlank()) { "请提供要删除的记忆卡片 ID 或标题" }
                val ok = docsRepo.deleteMemoryCard(targetId)
                require(ok) { "未找到要删除的记忆卡片：$targetId" }
                ToolExecOutput("已删除记忆卡片「$targetId」，并自动清理所有失效关联引用。")
            }

            call.name == "memory_append" -> runCatching {
                val section = args["section"]?.jsonPrimitive?.contentOrNull?.ifBlank { "用户偏好" } ?: "用户偏好"
                val fact = args["fact"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(fact.isNotBlank()) { "记忆内容不能为空" }
                docsRepo.appendMemory(section, fact)
                ToolExecOutput("已将长期记忆追加至记忆卡片「$section」。")
            }

            call.name == "memory_replace" -> runCatching {
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(content.isNotBlank()) { "记忆内容不能为空" }
                docsRepo.replaceMemory(content)
                ToolExecOutput("已按分组整理并同步更新长期记忆卡片集合。")
            }

            // --- GitHub MCP Installer & Managed Archives ---
            call.name == "mcp_install_from_github" -> {
                val repoUrl = args["repo_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val preferredName = args["name"]?.jsonPrimitive?.contentOrNull
                GitHubMcpInstaller.inspectAndArchive(appContext, repoUrl, preferredName).mapCatching { archive ->
                    var finalArchive = archive
                    val statusDetail = when (archive.runtime) {
                        McpArchiveRuntime.DECLARATIVE_HTTP -> {
                            val srv = vault.registerDeclarativeMcpServer(archive)
                            checkNotNull(srv) { appContext.getString(com.antigravity.companion.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已自动识别声明式 HTTP MCP 并完成原生登记（共 ${archive.declarativeTools.size} 个工具），可到插件页检查并启用。"
                        }
                        McpArchiveRuntime.REMOTE_HTTP -> {
                            val endpoint = archive.detectedEndpointUrl.orEmpty()
                            val srv = vault.addOrUpdateMcpServer(
                                existingId = null,
                                name = archive.displayName,
                                url = endpoint,
                                plainBearerToken = null,
                                archiveId = archive.id,
                            )
                            checkNotNull(srv) { appContext.getString(com.antigravity.companion.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已登记远端 MCP ($endpoint)。请在插件页核对来源后同步并启用。"
                        }
                        McpArchiveRuntime.NODE_STDIO, McpArchiveRuntime.PYTHON_STDIO -> {
                            val bridgeUrl = "http://127.0.0.1:${archive.localPort}/mcp"
                            val srv = vault.addOrUpdateMcpServer(
                                existingId = null,
                                name = "${archive.displayName} (本地桥接)",
                                url = bridgeUrl,
                                plainBearerToken = null,
                                archiveId = archive.id,
                            )
                            checkNotNull(srv) { appContext.getString(com.antigravity.companion.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已妥善归档仓库文件至 ${archive.localArchiveDir}，并预登记本地桥接端点 $bridgeUrl。该 MCP 属于 ${archive.runtime.label}，可在插件页一键通过 Termux 启动本地桥接（`${archive.termuxBridgeCommand}`）或在云端运行 `${archive.cloudBridgeCommand}`。"
                        }
                        McpArchiveRuntime.UNKNOWN -> {
                            "已将仓库清单妥善归档保存至 ${archive.localArchiveDir}（归档文件：${archive.archivedFiles.joinToString(", ")}）。未检测到标准远端或 stdio 启动入口，请在插件页查看详情或手动配置端点。"
                        }
                    }
                    vault.addOrUpdateMcpArchive(finalArchive)
                    val out = buildJsonObject {
                        put("repo", finalArchive.repoFullName)
                        put("runtime", finalArchive.runtime.label)
                        put("archive_dir", finalArchive.localArchiveDir)
                        put("archived_files", buildJsonArray { finalArchive.archivedFiles.forEach { add(JsonPrimitive(it)) } })
                        finalArchive.detectedEndpointUrl?.let { put("endpoint_url", it) }
                        finalArchive.stdioCommand?.let { put("stdio_command", it) }
                        finalArchive.termuxBridgeCommand?.let { put("termux_bridge_command", it) }
                        finalArchive.cloudBridgeCommand?.let { put("cloud_bridge_command", it) }
                        put("status", statusDetail)
                    }
                    ToolExecOutput(json.encodeToString(out))
                }
            }

            call.name == "mcp_list_managed_archives" -> runCatching {
                val archives = vault.state.value.mcpArchives
                val out = buildJsonObject {
                    put("count", archives.size)
                    put(
                        "archives",
                        buildJsonArray {
                            archives.forEach { a ->
                                add(
                                    buildJsonObject {
                                        put("id", a.id)
                                        put("repo", a.repoFullName)
                                        put("runtime", a.runtime.label)
                                        put("archive_dir", a.localArchiveDir)
                                        put("files", a.archivedFiles.joinToString(", "))
                                        a.detectedEndpointUrl?.let { put("endpoint", it) }
                                        a.termuxBridgeCommand?.let { put("termux_bridge", it) }
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            // --- Pricing ---
            call.name == "pricing_sync_online" -> {
                pricingRepo.syncFromModelsDev().map { count ->
                    ToolExecOutput("已从 models.dev 同步 $count 个模型定价。")
                }
            }

            call.name == "pricing_set_override" -> runCatching {
                val modelId = args["model_id"]?.jsonPrimitive?.contentOrNull
                    ?: error("缺少 model_id 参数")
                val inputP = args["input_per_million"]?.jsonPrimitive?.doubleOrNull
                    ?: error("缺少 input_per_million 参数")
                val outputP = args["output_per_million"]?.jsonPrimitive?.doubleOrNull
                    ?: error("缺少 output_per_million 参数")
                val cacheRead = args["cache_read_per_million"]?.jsonPrimitive?.doubleOrNull
                val ctx = args["context_window"]?.jsonPrimitive?.intOrNull
                val updated = pricingRepo.setModelOverride(
                    modelId = modelId,
                    inputPerMillion = inputP,
                    outputPerMillion = outputP,
                    cacheReadPerMillion = cacheRead,
                    contextWindow = ctx,
                )
                ToolExecOutput("已更新 ${updated.modelId} 定价：输入 $${updated.inputPerMillion}/1M，输出 $${updated.outputPerMillion}/1M，缓存 $${updated.cacheReadPerMillion}/1M。")
            }

            // --- Remote HTTP/SSE & Declarative HTTP MCP Dispatch ---
            call.name.startsWith("mcp__") -> {
                val rest = call.name.removePrefix("mcp__")
                val sepIdx = rest.indexOf("__")
                if (sepIdx <= 0) return Result.failure(IllegalArgumentException("非法 MCP 工具名: ${call.name}"))
                val serverId = rest.substring(0, sepIdx)
                val remoteTool = rest.substring(sepIdx + 2)
                val server = liveSnapshot.mcpServers.firstOrNull { it.id == serverId && it.enabled }
                    ?: return Result.failure(IllegalStateException("MCP Server 未启用: $serverId"))
                val advertisedServer = roundSnapshot.mcpServers.firstOrNull { it.id == serverId }
                if (advertisedServer == null || server.url != advertisedServer.url || server.archiveId != advertisedServer.archiveId ||
                    server.encryptedBearerToken != advertisedServer.encryptedBearerToken
                ) {
                    return Result.failure(IllegalStateException("MCP connection changed after the tool was requested: $serverId"))
                }

                if (server.url.startsWith("declarative://") && !server.archiveId.isNullOrBlank()) {
                    val archive = liveSnapshot.mcpArchives.firstOrNull { it.id == server.archiveId }
                    val spec = archive?.declarativeTools?.firstOrNull { it.name == remoteTool }
                        ?: return Result.failure(IllegalStateException("未找到声明式工具定义: $remoteTool"))
                    val advertisedSpec = roundSnapshot.mcpArchives.firstOrNull { it.id == server.archiveId }
                        ?.declarativeTools?.firstOrNull { it.name == remoteTool }
                    if (spec != advertisedSpec) {
                        return Result.failure(IllegalStateException("MCP tool changed after it was requested: $remoteTool"))
                    }
                    GitHubMcpInstaller.callDeclarativeTool(spec, call.argumentsJson).map { ToolExecOutput(it) }
                } else {
                    val token = vault.decryptMcpToken(server)
                    McpHttpClient.callTool(server, token, remoteTool, call.argumentsJson).map { ToolExecOutput(it) }
                }
            }

            else -> Result.failure(IllegalArgumentException("未知工具: ${call.name}"))
        }
    }

    private fun buildWireHistory(messages: List<ChatMessage>): List<WireMessage> {
        val out = mutableListOf<WireMessage>()
        // Keep base64 images only for the 2 most recent historical user messages with attachments
        val userWithAttIndices = messages.indices.filter {
            messages[it].role == MessageRole.USER && messages[it].attachments.isNotEmpty()
        }
        val keepImageHistorySet = userWithAttIndices.takeLast(2).toSet()

        messages.forEachIndexed { idx, m ->
            when (m.role) {
                MessageRole.USER -> {
                    if (m.attachments.isEmpty()) {
                        out.add(WireMessage(role = "user", content = m.content))
                    } else {
                        val (attText, attImages) = AttachmentStorage.toWirePayload(
                            attachments = m.attachments,
                            includeImages = idx in keepImageHistorySet,
                        )
                        val merged = buildString {
                            if (m.content.isNotBlank()) append(m.content)
                            if (attText.isNotBlank()) {
                                if (isNotEmpty()) append("\n\n")
                                append(attText)
                            }
                        }.ifBlank { "用户上传了附件。" }
                        out.add(WireMessage(role = "user", content = merged, images = attImages))
                    }
                }
                MessageRole.ASSISTANT -> {
                    val toolSummary = if (m.toolCalls.isNotEmpty() && m.content.contains("执行已中断")) {
                        val trace = m.toolCalls.takeLast(5).joinToString("；") { tc ->
                            val status = if (tc.isError) "失败/中断" else "完成"
                            "${tc.name}($status)"
                        }
                        "\n[上一轮已执行步骤摘要：$trace]"
                    } else ""
                    val body = (m.content + toolSummary).trim()
                    if (body.isNotBlank()) {
                        out.add(WireMessage(role = "assistant", content = body))
                    }
                }
                MessageRole.TOOL -> Unit
            }
        }
        return out
    }
}
