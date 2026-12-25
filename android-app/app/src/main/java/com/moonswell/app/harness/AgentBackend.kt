package com.moonswell.app.harness

import com.moonswell.app.system.taskResources
import android.content.Context
import com.moonswell.app.security.ToolHistory
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.ChatMessage
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.ContextBreakdown
import com.moonswell.app.data.McpArchiveRuntime
import com.moonswell.app.data.McpServerConfig
import com.moonswell.app.data.MemoryCategory
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.ModelPricingRepository
import com.moonswell.app.data.PermissionTemplate
import com.moonswell.app.data.compactHistory
import com.moonswell.app.data.contextMessages
import com.moonswell.app.data.serversFor
import com.moonswell.app.data.allowsCore
import com.moonswell.app.data.UsageRecord
import com.moonswell.app.data.UsageLedger
import com.moonswell.app.data.Measurement
import com.moonswell.app.data.RequestState
import com.moonswell.app.data.toStats
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.moonswell.app.data.SkillEntry
import com.moonswell.app.data.SubSessionStatus
import com.moonswell.app.data.ToolCallRecord
import com.moonswell.app.data.ToolPermissionOverride
import com.moonswell.app.data.TurnUsageStats
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.data.VaultSnapshot
import com.moonswell.app.data.WorkspaceDocsRepository
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.system.AttachmentStorage
import com.moonswell.app.system.DeviceControlManager
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.system.MoonswellAccessibilityService
import com.moonswell.app.system.ApprovedPhoneWindow
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.withContext
import com.moonswell.app.ui.components.GenerativeUiParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import com.moonswell.app.data.AppSettingsRepository
import com.moonswell.app.data.ThinkingTierCatalog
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
import com.moonswell.app.security.ReleasePrivacy
import com.moonswell.app.R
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
    val id: String = "apr_${UUID.randomUUID()}",
    val record: ToolCallRecord,
    val recipient: String? = null,
    val returnToExternalApp: Boolean = false,
    val request: AccessRequest? = null,
    val cliReview: Boolean = false,
    val deferred: CompletableDeferred<ToolApprovalDecision>,
    val galleryReview: List<Pair<String, Long>> = emptyList(),
) {
    // A durable choice only makes sense when the dispatcher supplied an exact grant scope.
    val canGrantSession: Boolean get() = request?.let { !it.autoDenied && it.scope.sessionId.isNotBlank() } == true
}

data class ToolExecOutput(
    val text: String,
    val attachedImages: List<WireImageAttachment> = emptyList(),
    val galleryCandidates: Set<String> = emptySet(),
)

