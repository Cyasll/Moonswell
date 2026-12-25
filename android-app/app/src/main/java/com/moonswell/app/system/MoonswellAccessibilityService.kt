package com.moonswell.app.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Base64
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.moonswell.app.MainActivity
import com.moonswell.app.harness.PendingToolApproval
import com.moonswell.app.harness.HoldReason
import com.moonswell.app.R
import com.moonswell.app.data.AppSettingsRepository
import com.moonswell.app.data.PhoneCursorStyle
import com.moonswell.app.data.ProviderType
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.harness.WireImageAttachment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class UserHandoffDecision {
    CONTINUE,
    ABORT,
}

/** Limits an approved operation to the app the user was looking at when review began. */
internal data class PhoneTarget(val packageName: String, val window: Int, val page: Int)
/** Require a continuously stable target, not an arbitrary delay after launch. */
internal class LaunchTarget(private val expectedPackage: String) {
    private var last: PhoneTarget? = null
    private var since = 0L
    private var samples = 0

    fun observe(target: PhoneTarget?, now: Long): PhoneTarget? {
        if (target == null || target.packageName != expectedPackage) {
            last = null
            samples = 0
            return null
        }
        if (target != last || now < since) {
            last = target
            since = now
            samples = 1
            return null
        }
        samples++
        return target.takeIf { samples >= 3 && now - since >= 600L }
    }
}

internal class ApprovedPhoneWindow(
    val target: PhoneTarget?,
    val authorized: () -> Boolean,
    val allowReadAfter: () -> Boolean,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<ApprovedPhoneWindow>
}

/**
 * Moonswell native on-device Phone Use AccessibilityService:
 * - Turn/Session-scoped Emergency Kill Switch with instant Return-to-Moonswell & explicit interruption reason;
 * - Anti-Self-Tap Kill Switch protection: Kill Switch pill auto-dodges colliding targets AND synchronously
 *   switches to `FLAG_NOT_TOUCHABLE` during synthetic `dispatchGesture` injection;
 * - Resilient `awaitActiveRoot()` retries across Android Activity transitions so long-horizon tasks never
 *   fail on transient null windows;
 * - Non-destructive Manual Handoff (`performUserHandoff`): pauses cleanly with a calm amber floating card
 *   so users can enter passwords/OTP/CAPTCHA/payment and tap 「已完成，继续执行」 without killing the turn!
 */
class MoonswellAccessibilityService : AccessibilityService() {

    companion object {
        private val json = Json { prettyPrint = false }

        @Volatile
        private var instance: MoonswellAccessibilityService? = null

        private val _serviceConnected = MutableStateFlow(false)
        val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

        private val _phoneUseActive = MutableStateFlow(false)
        val phoneUseActive: StateFlow<Boolean> = _phoneUseActive.asStateFlow()

        @Volatile
        var lastSensitiveScreen: SensitiveScreenResult = SensitiveScreenResult(false)
            private set

        @Volatile
        var lastInterruptReason: String? = null
            private set

        @Volatile
        private var activeHandoffDeferred: CompletableDeferred<UserHandoffDecision>? = null

        // Turn & session scoped kill-switch tracking (never sticks across new turns or new sessions!)
        @Volatile
        private var activeSessionId: String? = null

        @Volatile
        private var activeTurnId: String? = null

        // Showing an approval alone never starts supervised phone control.
        @Volatile
        private var supervisedTurnId: String? = null

        internal fun supervising(turnId: String?): Boolean =
            turnId != null && turnId == supervisedTurnId && turnId == activeTurnId &&
                _phoneUseActive.value && isEnabled() && !isAbortedForActiveTurn()

        @Volatile
        private var abortedTurnId: String? = null

        fun foregroundPackage(): String? = instance?.rootInActiveWindow?.packageName?.toString()

        /** Local only. A pending approval is tied to a specific visible hierarchy, never just the app label. */
        internal fun currentTarget(): PhoneTarget? {
            val service = instance ?: return null
            if (!service.getSystemService(android.os.PowerManager::class.java).isInteractive ||
                service.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return null
            val root = service.rootInActiveWindow ?: return null
            val pkg = root.packageName?.toString() ?: return null
            if (Build.VERSION.SDK_INT < 34 || pkg == service.packageName) {
                return PhoneTarget(pkg, root.windowId, 0)
            }
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var fingerprint = 17
            var seen = 0
            val rect = Rect()
            while (queue.isNotEmpty() && seen++ < 160) {
                val node = queue.removeFirst()
                node.getBoundsInScreen(rect)
                fingerprint = fingerprint * 31 + rect.hashCode()
                fingerprint = fingerprint * 31 + node.className?.toString().hashCode()
                if (!node.isPassword && !node.isAccessibilityDataSensitive) {
                    fingerprint = fingerprint * 31 + node.text?.toString().hashCode()
                    fingerprint = fingerprint * 31 + node.contentDescription?.toString().hashCode()
                }
                for (i in 0 until node.childCount.coerceAtMost(160 - queue.size)) node.getChild(i)?.let(queue::add)
            }
            return PhoneTarget(pkg, root.windowId, fingerprint)
        }

        /** A launch acknowledgement is not a content grant. Inspect only when an eligible phone
         * tool follows, and bind it to the requested app after the activity enters a stable frame. */
        internal suspend fun targetAfterLaunch(expected: String): PhoneTarget? = withTimeoutOrNull(4_000L) {
            val settling = LaunchTarget(expected)
            var stable: PhoneTarget? = null
            while (stable == null) {
                if (!isEnabled() || isAbortedForActiveTurn()) return@withTimeoutOrNull null
                val current = if (foregroundPackage() == expected) currentTarget() else null
                stable = settling.observe(current, android.os.SystemClock.elapsedRealtime())
                if (stable == null) delay(160L)
            }
            stable
        }

        suspend fun awaitApprovedApp(expected: String): Boolean = withTimeoutOrNull(3_000L) {
            while (foregroundPackage() != expected) delay(50L)
            true
        } ?: false

        fun isEnabled(): Boolean = instance != null && _serviceConnected.value

        /** Called automatically at the start of every new turn or session switch to disarm prior Kill Switch abort. */
        fun resetForNewTurn(sessionId: String?, turnId: String?) {
            activeSessionId = sessionId
            supervisedTurnId = null
            activeTurnId = turnId
            abortedTurnId = null
            lastInterruptReason = null
            lastSensitiveScreen = SensitiveScreenResult(false)
            activeHandoffDeferred?.let { pending ->
                instance?.overlayController?.hide(immediate = true)
                pending.complete(UserHandoffDecision.ABORT)
            }
            activeHandoffDeferred = null
        }

        internal fun isAbortedForActiveTurn(): Boolean {
            val ab = abortedTurnId ?: return false
            val cur = activeTurnId ?: return true
            return ab == cur
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { AppNotificationManager.openAppDetailsSettings(context) }
        }

        /** Brings Moonswell MainActivity smoothly back to the foreground after Kill Switch or Handoff Abort. */
        fun returnToMoonswellApp(context: Context) {
            val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                )
            }
            runCatching { context.applicationContext.startActivity(intent) }
        }

