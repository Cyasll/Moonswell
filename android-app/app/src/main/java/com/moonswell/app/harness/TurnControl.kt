package com.moonswell.app.harness

import android.content.Context
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.ExecutionLimits
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.TurnUsageStats
import com.moonswell.app.data.VaultSnapshot
import com.moonswell.app.data.visible
import com.moonswell.app.security.ReleasePrivacy
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

sealed interface ModelConnection {
    val id: String
    val provider: ProviderType
    val label: String
    val endpoint: String

    data class Direct(val card: ApiKeyCard) : ModelConnection {
        override val id get() = card.id
        override val provider get() = card.provider
        override val endpoint get() = card.baseUrl
        override val label get() = ReleasePrivacy.recipient(endpoint)
    }

    data class Computer(
        override val id: String, val account: String, override val label: String,
        val harness: String = "codex",
    ) : ModelConnection {
        override val provider get() = ProviderType.OPENAI
        override val endpoint get() = "bridge://$id/$account/$harness"
    }
}

data class TurnRequest(
    val session: ChatSession, val userText: String, val connection: ModelConnection, val modelId: String,
    val control: TurnControl, val explicitDirectives: String = "", val userAttachments: List<ChatAttachment> = emptyList(),
)

/** Check again after suspension. Selection of another chat does not change a turn's destination. */
internal fun TurnRequest.boundSession(snapshot: VaultSnapshot): ChatSession? {
    val now = snapshot.sessions.find { it.id == session.id && it.visible } ?: return null
    if (now.permissionRevision != session.permissionRevision || now.permissionTemplate != session.permissionTemplate ||
        now.boundModelId != modelId || now.attachedAgentDocNames != session.attachedAgentDocNames ||
        now.coreTools != session.coreTools || now.toolPermissionOverrides != session.toolPermissionOverrides) return null
    return when (val source = connection) {
        is ModelConnection.Direct -> now.takeIf {
            val key = snapshot.resolveSessionCard(now)
            key != null && key.id == source.id && key.provider == source.provider &&
                key.baseUrl == source.endpoint && key.encryptedApiKey == source.card.encryptedApiKey
        }
        is ModelConnection.Computer -> now.takeIf {
            it.boundCardId == null && it.remoteDeviceId == source.id && it.remoteAccountId == source.account
        }
    }
}

interface AgentBackend {
    val backendName: String
    fun runTurn(request: TurnRequest): Flow<HarnessEvent>
    fun cancelTurn(id: String) = Unit
    fun setPaused(id: String, paused: Boolean) = Unit
}

enum class HoldReason { USER, HANDOFF, REPEAT, SCREEN, DISCONNECTED, LOCKED, NO_REVIEW, UNCERTAIN }

internal fun HoldReason.explanation(reconnected: Boolean = false): Int = when (this) {
    HoldReason.REPEAT -> com.moonswell.app.R.string.phone_repeat
    HoldReason.NO_REVIEW -> com.moonswell.app.R.string.approval_background_unavailable
    HoldReason.UNCERTAIN -> com.moonswell.app.R.string.task_uncertain
    HoldReason.DISCONNECTED -> if (reconnected) com.moonswell.app.R.string.phone_reconnected
        else com.moonswell.app.R.string.task_service_lost
    HoldReason.HANDOFF -> com.moonswell.app.R.string.phone_handoff_resume
    else -> com.moonswell.app.R.string.phone_pause_hint
}

class RequestLimit(val kind: String) : Exception(kind)