sealed interface HarnessEvent {
    data class ThinkingDelta(val delta: String) : HarnessEvent
    data class TextDelta(val delta: String) : HarnessEvent
    data class ApprovalRequired(val pending: PendingToolApproval) : HarnessEvent
    data class ToolStarted(val record: ToolCallRecord) : HarnessEvent
    data class ToolFinished(val record: ToolCallRecord) : HarnessEvent
    data class UsageUpdated(val usage: TurnUsageStats) : HarnessEvent
    data class Finished(val finalMessage: ChatMessage) : HarnessEvent
    data class Failed(val message: String, val restoreDraft: Boolean = false) : HarnessEvent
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
        template == PermissionTemplate.FULL_ACCESS && subSessionDepth == 0 && toolName in AUTOMATIC_PHONE_USE_TOOLS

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
            PermissionTemplate.FULL_ACCESS -> ToolPermissionOutcome.ALLOW
            PermissionTemplate.ON_DEMAND -> {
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

class DirectApiHarnessBackend(
    private val appContext: Context,
    private val vault: VaultRepository,
    private val pricingRepo: ModelPricingRepository,
    private val docsRepo: WorkspaceDocsRepository = WorkspaceDocsRepository(appContext),
) : AgentBackend {

    override val backendName: String = "Moonswell Direct API"
    internal val executor = DeviceToolExecutor(appContext, vault, pricingRepo, docsRepo)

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
                m.role == "tool" && (m.content.contains("\"ui_after\"") ||
                    (m.toolName == "phone_ui_tree" && !m.content.contains("\"ui_after_compacted\"")))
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
        tools: Set<String>,
        explicitDirectives: String = "",
    ): String = buildString {
        val today = runCatching { LocalDate.now().toString() }.getOrDefault("2026-11-26")
        if (isSubSession) {
            appendLine("You are a focused Moonswell Read-Only Sub-Agent spawned by the main conversation to complete one delegated subtask concisely and accurately.")
        } else {
            appendLine("You are Moonswell, a crisp, helpful AI assistant running natively on Android.")
        }
        appendLine("Current local device date: $today.")
        appendLine("Respond in the user's language (default Chinese when the user speaks Chinese).")
        appendLine("Use rich Markdown formatting cleanly: headings, tables, fenced code blocks, GitHub callouts (`> [!TIP]` / `> [!IMPORTANT]` / `> [!WARNING]`), and LaTeX math (`\$...\$` inline, `\$\$...\$\$` display).")
        append(toolInstructions(tools))
        if ("ui_generative_render" in tools) {
            appendLine()
            appendLine(GenerativeUiParser.SYSTEM_PROMPT_GUIDE)
        }

        // Mount primary AGENTS.md + session-attached Agents.md + Memory.md
        val workspaceBlock = docsRepo.buildPromptInjection(attachedAgentDocNames, "agents_md_read" in tools, "memory_read" in tools)
        if (workspaceBlock.isNotBlank()) {
            append(workspaceBlock)
        }

        if (enabledSkills.isNotEmpty() && "skill_list" in tools && "skill_read" in tools) {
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
        card: ApiKeyCard?,
    ): ContextBreakdown {
        val pricing = card?.let { pricingRepo.lookup(modelId, it.provider, it.id) }
        val tools = collectActiveTools(enabledMcpServers).filterNot { session.isSubSession && it.name == "subsession_spawn" }
        val activeNames = tools.mapTo(mutableSetOf()) { it.name }
        val baseSystem = buildSystemPrompt(
            enabledSkills = emptyList(),
            compactedSummary = "",
            attachedAgentDocNames = session.attachedAgentDocNames,
            isSubSession = session.isSubSession,
            tools = activeNames - "memory_read",
        )
        val memory = if ("memory_read" in activeNames)
            docsRepo.buildPromptInjection(includeAgents = false, includeMemory = true) else ""
        return TokenEstimator.buildContextBreakdown(
            baseSystemPrompt = baseSystem,
            enabledSkills = enabledSkills,
            toolSchemasJson = tools.map { "${it.name}:${it.description}:${it.parametersSchemaJson}" },
            messages = session.contextMessages,
            compactedSummary = session.compactedSummary,
            contextWindow = pricing?.contextWindow ?: 128_000,
            assumedWindow = pricing?.contextWindow == null,
            memory = memory,
        )
    }

    override fun runTurn(request: TurnRequest): Flow<HarnessEvent> {
        val card = (request.connection as ModelConnection.Direct).card
        return runTurnInternal(
            session = request.session, userText = request.userText, card = card,
            modelId = request.modelId, subSessionDepth = if (request.session.isSubSession) 1 else 0,
            explicitDirectives = request.explicitDirectives, userAttachments = request.userAttachments,
            control = request.control,
        )
    }

    private fun runTurnInternal(
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        subSessionDepth: Int,
        explicitDirectives: String = "",
        userAttachments: List<ChatAttachment> = emptyList(),
        control: TurnControl,
    ): Flow<HarnessEvent> = flow {
        val source = ModelConnection.Direct(card)
        val request = TurnRequest(session, userText, source, modelId, control, explicitDirectives, userAttachments)
        val dispatcher = ToolDispatcher(appContext, vault, executor, request, { emit(it) },
            child = if (subSessionDepth > 0) null else { args ->
                spawn(args, session, card, modelId, subSessionDepth, control)
            })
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
                    "「${card.label}」已达预算上限 ($${String.format(java.util.Locale.US, "%.2f", card.budgetLimitUsd ?: 0.0)})。",
                ),
            )
            return@flow
        }

