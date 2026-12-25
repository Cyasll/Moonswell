package com.moonswell.app.harness

import com.moonswell.app.system.taskResources
import android.content.Context
import com.moonswell.app.security.ToolHistory
import android.os.Handler
import android.os.Looper
import com.moonswell.app.R
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.ChatMessage
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.followsFirstMessage
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.ToolCallRecord
import com.moonswell.app.data.TurnUsageStats
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.system.AgentForegroundService
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.system.MoonswellAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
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
    val paused: HoldReason? = null,
    val awaitingHandoff: Boolean = false,
    val startedAtMs: Long = 0L,
    val round: Int = 0,
    val computer: Boolean = false,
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
                    MoonswellAccessibilityService.hideApprovalReminder()
                    return@synchronized
                }
                val capsule = !isAppInForeground && MoonswellAccessibilityService.showApprovalReminder(pending)
                if (capsule || isAppInForeground) {
                    if (isAppInForeground) MoonswellAccessibilityService.hideApprovalReminder()
                    AppNotificationManager.cancelApprovalNotification(appContext)
                } else {
                    MoonswellAccessibilityService.hideApprovalReminder()
                    val posted = AppNotificationManager.showToolApprovalNotification(appContext,pending.id)
                    if (!posted && !isAppInForeground) pause(appContext, HoldReason.NO_REVIEW)
                }
            }
        }
    }

    private class Turn(
        val vault: VaultRepository, val modelId: String, val provider: ProviderType, val backend: AgentBackend,
        val control: TurnControl, val source: ModelConnection, val context: android.app.Application,
    ) {
        var job: Job? = null
        var committed = false
    }

    private var activeTurn: Turn? = null

    private inline fun withTurn(turn: Turn, action: () -> Unit) = synchronized(this) {
        if (activeTurn === turn) action()
    }

    @Synchronized
    internal fun stopComputer(context: Context, id: String) {
        val source = activeTurn?.source as? ModelConnection.Computer ?: return
        if (source.id == id) stopActiveTurn(context,context.taskResources.getString(R.string.task_no_source))
    }

    @Synchronized
    fun clearError() {
        _state.update { it.copy(errorBanner = null) }
    }

    @Synchronized
    fun startTurn(
        appContext: Context,
        vault: VaultRepository,
        harness: AgentBackend,
        session: ChatSession,
        userText: String,
        card: ApiKeyCard? = null,
        modelId: String,
        explicitDirectives: String = "",
        userAttachments: List<ChatAttachment> = emptyList(),
        connection: ModelConnection? = card?.let { ModelConnection.Direct(it) },
    ) {
        if (activeTurn != null) return
        val source = connection ?: return
        val turnMsgId = "msg_${UUID.randomUUID()}"
        // Always scope Phone Use Kill Switch strictly to the aborted turn — a new turn or new session starts fresh!
        MoonswellAccessibilityService.resetForNewTurn(sessionId = session.id, turnId = turnMsgId)

        val control = TurnControl(turnMsgId, session.execution)
        val turn = Turn(vault, modelId, source.provider, harness, control, source, appContext.applicationContext as android.app.Application)
        activeTurn = turn

        _state.value = AgentRuntimeState(
            isRunning = true,
            computer = source is ModelConnection.Computer,
            sessionId = session.id,
            pendingMessageId = turnMsgId,
            startedAtMs = System.currentTimeMillis(),
        )
        AgentForegroundService.startOrUpdate(appContext, R.string.notif_bg_processing_default)

        turn.job = scope.launch {
            val request = TurnRequest(session, userText, source, modelId, control, explicitDirectives, userAttachments)
            val permissionObserver = launch {
                vault.state.collect { snapshot ->
                    if (request.boundSession(snapshot) == null) withTurn(turn) {
                        if (!turn.committed && !control.isStopped) {
                            SessionGrants.clear(session.id)
                            stopActiveTurn(appContext, appContext.taskResources.getString(R.string.task_access_changed), control.id)
                        }
                    }
                }
            }
            val pauseObserver = launch {
                control.paused.collect { reason ->
                    withTurn(turn) {
                        _state.update { it.copy(paused = reason) }
                        harness.setPaused(control.id, reason != null)
                        if (reason != null) AgentForegroundService.startOrUpdate(appContext, R.string.task_paused)
                    }
                    if (reason != null) control.checkpoint(TaskPhase.PAUSED, reason.name)
                }
            }
            // An approval, handoff or silent server can outlive the next beforeRequest check.
            val deadline = control.remainingMs()?.let { remaining ->
                launch {
                    delay(remaining)
                    withTurn(turn) {
                        if (!turn.committed && !control.isStopped) {
                            control.noteLimit("time")
                            stopActiveTurn(appContext, appContext.taskResources.getString(R.string.task_deadline))
                        }
                    }
                }
            }
            var completedSummary: String? = null
            var lastStatusUpdateMs = 0L
            try {
                val anchor = vault.state.value.sessions.find { it.id == session.id }?.messages?.lastOrNull()?.id.orEmpty()
                control.begin(appContext, session.id, source.label, modelId, anchor)
                harness.runTurn(request).collect { ev ->
                    withTurn(turn) {
                        if (control.round != _state.value.round) _state.update { it.copy(round = control.round) }
                        when (ev) {
                            is HarnessEvent.ThinkingDelta -> {
                                _state.update { it.copy(streamingThinking = it.streamingThinking + ev.delta) }
                                val now = System.currentTimeMillis()
                                if (now - lastStatusUpdateMs > 1800L) {
                                    lastStatusUpdateMs = now
                                    AgentForegroundService.startOrUpdate(appContext, R.string.stream_thinking)
                                }
                            }

                            is HarnessEvent.TextDelta -> {
                                _state.update { it.copy(streamingText = it.streamingText + ev.delta) }
                                val now = System.currentTimeMillis()
                                if (now - lastStatusUpdateMs > 1800L) {
                                    lastStatusUpdateMs = now
                                    AgentForegroundService.startOrUpdate(appContext, R.string.stream_generating)
                                }
                            }

                            is HarnessEvent.ApprovalRequired -> {
                                _state.update { it.copy(pendingApproval = ev.pending) }
                                AgentForegroundService.startOrUpdate(appContext, R.string.approval_background_review)
                                refreshApprovalReminder(appContext)
                            }

                            is HarnessEvent.ToolStarted -> {
                                _state.update { cur ->
                                    val list = cur.streamingTools.toMutableList()
                                    val idx = list.indexOfFirst { it.id == ev.record.id }
                                    val safe = ToolHistory.compact(ev.record)
                                    if (idx >= 0) list[idx] = safe else list.add(safe)
                                    cur.copy(streamingTools = list)
                                }
                                if (ev.record.running) {
                                    AgentForegroundService.startOrUpdate(appContext, R.string.task_status_running)
                                }
                            }

                            is HarnessEvent.ToolFinished -> {
                                _state.update { cur ->
                                    val list = cur.streamingTools.toMutableList()
                                    val idx = list.indexOfFirst { it.id == ev.record.id }
                                    val safe = ToolHistory.compact(ev.record)
                                    if (idx >= 0) list[idx] = safe else list.add(safe)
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
                                val committed = ev.finalMessage.copy(id = turnMsgId, turnId = turnMsgId,
                                    toolCalls = ev.finalMessage.toolCalls.map(ToolHistory::compact),
                                    elapsedMs = control.elapsedMs, recipientId = source.id)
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
                                        remoteThreadId = committed.computerThread ?: s.remoteThreadId,
                                        remotePendingTurn = if (committed.computerThread != null) null else s.remotePendingTurn,
                                        totalCostUsd = s.totalCostUsd + (u?.costUsd ?: 0.0),
                                        totalInputTokens = s.totalInputTokens + (u?.inputTokens ?: 0),
                                        totalCacheReadTokens = s.totalCacheReadTokens + (u?.cacheReadTokens ?: 0),
                                        totalOutputTokens = s.totalOutputTokens + (u?.outputTokens ?: 0),
                                    )
                                }
                                if (!saved) {
                                    _state.update { it.copy(errorBanner = appContext.taskResources.getString(com.moonswell.app.R.string.vault_save_failed)) }
                                    return@withTurn
                                }
                                completedSummary = committed.content.replace("\n", " ").trim().take(110)
                            }

                            is HarnessEvent.Failed -> {
                                // Preserve partial tool traces & report exact interruption reason cleanly in chat history
                                val curSnap = _state.value
                                if (ev.restoreDraft && source is ModelConnection.Computer && !turn.committed) {
                                    // No turn was admitted. Keep any newer draft that the user already typed.
                                    vault.updateSession(session.id) { s ->
                                        val last = s.messages.lastOrNull()
                                        if (last?.id != anchor || last.role != MessageRole.USER ||
                                            (s.remotePendingTurn != null && s.remotePendingTurn != session.remotePendingTurn) || !s.draft.isEmpty) s else s.copy(
                                            title = if (s.messages.count { it.role == MessageRole.USER } == 1 && s.followsFirstMessage)
                                                appContext.taskResources.getString(R.string.chat_new_session) else s.title,
                                            messages = s.messages.dropLast(1),
                                            draft = MentionDirectiveParser.draftFor(last),
                                        )
                                    }
                                }
                                if (!turn.committed && (curSnap.streamingTools.isNotEmpty() || curSnap.streamingText.isNotBlank())) {
                                    commitInterruptedTurn(
                                        turn = turn,
                                        snap = curSnap,
                                        vault = vault,
                                        modelId = modelId,
                                        provider = source.provider,
                                        interruptReason = ev.message,
                                    )
                                }
                                _state.update { it.copy(errorBanner = ev.message) }
                            }
                        }
                    }
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                withTurn(turn) {
                    val reason = appContext.taskResources.getString(R.string.task_failed_safe)
                    if (!turn.committed) commitInterruptedTurn(turn, _state.value, vault, modelId, source.provider, reason)
                    _state.update { it.copy(errorBanner = reason) }
                }
            } finally {
                deadline?.cancel()
                permissionObserver.cancel()
                pauseObserver.cancel()
                val endPhase = when {
                    control.uncertain -> TaskPhase.VERIFY
                    control.limit != null -> TaskPhase.LIMIT
                    control.isStopped -> TaskPhase.STOPPED
                    completedSummary == null -> TaskPhase.FAILED
                    else -> TaskPhase.COMPLETE
                }
                runCatching { control.checkpoint(endPhase, control.limit.orEmpty()) }
                withTurn(turn) {
                    _state.value.pendingApproval?.deferred?.complete(ToolApprovalDecision.DENY)
                    refreshApprovalReminder(appContext)
                    AgentForegroundService.stop()
                    MoonswellAccessibilityService.endPhoneUseSession(appContext.taskResources.getString(when (endPhase) {
                        TaskPhase.COMPLETE -> R.string.task_complete
                        TaskPhase.LIMIT -> R.string.task_limit
                        TaskPhase.VERIFY -> R.string.task_verify
                        else -> R.string.task_failed
                    }))

                    val err = _state.value.errorBanner
                    if (!isAppInForeground) {
                        if (completedSummary != null) {
                            AppNotificationManager.showTaskNotification(
                                context = appContext,
                                title = appContext.taskResources.getString(R.string.task_complete),
                                body = appContext.taskResources.getString(R.string.task_return),
                                highPriority = true,
                            )
                        } else if (!err.isNullOrBlank()) {
                            AppNotificationManager.showTaskNotification(
                                context = appContext,
                                title = appContext.taskResources.getString(R.string.task_failed),
                                body = appContext.taskResources.getString(R.string.task_return),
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

    // An in-flight manual step has its own continuation. It cannot be resumed like a paused turn.
    @Synchronized
    internal fun userHandoff(turnId: String, waiting: Boolean): Boolean {
        val turn = activeTurn ?: return false
        if (turn.control.id != turnId || turn.control.isStopped || turn.committed) return false
        if (waiting && (turn.control.paused.value != null || _state.value.pendingApproval != null)) return false
        _state.update { it.copy(awaitingHandoff = waiting) }
        return true
    }

    @Synchronized
    fun pause(context: Context, reason: HoldReason = HoldReason.USER) {
        val turn = activeTurn ?: return
        turn.control.pause(reason)
        _state.value.pendingApproval?.deferred?.complete(ToolApprovalDecision.DENY)
        _state.update { it.copy(paused = reason, pendingApproval = null) }
        refreshApprovalReminder(context)
    }

    @Synchronized
    fun resume(): Boolean {
        val turn = activeTurn ?: return false
        val control = turn.control
        if (_state.value.awaitingHandoff) return false
        val reason = control.paused.value ?: return false
        if (control.isStopped ||
            !turn.context.getSystemService(android.os.PowerManager::class.java).isInteractive ||
            turn.context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return false
        if (reason == HoldReason.DISCONNECTED && !control.canResumePhone(
                MoonswellAccessibilityService.isEnabled(), MoonswellAccessibilityService.foregroundPackage(),
            )) return false
        control.resume()
        _state.update { it.copy(paused = null) }
        AgentForegroundService.startOrUpdate(turn.context, R.string.task_status_running)
        return true
    }

    @Synchronized
    fun resolveApproval(
        context: Context,
        approvalId: String?,
        decision: ToolApprovalDecision,
    ): Boolean {
        val pending = _state.value.pendingApproval ?: return false
        val turn = activeTurn ?: return false
        if (pending.id != approvalId || turn.control.isStopped || !pending.deferred.isActive) return false
        if (decision != ToolApprovalDecision.DENY &&
            (_state.value.paused != null || turn.control.paused.value != null ||
                !context.getSystemService(android.os.PowerManager::class.java).isInteractive ||
                context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked)) return false
        _state.update { it.copy(pendingApproval = null) }
        refreshApprovalReminder(context)
        return pending.deferred.complete(decision)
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
        expectedTurn: String? = null,
    ) {
        val turn = activeTurn ?: return
        if (expectedTurn != null && expectedTurn != turn.control.id) return
        val snap = _state.value
        // Freeze follow-up actions before any potentially slow storage or transport work.
        turn.control.stop()
        if (snap.streamingTools.any { it.running }) turn.control.uncertain = true
        turn.backend.cancelTurn(turn.control.id)
        turn.job?.cancel()
        val reason = interruptReason?.trim().takeIf { !it.isNullOrBlank() }
            ?: context.taskResources.getString(R.string.task_manual_stop)

        if (snap.isRunning && !turn.committed && snap.sessionId != null) {
            commitInterruptedTurn(turn, snap, turn.vault, turn.modelId, turn.provider, reason)
        }

        val pending = snap.pendingApproval
        pending?.deferred?.complete(ToolApprovalDecision.DENY)
        MoonswellAccessibilityService.endPhoneUseSession(context.taskResources.getString(if (turn.control.limit != null) R.string.task_limit else R.string.task_stopped))
        refreshApprovalReminder(context)
        activeTurn = null
        AgentForegroundService.stop()
        _state.value = AgentRuntimeState()
        refreshApprovalReminder(context)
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
            if (tc.id == turn.control.awaitingReceipt) {
                tc.copy(running = false, awaitingApproval = false, isError = true,
                    needsVerification = true, problem = "unconfirmed")
            } else if (tc.running || tc.awaitingApproval) {
                tc.copy(
                    running = false,
                    awaitingApproval = false,
                    isError = true,
                    resultText = null, problem = "stopped",
                    needsVerification = tc.running,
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
            appendLine("> **${turn.context.taskResources.getString(R.string.task_failed)}** · $interruptReason")
            if (finalizedTools.any { it.problem == "unconfirmed" }) {
                append("> " + turn.context.taskResources.getString(R.string.computer_receipt))
            } else if (finalizedTools.isNotEmpty()) {
                append("> " + turn.context.taskResources.getString(R.string.task_progress_total, completedSteps, finalizedTools.size))
            }
        }.trim()

        val msgId = snap.pendingMessageId ?: "msg_${UUID.randomUUID().toString().take(10)}"
        val u = snap.streamingUsage
        val interruptedMsg = ChatMessage(
            id = msgId,
            turnId = msgId, elapsedMs = turn.control.elapsedMs, recipientId = turn.source.id,
            role = MessageRole.ASSISTANT,
            content = interruptBlock,
            thinking = snap.streamingThinking.trim(),
            toolCalls = finalizedTools.map(ToolHistory::compact),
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
