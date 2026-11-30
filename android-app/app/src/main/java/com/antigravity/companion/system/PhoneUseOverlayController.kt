package com.antigravity.companion.system

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.antigravity.companion.R
import com.antigravity.companion.data.PhoneCursorStyle
import com.antigravity.companion.data.ProviderType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Moonswell redesigned Phone Use overlay rendered via native `TYPE_ACCESSIBILITY_OVERLAY`:
 * 1. Hardware-rounded-corner adaptive 3-layer ambient luminous edge aura (22dp soft ambient glow
 *    + 6dp rotating aurora ribbon + 1.6dp crystalline inner rim) with breathing pulse & fade transitions;
 * 2. Sculpted luminous pointer with organic Bezier curved glide, velocity tilt, 7-frame comet trail,
 *    spring tap squish (`1.0 -> 0.78 -> 1.07 -> 1.0`), dual staggered ripple rings, frosted action badge,
 *    and gradient tapered comet swipe ribbon;
 * 3. Horizontally draggable frosted Dynamic-Island Kill Switch pill with pulsing status dot.
 */
class PhoneUseOverlayController(
    private val context: Context,
    private val onEmergencyKill: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var stageView: PhoneUseStageView? = null
    private var killPillView: LinearLayout? = null
    private var approvalReminderView: TextView? = null
    private var approvalReminderId: String? = null
    private var killPillParams: WindowManager.LayoutParams? = null
    private var handoffCardView: LinearLayout? = null
    private var handoffCardParams: WindowManager.LayoutParams? = null
    private var statusTextView: TextView? = null
    private var liveDotAnimator: ObjectAnimator? = null
    private var handoffDotAnimator: ObjectAnimator? = null
    private var isShowing = false
    private var isHiding = false
    private var isHandoffVisible = false
    private var lastProvider: ProviderType? = ProviderType.GOOGLE
    private var cursorStyle: PhoneCursorStyle = PhoneCursorStyle.MOONFLOW_DROPLET
    private var customCursorPath: String = ""
    private var customHotspotX: Float = 0.5f
    private var customHotspotY: Float = 0.5f

    fun setCursorAppearance(
        style: PhoneCursorStyle,
        customPath: String,
        hotspotXFrac: Float = 0.5f,
        hotspotYFrac: Float = 0.5f,
    ) {
        runOnMain {
            cursorStyle = style
            customCursorPath = customPath
            customHotspotX = hotspotXFrac.coerceIn(0f, 1f)
            customHotspotY = hotspotYFrac.coerceIn(0f, 1f)
            stageView?.setCursorAppearance(style, customPath, customHotspotX, customHotspotY)
        }
    }

    fun show(statusText: String, provider: ProviderType? = ProviderType.GOOGLE) {
        runOnMain {
            isHiding = false
            lastProvider = provider
            if (!isShowing) {
                attachOverlays(provider)
                isShowing = true
            } else {
                stageView?.setHandoffPausedMode(false)
                stageView?.setProviderColors(provider)
                stageView?.setCursorAppearance(cursorStyle, customCursorPath, customHotspotX, customHotspotY)
                stageView?.fadeIn()
            }
            if (isHandoffVisible) {
                detachHandoffCardImmediate()
                killPillView?.visibility = View.VISIBLE
            }
            statusTextView?.text = statusText
        }
    }

    fun updateStatus(statusText: String) {
        runOnMain {
            statusTextView?.text = statusText
        }
    }

    fun setStageTemporarilyHidden(hidden: Boolean) {
        runOnMain {
            stageView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
            if (!isHandoffVisible) {
                killPillView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
            }
            handoffCardView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        }
    }

    /**
     * Synchronously toggles `FLAG_NOT_TOUCHABLE` on the Kill Switch pill during synthetic
     * `dispatchGesture` injection so the Agent can NEVER accidentally tap its own Kill Switch!
     */
    fun setKillPillTouchableSync(touchable: Boolean) {
        val action = {
            val pill = killPillView
            val params = killPillParams
            if (pill != null && params != null && pill.isAttachedToWindow) {
                val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                val newFlags = if (touchable) {
                    baseFlags
                } else {
                    baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                }
                if (params.flags != newFlags) {
                    params.flags = newFlags
                    runCatching { windowManager.updateViewLayout(pill, params) }
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            val latch = java.util.concurrent.CountDownLatch(1)
            mainHandler.post {
                try {
                    action()
                } finally {
                    latch.countDown()
                }
            }
            runCatching { latch.await(180L, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
    }

    /**
     * Smoothly slides the Kill Switch pill horizontally out of the way whenever a target tap
     * coordinate lands near the pill's screen bounds, avoiding both visual overlap and accidental hits.
     */
    fun dodgePointIfNeeded(targetX: Float, targetY: Float) {
        runOnMain {
            val pill = killPillView ?: return@runOnMain
            val params = killPillParams ?: return@runOnMain
            if (!pill.isAttachedToWindow || pill.width <= 0 || pill.height <= 0) return@runOnMain
            val loc = IntArray(2)
            pill.getLocationOnScreen(loc)
            val left = loc[0].toFloat()
            val top = loc[1].toFloat()
            val right = left + pill.width
            val bottom = top + pill.height
            if (PhoneUseKillZoneGuard.intersectsWithMargin(left, top, right, bottom, targetX, targetY, dp(56f))) {
                val screenW = context.resources.displayMetrics.widthPixels
                val nextX = PhoneUseKillZoneGuard.computeDodgedOffsetX(params.x, screenW, targetX)
                params.x = clampPillOffset(pill, nextX)
                runCatching { windowManager.updateViewLayout(pill, params) }
            }
        }
    }

    fun showApprovalReminder(approvalId: String, onReview: () -> Unit): Boolean {
        val shown = approvalReminderView
        if (shown?.isAttachedToWindow == true && approvalReminderId == approvalId) return true
        hideApprovalReminder()

        val reminder = TextView(context).apply {
            text = context.getString(R.string.approval_background_review)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            minHeight = dp(48f).toInt()
            setPadding(dp(20f).toInt(), 0, dp(20f).toInt(), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(24f)
                setColor(0xFF20283A.toInt())
                setStroke(dp(1f).toInt().coerceAtLeast(1), 0xFF7DD3FC.toInt())
            }
            setOnClickListener { onReview() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            val topMargin = if (killPillView?.visibility == View.VISIBLE) dp(54f) else dp(8f)
            y = getStatusBarHeightPx() + topMargin.toInt()
        }
        return runCatching {
            windowManager.addView(reminder, params)
            approvalReminderView = reminder
            approvalReminderId = approvalId
        }.isSuccess
    }

    fun hideApprovalReminder() {
        val reminder = approvalReminderView
        approvalReminderView = null
        approvalReminderId = null
        if (reminder != null) runCatching { windowManager.removeViewImmediate(reminder) }
    }

    /**
     * Enters calm warm-amber Manual Handoff pause mode without terminating the Phone Use session:
     * - Softens the edge aura to warm amber breathing & hides the cursor so user has unobstructed view;
     * - Replaces the Kill Switch pill with a compact, draggable frosted glass banner near the top
     *   offering 「已完成，继续」 and 「终止并返回」 buttons.
     */
    fun showUserHandoff(
        instruction: String,
        reasonLabel: String,
        provider: ProviderType? = lastProvider,
        onContinue: () -> Unit,
        onAbort: () -> Unit,
    ) {
        runOnMain {
            isHiding = false
            lastProvider = provider
            if (!isShowing) {
                attachOverlays(provider)
                isShowing = true
            }
            stageView?.setHandoffPausedMode(true)
            killPillView?.visibility = View.GONE
            detachHandoffCardImmediate()

            val statusBarH = getStatusBarHeightPx()
            val maxCardW = (context.resources.displayMetrics.widthPixels - dp(24f).toInt()).coerceAtLeast(dp(260f).toInt())
            val cardParams = WindowManager.LayoutParams(
                maxCardW,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = statusBarH + dp(8f).toInt()
            }

            val card = buildUserHandoffCard(
                params = cardParams,
                instruction = instruction,
                reasonLabel = reasonLabel,
                onContinue = {
                    exitUserHandoff()
                    onContinue()
                },
                onAbort = {
                    hide(immediate = true)
                    onAbort()
                },
            ).apply {
                alpha = 0f
                translationY = -dp(28f)
            }

            runCatching {
                windowManager.addView(card, cardParams)
                handoffCardView = card
                handoffCardParams = cardParams
                isHandoffVisible = true
                card.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(280L)
                    .setInterpolator(OvershootInterpolator(1.03f))
                    .start()
            }
        }
    }

    fun exitUserHandoff() {
        runOnMain {
            detachHandoffCardImmediate()
            if (isShowing) {
                stageView?.setHandoffPausedMode(false)
                stageView?.setProviderColors(lastProvider)
                killPillView?.visibility = View.VISIBLE
                statusTextView?.text = context.getString(R.string.overlay_resuming)
            }
        }
    }

    fun animateTap(x: Float, y: Float, label: String?) {
        runOnMain {
            isHiding = false
            if (!isShowing) {
                attachOverlays(lastProvider)
                isShowing = true
            }
            val clean = label?.trim().orEmpty()
            statusTextView?.text = if (clean.isNotEmpty()) context.getString(R.string.overlay_tapping_label, clean) else context.getString(R.string.overlay_tapping_coords, x.toInt(), y.toInt())
            stageView?.animateTapTo(x, y, clean)
        }
    }

    fun animateSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        runOnMain {
            isHiding = false
            if (!isShowing) {
                attachOverlays(lastProvider)
                isShowing = true
            }
            statusTextView?.text = context.getString(R.string.overlay_swiping)
            stageView?.animateSwipePath(x1, y1, x2, y2, durationMs)
        }
    }

    fun hide(immediate: Boolean = false) {
        runOnMain {
            if (!isShowing && handoffCardView == null) return@runOnMain
            if (immediate) {
                detachImmediate()
                return@runOnMain
            }
            if (isHiding) return@runOnMain
            isHiding = true
            detachHandoffCardImmediate()
            val pill = killPillView
            pill?.animate()
                ?.alpha(0f)
                ?.translationY(-dp(28f))
                ?.setDuration(200L)
                ?.start()
            val stage = stageView
            if (stage != null) {
                stage.fadeOutAndThen {
                    if (isHiding) detachImmediate()
                }
            } else {
                detachImmediate()
            }
        }
    }

    private fun detachHandoffCardImmediate() {
        handoffDotAnimator?.cancel()
        handoffDotAnimator = null
        runCatching { handoffCardView?.let { windowManager.removeViewImmediate(it) } }
        handoffCardView = null
        handoffCardParams = null
        isHandoffVisible = false
    }

    private fun detachImmediate() {
        isHiding = false
        liveDotAnimator?.cancel()
        liveDotAnimator = null
        detachHandoffCardImmediate()
        stageView?.stopAnimations()
        runCatching { stageView?.let { windowManager.removeViewImmediate(it) } }
        runCatching { killPillView?.let { windowManager.removeViewImmediate(it) } }
        stageView = null
        killPillView = null
        killPillParams = null
        statusTextView = null
        isShowing = false
    }

    private fun resolveDeviceCornerRadiusPx(): Float {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val insets = windowManager.currentWindowMetrics.windowInsets
                val tl = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val tr = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val best = max(tl, tr)
                if (best > 0) return best.toFloat()
            }
        }
        return dp(38f)
    }

    private fun attachOverlays(provider: ProviderType?) {
        val cornerPx = resolveDeviceCornerRadiusPx()
        // 1. Non-touchable full-screen luminous ambient aura + Bezier spring pointer stage
        val stage = PhoneUseStageView(context, cornerPx).apply {
            setProviderColors(provider)
            setCursorAppearance(cursorStyle, customCursorPath, customHotspotX, customHotspotY)
            startAmbientAnimations()
            fadeIn()
        }
        val stageParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            windowManager.addView(stage, stageParams)
            stageView = stage
        }

        // 2. Horizontally draggable frosted Dynamic-Island Kill Switch pill at top-center
        val statusBarH = getStatusBarHeightPx()
        val pillParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = statusBarH + dp(8f).toInt()
        }
        val pill = buildKillSwitchPill(pillParams).apply {
            alpha = 0f
            translationY = -dp(36f)
        }
        runCatching {
            windowManager.addView(pill, pillParams)
            killPillView = pill
            killPillParams = pillParams
            pill.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(320L)
                .setInterpolator(OvershootInterpolator(1.05f))
                .start()
        }
    }

    private fun buildUserHandoffCard(
        params: WindowManager.LayoutParams,
        instruction: String,
        reasonLabel: String,
        onContinue: () -> Unit,
        onAbort: () -> Unit,
    ): LinearLayout {
        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22f)
            setColor(0xF2151824.toInt())
            setStroke(dp(1.25f).toInt().coerceAtLeast(1), 0xB8F59E0B.toInt())
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            elevation = dp(18f)
            setPadding(dp(14f).toInt(), dp(11f).toInt(), dp(14f).toInt(), dp(11f).toInt())
        }

        // Allow dragging vertically so the user can move the banner away from any top input field
        var downRawY = 0f
        var startParamY = params.y
        root.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = ev.rawY
                    startParamY = params.y
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - downRawY).toInt()
                    if (abs(dy) > dp(5f)) {
                        val screenH = context.resources.displayMetrics.heightPixels
                        val minY = getStatusBarHeightPx() + dp(4f).toInt()
                        val maxY = (screenH * 0.65f).toInt().coerceAtLeast(minY + 100)
                        params.y = (startParamY + dy).coerceIn(minY, maxY)
                        runCatching { windowManager.updateViewLayout(root, params) }
                        true
                    } else false
                }
                else -> false
            }
        }

        // Header row: Amber pulsing dot + title + paused chip
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFF59E0B.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(9f).toInt(), dp(9f).toInt()).apply {
                marginEnd = dp(8f).toInt()
            }
        }
        handoffDotAnimator?.cancel()
        handoffDotAnimator = ObjectAnimator.ofPropertyValuesHolder(
            dot,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.35f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.35f, 1f),
        ).apply {
            duration = 1500L
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
        header.addView(dot)

        val titleView = TextView(context).apply {
            text = context.getString(R.string.overlay_handoff_title, reasonLabel)
            setTextColor(0xFFFDE68A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleView)

        val pausedBadge = TextView(context).apply {
            text = context.getString(R.string.overlay_handoff_paused)
            setTextColor(0xFFFBBF24.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(0x2EF59E0B)
            }
            setPadding(dp(8f).toInt(), dp(2.5f).toInt(), dp(8f).toInt(), dp(2.5f).toInt())
        }
        header.addView(pausedBadge)
        root.addView(header)

        // Instruction body
        val bodyView = TextView(context).apply {
            text = instruction.ifBlank { context.getString(R.string.overlay_handoff_default_instr) }
            setTextColor(0xFFF1F5F9.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dp(2f), 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(6f).toInt()
                bottomMargin = dp(10f).toInt()
            }
        }
        root.addView(bodyView)

        // Action row: Continue (Primary emerald) + Abort & Return (Subtle crimson)
        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val continueBtn = TextView(context).apply {
            text = context.getString(R.string.overlay_handoff_resume)
            gravity = Gravity.CENTER
            setTextColor(0xFF052E16.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.6f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f)
                setColor(0xFF34D399.toInt())
            }
            setPadding(dp(12f).toInt(), dp(8.5f).toInt(), dp(12f).toInt(), dp(8.5f).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                marginEnd = dp(8f).toInt()
            }
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(75L).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                }
                false
            }
            setOnClickListener { onContinue() }
        }
        actions.addView(continueBtn)

        val abortBtn = TextView(context).apply {
            text = context.getString(R.string.overlay_handoff_abort)
            gravity = Gravity.CENTER
            setTextColor(0xFFFCA5A5.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f)
                setColor(0x2EEF4444)
                setStroke(dp(1f).toInt().coerceAtLeast(1), 0x80EF4444.toInt())
            }
            setPadding(dp(10f).toInt(), dp(8.5f).toInt(), dp(10f).toInt(), dp(8.5f).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(75L).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                }
                false
            }
            setOnClickListener { onAbort() }
        }
        actions.addView(abortBtn)
        root.addView(actions)
        return root
    }

    private fun buildKillSwitchPill(params: WindowManager.LayoutParams): LinearLayout {
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(26f)
            setColor(0xEB0F1422.toInt())
            setStroke(dp(1.1f).toInt().coerceAtLeast(1), 0x667DD3FC)
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            elevation = dp(14f)
            setPadding(dp(13f).toInt(), dp(6.5f).toInt(), dp(7f).toInt(), dp(6.5f).toInt())
        }

        // Smoothly allow horizontal drag on capsule body to dodge top app buttons
        var downRawX = 0f
        var startParamX = 0
        container.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    startParamX = params.x
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downRawX).toInt()
                    if (abs(dx) > dp(4f)) {
                        params.x = clampPillOffset(container, startParamX + dx)
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }
                else -> false
            }
        }

        val dotSize = dp(8.5f).toInt()
        val pulseScale = 1.32f
        val dotSlotSize = ceil(dotSize * pulseScale).toInt()
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF38BDF8.toInt())
            }
            layoutParams = FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER)
        }
        val dotSlot = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dotSlotSize, dotSlotSize).apply {
                marginEnd = dp(8f).toInt()
            }
            addView(dot)
        }
        liveDotAnimator?.cancel()
        liveDotAnimator = ObjectAnimator.ofPropertyValuesHolder(
            dot,
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, pulseScale, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, pulseScale, 1f),
        ).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            start()
        }
        container.addView(dotSlot)

        val status = TextView(context).apply {
            text = context.getString(R.string.overlay_phone_use_running)
            setTextColor(0xFFF1F5F9.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(172f).toInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(10f).toInt()
            }
        }
        statusTextView = status
        container.addView(status)

        val stopBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18f)
            setColor(0xFFEF4444.toInt())
        }
        val stopBtn = TextView(context).apply {
            text = context.getString(R.string.overlay_stop_btn)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = stopBg
            setPadding(dp(12f).toInt(), dp(5f).toInt(), dp(12f).toInt(), dp(5f).toInt())
            setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80L).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
                false
            }
            setOnClickListener { onEmergencyKill() }
        }
        container.addView(stopBtn)
        return container
    }

    private fun clampPillOffset(pill: View, offset: Int): Int {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val edgeMargin = dp(8f).toInt()
        val maxShift = ((screenWidth - pill.width) / 2 - edgeMargin).coerceAtLeast(0)
        return offset.coerceIn(-maxShift, maxShift)
    }

    private fun getStatusBarHeightPx(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dp(32f).toInt()
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    /**
     * Fluid 60/120fps ambient edge aura + organic Bezier gliding sculpted pointer with comet trail,
     * spring tap press feedback, staggered dual ripple rings, and floating glass action tag.
     */
    private class PhoneUseStageView(
        context: Context,
        private val deviceCornerPx: Float,
    ) : View(context) {
        private val density = context.resources.displayMetrics.density
        private fun dp(v: Float) = v * density

        private val emphasizedEasing = PathInterpolator(0.22f, 1f, 0.36f, 1f)

        private var gradientColors: IntArray = intArrayOf(
            0xFF38BDF8.toInt(),
            0xFF6366F1.toInt(),
            0xFFC084FC.toInt(),
            0xFF2DD4BF.toInt(),
            0xFF60A5FA.toInt(),
            0xFF38BDF8.toInt(),
        )
        private var accentColor: Int = 0xFF38BDF8.toInt()
        private var secondaryAccentColor: Int = 0xFFC084FC.toInt()

        private var stageAlpha = 0f
        private var sweepAngle = 0f
        private var breathePhase = 0f

        private var fadeAnimator: ValueAnimator? = null
        private var borderAnimator: ValueAnimator? = null
        private var cursorAnimator: ValueAnimator? = null
        private var pressAnimator: ValueAnimator? = null
        private var rippleAnimator: ValueAnimator? = null
        private var badgeAnimator: ValueAnimator? = null

        private var cursorVisible = false
        private var cursorX = 0f
        private var cursorY = 0f
        private var cursorScale = 1f
        private var cursorTiltDeg = 0f

        private data class TrailDot(val x: Float, val y: Float)
        private val trailDots = ArrayDeque<TrailDot>(10)

        private var rippleProgress = 1f
        private var rippleCenterX = 0f
        private var rippleCenterY = 0f

        private var badgeText = ""
        private var badgeAlpha = 0f
        private var badgeX = 0f
        private var badgeY = 0f
        private var badgeLiftPx = 0f

        private var swipeActive = false
        private var swipeStartX = 0f
        private var swipeStartY = 0f
        private var swipeEndX = 0f
        private var swipeEndY = 0f
        private var swipeTrailAlpha = 0f

        // 3-layer soft luminous border paints
        private val ambientAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(20f)
            maskFilter = BlurMaskFilter(dp(22f), BlurMaskFilter.Blur.NORMAL)
        }
        private val auroraRibbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(5.2f)
            maskFilter = BlurMaskFilter(dp(5.5f), BlurMaskFilter.Blur.NORMAL)
        }
        private val crystalRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1.6f)
        }

        // Pointer & trail paints
        private val pointerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
            maskFilter = BlurMaskFilter(dp(11f), BlurMaskFilter.Blur.NORMAL)
        }
        private val orbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val orbRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2.6f)
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }
        private val customIconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private var cursorStyle: PhoneCursorStyle = PhoneCursorStyle.MOONFLOW_DROPLET
        private var customBitmap: Bitmap? = null
        private var loadedCustomPath: String = ""
        private var customHotspotX: Float = 0.5f
        private var customHotspotY: Float = 0.5f
        private val customIconDestRect = RectF()

        private val trailDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
            maskFilter = BlurMaskFilter(dp(4f), BlurMaskFilter.Blur.NORMAL)
        }
        private val ripplePrimaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2.6f)
            color = accentColor
        }
        private val rippleHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(6f)
            color = secondaryAccentColor
            maskFilter = BlurMaskFilter(dp(6f), BlurMaskFilter.Blur.NORMAL)
        }
        private val swipeTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(7f)
            strokeCap = Paint.Cap.ROUND
            maskFilter = BlurMaskFilter(dp(2.5f), BlurMaskFilter.Blur.NORMAL)
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xDD0F1422.toInt()
        }
        private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
            color = 0x887DD3FC.toInt()
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = dp(11.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        // Plump, soft-pointed Moonswell Droplet cursor (subtle directional nose at (0,0) -> rounded medallion belly)
        private val dropletBodyPath = Path().apply {
            moveTo(dp(0.8f), dp(0.8f))
            cubicTo(dp(8.5f), dp(-0.4f), dp(18.5f), dp(0.8f), dp(22.4f), dp(6.0f))
            cubicTo(dp(26.8f), dp(11.8f), dp(25.6f), dp(20.0f), dp(19.8f), dp(23.8f))
            cubicTo(dp(14.0f), dp(27.0f), dp(5.8f), dp(24.6f), dp(2.5f), dp(18.2f))
            cubicTo(dp(-0.2f), dp(12.6f), dp(-0.8f), dp(4.8f), dp(0.8f), dp(0.8f))
            close()
        }

        // Exact Scheme C crescent + tide wave scaled cleanly inside the droplet belly
        private val dropletCrescentPath = buildSchemeCCrescent(ox = dp(3.0f), oy = dp(3.0f), scale = dp(20.5f) / 108f)
        private val dropletWavePath = buildSchemeCWave(ox = dp(3.0f), oy = dp(3.0f), scale = dp(20.5f) / 108f)

        // Centered Scheme C crescent + tide wave for MOONFLOW_CREST medallion
        private val crestCrescentPath = buildSchemeCCrescent(ox = dp(-13f), oy = dp(-13f), scale = dp(26f) / 108f)
        private val crestWavePath = buildSchemeCWave(ox = dp(-13f), oy = dp(-13f), scale = dp(26f) / 108f)

        private fun buildSchemeCCrescent(ox: Float, oy: Float, scale: Float): Path = Path().apply {
            moveTo(ox + 58f * scale, oy + 23f * scale)
            cubicTo(ox + 37f * scale, oy + 24f * scale, ox + 23f * scale, oy + 39f * scale, ox + 25f * scale, oy + 57f * scale)
            cubicTo(ox + 27f * scale, oy + 68f * scale, ox + 35f * scale, oy + 74f * scale, ox + 47f * scale, oy + 73f * scale)
            cubicTo(ox + 37f * scale, oy + 65f * scale, ox + 34f * scale, oy + 54f * scale, ox + 37f * scale, oy + 42f * scale)
            cubicTo(ox + 40f * scale, oy + 32f * scale, ox + 48f * scale, oy + 26f * scale, ox + 58f * scale, oy + 23f * scale)
            close()
        }

        private fun buildSchemeCWave(ox: Float, oy: Float, scale: Float): Path = Path().apply {
            moveTo(ox + 26f * scale, oy + 62f * scale)
            cubicTo(ox + 33f * scale, oy + 73f * scale, ox + 45f * scale, oy + 77f * scale, ox + 54f * scale, oy + 67f * scale)
            cubicTo(ox + 61f * scale, oy + 59f * scale, ox + 68f * scale, oy + 51f * scale, ox + 77f * scale, oy + 55f * scale)
            cubicTo(ox + 85f * scale, oy + 59f * scale, ox + 86f * scale, oy + 71f * scale, ox + 78f * scale, oy + 76f * scale)
            cubicTo(ox + 72f * scale, oy + 79f * scale, ox + 65f * scale, oy + 75f * scale, ox + 66f * scale, oy + 69f * scale)
            cubicTo(ox + 69f * scale, oy + 73f * scale, ox + 75f * scale, oy + 73f * scale, ox + 77f * scale, oy + 69f * scale)
            cubicTo(ox + 79f * scale, oy + 65f * scale, ox + 76f * scale, oy + 61f * scale, ox + 72f * scale, oy + 62f * scale)
            cubicTo(ox + 66f * scale, oy + 64f * scale, ox + 62f * scale, oy + 73f * scale, ox + 53f * scale, oy + 80f * scale)
            cubicTo(ox + 42f * scale, oy + 87f * scale, ox + 30f * scale, oy + 78f * scale, ox + 26f * scale, oy + 62f * scale)
            close()
        }

        private val borderRect = RectF()
        private val badgeRect = RectF()
        private val shaderMatrix = Matrix()
        private var sweepShader: SweepGradient? = null

        fun setCursorAppearance(
            style: PhoneCursorStyle,
            customPath: String,
            hotspotXFrac: Float = 0.5f,
            hotspotYFrac: Float = 0.5f,
        ) {
            cursorStyle = style
            customHotspotX = hotspotXFrac.coerceIn(0f, 1f)
            customHotspotY = hotspotYFrac.coerceIn(0f, 1f)
            if (style == PhoneCursorStyle.CUSTOM_ICON && customPath.isNotBlank()) {
                if (customPath != loadedCustomPath || customBitmap == null) {
                    customBitmap = PersonalizationStorage.loadCursorBitmap(customPath)
                    loadedCustomPath = customPath
                }
            }
            invalidate()
        }

        private var handoffPausedMode = false

        fun setHandoffPausedMode(paused: Boolean) {
            handoffPausedMode = paused
            if (paused) {
                cursorVisible = false
                swipeActive = false
                trailDots.clear()
                gradientColors = intArrayOf(
                    0xFFF59E0B.toInt(),
                    0xFFFBBF24.toInt(),
                    0xFFFDE68A.toInt(),
                    0xFFD97706.toInt(),
                    0xFFF59E0B.toInt(),
                )
                accentColor = 0xFFF59E0B.toInt()
                secondaryAccentColor = 0xFFFBBF24.toInt()
                rebuildShader()
            }
            invalidate()
        }

        fun setProviderColors(provider: ProviderType?) {
            if (handoffPausedMode) return
            gradientColors = when (provider) {
                ProviderType.ANTHROPIC -> intArrayOf(
                    0xFFD97757.toInt(), 0xFFF59E0B.toInt(), 0xFFFB923C.toInt(), 0xFFEA580C.toInt(), 0xFFD97757.toInt(),
                )
                ProviderType.OPENAI -> intArrayOf(
                    0xFF38BDF8.toInt(), 0xFFE4E4E7.toInt(), 0xFF94A3B8.toInt(), 0xFFFFFFFF.toInt(), 0xFF38BDF8.toInt(),
                )
                ProviderType.DEEPSEEK -> intArrayOf(
                    0xFF4D6BFE.toInt(), 0xFF38BDF8.toInt(), 0xFF60A5FA.toInt(), 0xFF2563EB.toInt(), 0xFF4D6BFE.toInt(),
                )
                else -> intArrayOf(
                    0xFF4285F4.toInt(), 0xFF7DD3FC.toInt(), 0xFFA78BFA.toInt(),
                    0xFFD96570.toInt(), 0xFF34A853.toInt(), 0xFF4285F4.toInt(),
                )
            }
            accentColor = gradientColors[0]
            secondaryAccentColor = gradientColors.getOrElse(2) { accentColor }
            pointerGlowPaint.color = accentColor
            orbRingPaint.color = accentColor
            trailDotPaint.color = accentColor
            ripplePrimaryPaint.color = accentColor
            rippleHaloPaint.color = secondaryAccentColor
            rebuildShader()
            invalidate()
        }

        fun fadeIn() {
            fadeAnimator?.cancel()
            fadeAnimator = ValueAnimator.ofFloat(stageAlpha, 1f).apply {
                duration = 320L
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener { a ->
                    stageAlpha = a.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun fadeOutAndThen(onDone: () -> Unit) {
            fadeAnimator?.cancel()
            fadeAnimator = ValueAnimator.ofFloat(stageAlpha, 0f).apply {
                duration = 240L
                interpolator = DecelerateInterpolator()
                addUpdateListener { a ->
                    stageAlpha = a.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        onDone()
                    }
                })
                start()
            }
        }

        fun startAmbientAnimations() {
            borderAnimator?.cancel()
            borderAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 4600L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    sweepAngle = anim.animatedValue as Float
                    breathePhase = (sweepAngle / 360f) * (2f * PI.toFloat())
                    invalidate()
                }
                start()
            }
        }

        fun animateTapTo(targetX: Float, targetY: Float, label: String) {
            swipeActive = false
            val startX = if (cursorVisible) cursorX else max(width * 0.5f, 1f)
            val startY = if (cursorVisible) cursorY else max(height * 0.62f, 1f)
            cursorVisible = true
            trailDots.clear()

            // Compute organic subtle Bezier bow control point perpendicular to travel vector
            val dx = targetX - startX
            val dy = targetY - startY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val bow = min(dist * 0.16f, dp(46f)) * if (dx >= 0f) -1f else 1f
            val ctrlX = (startX + targetX) * 0.5f + (-dy / dist) * bow
            val ctrlY = (startY + targetY) * 0.5f + (dx / dist) * bow

            val moveDur = (210L + (dist / dp(14f)).toLong().coerceIn(0L, 140L))

            cursorAnimator?.cancel()
            cursorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = moveDur
                interpolator = emphasizedEasing
                addUpdateListener { a ->
                    val t = a.animatedValue as Float
                    val omt = 1f - t
                    val nx = omt * omt * startX + 2f * omt * t * ctrlX + t * t * targetX
                    val ny = omt * omt * startY + 2f * omt * t * ctrlY + t * t * targetY
                    val vx = nx - cursorX
                    val vy = ny - cursorY
                    if (hypot(vx, vy) > 0.8f) {
                        val speedFactor = (1f - t).coerceIn(0f, 1f)
                        val targetTilt = (vx / max(hypot(vx, vy), 1f)) * 12f * speedFactor
                        cursorTiltDeg = cursorTiltDeg * 0.65f + targetTilt * 0.35f
                    } else {
                        cursorTiltDeg *= 0.8f
                    }
                    cursorX = nx
                    cursorY = ny
                    trailDots.addLast(TrailDot(nx, ny))
                    while (trailDots.size > 8) trailDots.removeFirst()
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        cursorTiltDeg = 0f
                        trailDots.clear()
                    }
                })
                start()
            }

            // Spring tap press squish on arrival
            pressAnimator?.cancel()
            val kf = arrayOf(
                Keyframe.ofFloat(0f, 1f),
                Keyframe.ofFloat(0.32f, 0.76f),
                Keyframe.ofFloat(0.70f, 1.08f),
                Keyframe.ofFloat(1f, 1f),
            )
            pressAnimator = ValueAnimator.ofPropertyValuesHolder(PropertyValuesHolder.ofKeyframe("s", *kf)).apply {
                startDelay = (moveDur - 40L).coerceAtLeast(80L)
                duration = 280L
                addUpdateListener { a ->
                    cursorScale = a.animatedValue as Float
                    invalidate()
                }
                start()
            }

            // Dual staggered ripples
            rippleCenterX = targetX
            rippleCenterY = targetY
            rippleAnimator?.cancel()
            rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = (moveDur - 20L).coerceAtLeast(100L)
                duration = 560L
                interpolator = DecelerateInterpolator(1.7f)
                addUpdateListener { a ->
                    rippleProgress = a.animatedValue as Float
                    invalidate()
                }
                start()
            }

            // Floating frosted action badge
            if (label.isNotBlank()) {
                badgeText = context.getString(R.string.overlay_tap_badge, label.take(12))
                badgeX = targetX
                badgeY = targetY
                badgeAnimator?.cancel()
                badgeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    startDelay = (moveDur - 10L).coerceAtLeast(90L)
                    duration = 820L
                    addUpdateListener { a ->
                        val f = a.animatedValue as Float
                        badgeAlpha = when {
                            f < 0.22f -> f / 0.22f
                            f > 0.72f -> (1f - f) / 0.28f
                            else -> 1f
                        }.coerceIn(0f, 1f)
                        badgeLiftPx = dp(10f) * f
                        invalidate()
                    }
                    start()
                }
            }
        }

        fun animateSwipePath(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
            cursorVisible = true
            swipeActive = true
            trailDots.clear()
            swipeStartX = x1
            swipeStartY = y1
            swipeEndX = x1
            swipeEndY = y1
            swipeTrailAlpha = 1f
            cursorScale = 0.88f

            val travelAngle = (atan2(y2 - y1, x2 - x1) * 180.0 / PI).toFloat()
            cursorTiltDeg = (travelAngle * 0.08f).coerceIn(-10f, 10f)

            cursorAnimator?.cancel()
            cursorAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs.coerceIn(260L, 920L)
                interpolator = emphasizedEasing
                addUpdateListener { a ->
                    val f = a.animatedValue as Float
                    cursorX = x1 + (x2 - x1) * f
                    cursorY = y1 + (y2 - y1) * f
                    swipeEndX = cursorX
                    swipeEndY = cursorY
                    swipeTrailAlpha = (1f - f * 0.55f).coerceIn(0f, 1f)
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        cursorScale = 1f
                        cursorTiltDeg = 0f
                        swipeActive = false
                        invalidate()
                    }
                })
                start()
            }
        }

        fun stopAnimations() {
            fadeAnimator?.cancel()
            borderAnimator?.cancel()
            cursorAnimator?.cancel()
            pressAnimator?.cancel()
            rippleAnimator?.cancel()
            badgeAnimator?.cancel()
            fadeAnimator = null
            borderAnimator = null
            cursorAnimator = null
            pressAnimator = null
            rippleAnimator = null
            badgeAnimator = null
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            rebuildShader()
        }

        private fun rebuildShader() {
            if (width <= 0 || height <= 0) return
            sweepShader = SweepGradient(width / 2f, height / 2f, gradientColors, null)
            ambientAuraPaint.shader = sweepShader
            auroraRibbonPaint.shader = sweepShader
            crystalRimPaint.shader = sweepShader
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f || stageAlpha <= 0.01f) return

            val breathe = 0.78f + 0.22f * ((sin(breathePhase) + 1f) * 0.5f)

            // 1. 3-Layer Hardware-Corner-Matched Ambient Luminous Edge Aura
            sweepShader?.let { sh ->
                shaderMatrix.reset()
                shaderMatrix.setRotate(sweepAngle, w / 2f, h / 2f)
                sh.setLocalMatrix(shaderMatrix)
            }
            val inset = dp(1.2f)
            val corner = deviceCornerPx.coerceIn(dp(18f), dp(58f))
            borderRect.set(inset, inset, w - inset, h - inset)

            ambientAuraPaint.alpha = (92f * breathe * stageAlpha).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(borderRect, corner, corner, ambientAuraPaint)

            auroraRibbonPaint.alpha = (185f * breathe * stageAlpha).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(borderRect, corner, corner, auroraRibbonPaint)

            crystalRimPaint.alpha = (210f * stageAlpha).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(borderRect, corner, corner, crystalRimPaint)

            // 2. Gradient Tapered Comet Swipe Ribbon
            if (swipeActive && swipeTrailAlpha > 0.02f) {
                val dist = hypot(swipeEndX - swipeStartX, swipeEndY - swipeStartY)
                if (dist > 2f) {
                    val alphaHead = (225f * swipeTrailAlpha * stageAlpha).toInt().coerceIn(0, 255)
                    val headCol = (accentColor and 0x00FFFFFF) or (alphaHead shl 24)
                    val tailCol = (secondaryAccentColor and 0x00FFFFFF)
                    swipeTrailPaint.shader = LinearGradient(
                        swipeStartX, swipeStartY, swipeEndX, swipeEndY,
                        tailCol, headCol, Shader.TileMode.CLAMP,
                    )
                    canvas.drawLine(swipeStartX, swipeStartY, swipeEndX, swipeEndY, swipeTrailPaint)
                }
            }

            // 3. Staggered Dual Ripple Rings on Tap
            if (rippleProgress < 0.99f) {
                val r1 = dp(8f) + dp(34f) * rippleProgress
                ripplePrimaryPaint.alpha = ((1f - rippleProgress) * 225f * stageAlpha).toInt().coerceIn(0, 255)
                canvas.drawCircle(rippleCenterX, rippleCenterY, r1, ripplePrimaryPaint)

                val p2 = ((rippleProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)
                if (p2 > 0f && p2 < 0.99f) {
                    val r2 = dp(6f) + dp(44f) * p2
                    rippleHaloPaint.alpha = ((1f - p2) * 140f * stageAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(rippleCenterX, rippleCenterY, r2, rippleHaloPaint)
                }
            }

            // 4. Fading Comet Trail behind gliding pointer
            if (trailDots.size > 1) {
                val n = trailDots.size
                trailDots.forEachIndexed { idx, pt ->
                    val frac = (idx + 1).toFloat() / n.toFloat()
                    trailDotPaint.alpha = (frac * frac * 115f * stageAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(pt.x, pt.y, dp(2.2f + 4.2f * frac), trailDotPaint)
                }
            }

            // 5. Customizable Modern Luminous Cursor (Moonswell Droplet / Orb / Moonswell Crest / Custom ICO/CUR/PNG)
            if (cursorVisible) {
                canvas.save()
                canvas.translate(cursorX, cursorY)
                if (cursorStyle == PhoneCursorStyle.MOONFLOW_DROPLET || cursorStyle == PhoneCursorStyle.MOONFLOW_CREST) {
                    canvas.rotate(cursorTiltDeg)
                }
                canvas.scale(cursorScale, cursorScale)

                val aFill = (248f * stageAlpha).toInt().coerceIn(0, 255)
                val aStroke = (240f * stageAlpha).toInt().coerceIn(0, 255)
                pointerGlowPaint.alpha = (130f * stageAlpha).toInt().coerceIn(0, 255)
                orbRingPaint.color = accentColor

                when (cursorStyle) {
                    PhoneCursorStyle.MOONFLOW_DROPLET -> {
                        drawMoonflowDroplet(canvas, aFill, aStroke)
                    }
                    PhoneCursorStyle.LUMINOUS_ORB -> {
                        canvas.drawCircle(0f, 0f, dp(13.5f), pointerGlowPaint)
                        orbRingPaint.alpha = (140f * stageAlpha).toInt().coerceIn(0, 255)
                        orbRingPaint.strokeWidth = dp(4.5f)
                        canvas.drawCircle(0f, 0f, dp(10.5f), orbRingPaint)
                        orbFillPaint.color = Color.WHITE
                        orbFillPaint.alpha = aFill
                        canvas.drawCircle(0f, 0f, dp(7.8f), orbFillPaint)
                        orbRingPaint.alpha = aStroke
                        orbRingPaint.strokeWidth = dp(2.4f)
                        canvas.drawCircle(0f, 0f, dp(7.8f), orbRingPaint)
                        orbFillPaint.color = accentColor
                        orbFillPaint.alpha = (180f * stageAlpha).toInt().coerceIn(0, 255)
                        canvas.drawCircle(0f, 0f, dp(3.0f), orbFillPaint)
                    }
                    PhoneCursorStyle.MOONFLOW_CREST -> {
                        val discR = dp(13.5f)
                        canvas.drawCircle(0f, 0f, dp(15.5f), pointerGlowPaint)
                        orbFillPaint.color = Color.WHITE
                        orbFillPaint.alpha = aFill
                        canvas.drawCircle(0f, 0f, discR, orbFillPaint)
                        orbRingPaint.alpha = (210f * stageAlpha).toInt().coerceIn(0, 255)
                        orbRingPaint.strokeWidth = dp(1.8f)
                        canvas.drawCircle(0f, 0f, discR, orbRingPaint)
                        orbFillPaint.color = accentColor
                        orbFillPaint.alpha = aStroke
                        canvas.drawPath(crestCrescentPath, orbFillPaint)
                        orbFillPaint.color = secondaryAccentColor
                        orbFillPaint.alpha = aStroke
                        canvas.drawPath(crestWavePath, orbFillPaint)
                    }
                    PhoneCursorStyle.CUSTOM_ICON -> {
                        val bmp = customBitmap
                        if (bmp != null && !bmp.isRecycled) {
                            val size = dp(32f)
                            val left = -size * customHotspotX
                            val top = -size * customHotspotY
                            val cx = left + size * 0.5f
                            val cy = top + size * 0.5f
                            canvas.drawCircle(cx, cy, dp(14.5f), pointerGlowPaint)
                            customIconDestRect.set(left, top, left + size, top + size)
                            customIconPaint.alpha = aFill
                            canvas.drawBitmap(bmp, null, customIconDestRect, customIconPaint)
                        } else {
                            // Graceful fallback to Moonswell Droplet if custom icon missing
                            drawMoonflowDroplet(canvas, aFill, aStroke)
                        }
                    }
                }
                canvas.restore()
            }

            // 6. Transient Frosted Glass Action Badge near tap point
            if (badgeAlpha > 0.02f && badgeText.isNotBlank()) {
                val tw = badgeTextPaint.measureText(badgeText)
                val padH = dp(10f)
                val padV = dp(5f)
                val bw = tw + padH * 2f
                val bh = dp(24f)
                val bx = (badgeX + dp(18f)).coerceIn(dp(12f), w - bw - dp(12f))
                val by = (badgeY - dp(32f) - badgeLiftPx).coerceIn(dp(64f), h - bh - dp(18f))

                badgeRect.set(bx, by, bx + bw, by + bh)
                badgeBgPaint.alpha = (218f * badgeAlpha * stageAlpha).toInt().coerceIn(0, 255)
                badgeStrokePaint.alpha = (135f * badgeAlpha * stageAlpha).toInt().coerceIn(0, 255)
                badgeTextPaint.alpha = (250f * badgeAlpha * stageAlpha).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(badgeRect, dp(12f), dp(12f), badgeBgPaint)
                canvas.drawRoundRect(badgeRect, dp(12f), dp(12f), badgeStrokePaint)
                val baseline = by + bh * 0.5f - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
                canvas.drawText(badgeText, bx + padH, baseline, badgeTextPaint)
            }
        }

        private fun drawMoonflowDroplet(canvas: Canvas, aFill: Int, aStroke: Int) {
            // Soft ambient halo centered under droplet belly
            canvas.drawCircle(dp(12.5f), dp(12.5f), dp(14f), pointerGlowPaint)
            // Pure frosted teardrop body (tip at ~(0,0), smooth curved medallion belly)
            orbFillPaint.color = Color.WHITE
            orbFillPaint.alpha = aFill
            canvas.drawPath(dropletBodyPath, orbFillPaint)
            // Crisp theme-accent outline
            orbRingPaint.color = accentColor
            orbRingPaint.alpha = aStroke
            orbRingPaint.strokeWidth = dp(2.1f)
            canvas.drawPath(dropletBodyPath, orbRingPaint)
            // Signature Scheme C crescent & flowing tide wave inside belly
            orbFillPaint.color = accentColor
            orbFillPaint.alpha = aStroke
            canvas.drawPath(dropletCrescentPath, orbFillPaint)
            orbFillPaint.color = secondaryAccentColor
            orbFillPaint.alpha = aStroke
            canvas.drawPath(dropletWavePath, orbFillPaint)
        }
    }
}