        fun systemPromptFor(snapshot: VaultSnapshot, toolNames: Set<String>) = buildSystemPrompt(
            enabledSkills = snapshot.skills.filter { it.enabled && "skill_list" in toolNames },
            compactedSummary = session.compactedSummary,
            attachedAgentDocNames = session.attachedAgentDocNames,
            isSubSession = subSessionDepth > 0,
            tools = toolNames,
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
        val wireMessages = buildWireHistory(session.contextMessages) + WireMessage(
            role = "user",
            content = composedUserContent,
            images = attImages,
        )
        val mutableHistory = wireMessages.toMutableList()
        val historyWindow = TurnHistory(wireMessages.size)

        val accText = StringBuilder()
        val accThinking = StringBuilder()
        val allToolRecords = mutableListOf<ToolCallRecord>()

        var sumInput = 0
        var sumOutput = 0
        var sumCacheRead = 0
        var sumCacheWrite = 0
        var sumReasoning = 0
        var sumCost = 0.0
        var pendingPrice = false
        var missingTokens = false
        val ledger = UsageLedger.get(appContext)
        val usageTurnId = if (subSessionDepth > 0) "child_${session.id}" else control.id
        fun accumulate(used: TurnUsageStats) {
            control.account(used)
            sumInput += used.inputTokens
            sumOutput += used.outputTokens
            sumCacheRead += used.cacheReadTokens
            sumCacheWrite += used.cacheWriteTokens
            sumReasoning += used.reasoningTokens
            sumCost += used.costUsd
            pendingPrice = pendingPrice || used.pendingPricing
            missingTokens = missingTokens || used.unknownTokens
        }

        fun aggregate() = TurnUsageStats(
            sumInput, sumOutput, sumCacheRead, sumCacheWrite, sumReasoning, sumCost,
            pendingPricing = pendingPrice, unknownTokens = missingTokens,
        )

        var usedPhoneUseInTurn = explicitDirectives.contains("PhoneUse", ignoreCase = true) ||
            userText.contains("@PhoneUse", ignoreCase = true)
        var emptyRecoveries = 0
        var didReachLimit = false

        try {
            var round = 0
            while (true) {
                control.awaitReady()
                val max = session.execution.roundLimit(usedPhoneUseInTurn, subSessionDepth > 0)
                if (max != null && round >= max) {
                    didReachLimit = true
                    break
                }
                round++
                val roundSnapshot = vault.state.value
                val liveSession = request.boundSession(roundSnapshot)
                    ?: error(appContext.taskResources.getString(R.string.task_no_source))
                val activeTools = collectActiveTools(roundSnapshot.serversFor(liveSession)).filterNot {
                    subSessionDepth > 0 && it.name == "subsession_spawn"
                }
                val activeToolNames = activeTools.map { it.name }.toSet()
                val systemPrompt = systemPromptFor(roundSnapshot, activeToolNames)

                val roundText = StringBuilder()
                val roundToolCalls = mutableListOf<WireToolCall>()
                val roundThinkingBlocks = mutableListOf<WireThinkingBlock>()
                val responseReasoning = mutableListOf<JsonObject>()
                var roundUsage: RawTokenUsage? = null
                var roundFinishReason: String? = null

                historyWindow.trim(mutableHistory, allToolRecords)
                val requestMessages = mutableHistory

                val issuedEpoch = control.proposalEpoch()
                // Resilient streaming with up to 2 automatic retries on transient network / 429 / 5xx blips
                var streamAttempt = 0
                while (true) {
                    control.beforeRequest(round, subSessionDepth > 0, pricingRepo.lookup(modelId, card.provider, card.id) != null)
                    val current = vault.state.value
                    val bound = current.resolveSessionCard(request.boundSession(current)
                        ?: error(appContext.taskResources.getString(R.string.task_access_changed)))
                    if (bound == null || bound.id != card.id || bound.encryptedApiKey != card.encryptedApiKey ||
                        bound.baseUrl != card.baseUrl) error(appContext.taskResources.getString(R.string.task_no_source))
                    if (bound.blockWhenBudgetExceeded && bound.isBudgetExceeded) control.exceed("budget")
                    val attempt = UsageRecord(
                        id = "request_" + UUID.randomUUID(), timestampMs = System.currentTimeMillis(),
                        cardId = card.id, cardLabel = card.label, provider = card.provider, modelId = modelId,
                        sessionId = session.id, turnId = usageTurnId, round = round, attempt = streamAttempt + 1,
                        parentTurnId = control.id.takeIf { subSessionDepth > 0 },
                        inputTokens = 0, outputTokens = 0,
                    )
                    withContext(NonCancellable) { check(ledger.begin(attempt)) }
                    roundUsage = null
                    var completed = false
                    var cancelled = false
                    var retry = false
                    try {
                        currentCoroutineContext().ensureActive()
                        control.awaitReady()
                        if (request.boundSession(vault.state.value) == null) error(appContext.taskResources.getString(R.string.task_access_changed))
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
                        completed = true
                    } catch (exc: Exception) {
                        if (exc is CancellationException) {
                            cancelled = true
                            throw exc
                        }
                        val canRetry = streamAttempt < 2 &&
                            roundText.isEmpty() &&
                            roundToolCalls.isEmpty() &&
                            !MoonswellAccessibilityService.isAbortedForActiveTurn() &&
                            isTransientStreamError(exc)
                        if (!canRetry) throw exc
                        retry = true
                    } finally {
                        val usage = roundUsage ?: if (completed) RawTokenUsage(
                            inputTokens = TokenEstimator.estimate(systemPrompt) +
                                requestMessages.sumOf { TokenEstimator.estimate(it.content) } +
                                activeTools.sumOf { TokenEstimator.estimate(it.parametersSchemaJson + it.description) },
                            outputTokens = TokenEstimator.estimate(roundText.toString()) +
                                roundToolCalls.sumOf { TokenEstimator.estimate(it.argumentsJson) },
                        ) else null
                        val status = when {
                            cancelled -> RequestState.CANCELLED
                            completed -> RequestState.COMPLETED
                            else -> RequestState.FAILED
                        }
                        val measured = when {
                            roundUsage != null -> Measurement.REPORTED
                            completed -> Measurement.ESTIMATED
                            else -> Measurement.UNKNOWN
                        }
                        val finished = attempt.copy(
                            inputTokens = usage?.inputTokens ?: 0, outputTokens = usage?.outputTokens ?: 0,
                            cacheReadTokens = usage?.cacheReadTokens ?: 0, cacheWriteTokens = usage?.cacheWriteTokens ?: 0,
                            reasoningTokens = usage?.reasoningTokens ?: 0, state = status, measurement = measured,
                            durationMs = (System.currentTimeMillis() - attempt.timestampMs).coerceAtLeast(0L),
                        )
                        val saved = withContext(NonCancellable) { ledger.finish(finished) }
                        accumulate(saved.toStats())
                    }
                    emit(HarnessEvent.UsageUpdated(aggregate()))
                    if (!retry) break
                    streamAttempt++
                    roundThinkingBlocks.clear()
                    responseReasoning.clear()
                    roundFinishReason = null
                    delay(streamAttempt * 900L)
                }

                if (roundToolCalls.isEmpty()) {
                    // Recover cleanly from Gemini MALFORMED_FUNCTION_CALL or silent empty post-tool rounds
                    // instead of abruptly ending long-horizon Phone Use sessions!
                    val isMalformedOrSilent = roundFinishReason.equals("MALFORMED_FUNCTION_CALL", ignoreCase = true) ||
                        (round > 1 && roundText.isBlank())
                    if (isMalformedOrSilent && emptyRecoveries < 2 && !MoonswellAccessibilityService.isAbortedForActiveTurn()) {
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

                // A pending decision must suspend the stream. Never run sibling actions behind a review.
                for (call in roundToolCalls) {
                    val response = dispatcher.dispatch(call, roundSnapshot, activeToolNames, issuedEpoch = issuedEpoch)
                    if (allToolRecords.none { it.id == response.record.id }) allToolRecords.add(ToolHistory.compact(response.record))
                    roundAttachedImages.addAll(response.output.attachedImages)
                    mutableHistory.add(
                        WireMessage(
                            role = "tool", content = response.output.text, toolCallId = call.id, toolName = call.name,
                        ),
                    )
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

            if (didReachLimit) {
                // An extra model request would itself exceed the user-selected cap.
                val message = allToolRecords.count { !it.isError }.let { count -> appContext.resources.getQuantityString(R.plurals.task_cap, count, count) }
                accText.append("\n\n$message")
                emit(HarnessEvent.TextDelta("\n\n$message"))
                control.markLimit("rounds")
            }

            val finalUsage = aggregate()

            val assistantMsg = ChatMessage(
                id = usageTurnId, turnId = usageTurnId, recipientId = card.id,
                role = MessageRole.ASSISTANT,
                content = accText.toString().trim(),
                approvedMedia = dispatcher.gallery.referencedIn(accText),
                thinking = accThinking.toString().trim(),
                toolCalls = allToolRecords,
                usage = finalUsage,
                modelId = modelId,
                provider = card.provider,
            )
            emit(HarnessEvent.Finished(assistantMsg))
        } catch (exc: Exception) {
            if (exc is CancellationException) throw exc
            if (exc is RequestLimit) {
                control.checkpoint(TaskPhase.LIMIT, exc.kind)
                emit(HarnessEvent.Failed(appContext.taskResources.getString(when (exc.kind) {
                    "time" -> R.string.task_deadline
                    "missing_price" -> R.string.task_no_price
                    else -> R.string.task_budget
                })))
            } else if (exc is IncompleteProviderStream) {
                emit(HarnessEvent.Failed(appContext.taskResources.getString(R.string.stream_incomplete)))
            } else emit(HarnessEvent.Failed(exc.message ?: appContext.taskResources.getString(R.string.task_failed_safe)))
        }
    }

    suspend fun compactSessionLocally(session: ChatSession): ChatSession = session.compactHistory()

    private suspend fun spawn(
        args: JsonObject,
        currentSession: ChatSession,
        card: ApiKeyCard,
        modelId: String,
        subSessionDepth: Int,
        control: TurnControl,
    ): Result<ToolExecOutput> = runCatching {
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
        ) ?: error(appContext.taskResources.getString(com.moonswell.app.R.string.vault_save_failed))

        var finalAssistantMsg: ChatMessage? = null
        var failReason: String? = null

        runTurnInternal(
            session = child.copy(messages = emptyList()),
            control = control,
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

    private fun buildWireHistory(messages: List<ChatMessage>): List<WireMessage> {
        val out = mutableListOf<WireMessage>()
        val keepImageHistorySet = TokenEstimator.imageHistory(messages)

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
                    val toolSummary = m.interruptionTrace()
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
