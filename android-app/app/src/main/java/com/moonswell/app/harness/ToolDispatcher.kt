package com.moonswell.app.harness

import com.moonswell.app.system.taskResources
import android.content.Context
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.system.ApprovedPhoneWindow
import com.moonswell.app.system.MoonswellAccessibilityService as Phone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * Both incoming MCP calls and direct API tool calls enter here. A decision is only one step of the
 * transaction. Registration, the live permission revision, source and screen are checked again at use.
 */
internal class ToolDispatcher(
    private val context: Context,
    private val vault: VaultRepository,
    private val executor: DeviceToolExecutor,
    private val turn: TurnRequest,
    private val emit: suspend (HarnessEvent) -> Unit,
    private val child: (suspend (JsonObject) -> Result<ToolExecOutput>)? = null,
) {
    val gallery = GallerySelection()
    private val control get() = turn.control
    private val connection get() = turn.connection
    private val remote get() = connection is ModelConnection.Computer

    private fun live(): ChatSession? {
        val snapshot = vault.state.value
        val current = turn.boundSession(snapshot) ?: return null
        val matches = when (val source = connection) {
            is ModelConnection.Direct -> true
            is ModelConnection.Computer ->
                com.moonswell.app.computer.ComputerDirectory.get(context).isCurrent(source.id,source.account) &&
                control.deliveryValid()
        }
        return current.takeIf { matches }
    }

    private fun registered(snapshot: VaultSnapshot, session: ChatSession, name: String): Boolean {
        if (name == "subsession_spawn" && (remote || child == null)) return false
        if (name == "gallery_inspect_media" && !snapshot.allowsCore(session, "gallery_search_media")) return false
        if (!name.startsWith("mcp__")) return snapshot.allowsCore(session, name)
        return !remote && DirectApiHarnessBackend.collectRegisteredTools(snapshot.serversFor(session)).any { it.name == name }
    }

    private fun mayReadScreen(s: ChatSession, pkg: String?): Boolean {
        if (pkg.isNullOrBlank() || pkg == context.packageName || !vault.state.value.allowsCore(s, "phone_ui_tree")) return false
        if (s.permissionTemplate == PermissionTemplate.FULL_ACCESS) return true
        val read = ToolAccess.request(s, vault.state.value, WireToolCall("", "phone_ui_tree", "{}"),
            connection.id, connection.endpoint, pkg, false)
        return SessionGrants.allows(read.scope)
    }

    private fun screenUnlocked() =
        context.getSystemService(android.os.PowerManager::class.java).isInteractive &&
            !context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked

    private fun checkPhoneScreen() {
        if (screenUnlocked()) return
        // A screen-off broadcast can arrive several frames after the display actually locks.
        // Do not generate another billable request or pass data back in that interval.
        val reason = context.taskResources.getString(R.string.phone_status_screen_off)
        AgentExecutionManager.stopActiveTurn(context, reason, control.id)
        throw CancellationException(reason)
    }

    suspend fun dispatch(
        call: WireToolCall, advertised: VaultSnapshot, advertisedNames: Set<String>,
        cli: ToolPermissionOutcome = ToolPermissionOutcome.ALLOW,
        challenge: String? = null,
        issuedEpoch: Long = control.proposalEpoch(),
        resolveCli: suspend (ToolApprovalDecision) -> Boolean = { false },
    ): ToolResponse {
        control.awaitReady()
        val taskKey = turn.session.id + "/" + call.id
        val token = digest(call.name + "\n" + call.argumentsJson)
        val base = ToolCallRecord(
            id = call.id, name = call.name, argumentsJson = call.argumentsJson,
            startedAtMs = System.currentTimeMillis(), source = connection.label,
        )
        val session = live() ?: return failure(base, R.string.task_no_source)
        val srv = vault.state.value
        val phone = call.name.startsWith("phone_")
        val canDispatch = control.valid(issuedEpoch) && call.name in advertisedNames && registered(srv, session, call.name)
        // Do not acquire the foreground window on a rejected, malformed or child call.
        val preliminary = ToolAccess.request(session, srv, call, connection.id, connection.endpoint,
            foreground = null, readAfter = false, deviceName = connection.label.takeIf { remote })
        val eligible = preliminary.phone && !session.isSubSession && canDispatch &&
            ToolAccess.resolve(session, preliminary, canDispatch, false, cli) != ToolPermissionOutcome.DENY
        val launch = call.name == "device_launch_app"
        val pkg = if (launch && eligible)
            com.moonswell.app.system.DeviceControlManager.resolveLaunchPackage(context, preliminary.scope.target) else null
        val launched = control.pendingLaunch
        val target = when {
            !eligible || !phone -> null
            launched != null -> Phone.targetAfterLaunch(launched)
            else -> Phone.currentTarget()
        }
        val req = when {
            pkg != null -> preliminary.copy(scope = preliminary.scope.copy(target = pkg, operation = digest(pkg)))
            target != null -> preliminary.copy(scope = preliminary.scope.copy(target = target.packageName),
                readAfter = mayOfferInlineUi(remote, "phone_ui_tree" in advertisedNames) &&
                    mayReadScreen(session, target.packageName))
            else -> preliminary
        }
        val approvalKey = req.scope
        val policy = ToolAccess.resolve(session, req, canDispatch, SessionGrants.allows(approvalKey), cli)
        if (req.phone && policy != ToolPermissionOutcome.DENY && !session.isSubSession) {
            control.phoneCheckpoint = ::checkPhoneScreen
            checkPhoneScreen()
        }
        val replayScope = ReplayScope(token, req, control.epoch, cli, challenge, target?.page)
        if (taskKey in control.processed) {
            val previous = control.responses[taskKey]
            if (previous != null && previous.first.permits(replayScope, policy) &&
                approvalKey !in control.refused && !Phone.isAbortedForActiveTurn() &&
                (!phone || !Phone.lastSensitiveScreen.isSensitive) && control.valid(replayScope.epoch)) {
                return previous.second
            }
            // A repeated id must not run again, ask twice or replace the original result in the UI.
            val reason = context.taskResources.getString(R.string.task_replay_unavailable)
            return ToolResponse(base.copy(isError = true, deniedByUser = true, problem = "blocked",
                resultText = reason), ToolExecOutput(reason))
        }
        control.processed.add(taskKey)
        val isHandoff = call.name == "phone_request_user_handoff"
        val sensitive = phone && !isHandoff && Phone.lastSensitiveScreen.isSensitive

        var reviewId: String? = null
        suspend fun deny(reason: Int, decision: String = "BLOCKED"): ToolResponse {
            if (decision != "DENY") reviewId?.let {
                Phone.approvalFeedback(it, if (reason == R.string.task_target_changed) R.string.phone_expired else R.string.phone_blocked)
            }
            control.journal.claim(control.id, taskKey, req, decision, StepState.DENIED)
            return failure(base, reason, denied = true)
        }

        if (!control.valid(issuedEpoch)) return deny(R.string.task_target_changed)
        if (policy == ToolPermissionOutcome.DENY || approvalKey in control.refused ||
            (cli == ToolPermissionOutcome.ASK && (sensitive || challenge.isNullOrBlank()))) return deny(R.string.task_blocked)
        if (session.isSubSession && (policy == ToolPermissionOutcome.ASK || req.phone)) return deny(R.string.task_blocked)
        if (launch && pkg == null) return deny(R.string.launch_unresolved)
        if (call.name == "gallery_search_media" && !GallerySelection.validSearch(call.argumentsJson)) {
            return deny(R.string.gallery_query_invalid)
        }
        val galleryReview = if (call.name == "gallery_inspect_media") {
            gallery.forReview(call.argumentsJson).ifEmpty { return deny(R.string.gallery_candidates_only) }
        } else emptyList()
        if (phone && (target == null || target.packageName == context.packageName)) {
            return deny(R.string.task_target_changed)
        }
        if (target != null) {
            control.lastPhonePackage = target.packageName
            control.pendingLaunch = null
        }
        if (req.phone && call.name != "phone_wait" && control.repeated(token + target?.page)) {
            control.pause(HoldReason.REPEAT)
            control.awaitReady()
        }
        val epoch = issuedEpoch
        if (!control.valid(epoch)) return deny(R.string.task_target_changed)
        fun authorized(): Boolean {
            val now = live() ?: return false
            return control.valid(epoch) && (!req.phone || screenUnlocked()) &&
                now.permissionRevision == session.permissionRevision &&
                now.permissionTemplate == session.permissionTemplate && registered(vault.state.value, now, call.name) &&
                !Phone.isAbortedForActiveTurn()
        }
        fun proposalStillValid(): Boolean {
            if (!authorized()) return false
            if (target == null || isHandoff) return true
            return Phone.currentTarget() == target
        }
        var decision = if (SessionGrants.allows(approvalKey)) "SESSION" else "POLICY"
        if (policy == ToolPermissionOutcome.ASK && !sensitive) {
            val awaiting = base.copy(awaitingApproval = true)
            control.checkpoint(TaskPhase.APPROVAL, step = call.name)
            emit(HarnessEvent.ToolStarted(awaiting))
            val pending = PendingToolApproval(
                record = awaiting,
                recipient = req.displayRecipient,
                returnToExternalApp = target != null,
                deferred = CompletableDeferred(),
                request = req, cliReview = cli == ToolPermissionOutcome.ASK,
                galleryReview = galleryReview,
            )
            reviewId = pending.id
            emit(HarnessEvent.ApprovalRequired(pending))
            val lost = control.deliveryLost
            val response = if (lost == null) pending.deferred.await() else kotlinx.coroutines.selects.select {
                lost.onAwait { ToolApprovalDecision.DENY }
                pending.deferred.onAwait { it }
            }
            if (lost?.isCompleted == true) {
                pending.deferred.complete(ToolApprovalDecision.DENY)
                return deny(R.string.task_target_changed)
            }
            if (response == ToolApprovalDecision.DENY && control.epoch != epoch) {
                if (cli == ToolPermissionOutcome.ASK) resolveCli(response)
                // Close the stale approval immediately. The next operation waits on the hold.
                return deny(R.string.task_target_changed)
            }
            if (response == ToolApprovalDecision.DENY) {
                control.refused.add(approvalKey)
                if (cli == ToolPermissionOutcome.ASK) resolveCli(response)
                return deny(R.string.task_blocked, "DENY")
            }
            if (target != null && !Phone.awaitApprovedApp(target.packageName)) return deny(R.string.task_target_changed)
            if (!proposalStillValid()) return deny(R.string.task_target_changed)
            if (cli == ToolPermissionOutcome.ASK && !resolveCli(response)) return deny(R.string.task_blocked)
            decision = response.name

        }
        control.awaitReady()
        if (!proposalStillValid()) return deny(R.string.task_target_changed)

        reviewId?.let {
            val sessionGrant = decision == ToolApprovalDecision.ALLOW_SESSION.name
            if (sessionGrant) SessionGrants.grant(approvalKey)
            Phone.approvalFeedback(it, if (sessionGrant) R.string.phone_granted_chat else R.string.phone_granted)
        }
        val started = base.copy(running = true, startedAtMs = System.currentTimeMillis())
        val state = if (isHandoff || sensitive) TaskPhase.HANDOFF else TaskPhase.RUNNING
        control.checkpoint(state, step = call.name)
        emit(HarnessEvent.ToolStarted(started))
        if (!control.journal.claim(control.id, taskKey, req, decision, StepState.DISPATCHING)) {
            return failure(base, R.string.task_uncertain, verify = true)
        }
        val readAfter = {
            authorized() && req.readAfter && mayReadScreen(session, Phone.foregroundPackage())
        }
        val gate = ApprovedPhoneWindow(target, ::authorized, readAfter)
        val result = try {
            withContext(gate) {
                if (sensitive) {
                    Phone.performUserHandoff(context.taskResources.getString(R.string.phone_handoff_resume), Phone.lastSensitiveScreen.category,
                        connection.provider, false).map { ToolExecOutput(it) }
                } else {
                    val out = executor.execute(call, connection.provider, advertised, req.readAfter, ::authorized, child, pkg)
                    if (out.isSuccess && pkg != null) {
                        control.pendingLaunch = pkg
                        control.lastPhonePackage = pkg
                    }
                    currentCoroutineContext().ensureActive()
                    if (target != null && !isHandoff && Phone.lastSensitiveScreen.isSensitive && authorized()) {
                        control.checkpoint(TaskPhase.HANDOFF, step = call.name)
                        Phone.performUserHandoff(context.taskResources.getString(R.string.phone_handoff_resume), Phone.lastSensitiveScreen.category,
                            connection.provider, false).map { ToolExecOutput(it) }
                    } else out
                }
            }
        } catch (cancel: CancellationException) {
            control.journal.finishStep(control.id, taskKey, StepState.VERIFY)
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
        currentCoroutineContext().ensureActive()
        control.phoneCheckpoint?.invoke()
        val resultAllowed = authorized() && (!req.readAfter || readAfter())
        val uncertain = !resultAllowed && req.scope.risk in setOf(ToolRisk.WRITE, ToolRisk.EXTERNAL, ToolRisk.UNKNOWN)
        val status = when {
            uncertain -> StepState.VERIFY
            result.isFailure || !resultAllowed -> StepState.FAILED
            else -> StepState.DONE
        }
        control.journal.finishStep(control.id, taskKey, status)
        if (uncertain) control.uncertain = true
        val end = System.currentTimeMillis()
        val output = when {
            !resultAllowed -> ToolExecOutput(context.taskResources.getString(if (uncertain) R.string.task_uncertain else R.string.task_target_changed))
            result.isSuccess -> result.getOrThrow()
            else -> ToolExecOutput(result.exceptionOrNull()?.message?.take(600) ?: context.taskResources.getString(R.string.task_failed_safe))
        }
        val finished = started.copy(
            resultText = output.text, problem = when {
                uncertain -> "verify"
                !resultAllowed -> "changed"
                result.isFailure -> "failed"
                else -> ""
            }, isError = status != StepState.DONE, needsVerification = uncertain,
            durationMs = (end - started.startedAtMs).coerceAtLeast(1L), running = false, finishedAtMs = end,
        )
        if (status == StepState.DONE && call.name == "gallery_search_media") gallery.record(output.galleryCandidates)
        if (remote && status == StepState.DONE) control.awaitingReceipt = call.id
        val response = ToolResponse(finished, output)
        // Cache only a bounded text result, never an image. All ids stay consumed until turn end.
        if (resultAllowed && !sensitive && !uncertain && output.attachedImages.isEmpty() && output.text.length <= 32_768) {
            control.responses[taskKey] = replayScope.copy(epoch = epoch) to response
        }
        emit(HarnessEvent.ToolFinished(finished))
        if (uncertain) throw IllegalStateException(context.taskResources.getString(R.string.task_uncertain))
        return response
    }

    private suspend fun failure(base: ToolCallRecord, reason: Int, denied: Boolean = false, verify: Boolean = false): ToolResponse {
        val message = context.taskResources.getString(reason)
        val record = base.copy(resultText = message, problem = when (reason) {
            R.string.task_target_changed -> "changed"
            R.string.task_no_source -> "source"
            R.string.task_uncertain -> "verify"
            else -> if (denied) "denied" else "failed"
        }, isError = true, deniedByUser = denied, needsVerification = verify,
            finishedAtMs = System.currentTimeMillis())
        emit(HarnessEvent.ToolFinished(record))
        return ToolResponse(record, ToolExecOutput(message))
    }
}
