package com.moonswell.app.system

import com.moonswell.app.ui.theme.MotionTiming
import com.moonswell.app.data.MotionStyle

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.view.animation.PathInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.core.graphics.withScale
import com.moonswell.app.R
import com.moonswell.app.data.ArtworkStyle
import kotlin.math.*

/** A presentational model shared with the isolated preview. No task, token, deferred or raw input. */
internal data class CapsuleState(
    val phase: PhonePhase, val title: String, val step: Int = 1,
    val description: String = "", val detail: String = "", val approval: String? = null,
    val neutralAction: String = "", val allowInChat: Boolean = true,
    val expanded: Boolean = false, val total: Int? = null,
)

internal enum class CapsuleCommand { STOP, PAUSE, RESUME, TAKE_OVER, CHAT, ONCE, CHAT_GRANT, DENY }

internal class PhoneCapsule(context: Context) : LinearLayout(context) {
    private var strings = context.resources
    private var renderedLocale = strings.configuration.locales[0]
    private val glyph = PhoneGlyph()
    private val d = resources.displayMetrics.density
    private val wide get() = expanded || state.phase == PhonePhase.REVIEW || state.phase == PhonePhase.HANDOFF
    private val light get() = art == ArtworkStyle.EXPRESSIVE
    private var state = CapsuleState(PhonePhase.ACTIVE, "")
    private var art: ArtworkStyle = ArtworkStyle.MOONSWELL
    private var palette = PhonePalette.of(art)
    private var expanded = false
    private var details = false
    private var reduced = false
    private val decisionButtons = ArrayList<Button>(3)
    private var locked = false
    private var startTap = 0L
    private val animated get() = !reduced && ValueAnimator.areAnimatorsEnabled()
    var smoothMotion = false
    var haptics = true
    private var revealing = false
    private var version = 0L
    private var attachedReveal = false
    private var lastPhaseChange = 0L
    private var elapsedArt = 0L
    private var lastTick = 0L
    private var pulse = 0f
    private var angle = 0f
    private val tick = Runnable {
        if (isShown && isAttachedToWindow && windowVisibility == VISIBLE && animated) {
            invalidate()
            redrawSymbol()
        }
    }
    private fun redrawSymbol() = emblem.invalidate()
    private val enterCurve = PathInterpolator(.2f, 0f, 0f, 1f)
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val decoration = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wave = Path()
    private val outline = Path()
    private val header = LinearLayout(context)
    private val clickArea = object : LinearLayout(context) {
        private var previous = 0f
        private var initial = 0f
        private var initialY = 0f
        private var moving = false
        private var canceled = false
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            this@PhoneCapsule.invalidate()
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (state.phase == PhonePhase.DONE) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initial = event.rawX
                    initialY = event.rawY
                    previous = initial
                    moving = false
                    canceled = false
                    isPressed = isClickable
                }
                MotionEvent.ACTION_MOVE -> {
                    if (canceled) return true
                    if (!moving) {
                        val dx = abs(event.rawX - initial)
                        val dy = abs(event.rawY - initialY)
                        if (dy > slop && dy > dx) {
                            isPressed = false
                            canceled = true
                            return true
                        }
                        if (dx > slop) {
                            moving = true
                            isPressed = false
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    if (moving) {
                        drag((event.rawX - previous).roundToInt())
                        previous = event.rawX
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    canceled = true
                    isPressed = false
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                    isPressed = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if (isClickable && !canceled && !moving && event.actionMasked == MotionEvent.ACTION_UP &&
                        event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) performClick()
                }
            }
            return true
        }
    }
    private val scroll = ScrollView(context)
    private val body = LinearLayout(context)
    private var title = TextView(context)
    private var label = TextView(context)
    private val stop = object : View(context) {
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val x = width/2f
            val y = height/2f
            val r = 16.5f*d
            val corner = if (light) 10f*d else r
            brush.color = if (light) (if (isPressed || isFocused) 0xffffbbc8.toInt() else 0xffffd8df.toInt())
                else palette.stop.opacity(if (isPressed || isFocused) .44f else .16f)
            canvas.drawRoundRect(x-r,y-r,x+r,y+r,corner,corner,brush)
            brush.color = palette.stop
            val b = 5.3f*d
            canvas.drawRoundRect(x-b,y-b,x+b,y+b,3f*d,3f*d,brush)
        }
    }
    var act: (CapsuleCommand, String?) -> Unit = { _, _ -> }
    var drag: (Int) -> Unit = {}
    var onSize: (Boolean) -> Unit = {}
    var maxBody = context.px(340)
    private val textSize get() = 13.5f
    private val emblem = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            canvas.withScale(width / 48f, height / 48f) {
                glyph.paint(this, art, false, state.phase, angle, pulse)
            }
        }
    }

    private fun textView(value: String, sp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        setLineSpacing(context.px(1).toFloat(), 1f)
        if (bold) typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        filterTouchesWhenObscured = true
        clipChildren = true
        clipToPadding = true
        header.gravity = Gravity.CENTER_VERTICAL
        clickArea.gravity = Gravity.CENTER_VERTICAL
        clickArea.setPadding(context.px(10),0,0,0)
        clickArea.addView(emblem, LayoutParams(context.px(36), context.px(36)))
        title = textView("",textSize,palette.text,true).apply {
            setPadding(context.px(8),0,context.px(2),0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        clickArea.addView(title, LayoutParams(0,-2,1f))
        label = textView("",12f,palette.subtle,true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = context.px(100)
        }
        clickArea.addView(label,LayoutParams(-2,-2))
        header.addView(clickArea,LayoutParams(0,-1,1f))
        stop.contentDescription = strings.getString(R.string.task_stop)
        stop.isFocusable = true
        stop.setOnClickListener {
            if (state.phase == PhonePhase.DONE) return@setOnClickListener
            feedback(stop)
            act(CapsuleCommand.STOP, state.approval)
        }
        header.addView(stop,LayoutParams(context.px(48),context.px(48)))
        addView(header,LayoutParams(-1,context.px(52)))
        body.orientation = VERTICAL
        scroll.isVerticalScrollBarEnabled = true
        scroll.addView(body,FrameLayout.LayoutParams(-1,-2))
        addView(scroll,LayoutParams(-1,-2))
        clickArea.isFocusable = true
        clickArea.setOnClickListener {
            if (!clickArea.isClickable) return@setOnClickListener
            feedback(clickArea)
            if (state.phase == PhonePhase.REVIEW) details = !details
            else if (state.phase != PhonePhase.HANDOFF) expanded = !expanded
            layoutContent(true)
        }
    }

    private fun feedback(source: View) {
        if (haptics) source.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    override fun onDetachedFromWindow() {
        version++
        removeCallbacks(tick)
        animate().cancel()
        body.animate().cancel()
        header.animate().cancel()
        lastTick = 0L
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (attachedReveal) {
            attachedReveal = false
            enter()
        }
    }

    private fun enter() {
        animate().cancel()
        header.animate().cancel()
        pivotY = 0f
        val moving = animated && state.phase != PhonePhase.REVIEW
        alpha = if (moving) .45f else 1f
        scaleX = if (moving) .84f else 1f
        scaleY = if (moving) .78f else 1f
        translationY = if (moving) -context.px(9).toFloat() else 0f
        header.alpha = if (moving) .35f else 1f
        if (moving) {
            animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(0L)
                .setDuration(MotionTiming.page(if (smoothMotion) MotionStyle.SMOOTH else MotionStyle.BOUNCY).toLong())
                .setInterpolator(if (!smoothMotion && light) OvershootInterpolator(.7f) else enterCurve).start()
            header.animate().alpha(1f).setStartDelay(38L).setDuration(160L).setInterpolator(enterCurve).start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val bound = MeasureSpec.getSize(heightMeasureSpec)
        val height = maxBody + context.px(52)
        val available = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) height else min(bound,height)
        super.onMeasure(widthMeasureSpec,MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST))
    }

    fun display(
        next: CapsuleState, style: ArtworkStyle, reducedMotion: Boolean, appear: Boolean = false,
        labels: android.content.res.Resources = context.resources,
    ) {
        val relabel = strings !== labels || strings.configuration.locales[0] != renderedLocale
        strings = labels
        renderedLocale = strings.configuration.locales[0]
        if (relabel) stop.contentDescription = strings.getString(R.string.task_stop)
        val changed = next.phase != state.phase || next.approval != state.approval
        val restyle = relabel || style != art || reducedMotion != reduced
        if (!changed && !restyle && next == state && !appear) return
        if (changed || (appear && next.phase != PhonePhase.REVIEW)) {
            expanded = next.expanded
            details = false
            locked = false
            if (next.phase == PhonePhase.REVIEW) startTap = SystemClock.elapsedRealtime()
        }
        if (changed || appear || style != art) {
            lastPhaseChange = SystemClock.uptimeMillis()
            lastTick = 0L
        }
        state = next
        art = style
        palette = PhonePalette.of(style)
        reduced = reducedMotion
        if (changed || restyle || wide || appear) layoutContent(changed || appear)
        else updateTitle()
        if (appear || !animated || next.phase == PhonePhase.REVIEW) {
            if (isAttachedToWindow || !animated || !appear) enter() else attachedReveal = true
        }
    }

    private fun updateTitle() {
        val review = state.phase == PhonePhase.REVIEW
        val step = state.total?.let { "${state.step} / $it" } ?: strings.getString(R.string.phone_step, state.step)
        title.text = if (review) strings.getString(R.string.phone_waiting) else state.title
        title.setTextColor(if (review || state.phase == PhonePhase.WAITING) (if (light) 0xff863900.toInt() else 0xffffd786.toInt()) else palette.text)
        label.text = when {
            review -> strings.getString(R.string.phone_detail) + if (details) "  ▴" else "  ▾"
            state.phase == PhonePhase.DONE || state.phase == PhonePhase.FEEDBACK -> ""
            else -> step + if (wide) "  ▴" else "  ▾"
        }
        label.setTextColor(palette.subtle)
        val done = state.phase == PhonePhase.DONE
        val feedback = state.phase == PhonePhase.FEEDBACK
        val toggle = !done && !feedback && state.phase != PhonePhase.HANDOFF
        stop.visibility = if (done) GONE else VISIBLE
        stop.isEnabled = !done
        clickArea.isClickable = toggle
        clickArea.isFocusable = toggle
        clickArea.stateDescription = if (!toggle) null else {
            val open = if (review) details else wide
            strings.getString(if (open) R.string.ui_expanded else R.string.ui_collapsed)
        }
        clickArea.contentDescription = buildList {
            add(title.text.toString())
            if (review) add(strings.getString(R.string.phone_detail))
            else if (!done && !feedback) add(step)
            if (!done) add(strings.getString(R.string.phone_drag))
        }.filter { it.isNotBlank() }.joinToString(" · ")
        clickArea.setPadding(context.px(9),0,context.px(3),0)
        emblem.invalidate()
        stop.invalidate()
        invalidate()
    }

    private fun action(command: CapsuleCommand, labelRes: Int, primary: Boolean = false) : Button {
        val id = state.approval
        val deny = command == CapsuleCommand.DENY
        val decision = deny || command == CapsuleCommand.CHAT_GRANT || command == CapsuleCommand.ONCE
        val ink = when {
            primary -> palette.onButton
            deny -> palette.stop
            else -> palette.text
        }
        val surface = GradientDrawable().apply {
            cornerRadius = context.px(if (light || art == ArtworkStyle.ECLIPSE) 13 else 25).toFloat()
            setColor(when {
                primary -> palette.button
                deny && light -> 0xffffdce1.toInt()
                deny -> palette.stop.opacity(.14f)
                else -> palette.button.opacity(.125f)
            })
            if (!primary && !deny) setStroke(context.px(1),palette.outline)
        }
        return Button(context, null, 0).apply {
            isAllCaps = false
            minimumHeight = context.px(48)
            minimumWidth = context.px(48)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL)
            text = strings.getString(labelRes)
            gravity = Gravity.CENTER
            setPadding(context.px(7),context.px(5),context.px(7),context.px(5))
            background = RippleDrawable(ColorStateList.valueOf(ink.opacity(.2f)),surface,null)
            filterTouchesWhenObscured = true
            if (decision) {
                decisionButtons.add(this)
                isEnabled = !locked && !revealing
            }
            setOnClickListener {
                if (!isAttachedToWindow || state.approval != id || locked || revealing || !isEnabled) return@setOnClickListener
                if (decision) {
                    if (id == null || SystemClock.elapsedRealtime() - startTap < 240L) return@setOnClickListener
                    locked = true
                    decisionButtons.forEach { it.isEnabled = false }
                } else if (command == CapsuleCommand.CHAT && expanded &&
                    state.phase != PhonePhase.HANDOFF && state.phase != PhonePhase.REVIEW) {
                    // Returning to chat may keep the same task and phase. Uncover the
                    // chat controls even when there is no new state to trigger a resize.
                    expanded = false
                    layoutContent(false)
                }
                feedback(this)
            act(command,id)
            }
        }
    }

    private fun layoutContent(transition: Boolean) {
        val token = ++version
        body.animate().cancel()
        revealing = transition && wide && animated
        updateTitle()
        decisionButtons.clear()
        body.removeAllViews()
        onSize(wide)
        scroll.visibility = if (wide) VISIBLE else GONE
        if (wide) {
            body.setPadding(context.px(15),0,context.px(15),context.px(15))
            fun line(value: String, prominent: Boolean = false) {
                if (value.isBlank()) return
                body.addView(textView(value, if (prominent) 16f else 13.5f,
                    if (prominent) palette.text else palette.subtle,prominent),
                    LayoutParams(-1,-2).apply { bottomMargin = context.px(7) })
            }
            fun buttons(vararg actions: Pair<CapsuleCommand,Int>) {
                val stack = resources.configuration.fontScale > 1.28f ||
                    resources.configuration.screenWidthDp < 336 && actions.size == 3
                val row = LinearLayout(context).apply {
                    orientation = if (stack) VERTICAL else HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                for ((i, entry) in actions.withIndex()) {
                    val params = if (stack) LayoutParams(-1,-2) else LayoutParams(0,-2,
                        when (entry.first) {
                            CapsuleCommand.CHAT_GRANT -> 1.26f
                            CapsuleCommand.DENY -> .72f
                            else -> 1f
                        })
                    if (i > 0 && stack) params.topMargin = context.px(5)
                    if (i > 0 && !stack) params.marginStart = context.px(6)
                    row.addView(action(entry.first,entry.second,i==0),params)
                }
                body.addView(row,LayoutParams(-1,-2).apply { topMargin = context.px(6) })
            }
            when (state.phase) {
                PhonePhase.REVIEW -> {
                    line(state.title,true)
                    line(state.description)
                    if (details) {
                        line(state.detail)
                        if (state.allowInChat) line(strings.getString(R.string.access_grant_scope))
                        body.addView(action(CapsuleCommand.CHAT,R.string.phone_open_chat),LayoutParams(-1,-2))
                    }
                    val once = CapsuleCommand.ONCE to R.string.tool_approve_once
                    val deny = CapsuleCommand.DENY to R.string.tool_deny
                    if (state.allowInChat) buttons(once, CapsuleCommand.CHAT_GRANT to R.string.tool_approve_session,deny)
                    else buttons(once,deny)
                }
                PhonePhase.WAITING -> {
                    line(state.description)
                    body.addView(action(CapsuleCommand.CHAT,R.string.phone_open_chat),LayoutParams(-1,-2))
                }
                PhonePhase.HANDOFF, PhonePhase.PAUSED -> {
                    line(state.description.ifBlank { strings.getString(R.string.overlay_handoff_default_instr) })
                    buttons(CapsuleCommand.RESUME to if (state.phase == PhonePhase.HANDOFF) R.string.phone_leave else R.string.task_resume,
                        CapsuleCommand.CHAT to R.string.phone_open_chat)
                }
                PhonePhase.ACTIVE -> {
                    line(state.description)
                    buttons(CapsuleCommand.PAUSE to R.string.task_pause, CapsuleCommand.TAKE_OVER to R.string.task_takeover,
                        CapsuleCommand.CHAT to R.string.phone_open_chat)
                }
                else -> Unit
            }
            scroll.scrollTo(0,0)
            body.pivotY = 0f
            body.scaleY = 1f
            body.alpha = if (revealing) .2f else 1f
            body.translationY = if (revealing) -context.px(6).toFloat() else 0f
            if (revealing) {
                // Layout and centre the full frame first. Actions cannot be accepted mid-transition.
                body.animate().alpha(1f).translationY(0f)
                    .setStartDelay(0L).setDuration(MotionTiming.EXPAND.toLong()).setInterpolator(enterCurve)
                    .withEndAction {
                        if (version == token && isAttachedToWindow) {
                            revealing = false
                            decisionButtons.forEach { it.isEnabled = !locked }
                        }
                    }.start()
            }
        }
        requestLayout()
        invalidate()
    }

    private var lastArt = art
    private var lastHeight = 0

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width / d
        val h = height / d
        if (h < 1f || w < 1f) return
        val now = SystemClock.uptimeMillis()
        val idle = animated && state.phase == PhonePhase.ACTIVE &&
            (art == ArtworkStyle.MOONSWELL || art == ArtworkStyle.ORBIT)
        if (idle && lastTick != 0L) elapsedArt = (elapsedArt + (now - lastTick).coerceIn(0L,100L)) % 9000L
        lastTick = if (idle) now else 0L
        angle = if (idle) elapsedArt * .000698132f else .8f
        pulse = if (!animated || state.phase == PhonePhase.REVIEW || state.phase == PhonePhase.HANDOFF)
            0f else (1f - (now - lastPhaseChange) / 430f).coerceIn(0f,1f)
        canvas.withScale(d, d) { paintCapsule(this, w, h) }
        removeCallbacks(tick)
        if ((idle || pulse > 0f) && isShown && windowVisibility == VISIBLE)
            postOnAnimationDelayed(tick, if (pulse > 0f) 0L else 30L)
    }

    private fun paintCapsule(canvas: Canvas, w: Float, h: Float) {
        val radius = when {
            light -> if (wide) 24f else 18f
            art == ArtworkStyle.ECLIPSE -> if (wide) 22f else 20f
            else -> 26f
        }
        outline.rewind()
        outline.addRoundRect(.5f, .5f, w-.5f, h-.5f, radius, radius, Path.Direction.CW)
        if (bg.shader == null || lastArt != art || lastHeight != height) {
            lastArt = art
            lastHeight = height
            bg.shader = LinearGradient(0f,0f,0f,h,palette.top,palette.bottom,Shader.TileMode.CLAMP)
        }
        canvas.drawPath(outline, bg)
        canvas.clipPath(outline)
        when (art) {
            ArtworkStyle.MOONSWELL -> drawWater(canvas, w, h)
            ArtworkStyle.EXPRESSIVE -> {
                // One asymmetric tonal block behind the symbol. This is never a progress meter.
                decoration.style = Paint.Style.FILL
                decoration.color = palette.button.opacity(.09f + .05f * pulse)
                canvas.drawRoundRect(-12f, -5f, 48f, 49f, 23f, 23f, decoration)
            }
            ArtworkStyle.ORBIT -> {
                // The only orbit is drawn by the emblem, leaving the text area uninterrupted.
                decoration.style = Paint.Style.FILL
                decoration.color = palette.glow.opacity(.075f)
                canvas.drawCircle(27f, 26f, 22f, decoration)
            }
            ArtworkStyle.ECLIPSE -> {
                if (pulse > 0f) {
                    decoration.style = Paint.Style.STROKE
                    decoration.strokeWidth = 1f
                    decoration.color = palette.glow.opacity(.45f * pulse)
                    canvas.drawCircle(27f, 26f, 27f - 8f * pulse, decoration)
                }
            }
        }
        decoration.style = Paint.Style.STROKE
        decoration.strokeWidth = 1.6f
        decoration.color = palette.outline.opacity(if (state.phase == PhonePhase.REVIEW) 1f else .68f)
        canvas.drawPath(outline, decoration)
        if (clickArea.isFocused || clickArea.isPressed) {
            decoration.style = Paint.Style.FILL
            decoration.color = palette.text.opacity(.11f)
            canvas.drawRoundRect(3f,3f,w-49f,49f,21f,21f,decoration)
        }
    }

    private fun drawWater(canvas: Canvas, width: Float, height: Float) {
        val moving = state.phase == PhonePhase.ACTIVE
        for (layer in 0..1) {
            wave.rewind()
            for (i in 0..48) {
                val x = width * i / 48f
                val drift = if (layer == 0) angle else -angle
                val y = height - 5.8f + layer*2.4f +
                    1.45f * sin(x * .042f + drift) + .85f * cos(x * .071f - drift)
                if (i == 0) wave.moveTo(0f, y) else wave.lineTo(x,y)
            }
            decoration.style = Paint.Style.STROKE
            decoration.strokeWidth = .96f
            decoration.color = palette.button.opacity(if (moving) .56f else .23f)
            canvas.drawPath(wave, decoration)
            wave.lineTo(width, height)
            wave.lineTo(0f, height)
            wave.close()
            decoration.style = Paint.Style.FILL
            decoration.color = palette.glow.opacity(if (moving) .24f else .09f)
            canvas.drawPath(wave, decoration)
        }
    }
}
