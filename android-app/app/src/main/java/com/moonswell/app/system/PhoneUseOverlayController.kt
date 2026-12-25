package com.moonswell.app.system

import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.view.WindowManager.LayoutParams
import com.moonswell.app.MainActivity
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import com.moonswell.app.security.ToolHistory
import com.moonswell.app.ui.i18n.toolDescriptionId
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*

/** One non-touchable drawing surface and one bounded, draggable accessibility window.
 * The capsule carries a decision ID, never a capability. The dispatcher owns authorization. */
class PhoneUseOverlayController(
    private val context: Context,
    private val onEmergencyKill: () -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stage: PhoneStage? = null
    private var panel: PhoneCapsule? = null
    private var params: LayoutParams? = null
    private var visual = VisualBrandingConfig()
    private var reduced = false
    private var smooth = false
    private var haptics = true
    private var displayLanguage: AppLanguage? = null
    private var closed = false
    private var hiding = false
    private var task: String? = null
    private var status = context.taskResources.getString(R.string.overlay_phone_use_running)
    private var review: CapsuleState? = null
    private var handoff: CapsuleState? = null
    private var handBack: (() -> Unit)? = null
    private var feedback: CapsuleState? = null
    private var wide = false
    private var hidden = false
    private var paused: HoldReason? = null
    private val runtime get() = AgentExecutionManager.state.value
    private val step get() = runtime.streamingTools.size.coerceAtLeast(1)
    private val still get() = reduced || !ValueAnimator.areAnimatorsEnabled()
    private val finish = Runnable { if (hiding) detach() }
    private val clearFeedback = Runnable { feedback = null; render() }

    init {
        scope.launch {
            AppSettingsRepository(context.applicationContext).state
                .map { Triple(it.visual, it.theme.motionStyle to it.theme.hapticsEnabled, it.workspace.appLanguage) }
                .distinctUntilChanged().collect { (appearance, motion, language) ->
                    visual = appearance
                    reduced = motion.first == MotionStyle.REDUCED
                    smooth = motion.first == MotionStyle.SMOOTH
                    haptics = motion.second
                    stage?.configure(appearance,reduced)
                    if (displayLanguage != language) {
                        displayLanguage = language
                        refreshLabels()
                    } else render()
                }
        }
        scope.launch {
            AgentExecutionManager.state.map {
                Triple(it.pendingMessageId, it.paused, it.streamingTools.size to it.pendingApproval?.id)
            }
                .distinctUntilChanged().collect { (id, hold, _) ->
                    if (panel != null && task != null && id == task && !hiding) {
                        paused = hold
                        if (hold != null || review?.approval != runtime.pendingApproval?.id) review = null
                        render()
                    }
                }
        }
    }

    private fun onMain(run: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (!closed) run()
        } else main.post { if (!closed) run() }
    }

    fun close() {
        closed = true
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        detach()
    }

    fun setCursorAppearance(style: PhoneCursorStyle, customPath: String, hotspotXFrac: Float, hotspotYFrac: Float) = onMain {
        visual = visual.copy(phoneCursorStyle = style, customCursorPath = customPath,
            customCursorHotspotX = hotspotXFrac, customCursorHotspotY = hotspotYFrac)
        stage?.configure(visual,reduced)
    }

    private fun unlocked() = context.getSystemService(PowerManager::class.java).isInteractive &&
        !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    fun show(statusText: String, provider: ProviderType?) = onMain {
        status = statusText.take(96)
        if (!ensureWindow() && runtime.isRunning) AgentExecutionManager.pause(context,HoldReason.NO_REVIEW)
        else render()
    }

    fun setStageTemporarilyHidden(value: Boolean) = onMain {
        hidden = value
        val visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        panel?.visibility = visibility
        stage?.visibility = visibility
    }

    internal fun approval(pending: PendingToolApproval): Boolean {
        if (closed || pending.id != runtime.pendingApproval?.id || !pending.deferred.isActive ||
            !unlocked() || runtime.paused != null || handoff != null) return false
        if (pending.request?.phone != true && stage == null) return false
        clearResult()
        review = describe(pending)
        if (!ensureWindow()) {
            review = null
            return false
        }
        render()
        // addView assigns a parent synchronously. isAttachedToWindow becomes true only
        // during the first traversal, usually one frame after this decision.
        val pill = panel ?: return false
        if (pill.parent == null || hidden) return false
        if (!pill.isAttachedToWindow) main.postDelayed({
            if (!closed && panel === pill && review?.approval == pending.id &&
                (!pill.isAttachedToWindow || !pill.isShown)) {
                detach()
                AgentExecutionManager.pause(context, HoldReason.NO_REVIEW)
            }
        }, 1_500L)
        return true
    }

    private fun describe(pending: PendingToolApproval): CapsuleState {
        val rec = pending.record
        val req = pending.request
        val args = runCatching { Json.parseToJsonElement(rec.argumentsJson).jsonObject }.getOrNull()
        fun String.clean(limit: Int = 512) = DeviceControlManager.reviewLine(this, limit)
        fun arg(field: String) = (args?.get(field) as? JsonPrimitive)?.contentOrNull.orEmpty()
        val description = toolDescriptionId(rec.name)?.let { context.taskResources.getString(it) } ?: rec.name
        val action = when (rec.name) {
            "phone_ui_tree" -> context.taskResources.getString(R.string.phone_review_read)
            "phone_screenshot" -> context.taskResources.getString(R.string.phone_review_capture)
            "phone_tap" -> context.taskResources.getString(R.string.overlay_tapping_coords,arg("x").toFloatOrNull()?.toInt() ?: 0,
                arg("y").toFloatOrNull()?.toInt() ?: 0)
            "phone_tap_text" -> context.taskResources.getString(R.string.overlay_tapping_label,arg("query").clean(60))
            "phone_type_text" -> arg("text").length.let { count -> context.taskResources.getQuantityString(R.plurals.phone_review_text, count, count) }
            "phone_wait" -> context.taskResources.getString(R.string.phone_review_wait)
            "phone_swipe" -> context.taskResources.getString(R.string.overlay_swiping)
            "phone_global_action" -> context.taskResources.getString(R.string.phone_status_system_action) + " " + arg("action").clean(30)
            "device_launch_app" -> context.taskResources.getString(R.string.phone_review_app,arg("target").clean(48))
            else -> description
        }
        val target = req?.scope?.target?.clean().orEmpty()
        val app = if (target.isBlank()) "Moonswell" else DeviceControlManager.appLabel(context, target)
        val audience = pending.recipient.orEmpty().clean().ifBlank { "Moonswell" }
        val subtitle = buildString {
            append(context.taskResources.getString(R.string.phone_target,app,audience))
            if (req?.readAfter == true) append("\n" + context.taskResources.getString(R.string.tools_read_after))
            if (pending.cliReview) append("\n" + context.taskResources.getString(R.string.access_cli))
        }
        val safe = ToolHistory.arguments(rec.argumentsJson).takeUnless { it == "{}" }.orEmpty()
        val detail = listOf(description.takeIf { it != action }, rec.name, target.takeIf { it != app }, safe)
            .filterNotNull().filter { it.isNotBlank() }.joinToString("\n")
        return CapsuleState(PhonePhase.REVIEW, action, step, subtitle, detail, pending.id,
            allowInChat = pending.canGrantSession)
    }

    fun hideApprovalReminder() = onMain {
        if (review != null) {
            review = null
            if (!MoonswellAccessibilityService.phoneUseActive.value && feedback == null) hide(true)
            else render()
        }
    }

    fun showUserHandoff(
        instruction: String, reasonLabel: String, provider: ProviderType?,
        onContinue: () -> Unit, onAbort: () -> Unit,
    ) = onMain {
        clearResult()
        review = null
        handoff = CapsuleState(PhonePhase.HANDOFF,context.taskResources.getString(R.string.overlay_handoff_title,reasonLabel),
            step,instruction.take(400))
        handBack = onContinue
        if (ensureWindow()) render()
        else { exitUserHandoff(); onAbort() }
    }

    fun exitUserHandoff() = onMain {
        handoff = null
        handBack = null
        status = context.taskResources.getString(R.string.overlay_resuming)
        render()
    }

    private fun presentation(): CapsuleState {
        handoff?.let { return it }
        val hold = paused
        if (hold != null) {
            val manual = hold == HoldReason.HANDOFF
            val reason = if (hold == HoldReason.DISCONNECTED) R.string.phone_recheck else hold.explanation()
            return CapsuleState(if (manual) PhonePhase.HANDOFF else PhonePhase.PAUSED,
                context.taskResources.getString(if (manual) R.string.task_takeover else R.string.task_paused),
                step, context.taskResources.getString(reason),expanded = true)
        }
        // The chat owns the decision while in front. Keep the task visible without
        // showing a stale action or a second set of approval buttons above the chat.
        runtime.pendingApproval?.let { pending ->
            return review?.takeIf { it.approval == pending.id } ?: CapsuleState(
                PhonePhase.WAITING, context.taskResources.getString(R.string.phone_waiting), step,
                context.taskResources.getString(R.string.stream_awaiting_approval), approval = pending.id,
            )
        }
        val done = runtime.streamingTools.count { !it.running && !it.awaitingApproval }
        val progress = if (runtime.computer) context.taskResources.getQuantityString(R.plurals.task_computer_progress, done, done)
            else context.taskResources.getString(R.string.task_progress, runtime.round, done)
        return feedback ?: CapsuleState(PhonePhase.ACTIVE,status,step,progress)
    }

    private fun render(appear: Boolean = false) {
        val pill = panel ?: return
        if (hiding || closed) return
        val model = presentation()
        stage?.phase = model.phase
        pill.smoothMotion = smooth
        pill.haptics = haptics
        pill.display(model,visual.capsuleArt,still,appear,context.taskResources)
    }

    internal fun approvalFeedback(id: String, label: Int) = onMain {
        if (feedback?.approval != id || hiding || review != null) return@onMain
        feedback = CapsuleState(PhonePhase.FEEDBACK,context.taskResources.getString(label),step,approval = id)
        main.removeCallbacks(clearFeedback)
        render()
        main.postDelayed(clearFeedback, if (label == R.string.phone_expired) 1_250L else 650L)
    }

    private fun clearResult() {
        feedback = null
        main.removeCallbacks(clearFeedback)
    }

    private fun handle(command: CapsuleCommand, id: String?) {
        if (hiding || closed || task == null || runtime.pendingMessageId != task) return
        if (command == CapsuleCommand.STOP) {
            onEmergencyKill()
            return
        }
        if (!unlocked()) { hide(true); return }
        when (command) {
            CapsuleCommand.CHAT -> {
                if (id != null && runtime.pendingApproval?.id == id) runCatching {
                    context.startActivity(MainActivity.reviewApprovalIntent(context,id))
                } else MoonswellAccessibilityService.returnToMoonswellApp(context)
            }
            CapsuleCommand.TAKE_OVER -> AgentExecutionManager.pause(context,HoldReason.HANDOFF)
            CapsuleCommand.PAUSE -> AgentExecutionManager.pause(context)
            CapsuleCommand.RESUME -> {
                val action = handBack
                if (action != null) action()
                else if (paused != null && !AgentExecutionManager.resume()) {
                    android.widget.Toast.makeText(context, R.string.phone_recheck, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            CapsuleCommand.ONCE, CapsuleCommand.CHAT_GRANT, CapsuleCommand.DENY -> {
                if (id == null || id != review?.approval || id != runtime.pendingApproval?.id) return
                val decision = when (command) {
                    CapsuleCommand.ONCE -> ToolApprovalDecision.ALLOW_ONCE
                    CapsuleCommand.CHAT_GRANT -> ToolApprovalDecision.ALLOW_SESSION
                    else -> ToolApprovalDecision.DENY
                }
                if (!AgentExecutionManager.resolveApproval(context,id,decision)) return
                val denied = decision == ToolApprovalDecision.DENY
                val string = if (denied) R.string.phone_refused else R.string.phone_check
                review = null
                feedback = CapsuleState(PhonePhase.FEEDBACK,context.taskResources.getString(string),step,approval = id)
                render()
                main.postDelayed(clearFeedback, if (denied) 650L else 4_000L)
            }
            else -> Unit
        }
    }

    private fun ensureWindow(): Boolean {
        if (!unlocked() || closed || !runtime.isRunning) return false
        val id = runtime.pendingMessageId ?: return false
        if (task != id || hiding) {
            val requested = review
            val pending = handoff
            val next = handBack
            detach()
            review = requested
            handoff = pending
            handBack = next
        }
        if (panel != null) return true
        task = id
        paused = runtime.paused
        val surface = PhoneStage(context)
        val pill = PhoneCapsule(context)
        val drawing = LayoutParams(-1,-1,LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
            title = "Moonswell effects"
        }
        val card = LayoutParams(context.px(264),-2,LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setFitInsetsTypes(0)
            title = "Moonswell"
        }
        return runCatching {
            stage = surface
            panel = pill
            params = card
            surface.configure(visual,reduced)
            pill.onSize = { expand -> wide = expand; place() }
            pill.drag = { delta -> card.x += delta; place() }
            pill.act = { cmd, approval ->
                if (panel === pill && id == task) handle(cmd,approval)
            }
            wide = review != null || handoff != null || paused != null
            place()
            windows.addView(surface,drawing)
            windows.addView(pill,card)
            render(true)
            if (!still) {
                surface.alpha = 0f
                surface.animate().alpha(1f).setDuration(210L).start()
            }
            true
        }.getOrElse {
            android.util.Log.w("MoonswellOverlay", "Window unavailable (" + it.javaClass.simpleName + ")")
            detach()
            false
        }
    }

    private fun refreshLabels() {
        // Rebuild text from the pending event, keeping its original ID, deadline and decision lock.
        if (review != null) {
            review = runtime.pendingApproval?.takeIf { it.id == review?.approval }?.let(::describe)
        }
        render()
    }

    fun onConfigurationChanged() = onMain { refreshLabels(); place() }

    private fun place() {
        val pill = panel ?: return
        val card = params ?: return
        val metrics = windows.currentWindowMetrics
        val bounds = metrics.bounds
        val insets = metrics.windowInsets
        val safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val d = context.resources.displayMetrics.density
        val corners = if (Build.VERSION.SDK_INT >= 31) FloatArray(4) { i ->
            val position = when (i) {
                0 -> RoundedCorner.POSITION_TOP_LEFT
                1 -> RoundedCorner.POSITION_TOP_RIGHT
                2 -> RoundedCorner.POSITION_BOTTOM_RIGHT
                else -> RoundedCorner.POSITION_BOTTOM_LEFT
            }
            (insets.getRoundedCorner(position)?.radius ?: 0) / d
        } else FloatArray(4) { 22f }
        stage?.corners(corners)
        val pad = context.px(9)
        val room = (bounds.width()-safe.left-safe.right-2*pad).coerceAtLeast(1)
        card.width = min(context.px(if (wide) 390 else 268),room)
        card.y = safe.top + context.px(6)
        pill.maxBody = (bounds.height()-card.y-safe.bottom-context.px(70)).coerceIn(1,context.px(395))
        val center = (safe.left-safe.right)/2
        val limit = (room-card.width)/2
        card.x = card.x.coerceIn(center-limit,center+limit)
        if (pill.isAttachedToWindow) runCatching { windows.updateViewLayout(pill,card) }
    }

    fun dodgePointIfNeeded(targetX: Float, targetY: Float) = onMain {
        val pill = panel ?: return@onMain
        val card = params ?: return@onMain
        if (!pill.isAttachedToWindow) return@onMain
        val loc = IntArray(2)
        pill.getLocationOnScreen(loc)
        val x = loc[0].toFloat()
        val y = loc[1].toFloat()
        if (PhoneUseKillZoneGuard.intersectsWithMargin(x,y,x+pill.width,y+pill.height,
                targetX,targetY,context.px(34).toFloat())) {
            card.x = PhoneUseKillZoneGuard.computeDodgedOffsetX(card.x,windows.currentWindowMetrics.bounds.width(),targetX)
            place()
        }
    }

    fun animateTap(x: Float,y: Float,label: String?) = onMain {
        if (runtime.paused != null || review != null) return@onMain
        status = if (label.isNullOrBlank()) context.taskResources.getString(R.string.overlay_tapping_coords,x.toInt(),y.toInt())
            else context.taskResources.getString(R.string.overlay_tapping_label,label.trim().take(60))
        render()
        stage?.tap(x,y)
    }
    fun animateSwipe(x1: Float,y1: Float,x2: Float,y2: Float,durationMs: Long) = onMain {
        if (runtime.paused != null || review != null) return@onMain
        stage?.swipe(x1,y1,x2,y2,durationMs)
    }

    /** Fails closed if Android cannot apply touch exclusion. Always restore it on cancellation. */
    suspend fun setGesturePassThrough(injecting: Boolean): Boolean = withContext(NonCancellable + Dispatchers.Main.immediate) {
        val pill = panel ?: return@withContext false
        val card = params ?: return@withContext false
        if (!pill.isAttachedToWindow || closed || hiding) return@withContext false
        if (injecting && (review != null || handoff != null || !unlocked() || runtime.paused != null ||
                runtime.pendingApproval != null || runtime.pendingMessageId != task)) return@withContext false
        card.flags = if (injecting) card.flags or LayoutParams.FLAG_NOT_TOUCHABLE
            else card.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        val ok = runCatching { windows.updateViewLayout(pill,card) }.isSuccess
        if (!ok) {
            detach()
            AgentExecutionManager.pause(context,HoldReason.NO_REVIEW)
        }
        ok
    }

    fun hide(immediate: Boolean = false, result: String? = null) = onMain {
        if (immediate || still || !unlocked()) { detach();return@onMain }
        val pill = panel ?: return@onMain
        if (hiding) return@onMain
        hiding = true
        val receipt = feedback?.title
        clearResult()
        stage?.phase = PhonePhase.DONE
        pill.display(CapsuleState(PhonePhase.DONE,receipt ?: result ?: context.taskResources.getString(R.string.task_complete),step),
            visual.capsuleArt,still,labels = context.taskResources)
        pill.animate().cancel()
        pill.animate().alpha(0f).translationY(-context.px(12).toFloat()).setStartDelay(420L).setDuration(205L)
            .setInterpolator(android.view.animation.AccelerateInterpolator()).start()
        stage?.animate()?.alpha(0f)?.setDuration(365L)?.start()
        main.postDelayed(finish,645L)
    }

    private fun detach() {
        clearResult()
        main.removeCallbacks(finish)
        listOfNotNull<View>(panel,stage).forEach {
            it.animate().cancel()
            runCatching { windows.removeViewImmediate(it) }
        }
        panel = null
        params = null
        stage = null
        review = null
        handoff = null
        handBack = null
        task = null
        paused = null
        hidden = false
        hiding = false
        wide = false
    }
}