        internal fun showApprovalReminder(pending: PendingToolApproval): Boolean {
            val service = instance ?: return false
            val shown = service.overlayController?.approval(pending) == true
            if (shown && pending.request?.phone == true) _phoneUseActive.value = true
            return shown
        }

        internal fun approvalFeedback(id: String, label: Int) {
            instance?.overlayController?.approvalFeedback(id, label)
        }

        fun hideApprovalReminder() {
            instance?.overlayController?.hideApprovalReminder()
        }

        private fun beginPhoneUseSession(statusText: String, provider: ProviderType?) {
            val svc = instance ?: return
            _phoneUseActive.value = true
            if (supervisedTurnId != activeTurnId) {
                supervisedTurnId = activeTurnId
                AgentForegroundService.refreshPhoneStatus()
            }
            svc.overlayController?.show(statusText, provider)
        }

        fun endPhoneUseSession(result: String? = null) {
            supervisedTurnId = null
            _phoneUseActive.value = false
            lastSensitiveScreen = SensitiveScreenResult(false)
            activeHandoffDeferred?.complete(UserHandoffDecision.ABORT)
            activeHandoffDeferred = null
            instance?.overlayController?.hide(result = result)
        }

        fun triggerEmergencyKill(
            context: Context,
            reason: String = context.taskResources.getString(R.string.chat_user_stopped_reason),
            returnToApp: Boolean = true,
        ) {
            abortedTurnId = activeTurnId ?: "manual_kill"
            lastInterruptReason = reason
            _phoneUseActive.value = false
            activeHandoffDeferred?.complete(UserHandoffDecision.ABORT)
            activeHandoffDeferred = null
            instance?.overlayController?.hide(immediate = true)
            AgentExecutionManager.stopActiveTurn(
                context = context.applicationContext,
                interruptReason = reason,
            )
            runCatching {
                @Suppress("DEPRECATION")
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 55, 45, 85), -1))
            }
            if (returnToApp) {
                returnToMoonswellApp(context.applicationContext)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context.applicationContext, reason, Toast.LENGTH_SHORT).show()
            }
        }

        private fun abortedFailure(): Result<Nothing> {
            val reason = lastInterruptReason ?: instance?.taskResources?.getString(R.string.chat_user_stopped_reason) ?: "Phone Use stopped."
            return Result.failure(IllegalStateException(reason))
        }

        suspend fun dumpUiTree(
            provider: ProviderType? = ProviderType.GOOGLE,
            maxNodes: Int = 55,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先在「会话权限菜单 → 手机系统权限」开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_read), provider)
            return svc.readUiTreeInternal(maxNodes).map { json.encodeToString(it) }
        }

        suspend fun captureScreenForVision(
            provider: ProviderType? = ProviderType.GOOGLE,
        ): Result<Pair<String, WireImageAttachment>> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先在「会话权限菜单 → 手机系统权限」开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_capture), provider)
            return svc.takeScreenshotInternal()
        }

        suspend fun performTap(
            x: Float,
            y: Float,
            label: String? = null,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            val status = if (label.isNullOrBlank()) {
                svc.taskResources.getString(R.string.phone_status_tap)
            } else {
                svc.taskResources.getString(R.string.overlay_tapping_label, label)
            }
            beginPhoneUseSession(status, provider)
            return svc.tapInternal(x, y, label, includeUiAfter)
        }

        suspend fun performTapByText(
            query: String,
            occurrence: Int = 1,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) return Result.failure(IllegalArgumentException("缺少目标控件文本 query"))
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_find, cleanQuery), provider)
            return svc.tapByTextInternal(cleanQuery, occurrence.coerceAtLeast(1), includeUiAfter)
        }

        suspend fun performSwipe(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            durationMs: Long = 380L,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            beginPhoneUseSession(svc.taskResources.getString(R.string.overlay_swiping), provider)
            return svc.swipeInternal(x1, y1, x2, y2, durationMs, includeUiAfter)
        }

        suspend fun performTypeText(
            text: String,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_type), provider)
            return svc.typeTextInternal(text, includeUiAfter)
        }

        suspend fun performGlobal(
            action: String,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_system_action), provider)
            return svc.globalActionInternal(action, includeUiAfter)
        }

        suspend fun performWait(
            waitMs: Long,
            provider: ProviderType? = ProviderType.GOOGLE,
            includeUiAfter: Boolean = true,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()
            val safeMs = waitMs.coerceIn(200L, 6000L)
            beginPhoneUseSession(svc.taskResources.getString(R.string.phone_status_wait), provider)
            delay(safeMs)
            if (isAbortedForActiveTurn()) return abortedFailure()
            return svc.wrapActionResult("已等待 ${safeMs}ms。", includeUiAfter)
        }

        /**
         * Non-destructive Manual Handoff: pauses automation with a calm amber floating card
         * so the user can enter passwords, OTP codes, CAPTCHA, or confirm payment, and then tap
         * 「已完成，继续执行」 to resume seamlessly with the updated screen state!
         */
        suspend fun performUserHandoff(
            instruction: String,
            reason: String = "other",
            provider: ProviderType? = ProviderType.GOOGLE,
            readAfter: Boolean = false,
        ): Result<String> {
            val svc = instance ?: return Result.failure(
                IllegalStateException("Moonswell Phone Use 无障碍服务未开启，请先开启无障碍服务。"),
            )
            if (isAbortedForActiveTurn()) return abortedFailure()

            val gate = coroutineContext[ApprovedPhoneWindow] ?: return abortedFailure()
            if (gate.target == null || !gate.authorized()) return abortedFailure()
            val handoffTurn = activeTurnId ?: return abortedFailure()
            val handoffSession = activeSessionId
            val reasonLabel = svc.taskResources.getString(if (Build.VERSION.SDK_INT < 34) R.string.phone_manual_title else when (reason.trim().lowercase()) {
                "password" -> R.string.release_reason_password
                "payment" -> R.string.release_reason_payment
                "captcha", "otp" -> R.string.release_reason_verify
                "login" -> R.string.release_reason_login
                "confirm" -> R.string.release_reason_confirm
                "protected" -> R.string.release_reason_protected
                else -> R.string.phone_step_manual
            })
            val cleanInstruction = DeviceControlManager.reviewLine(instruction, 280).ifBlank {
                svc.taskResources.getString(if (Build.VERSION.SDK_INT < 34) R.string.phone_manual_body else R.string.phone_handoff_resume)
            }

            supervisedTurnId = null
            _phoneUseActive.value = true

            AgentForegroundService.startOrUpdate(
                svc.applicationContext,
                R.string.phone_handoff_notice,
            )
            runCatching {
                @Suppress("DEPRECATION")
                val vib = svc.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vib?.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
            }

            if (!AgentExecutionManager.userHandoff(handoffTurn, true)) return abortedFailure()
            val decision = try {
                withTimeoutOrNull<UserHandoffDecision>(600_000L) {
                    var reminder = cleanInstruction
                    var resolved: UserHandoffDecision? = null
                    while (resolved == null) {
                        if (isAbortedForActiveTurn() || instance !== svc || handoffTurn != activeTurnId) {
                            return@withTimeoutOrNull UserHandoffDecision.ABORT
                        }
                        val panel = svc.overlayController ?: return@withTimeoutOrNull UserHandoffDecision.ABORT
                        val deferred = CompletableDeferred<UserHandoffDecision>()
                        activeHandoffDeferred = deferred
                        panel.showUserHandoff(
                            instruction = reminder, reasonLabel = reasonLabel, provider = provider,
                            onContinue = { deferred.complete(UserHandoffDecision.CONTINUE) },
                            onAbort = { deferred.complete(UserHandoffDecision.ABORT) },
                        )
                        val answer = try {
                            deferred.await()
                        } finally {
                            if (activeHandoffDeferred === deferred) activeHandoffDeferred = null
                        }
                        if (answer == UserHandoffDecision.ABORT) return@withTimeoutOrNull answer
                        delay(320L)
                        if (!gate.authorized()) return@withTimeoutOrNull UserHandoffDecision.ABORT
                        // The acknowledgement does not authorize a new page. Only inspect sensitivity
                        // locally, without relaying any labels, pixels or credentials while protected.
                        val sameApp = foregroundPackage() == gate.target.packageName
                        val ready = sameApp && (Build.VERSION.SDK_INT < 34 ||
                            runCatching { svc.readableWindow() != null }.getOrDefault(false))
                        if (ready) resolved = answer
                        else reminder = svc.taskResources.getString(if (sameApp) R.string.phone_still_private else R.string.phone_return_first)
                    }
                    resolved
                }
            } finally {
                AgentExecutionManager.userHandoff(handoffTurn, false)
            }

            if (handoffTurn != activeTurnId || handoffSession != activeSessionId || isAbortedForActiveTurn()) {
                return abortedFailure()
            }
            return when (decision) {
                UserHandoffDecision.CONTINUE -> {
                    AgentForegroundService.startOrUpdate(svc.applicationContext, R.string.overlay_resuming)
                    svc.overlayController?.exitUserHandoff()
                    lastSensitiveScreen = SensitiveScreenResult(false)
                    val uiAfter = if (Build.VERSION.SDK_INT >= 34 && readAfter && gate.allowReadAfter())
                        svc.readUiTreeInternal(maxNodes = 48).getOrNull() else null
                    val payload = buildJsonObject {
                        put("status", "continued_by_user")
                        put("action_result", svc.taskResources.getString(if (uiAfter == null) R.string.phone_manual_result else R.string.phone_manual_read_result))
                        if (uiAfter != null) {
                            put("ui_after", uiAfter)
                        }
                    }
                    Result.success(json.encodeToString(payload))
                }

                UserHandoffDecision.ABORT -> {
                    val abortReason = svc.taskResources.getString(R.string.phone_handoff_stopped)
                    abortedTurnId = handoffTurn
                    lastInterruptReason = abortReason
                    _phoneUseActive.value = false
                    svc.overlayController?.hide(immediate = true)
                    returnToMoonswellApp(svc.applicationContext)
                    AgentExecutionManager.stopActiveTurn(svc, abortReason, handoffTurn)
                    val payload = buildJsonObject {
                        put("status", "aborted_by_user")
                        put("interrupt_reason", abortReason)
                        put("instruction_to_agent", "用户已主动终止本次 Phone Use 任务并返回 App，请立即停止后续手机操作，并向用户简明汇报已完成进度与中断原因。")
                    }
                    Result.success(json.encodeToString(payload))
                }

                null -> {
                    val timeoutReason = svc.taskResources.getString(R.string.phone_handoff_timeout)
                    abortedTurnId = handoffTurn
                    lastInterruptReason = timeoutReason
                    svc.overlayController?.exitUserHandoff()
                    svc.overlayController?.hide(result = timeoutReason)
                    AgentExecutionManager.stopActiveTurn(svc, timeoutReason, handoffTurn)
                    _phoneUseActive.value = false
                    val payload = buildJsonObject {
                        put("status", "timeout")
                        put("interrupt_reason", timeoutReason)
                        put("instruction_to_agent", "人工接管已超时，请停止后续操作并告知用户随时可继续。")
                    }
                    Result.success(json.encodeToString(payload))
                }
            }
        }

        fun updateCursorAppearance(
            style: PhoneCursorStyle,
            customPath: String,
            hotspotXFrac: Float = 0.5f,
            hotspotYFrac: Float = 0.5f,
        ) {
            instance?.overlayController?.setCursorAppearance(style, customPath, hotspotXFrac, hotspotYFrac)
        }
    }

    private var overlayController: PhoneUseOverlayController? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (_phoneUseActive.value) {
                    triggerEmergencyKill(
                        context = this@MoonswellAccessibilityService,
                        reason = taskResources.getString(R.string.phone_status_screen_off),
                        returnToApp = false,
                    )
                } else {
                    AgentExecutionManager.refreshApprovalReminder(this@MoonswellAccessibilityService)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _serviceConnected.value = true
        val sp = AppSettingsRepository.phoneCursorPreferences(this)
        val savedStyle = PhoneCursorStyle.fromId(sp.getString(AppSettingsRepository.CURSOR_KEY_STYLE, null))
        val savedPath = sp.getString(AppSettingsRepository.CURSOR_KEY_PATH, "") ?: ""
        val savedHotX = sp.getFloat(AppSettingsRepository.CURSOR_KEY_HOTSPOT_X, 0.5f)
        val savedHotY = sp.getFloat(AppSettingsRepository.CURSOR_KEY_HOTSPOT_Y, 0.5f)
        overlayController = PhoneUseOverlayController(this) {
            triggerEmergencyKill(
                context = this,
                returnToApp = true,
            )
        }.apply {
            setCursorAppearance(savedStyle, savedPath, savedHotX, savedHotY)
        }
        val running = AgentExecutionManager.state.value
        if (running.paused == HoldReason.DISCONNECTED && running.pendingMessageId == activeTurnId && running.isRunning) {
            _phoneUseActive.value = true
            overlayController?.show(taskResources.getString(R.string.task_paused), null)
        }
        runCatching {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenOffReceiver, filter)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight passive observation; heavy reads happen only on explicit Agent tool invocation.
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController?.onConfigurationChanged()
    }

    override fun onInterrupt() {
        if (instance !== this) return
        lastInterruptReason = taskResources.getString(R.string.phone_status_interrupted)
        if (_phoneUseActive.value) AgentExecutionManager.pause(this,HoldReason.DISCONNECTED)
        endPhoneUseSession(lastInterruptReason)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        overlayController?.close()
        overlayController = null
        // A delayed onDestroy on an old instance must not clear a newer connection.
        if (instance !== this) return
        com.moonswell.app.harness.SessionGrants.clearPhoneGrants()
        if (_phoneUseActive.value) AgentExecutionManager.pause(this, HoldReason.DISCONNECTED)
        activeHandoffDeferred?.complete(UserHandoffDecision.ABORT)
        activeHandoffDeferred = null
        _phoneUseActive.value = false
        _serviceConnected.value = false
        supervisedTurnId = null
        instance = null
        AgentExecutionManager.refreshApprovalReminder(this)
    }

    private fun physicalScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val bounds = wm?.maximumWindowMetrics?.bounds
        return if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    /**
     * Resiliently acquires `rootInActiveWindow` across Android Activity transitions where the
     * active window briefly becomes `null` for 150–600ms between screens.
     */
    private suspend fun awaitActiveRoot(
        maxAttempts: Int = 6,
        intervalMs: Long = 180L,
    ): AccessibilityNodeInfo? {
        val gate = coroutineContext[ApprovedPhoneWindow]
        val expected = gate?.target?.packageName
        repeat(maxAttempts) { attempt ->
            if (isAbortedForActiveTurn() || gate?.authorized?.invoke() == false) return null
            val root = rootInActiveWindow
            if (root != null) {
                check(expected == null || root.packageName?.toString() == expected) {
                    taskResources.getString(R.string.release_return_target)
                }
                return root
            }
            if (attempt < maxAttempts - 1) delay(intervalMs)
        }
        return null
    }

    private suspend fun wrapActionResult(message: String, includeUiAfter: Boolean): Result<String> {
        if (!includeUiAfter || isAbortedForActiveTurn() || coroutineContext[ApprovedPhoneWindow]?.allowReadAfter?.invoke() != true) {
            return Result.success(message)
        }
        val uiAfter = readUiTreeInternal(maxNodes = 44).getOrNull()
        val payload = buildJsonObject {
            if (uiAfter?.get("sensitive_screen")?.toString() != "true") put("action_result", message)
            if (uiAfter != null) {
                put("ui_after", uiAfter)
            }
        }
        return Result.success(json.encodeToString(payload))
    }

    private suspend fun readUiTreeInternal(maxNodes: Int): Result<JsonObject> = withContext(Dispatchers.Default) {
        runCatching {
            if (Build.VERSION.SDK_INT < 34) return@runCatching protectedTree(PhoneUseGuard.unavailable)
            val root = awaitActiveRoot() ?: return@runCatching protectedTree(PhoneUseGuard.unavailable)
            val snapshot = inspectTree(root, maxNodes)
            if (!snapshot.first.isSensitive &&
                (!allowsWindowCapture(root.windowId) || rootInActiveWindow?.windowId != root.windowId)) {
                return@runCatching protectedTree(PhoneUseGuard.unavailable)
            }
            lastSensitiveScreen = snapshot.first
            if (snapshot.first.isSensitive) return@runCatching protectedTree(snapshot.first)
            val (width, height) = physicalScreenSize()
            buildJsonObject {
                put("package", root.packageName?.toString())
                put("screen", "${width}x$height")
                put("sensitive_screen", false)
                put("elements", snapshot.second)
            }
        }
    }

    private fun protectedTree(reason: SensitiveScreenResult): JsonObject {
        lastSensitiveScreen = reason
        return PhoneUseGuard.handoffPayload(reason)
    }

    private fun inspectTree(root: AccessibilityNodeInfo, limit: Int): Pair<SensitiveScreenResult, kotlinx.serialization.json.JsonArray> {
        val labels = mutableListOf<String>()
        val signatures = HashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var privateField = false
        val elements = buildJsonArray {
            while (queue.isNotEmpty() && visited < 1200) {
                val node = queue.removeFirst()
                visited++
                if (node.isPassword || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) {
                    privateField = true
                    break
                }
                val text = node.text?.toString().orEmpty()
                val desc = node.contentDescription?.toString().orEmpty()
                // Withhold unusually large trees or labels instead of returning a partly inspected screen.
                if (text.length > 4096 || desc.length > 4096) {
                    privateField = true
                    break
                }
                if (text.isNotBlank()) labels.add(text)
                if (desc.isNotBlank()) labels.add(desc)
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val label = text.ifBlank { desc }.trim().replace('\n', ' ').take(48)
                if (signatures.size < limit && node.isVisibleToUser && !rect.isEmpty &&
                    (label.isNotEmpty() || node.isEditable || node.isClickable)) {
                    val x = rect.centerX()
                    val y = rect.centerY()
                    if (signatures.add("$label|${x / 8}|${y / 8}")) {
                        val type = node.className?.toString()?.substringAfterLast('.') ?: "View"
                        val flags = listOfNotNull("click".takeIf { node.isClickable }, "edit".takeIf { node.isEditable })
                        add(kotlinx.serialization.json.JsonPrimitive("#${signatures.size} ${label.ifBlank { type }} [${flags.joinToString(",")}] @($x,$y)"))
                    }
                }
                for (index in 0 until node.childCount) {
                    if (queue.size >= 1200) { privateField = true; break }
                    // A protected or stale child may be withheld by Android. Never accept a
                    // partial tree as evidence that automation or capture is safe.
                    val child = node.getChild(index)
                    if (child == null) { privateField = true; break }
                    queue.add(child)
                }
                if (privateField) break
            }
        }
        val result = if (privateField || queue.isNotEmpty() || root.packageName.isNullOrBlank() ||
            getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
        ) PhoneUseGuard.unavailable else PhoneUseGuard.inspect(root.packageName.toString(), labels)
        return result to elements
    }

    // Android exposes secure-window rejection on its window-specific capture API (API 34+).
    // For text-only inspection the temporary hardware buffer is closed without mapping any pixels.
    private suspend fun allowsWindowCapture(windowId: Int): Boolean {
        if (Build.VERSION.SDK_INT < 34) return false
        repeat(3) { attempt ->
            val code = withTimeoutOrNull(2000) {
                suspendCancellableCoroutine<Int> { continuation ->
                    takeScreenshotOfWindow(windowId, mainExecutor, object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            screenshot.hardwareBuffer.close()
                            if (continuation.isActive) continuation.resume(0)
                        }
                        override fun onFailure(errorCode: Int) {
                            if (continuation.isActive) continuation.resume(errorCode)
                        }
                    })
                }
            }
            if (code == 0) return true
            if (code != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT || attempt == 2) return false
            delay(400)
        }
        return false
    }

    private suspend fun readableWindow(probeSecure: Boolean = true): Int? {
        if (Build.VERSION.SDK_INT < 34) {
            lastSensitiveScreen = PhoneUseGuard.unavailable
            return null
        }
        val root = awaitActiveRoot() ?: run {
            lastSensitiveScreen = PhoneUseGuard.unavailable
            return null
        }
        val result = inspectTree(root, 0).first
        lastSensitiveScreen = result
        if (result.isSensitive || isAbortedForActiveTurn()) return null
        if ((probeSecure && !allowsWindowCapture(root.windowId)) ||
            rootInActiveWindow?.windowId != root.windowId) {
            lastSensitiveScreen = PhoneUseGuard.unavailable
            return null
        }
        return root.windowId
    }

    private suspend fun tapByTextInternal(
        query: String,
        occurrence: Int,
        includeUiAfter: Boolean,
    ): Result<String> {
        val root = awaitActiveRoot()
            ?: return Result.failure(IllegalStateException("当前界面尚未就绪，可先调用 phone_wait 后再定位「$query」。"))
        if (readableWindow() != root.windowId) return Result.success(protectedTree(lastSensitiveScreen).toString())
        val found = withContext(Dispatchers.Default) {
            val qLow = query.lowercase()
            val exactMatches = mutableListOf<Pair<String, Rect>>()
            val partialMatches = mutableListOf<Pair<String, Rect>>()

            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val candidate = text.ifBlank { desc }
                if (candidate.isNotEmpty() && node.isVisibleToUser) {
                    val low = candidate.lowercase()
                    val isExact = low == qLow
                    val isPartial = !isExact && low.contains(qLow)
                    if (isExact || isPartial) {
                        val targetNode = findClickableTarget(node)
                        val r = Rect()
                        targetNode.getBoundsInScreen(r)
                        if (r.width() > 0 && r.height() > 0) {
                            val pair = candidate.take(24) to r
                            if (isExact) exactMatches.add(pair) else partialMatches.add(pair)
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            val list = if (exactMatches.isNotEmpty() || com.moonswell.app.harness.ToolAccess.navigationLabel(query)) exactMatches else partialMatches
            list.getOrNull(occurrence - 1) ?: list.firstOrNull()
        } ?: return Result.failure(
            IllegalStateException("当前界面未找到包含「$query」的可见控件，可调用 phone_ui_tree 或 phone_screenshot 检查界面。"),
        )

        val (matchedLabel, rect) = found
        return tapInternal(rect.centerX().toFloat(), rect.centerY().toFloat(), matchedLabel, includeUiAfter)
    }

    private fun findClickableTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 3) {
            if (cur.isClickable) return cur
            cur = cur.parent
            hops++
        }
        return node
    }

    private suspend fun takeScreenshotInternal(): Result<Pair<String, WireImageAttachment>> =
        withContext(Dispatchers.Default) {
            runCatching {
                overlayController?.setStageTemporarilyHidden(true)
                delay(70L)
                try {
                    val windowId = readableWindow(probeSecure = false) ?: error("manual_handoff_required")
                    val bmp = withTimeoutOrNull(4500L) {
                        suspendCancellableCoroutine<Bitmap?> { cont ->
                            val callback = object : TakeScreenshotCallback {
                                    override fun onSuccess(screenshot: ScreenshotResult) {
                                        val hb = screenshot.hardwareBuffer
                                        val softwareBmp = try {
                                            val hw = Bitmap.wrapHardwareBuffer(hb, screenshot.colorSpace)
                                            hw?.copy(Bitmap.Config.ARGB_8888, false).also { hw?.recycle() }
                                        } catch (_: Exception) {
                                            null
                                        } finally {
                                            runCatching { hb.close() }
                                        }
                                        if (cont.isActive) cont.resume(softwareBmp) else softwareBmp?.recycle()
                                    }

                                    override fun onFailure(errorCode: Int) {
                                        lastSensitiveScreen = PhoneUseGuard.unavailable
                                        if (cont.isActive) cont.resume(null)
                                    }
                            }
                            if (Build.VERSION.SDK_INT >= 34) takeScreenshotOfWindow(windowId, mainExecutor, callback)
                            else takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, callback)
                        }
                    } ?: error("截屏失败（可能处于 FLAG_SECURE 加密密码/支付界面，建议调用 phone_request_user_handoff 请用户手动操作）")

                    if (readableWindow(probeSecure = false) != windowId) {
                        bmp.recycle()
                        error("manual_handoff_required")
                    }
                    val scaled = scaleDownBitmap(bmp, maxEdge = 720)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 76, baos)
                    val w = scaled.width
                    val h = scaled.height
                    scaled.recycle()

                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    val (screenW, screenH) = physicalScreenSize()
                    val attachment = WireImageAttachment(
                        mimeType = "image/jpeg",
                        base64Data = b64,
                        caption = "Phone Use 实时屏幕截图（物理分辨率 ${screenW}x${screenH}，缩放图 ${w}x${h}；点击坐标请使用物理分辨率坐标系）。",
                    )
                    val summary = json.encodeToString(
                        buildJsonObject {
                            put("captured", true)
                            put("screen", "${screenW}x${screenH}")
                            put("note", "截图已附带至视觉上下文，坐标请按 screen 物理分辨率计算。")
                        },
                    )
                    summary to attachment
                } finally {
                    overlayController?.setStageTemporarilyHidden(false)
                }
            }
        }

    private suspend fun tapInternal(
        x: Float,
        y: Float,
        label: String?,
        includeUiAfter: Boolean,
    ): Result<String> {
        val (screenW, screenH) = physicalScreenSize()
        val safeX = x.coerceIn(2f, (screenW - 2).toFloat())
        val safeY = y.coerceIn(2f, (screenH - 2).toFloat())

        // Layer 1 anti-self-tap: dodge Kill Switch pill away from target tap zone before gliding
        overlayController?.dodgePointIfNeeded(safeX, safeY)
        // Organic Bezier pointer glide + spring tap press + glass badge
        overlayController?.animateTap(safeX, safeY, label)
        delay(270L)
        if (isAbortedForActiveTurn()) return abortedFailure()

        if (readableWindow() == null) return Result.success(protectedTree(lastSensitiveScreen).toString())
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        // Layer 2 anti-self-tap: make Kill Switch non-touchable during synthetic gesture injection!
        val overlay = overlayController
        if (overlay?.setGesturePassThrough(true) != true) {
            return Result.failure(IllegalStateException(taskResources.getString(R.string.task_target_changed)))
        }
        val ok = try {
            dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
        } finally {
            overlay.setGesturePassThrough(false)
        }
        delay(420L)
        if (isAbortedForActiveTurn()) return abortedFailure()
        return if (ok) {
            wrapActionResult("已完成点击 (${safeX.roundToInt()}, ${safeY.roundToInt()})。", includeUiAfter)
        } else {
            Result.failure(IllegalStateException("点击手势被系统取消（可能界面受保护、正在动画切换或被用户手指打断）"))
        }
    }

    private suspend fun swipeInternal(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        includeUiAfter: Boolean,
    ): Result<String> {
        val (screenW, screenH) = physicalScreenSize()
        val sx = x1.coerceIn(2f, (screenW - 2).toFloat())
        val sy = y1.coerceIn(2f, (screenH - 2).toFloat())
        val ex = x2.coerceIn(2f, (screenW - 2).toFloat())
        val ey = y2.coerceIn(2f, (screenH - 2).toFloat())
        val dur = durationMs.coerceIn(180L, 1200L)

        overlayController?.dodgePointIfNeeded(sx, sy)
        overlayController?.animateSwipe(sx, sy, ex, ey, dur)
        delay(110L)
        if (isAbortedForActiveTurn()) return abortedFailure()

        if (readableWindow() == null) return Result.success(protectedTree(lastSensitiveScreen).toString())
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur)
        val overlay = overlayController
        if (overlay?.setGesturePassThrough(true) != true) {
            return Result.failure(IllegalStateException(taskResources.getString(R.string.task_target_changed)))
        }
        val ok = try {
            dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
        } finally {
            overlay.setGesturePassThrough(false)
        }
        delay(420L)
        if (isAbortedForActiveTurn()) return abortedFailure()
        return if (ok) {
            wrapActionResult("已完成滑动 (${sx.roundToInt()},${sy.roundToInt()}) → (${ex.roundToInt()},${ey.roundToInt()})。", includeUiAfter)
        } else {
            Result.failure(IllegalStateException("滑动手势被系统取消（可能被用户打断或界面锁定）"))
        }
    }

    private suspend fun typeTextInternal(
        text: String,
        includeUiAfter: Boolean,
    ): Result<String> {
        val root = awaitActiveRoot()
            ?: return Result.failure(IllegalStateException("无法访问当前窗口输入框（界面可能正在切换或受安全保护）"))
        if (readableWindow() == null) return Result.success(protectedTree(lastSensitiveScreen).toString())
        val msgRes = withContext(Dispatchers.Main) {
            runCatching {
                val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: findFirstEditableNode(root)
                    ?: error("当前界面未找到聚焦或可编辑的输入框，请先用 phone_tap 或 phone_tap_text 点击输入框")
                check(!target.isPassword && target.windowId == rootInActiveWindow?.windowId) { "manual_handoff_required" }
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                verifyDispatch()
                val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                check(ok) { "向输入框写入文本失败（若为安全密码框，请调用 phone_request_user_handoff 请用户手动输入）" }
                "Text entered."
            }
        }
        val msg = msgRes.getOrElse { return Result.failure(it) }
        delay(300L)
        return wrapActionResult(msg, includeUiAfter)
    }

    private suspend fun globalActionInternal(
        action: String,
        includeUiAfter: Boolean,
    ): Result<String> {
        if (readableWindow() == null) return Result.success(protectedTree(lastSensitiveScreen).toString())
        val msgRes = withContext(Dispatchers.Main) {
            runCatching {
                val code = when (action.trim().lowercase()) {
                    "back" -> GLOBAL_ACTION_BACK
                    "home" -> GLOBAL_ACTION_HOME
                    "recents", "overview" -> GLOBAL_ACTION_RECENTS
                    "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
                    "quick_settings", "qs" -> GLOBAL_ACTION_QUICK_SETTINGS
                    else -> error("不支持的系统全局动作：$action（支持 back/home/recents/notifications/quick_settings）")
                }
                verifyDispatch()
                val ok = performGlobalAction(code)
                check(ok) { "执行全局动作失败：$action" }
                "已执行系统动作：$action"
            }
        }
        val msg = msgRes.getOrElse { return Result.failure(it) }
        delay(420L)
        return wrapActionResult(msg, includeUiAfter)
    }

    private suspend fun verifyDispatch() {
        val gate = coroutineContext[ApprovedPhoneWindow] ?: error(taskResources.getString(R.string.task_blocked))
        val target = currentTarget()
        check(gate.authorized() && !isAbortedForActiveTurn() && target != null &&
            target.packageName != packageName && gate.target == target &&
            AgentExecutionManager.state.value.pendingApproval == null) { taskResources.getString(R.string.task_target_changed) }
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        withTimeoutOrNull(3500L) {
            verifyDispatch()
            suspendCancellableCoroutine { cont ->
                val accepted = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    null,
                )
                if (!accepted && cont.isActive) cont.resume(false)
            }
        } ?: false

    private fun findFirstEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(root)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            if (cur.isEditable && cur.isVisibleToUser) return cur
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { q.add(it) }
            }
        }
        return null
    }

    private fun scaleDownBitmap(bmp: Bitmap, maxEdge: Int): Bitmap {
        val m = maxOf(bmp.width, bmp.height)
        if (m <= maxEdge || m <= 0) return bmp
        val ratio = maxEdge.toFloat() / m.toFloat()
        val w = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
        if (scaled != bmp) bmp.recycle()
        return scaled
    }
}