/** A task token is never recycled. Stop invalidates outstanding approvals even before the job unwinds. */
class TurnControl(
    val id: String, val limits: ExecutionLimits, private val clock: () -> Long = System::nanoTime,
) {
    private val started = clock()
    val elapsedMs get() = ((clock() - started) / 1_000_000).coerceAtLeast(0L)
    private val stopped = AtomicBoolean(false)
    private val generation = AtomicLong()
    private val hold = MutableStateFlow<HoldReason?>(null)
    val paused = hold.asStateFlow()
    val epoch get() = generation.get()
    val isStopped get() = stopped.get()
    private var lastAction: String? = null
    private var repetitions = 0
    private var tokens = 0
    var round = 0
        private set
    var cost = 0.0
        private set
    @Volatile var limit: String? = null
        private set
    @Volatile var uncertain = false
    @Volatile var awaitingReceipt: String? = null
        internal set
    internal val refused = mutableSetOf<AccessScope>()
    internal val responses = object : LinkedHashMap<String, Pair<ReplayScope, ToolResponse>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<ReplayScope, ToolResponse>>?) = size > 12
    }
    internal val processed = mutableSetOf<String>()
    @Volatile internal var deliveryLost: kotlinx.coroutines.Deferred<Unit>? = null
    @Volatile internal var deliveryValid: () -> Boolean = { true }
    // Installed only after entering Phone Use. Ordinary text turns may run with the screen off.
    @Volatile internal var phoneCheckpoint: (() -> Unit)? = null
    @Volatile internal var lastPhonePackage: String? = null
    @Volatile internal var pendingLaunch: String? = null
    // Proposals received during a hold must not turn into actions once the hold is released.
    @Synchronized internal fun proposalEpoch(): Long = if (hold.value == null && !isStopped) epoch else -1L

    internal fun canResumePhone(connected: Boolean, foreground: String?): Boolean {
        if (hold.value != HoldReason.DISCONNECTED) return true
        val required = lastPhonePackage
        return connected && (required == null || required == foreground)
    }
    internal lateinit var journal: TaskJournal
    internal fun begin(context: Context, sessionId: String, source: String, model: String, anchor: String) {
        journal = TaskJournal.get(context)
        journal.begin(id, sessionId, source, model, anchor)
    }

    @Synchronized
    fun pause(reason: HoldReason) {
        if (isStopped || hold.value == reason) return
        generation.incrementAndGet()
        hold.value = reason
    }

    @Synchronized
    fun resume() {
        if (isStopped) return
        hold.value = null
    }

    fun stop() {
        stopped.set(true)
        generation.incrementAndGet()
        hold.value = null
    }

    fun valid(at: Long) = !isStopped && at == epoch && hold.value == null

    fun checkpoint(phase: TaskPhase = TaskPhase.RUNNING, reason: String = "", step: String? = null) {
        if (::journal.isInitialized) journal.update(id, phase, round, tokens, cost, reason, step)
    }

    suspend fun awaitReady() {
        currentCoroutineContext().ensureActive()
        if (isStopped) throw CancellationException()
        if (hold.value != null) {
            checkpoint(TaskPhase.PAUSED, hold.value?.name.orEmpty())
            hold.first { it == null }
            if (isStopped) throw CancellationException()
            checkpoint()
        }
        phoneCheckpoint?.invoke()
        if (remainingMs() == 0L) exceed("time")
    }

    fun remainingMs(): Long? = limits.minutes?.let { (it.toLong() * 60_000L - elapsedMs).coerceAtLeast(0L) }

    internal fun noteLimit(kind: String) {
        limit = kind
    }

    fun markLimit(kind: String) {
        noteLimit(kind)
        checkpoint(TaskPhase.LIMIT, kind)
    }

    fun exceed(kind: String): Nothing {
        markLimit(kind)
        throw RequestLimit(kind)
    }

    suspend fun beforeRequest(index: Int, child: Boolean = false, hasPrice: Boolean = true) {
        awaitReady()
        limits.costUsd?.let {
            if (!hasPrice) exceed("missing_price")
            if (cost >= it) exceed("budget")
        }
        if (!child) round = index
        checkpoint()
    }

    fun account(stats: TurnUsageStats) {
        tokens += stats.totalTokens
        cost += stats.costUsd
        checkpoint()
    }

    fun repeated(action: String): Boolean {
        repetitions = if (lastAction == action) repetitions + 1 else 1
        lastAction = action
        if (repetitions < 4) return false
        repetitions = 0
        return true
    }
}

/** A redraw, re-pair, revoked grant or fresh challenge may never inherit a cached disclosure. */
internal data class ReplayScope(
    val digest: String, val request: AccessRequest, val epoch: Long,
    val cli: ToolPermissionOutcome, val challenge: String?, val page: Int?,
) {
    fun permits(next: ReplayScope, policy: ToolPermissionOutcome): Boolean {
        if (policy == ToolPermissionOutcome.DENY || next.cli == ToolPermissionOutcome.DENY ||
            next.request.autoDenied || this != next) return false
        return cli != ToolPermissionOutcome.ASK || !challenge.isNullOrBlank()
    }
}

data class ToolResponse(val record: com.moonswell.app.data.ToolCallRecord, val output: ToolExecOutput)
