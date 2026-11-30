package com.antigravity.companion.harness

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.antigravity.companion.R
import com.antigravity.companion.data.ApiKeyCard
import com.antigravity.companion.data.ChatAttachment
import com.antigravity.companion.data.ChatMessage
import com.antigravity.companion.data.ChatSession
import com.antigravity.companion.data.MessageRole
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.ToolCallRecord
import com.antigravity.companion.data.TurnUsageStats
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.system.AgentForegroundService
import com.antigravity.companion.system.AppNotificationManager
import com.antigravity.companion.system.MoonflowAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class AgentRuntimeState(
    val isRunning: Boolean = false,
    val sessionId: String? = null,
    val pendingMessageId: String? = null,
    val streamingText: String = "",
    val streamingThinking: String = "",
    val streamingTools: List<ToolCallRecord> = emptyList(),
    val pendingApproval: PendingToolApproval? = null,
    val streamingUsage: TurnUsageStats? = null,
    val errorBanner: String? = null,
)

/**
 * Process-scoped Agent runtime surviving tab switches, app minimization, and screen lock.
 * Guarantees atomic turn commit + teardown so streaming & finalized messages never overlap,
 * and preserves partial tool traces + explicit interruption reasons when Phone Use or turns abort.
 */
object AgentExecutionManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(AgentRuntimeState())
    val state: StateFlow<AgentRuntimeState> = _state.asStateFlow()

    private var isAppInForeground = true
    private val mainHandler = Handler(Looper.getMainLooper())

    @Synchronized
    fun onAppVisibilityChanged(context: Context, visible: Boolean) {
        isAppInForeground = visible
        refreshApprovalReminder(context)
    }

    fun refreshApprovalReminder(context: Context) {
        val appContext = context.applicationContext
        mainHandler.post {
            synchronized(this) {
                val pending = _state.value.pendingApproval
                if (pending == null) {
                    AppNotificationManager.cancelApprovalNotification(appContext)
                    MoonflowAccessibilityService.hideApprovalReminder()
                    return@synchronized
                }
                val notificationPosted = AppNotificationManager.showToolApprovalNotification(
                    context = appContext,
                    approvalId = pending.id,
                    toolName = pending.record.name,
                    argumentsJson = pending.record.argumentsJson,
                    requiresAppReview = pending.recipient != null,
                )
                if (isAppInForeground || notificationPosted) {
                    MoonflowAccessibilityService.hideApprovalReminder()
                } else if (!MoonflowAccessibilityService.showApprovalReminder(pending.id)) {
                    stopActiveTurn(appContext, appContext.getString(R.string.approval_background_unavailable))
                }
            }
        }
    }

    private class Turn(val vault: VaultRepository, val modelId: String, val provider: ProviderType) {
        var job: Job? = null
        var committed = false
    }

    private var activeTurn: Turn? = null

    private inline fun withTurn(turn: Turn, action: () -> Unit) = synchronized(this) {
        if (activeTurn === turn) action()
    }

    @Synchronized
    fun clearError() {
        _state.update { it.copy(errorBanner = null) }
    }

    @Synchronized
    fun startTurn(
        appContext: Context,
        vault: VaultRepository,
        harness: DirectApiHarnessBackend,
        session: ChatSession,
        userText: String,
        card: ApiKeyCard,
        modelId: String,
        explicitDirectives: String = "",
        userAttachments: List<ChatAttachment> = emptyList(),
    ) {
        if (activeTurn != null) return

        val turnMsgId = "msg_${UUID.randomUUID().toString().take(10)}"
        // Always scope Phone Use Kill Switch strictly to the aborted turn — a new turn or new session starts fresh!
        MoonflowAccessibilityService.resetForNewTurn(sessionId = session.id, turnId = turnMsgId)

        val turn = Turn(vault, modelId, card.provider)
        activeTurn = turn

        _state.value = AgentRuntimeState(
            isRunning = true,
            sessionId = session.id,
            pendingMessageId = turnMsgId,
        )
        AgentForegroundService.startOrUpdate(appContext, "正在调用 $modelId…")

        turn.job = scope.launch {
            var completedSummary: String? = null
            var lastStatusUpdateMs = 0L
            try {
                harness.runTurn(
                    session = session,
                    userText = userText,
                    card = card,
                    modelId = modelId,
                    explicitDirectives = explicitDirectives,
                    userAttachments = userAttachments,
                ).collect { ev ->
                    withTurn(turn) {
                        when (ev) {
                            is HarnessEvent.ThinkingDelta -> {
                                _state.update { it.copy(streamingThinking = it.streamingThinking + ev.delta) }
                                val now = System.currentTimeMillis()
                                if (now - lastStatusUpdateMs > 1800L) {
                                    lastStatusUpdateMs = now
                                    AgentForegroundService.startOrUpdate(appContext, "正在深度思考…")
                                }
                            }

                            is HarnessEvent.TextDelta -> {
                                _state.update { it.copy(streamingText = it.streamingText + ev.delta) }
                                val now = System.currentTimeMillis()
                                if (now - lastStatusUpdateMs > 1800L) {
                                    lastStatusUpdateMs = now
                                    AgentForegroundService.startOrUpdate(appContext, "正在生成回复…")
                                }
                            }

                            is HarnessEvent.ApprovalRequired -> {
                                _state.update { it.copy(pendingApproval = ev.pending) }
                                AgentForegroundService.startOrUpdate(appContext, "等待权限确认：${ev.pending.record.name}")
                                refreshApprovalReminder(appContext)
                            }

                            is HarnessEvent.ToolStarted -> {
                                _state.update { cur ->
                                    val list = cur.streamingTools.toMutableList()
                                    val idx = list.indexOfFirst { it.id == ev.record.id }
                                    if (idx >= 0) list[idx] = ev.record else list.add(ev.record)
                                    cur.copy(streamingTools = list)
                                }
                                if (ev.record.running) {
                                    AgentForegroundService.startOrUpdate(appContext, "正在执行：${ev.record.name}")
                                }
                            }

                            is HarnessEvent.ToolFinished -> {
                                _state.update { cur ->
                                    val list = cur.streamingTools.toMutableList()
                                    val idx = list.indexOfFirst { it.id == ev.record.id }
                                    if (idx >= 0) list[idx] = ev.record else list.add(ev.record)
                                    val clearApproval = cur.pendingApproval?.record?.id == ev.record.id
                                    cur.copy(
                                        streamingTools = list,
                                        pendingApproval = if (clearApproval) null else cur.pendingApproval,
                                    )
                                }
                                if (_state.value.pendingApproval == null) {
                                    refreshApprovalReminder(appContext)
                                }
                            }

                            is HarnessEvent.UsageUpdated -> {
                                _state.update { it.copy(streamingUsage = ev.usage) }
                            }

                            is HarnessEvent.Finished -> {
                                turn.committed = true
                                val committed = ev.finalMessage.copy(id = turnMsgId)
                                val u = committed.usage
                                // Atomically clear streaming state FIRST, then commit final message with matching id
                                // so LazyColumn never renders both streaming_turn and finalMessage on the same frame!
                                _state.value = AgentRuntimeState(
                                    isRunning = true,
                                    sessionId = null,
                                    pendingMessageId = null,
                                    errorBanner = null,
                                )
                                val saved = vault.updateSession(session.id) { s ->
                                    s.copy(
                                        messages = s.messages + committed,
                                        totalCostUsd = s.totalCostUsd + (u?.costUsd ?: 0.0),
                                        totalInputTokens = s.totalInputTokens + (u?.inputTokens ?: 0),
                                        totalCacheReadTokens = s.totalCacheReadTokens + (u?.cacheReadTokens ?: 0),
                                        totalOutputTokens = s.totalOutputTokens + (u?.outputTokens ?: 0),
                                    )
                                }
                                if (!saved) {
                                    _state.update { it.copy(errorBanner = appContext.getString(com.antigravity.companion.R.string.vault_save_failed)) }
                                    return@withTurn
                                }
                                completedSummary = committed.content.replace("\n", " ").trim().take(110)
                            }

                            is HarnessEvent.Failed -> {
                                // Preserve partial tool traces & report exact interruption reason cleanly in chat history
                                val curSnap = _state.value
                                if (!turn.committed && (curSnap.streamingTools.isNotEmpty() || curSnap.streamingText.isNotBlank())) {
                                    commitInterruptedTurn(
                                        turn = turn,
                                        snap = curSnap,
                                        vault = vault,
                                        modelId = modelId,
                                        provider = card.provider,
                                        interruptReason = ev.message,
                                    )
                                }
                                _state.update { it.copy(errorBanner = ev.message) }
                            }
                        }
                    }
                }
            } finally {
                withTurn(turn) {
                    _state.value.pendingApproval?.deferred?.complete(ToolApprovalDecision.DENY)
                    refreshApprovalReminder(appContext)
                    AgentForegroundService.stop()
                    MoonflowAccessibilityService.endPhoneUseSession()

                    val err = _state.value.errorBanner
                    if (!isAppInForeground) {
                        if (completedSummary != null) {
                            AppNotificationManager.showTaskNotification(
                                context = appContext,
                                title = "Moonswell 回复已完成",
                                body = completedSummary!!.ifBlank { "任务已执行完成，点按查看详情。" },
                                highPriority = true,
                            )
                        } else if (!err.isNullOrBlank()) {
                            AppNotificationManager.showTaskNotification(
                                context = appContext,
                                title = "Moonswell 执行中断",
                                body = err,
                                highPriority = true,
                            )
                        }
                    }

                    activeTurn = null
                    _state.update {
                        AgentRuntimeState(
                            isRunning = false,
                            sessionId = null,
                            pendingMessageId = null,
                            errorBanner = err,
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun resolveApproval(
        context: Context,
        approvalId: String?,
        decision: ToolApprovalDecision,
    ) {
        val pending = _state.value.pendingApproval ?: return
        if (approvalId != null && pending.id != approvalId) return
        _state.update { it.copy(pendingApproval = null) }
        refreshApprovalReminder(context)
        pending.deferred.complete(decision)
    }

    /**
     * Stops the active Agent turn and commits a visible interrupted assistant message containing
     * the exact interruption reason + completed tool trace so both the user and the Agent (on the
     * next turn) know precisely why execution stopped.
     */
    @Synchronized
    fun stopActiveTurn(
        context: Context,
        interruptReason: String? = null,
    ) {
        val turn = activeTurn ?: return
        val snap = _state.value
        val reason = interruptReason?.trim().takeIf { !it.isNullOrBlank() }
            ?: "用户手动点击停止终止了当前任务"

        if (snap.isRunning && !turn.committed && snap.sessionId != null) {
            commitInterruptedTurn(turn, snap, turn.vault, turn.modelId, turn.provider, reason)
        }

        val pending = snap.pendingApproval
        pending?.deferred?.complete(ToolApprovalDecision.DENY)
        MoonflowAccessibilityService.endPhoneUseSession()
        refreshApprovalReminder(context)
        activeTurn = null
        turn.job?.cancel()
        AgentForegroundService.stop()
        _state.value = AgentRuntimeState()
    }

    private fun commitInterruptedTurn(
        turn: Turn,
        snap: AgentRuntimeState,
        vault: VaultRepository,
        modelId: String?,
        provider: ProviderType?,
        interruptReason: String,
    ) {
        val sid = snap.sessionId ?: return
        if (turn.committed) return
        turn.committed = true

        val finalizedTools = snap.streamingTools.map { tc ->
            if (tc.running || tc.awaitingApproval) {
                tc.copy(
                    running = false,
                    awaitingApproval = false,
                    isError = true,
                    resultText = "操作已中断：$interruptReason",
                )
            } else {
                tc
            }
        }
        val completedSteps = finalizedTools.count { !it.isError }
        val interruptBlock = buildString {
            val partial = snap.streamingText.trim()
            if (partial.isNotEmpty()) {
                appendLine(partial)
                appendLine()
            }
            appendLine("> [!WARNING]")
            appendLine("> **执行已中断**：$interruptReason")
            if (finalizedTools.isNotEmpty()) {
                append("> 已执行 ${finalizedTools.size} 步工具调用（成功 $completedSteps 步）。发送新消息时 Agent 将自动获知此中断原因并可衔接继续。")
            }
        }.trim()

        val msgId = snap.pendingMessageId ?: "msg_${UUID.randomUUID().toString().take(10)}"
        val u = snap.streamingUsage
        val interruptedMsg = ChatMessage(
            id = msgId,
            role = MessageRole.ASSISTANT,
            content = interruptBlock,
            thinking = snap.streamingThinking.trim(),
            toolCalls = finalizedTools,
            usage = u,
            modelId = modelId,
            provider = provider,
        )
        vault.updateSession(sid) { s ->
            if (s.messages.any { it.id == msgId }) s
            else s.copy(
                messages = s.messages + interruptedMsg,
                totalCostUsd = s.totalCostUsd + (u?.costUsd ?: 0.0),
                totalInputTokens = s.totalInputTokens + (u?.inputTokens ?: 0),
                totalCacheReadTokens = s.totalCacheReadTokens + (u?.cacheReadTokens ?: 0),
                totalOutputTokens = s.totalOutputTokens + (u?.outputTokens ?: 0),
            )
        }
    }
}
