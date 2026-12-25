package com.moonswell.app.computer

import android.content.Context
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import com.moonswell.app.security.ToolHistory
import com.moonswell.app.system.AttachmentStorage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.*

private fun JsonObjectBuilder.putAll(fields: JsonObject) {
    fields.forEach { (k,v) -> put(k,v) }
}

/**
 * The computer owns the model loop. Android sends one incremental turn, consumes ordered
 * events and handles the authorized phone tools. It cannot fall through to an API key.
 */
internal class ComputerAgent(
    private val context: Context, private val vault: VaultRepository,
    pricing: ModelPricingRepository, docs: WorkspaceDocsRepository,
) : AgentBackend {
    override val backendName = "computer"
    private val directory = ComputerDirectory.get(context)
    private val ledger = UsageLedger.get(context)
    private val executor = DeviceToolExecutor(context,vault,pricing,docs)
    private val running = ConcurrentHashMap<String,RemoteTurn>()

    override fun runTurn(request: TurnRequest): Flow<HarnessEvent> = flow {
        val source = request.connection as? ModelConnection.Computer ?: throw LinkError(LinkProblem.ACCOUNT)
        val turn = RemoteTurn(request, source) { emit(it) }
        ensure(running.putIfAbsent(request.control.id,turn) == null,LinkProblem.BUSY)
        try { turn.drive() } finally { running.remove(request.control.id,turn) }
    }

    override fun cancelTurn(id: String) { running[id]?.cancel() }
    override fun setPaused(id: String, paused: Boolean) { running[id]?.hold(paused) }

    private inner class RemoteTurn(
        val request: TurnRequest, val source: ModelConnection.Computer,
        val emit: suspend (HarnessEvent) -> Unit,
    ) {
        val session = request.session
        val control = request.control
        val id = control.id
        val timeline = linkedMapOf<String,ToolCallRecord>()
        val text = StringBuilder()
        val summary = StringBuilder()
        val cursor = SequenceCursor()
        var offer = emptySet<String>()
        var usage = ComputerUsage(null)
        var row: UsageRecord? = null
        var result: String? = null
        var thread = ""
        @Volatile var admitted = false
        @Volatile var sending = false
        private var pendingRecorded = false
        @Volatile var current: AuthorizedChannel? = null
        @Volatile var route: TurnBinding? = null
        @Volatile var executing = false
        val dispatcher = ToolDispatcher(context,vault,executor,request, { event ->
            when (event) {
                is HarnessEvent.ToolStarted -> timeline[event.record.id] = ToolHistory.compact(event.record)
                is HarnessEvent.ToolFinished -> timeline[event.record.id] = ToolHistory.compact(event.record)
                else -> Unit
            }
            emit(event)
        })

        private fun live(): ChatSession {
            val s = request.boundSession(vault.state.value) ?: throw LinkError(LinkProblem.ACCOUNT)
            ensure(directory.isCurrent(source.id,source.account),LinkProblem.OFFLINE)
            return s
        }

        private suspend fun connect(): AuthorizedChannel {
            current?.let { directory.close(it.link) }
            val connection = directory.open(source.id,source.account,request.modelId)
            current = connection
            control.deliveryLost = connection.link.disconnected
            control.deliveryValid = {
                current === connection && !connection.link.disconnected.isCompleted && !control.isStopped
            }
            live()
            return connection
        }

        private fun bind(connection: AuthorizedChannel): TurnBinding =
            connection.binding(session.id,session.rootId,thread,id).also { route = it }

        private fun savePending(threadId: String?, pending: String?) {
            var applied = false
            val ok = vault.updateSession(session.id) { s ->
                if (!s.visible || s.remoteDeviceId != source.id || s.remoteAccountId != source.account ||
                    s.permissionRevision != session.permissionRevision && s.remotePendingTurn != id ||
                    (s.remotePendingTurn != id && s.remotePendingTurn != session.remotePendingTurn)) s
                else {
                    applied = true
                    s.copy(remoteThreadId = threadId,remotePendingTurn = pending)
                }
            }
            ensure(ok && applied,LinkProblem.STORAGE)
        }

        private suspend fun start(connection: AuthorizedChannel) {
            val link = connection.link
            val profile = connection.profile
            val model = profile.check(source.account,request.modelId)
            val args = connection.sessionParams(session.id,session.rootId)
            val wantsImages = request.userAttachments.any { it.kind == ChatAttachmentKind.IMAGE || it.kind == ChatAttachmentKind.PDF }
            ensure(!wantsImages || model.images,LinkProblem.UNSUPPORTED)
            val (attachmentText,images) = AttachmentStorage.toWirePayload(request.userAttachments, model.images)
            val expected = request.userAttachments.sumOf { when (it.kind) {
                ChatAttachmentKind.PDF -> it.pageImagePaths.size.coerceAtLeast(1)
                ChatAttachmentKind.IMAGE -> 1
                else -> 0
            } }
            ensure(images.size == expected,LinkProblem.STORAGE)
            val wireImages = images.wireImages()
            if (session.remotePendingTurn != null) {
                // A crash or uncertain receipt never restarts a turn. Ask about its status only.
                val prior = session.remoteThreadId ?: throw LinkError(LinkProblem.INTERRUPTED)
                val verification = link.request("session.resume",buildJsonObject {
                    putAll(args); put("thread",prior); put("turn",session.remotePendingTurn)
                    put("verifyOnly",true)
                })
                ensure(verification.str("thread") == prior && verification.str("turn") == session.remotePendingTurn &&
                    verification.flag("settled"), LinkProblem.INTERRUPTED)
            }
            val plan = sessionPlan(session,profile.forks)
            val reply = link.request(plan.method,buildJsonObject { putAll(args); putAll(plan.options) })
            ensure(reply.str("session") == session.id && reply.str("branch") == session.rootId &&
                reply.str("account") == source.account && reply.flag("isolated"), LinkProblem.ISOLATION)
            thread = reply.id("thread")
            when (plan.method) {
                "session.resume" -> ensure(thread == session.remoteThreadId && reply.str("after") == plan.options.str("after"))
                "session.fork" -> ensure(thread != plan.options.str("parent") && reply.str("after") == plan.options.str("after"))
                else -> ensure(thread != session.remoteThreadId)
            }
            usage = ComputerUsage(reply["baseline"] as? JsonObject)
            val scope = bind(connection)
            control.awaitReady()
            val active = live()
            val tools = coreOffer(vault.state.value, active, model.tools && profile.tools, images = model.images)
            offer = tools.mapTo(mutableSetOf()) { it.name }
            val payload = buildJsonObject {
                putAll(scope.fields())
                putAll(CodexAdapter.input(model,active.thinkingTierWire))
                put("text",listOf(request.userText,attachmentText).filter { it.isNotBlank() }.joinToString("\n\n"))
                if (request.explicitDirectives.isNotBlank()) put("instructions",request.explicitDirectives)
                put("images",wireImages)
                put("tools",tools.offer())
                put("policy",active.permissionTemplate.name)
                put("permissionRevision",active.permissionRevision)
            }
            ensure(payload.toString().toByteArray().size <= 12_000_000,LinkProblem.TOO_LARGE)
            val attempt = UsageRecord(id = "remote_$id",timestampMs = System.currentTimeMillis(),
                cardId = source.id, cardLabel = source.label, provider = source.provider, modelId = model.id,
                sessionId = session.id,turnId = id,inputTokens = 0,outputTokens = 0,source = CallSource.COMPUTER,
                billing = profile.login.billing,measurement = Measurement.UNKNOWN)
            live()
            control.awaitReady()
            savePending(thread,id)
            pendingRecorded = true
            withContext(NonCancellable) {
                ensure(ledger.begin(attempt),LinkProblem.STORAGE)
                row = attempt
            }
            currentCoroutineContext().ensureActive()
            ensure(control.deliveryValid() && live().permissionRevision == active.permissionRevision,LinkProblem.INTERRUPTED)
            currentCoroutineContext().ensureActive()
            ensure(!control.isStopped, LinkProblem.INTERRUPTED)
            sending = true
            pendingRecorded = false
            val accepted = link.request("turn.start",payload,30_000L)
            ensure(scope.accepts(accepted))
            if (!accepted.flag("accepted")) {
                sending = false
                savePending(session.remoteThreadId,null)
                throw LinkError(LinkProblem.entries.find { it.name == accepted.str("reason") } ?: LinkProblem.MODEL)
            }
            admitted = true
        }

        private fun notify(method: String) {
            val connection = current ?: return
            val scope = route ?: return
            if (scope.generation == connection.link.generation && sending) runCatching {
                connection.link.notify(method,scope.fields())
            }
        }
        fun hold(pressed: Boolean) = notify(if (pressed) "turn.pause" else "turn.continue")
        // The UI must freeze the phone immediately. The collector waits for the SAME
        // bounded cancellation receipt even if its own coroutine has just been cancelled.
        private var receipt: Deferred<Boolean>? = null
        @Synchronized
        private fun requestCancellation(): Deferred<Boolean>? {
            receipt?.let { return it }
            if (!sending) return null
            val channel = current?.link ?: return null
            val binding = route?.takeIf { it.generation == channel.generation } ?: return null
            return CoroutineScope(Dispatchers.IO).async {
                runCatching {
                    val status = channel.request("turn.cancel", binding.fields(), 3_500L)
                    binding.accepts(status) && status.flag("settled")
                }.getOrDefault(false)
            }.also { receipt = it }
        }

        fun cancel() {
            requestCancellation()
        }

        private suspend fun settleCancel() {
            if (!sending) return
            val confirmed = requestCancellation()?.await() == true
            if (!confirmed) control.uncertain = true
            else runCatching { savePending(null,null) }
        }

        private suspend fun resume(): AuthorizedChannel {
            control.checkpoint(TaskPhase.PAUSED,HoldReason.DISCONNECTED.name)
            var last = LinkError(LinkProblem.OFFLINE)
            repeat(3) { attempt ->
                control.awaitReady()
                delay(450L shl attempt)
                try {
                    val connection = connect()
                    val binding = bind(connection)
                    val resumed = connection.link.request("turn.resume",buildJsonObject {
                        putAll(binding.fields())
                        put("after",cursor.acknowledged)
                    })
                    ensure(binding.accepts(resumed) && resumed.flag("replay") &&
                        resumed.number("after") == cursor.acknowledged,LinkProblem.INTERRUPTED)
                    control.checkpoint()
                    return connection
                } catch (e: LinkError) {
                    if (e.problem !in offlineProblems) throw e
                    last = e
                }
            }
            throw last
        }

        private suspend fun tool(connection: AuthorizedChannel, binding: TurnBinding, event: JsonObject) {
            val cli = cliPermission(event.str("cli"))
            val challenge = if (cli == ToolPermissionOutcome.ASK) event.id("approval") else null
            val snapshot = vault.state.value
            val supported = connection.profile.tools && connection.profile.model(request.modelId)?.tools == true
            val active = coreOffer(snapshot, live(), supported, images = connection.profile.model(request.modelId)?.images == true)
                .mapTo(mutableSetOf()) { it.name }.intersect(offer)
            val link = connection.link
            val callId = event.id("call")
            val call = try {
                boundCall(event,active)
            } catch (e: LinkError) {
                if (e.problem != LinkProblem.DENIED) throw e
                // Consume the call ID and record a denial like any other call. A retry with
                // corrected arguments must not turn a blocked delivery into a new action.
                dispatcher.dispatch(blockedCall(event, snapshot), snapshot, emptySet(), ToolPermissionOutcome.DENY)
                val status = link.request("tools.result", buildJsonObject {
                    putAll(binding.fields()); put("call",callId); put("error",true)
                    put("denied",true); put("text","unavailable")
                })
                ensure(binding.accepts(status) && status.str("call") == callId && status.flag("received"))
                return
            }
            executing = true
            val outcome = dispatcher.dispatch(call,snapshot,active,cli,challenge) { decision ->
                val approval = challenge ?: return@dispatch false
                val response = link.request("approval.resolve",buildJsonObject {
                    putAll(binding.fields())
                    put("approval",approval)
                    put("call",call.id)
                    put("decision",decision.name)
                },30_000)
                binding.accepts(response) && response.str("call") == call.id && response.str("approval") == approval &&
                    response.flag("approved") && response.str("decision") == decision.name &&
                    control.deliveryValid() && decision != ToolApprovalDecision.DENY
            }
            control.awaitReady()
            val latest = live()
            val authorized = vault.state.value.allowsCore(latest,call.name) && control.deliveryValid() &&
                latest.permissionRevision == snapshot.sessions.find { it.id == session.id }?.permissionRevision
            val ack = link.request("tools.result",buildJsonObject {
                putAll(binding.fields()); put("call",call.id)
                put("error",outcome.record.isError || !authorized)
                put("denied",outcome.record.deniedByUser || !authorized)
                put("text", if (authorized) outcome.output.text else "unavailable")
                if (authorized && connection.profile.model(request.modelId)?.images == true) {
                    put("images",outcome.output.attachedImages.wireImages())
                }
            },30_000L)
            ensure(binding.accepts(ack) && ack.str("call") == call.id && ack.flag("received"))
            control.awaitingReceipt = null
            executing = false
        }

        private suspend fun receive(connection: AuthorizedChannel) {
            val link = connection.link
            val binding = route ?: throw LinkError(LinkProblem.PROTOCOL)
            val event = withTimeoutOrNull(180_000L) { link.next() } ?: throw LinkError(LinkProblem.NETWORK)
            ensure(binding.accepts(event) && current === connection && !link.disconnected.isCompleted,LinkProblem.INTERRUPTED)
            val seq = event.number("seq") ?: throw LinkError(LinkProblem.PROTOCOL)
            when (cursor.delivery(seq)) {
                Delivery.REPEAT -> {
                    link.notify("turn.ack",buildJsonObject { putAll(binding.fields()); put("seq",cursor.acknowledged) })
                    return
                }
                Delivery.GAP -> throw LinkError(LinkProblem.NETWORK)
                Delivery.ACCEPT -> Unit
            }
            control.awaitReady()
            val sessionNow = live()
            when (event.str("type")) {
                "text.delta","summary.delta" -> {
                    val chunk = event.str("text") ?: throw LinkError(LinkProblem.PROTOCOL)
                    ensure(text.length + summary.length + chunk.length < 4_000_000, LinkProblem.TOO_LARGE)
                    if (event.str("type") == "text.delta") {
                        text.append(chunk); emit(HarnessEvent.TextDelta(chunk))
                    } else {
                        summary.append(chunk); emit(HarnessEvent.ThinkingDelta(chunk))
                    }
                }
                "tools.list" -> {
                    val model = connection.profile.check(source.account,request.modelId)
                    val active = coreOffer(vault.state.value, sessionNow, connection.profile.tools && model.tools, images = model.images)
                        .filter { it.name in offer }
                    val reply = link.request("tools.list",buildJsonObject {
                        putAll(binding.fields()); put("tools",active.offer()); put("call",event.id("call"))
                    })
                    ensure(binding.accepts(reply) && reply.str("call") == event.id("call"))
                }
                "tools.call" -> tool(connection,binding,event)
                "usage.update" -> {
                    usage.accumulate(event)
                    row?.let { emit(HarnessEvent.UsageUpdated(usage.applyTo(it).toStats())) }
                }
                "completed" -> {
                    ensure(text.isNotBlank() || timeline.isNotEmpty(),LinkProblem.INTERRUPTED)
                    result = event.id("cursor")
                }
                "failed" -> {
                    ensure(event.flag("settled"),LinkProblem.INTERRUPTED)
                    sending = false
                    savePending(null,null)
                    throw LinkError(LinkProblem.entries.find { it.name == event.str("reason") && it !in offlineProblems }
                        ?: LinkProblem.INTERRUPTED)
                }
                else -> throw LinkError(LinkProblem.PROTOCOL)
            }
            cursor.complete(seq)
            link.notify("turn.ack",buildJsonObject { putAll(binding.fields()); put("seq",seq) })
        }

        suspend fun drive() {
            var failure: LinkError? = null
            var cancelled = false
            var total: TurnUsageStats? = null
            try {
                ensure(source.harness == HarnessKind.CODEX.wire && !session.isSubSession,LinkProblem.UNSUPPORTED)
                var channel = connect()
                start(channel)
                var retries = 0
                while (result == null) {
                    try {
                        receive(channel)
                        retries = 0
                    } catch (e: LinkError) {
                        // No automatic repeat of a call that may have written to another app.
                        if (e.problem !in offlineProblems || executing || ++retries > 2) throw e
                        channel = resume()
                    }
                }
                sending = false
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } catch (e: Exception) {
                failure = e as? LinkError ?: LinkError(LinkProblem.PROTOCOL)
                if (failure.problem in offlineProblems || failure.problem in setOf(LinkProblem.AUTH,LinkProblem.REVOKED,
                        LinkProblem.QUOTA,LinkProblem.CERTIFICATE,LinkProblem.ISOLATION)) directory.lost(source.id,failure.problem)
            } finally {
                withContext(NonCancellable) {
                    if (pendingRecorded) runCatching { savePending(session.remoteThreadId, session.remotePendingTurn) }
                    control.awaitingReceipt?.let { call ->
                        control.uncertain = true
                        runCatching { control.journal.awaitingReceipt(id, session.id + "/" + call) }
                    }
                    if (cancelled || failure != null) settleCancel()
                    current?.let { directory.close(it.link) }
                    current = null
                    control.deliveryLost = null
                    control.deliveryValid = { false }
                    row?.let { attempt ->
                        val state = when {
                            cancelled -> RequestState.CANCELLED
                            control.uncertain -> RequestState.INTERRUPTED
                            failure != null -> RequestState.FAILED
                            else -> RequestState.COMPLETED
                        }
                        val saved = ledger.finish(usage.applyTo(attempt).copy(state=state,durationMs=control.elapsedMs))
                        total = saved.toStats()
                        control.account(saved.toStats())
                    }
                }
            }
            total?.let { emit(HarnessEvent.UsageUpdated(it)) }
            val error = failure
            if (error != null) {
                val msg = context.getString(if (control.uncertain) R.string.task_uncertain else error.problem.messageId())
                emit(HarnessEvent.Failed(msg,restoreDraft = !admitted && !control.uncertain))
            } else {
                emit(HarnessEvent.Finished(ChatMessage(
                    id = id, turnId = id, role = MessageRole.ASSISTANT,
                    content = text.toString(), thinking = summary.toString(), toolCalls = timeline.values.toList(),
                    modelId = request.modelId,provider = source.provider,usage = total,
                    recipientId = source.id,computerThread = thread,computerCursor = result,
                    approvedMedia = dispatcher.gallery.referencedIn(text),
                )))
            }
        }
    }

    companion object {
        private val offlineProblems = setOf(LinkProblem.NETWORK,LinkProblem.OFFLINE)
    }
}
