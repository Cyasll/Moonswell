package com.moonswell.app.system

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.moonswell.app.data.ArtworkStyle
import com.moonswell.app.data.PhoneCursorStyle
import com.moonswell.app.data.VisualBrandingConfig
import kotlin.math.*

internal enum class PhonePhase { ACTIVE, REVIEW, WAITING, PAUSED, HANDOFF, FEEDBACK, DONE }

internal data class PhonePalette(
    val top: Int, val bottom: Int, val text: Int, val subtle: Int,
    val button: Int, val onButton: Int, val outline: Int, val stop: Int,
    val lead: Int, val glow: Int,
) {
    companion object {
        private val moon = PhonePalette(0xff092d48.toInt(), 0xff0c4a5a.toInt(), 0xfff3feff.toInt(),
            0xffbce3ee.toInt(), 0xff6cead9.toInt(), 0xff003932.toInt(), 0xff526f86.toInt(),
            0xffffa4a0.toInt(), 0xff05a7fe.toInt(), 0xff31f6db.toInt())
        private val expressive = PhonePalette(0xfff6f0ff.toInt(), 0xffe6dfff.toInt(), 0xff291d53.toInt(),
            0xff4a3b70.toInt(), 0xff5836ac.toInt(), Color.WHITE, 0xffb09bd9.toInt(),
            0xffa92040.toInt(), 0xff7352e9.toInt(), 0xffbea5ff.toInt())
        private val orbit = PhonePalette(0xff342350.toInt(), 0xff271947.toInt(), 0xfff9f2ff.toInt(),
            0xffd9c8f8.toInt(), 0xffe2bfff.toInt(), 0xff321553.toInt(), 0xff875cb6.toInt(),
            0xffffb9d2.toInt(), 0xff9256fe.toInt(), 0xffffbaf9.toInt())
        private val eclipse = PhonePalette(0xff151211.toInt(), 0xff251e19.toInt(), 0xfffff8e8.toInt(),
            0xffe7d3bc.toInt(), 0xffffda90.toInt(), 0xff321f07.toInt(), 0xff6b5036.toInt(),
            0xffffa88b.toInt(), 0xfff89e30.toInt(), 0xffffe5a6.toInt())
        fun of(style: ArtworkStyle) = when (style) {
            ArtworkStyle.MOONSWELL -> moon
            ArtworkStyle.EXPRESSIVE -> expressive
            ArtworkStyle.ORBIT -> orbit
            ArtworkStyle.ECLIPSE -> eclipse
        }
    }
}

internal fun Context.px(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()
internal fun Int.opacity(amount: Float) = ColorUtils.setAlphaComponent(this, (255f * amount.coerceIn(0f, 1f)).roundToInt())

/** Draw the actual pointer and the companion status symbol from the same palette. Pointer tips
 * are at (5,3) for a directional pointer and (24,24) for a centred reticle. */
internal class PhoneGlyph {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val flower = Path().apply {
        for (i in 0..120) {
            val angle = 2f * PI.toFloat() * i / 120f
            val radius = 18.1f - 1.8f * cos(angle * 10f)
            if (i == 0) moveTo(radius, 0f) else lineTo(radius * cos(angle), radius * sin(angle))
        }
        close()
    }
    private val drop = Path().apply {
        moveTo(5f,3f)
        cubicTo(12f,6f,26f,10f,34f,15.5f)
        cubicTo(47f,24f,40f,43f,25f,42f)
        cubicTo(12f,41f,11f,26f,5f,3f)
        close()
    }
    private val arrow = Path().apply {
        moveTo(5f,3f)
        lineTo(42f,18f)
        quadTo(44f,20f,41f,21.5f)
        lineTo(28f,26f)
        lineTo(22f,40f)
        quadTo(20f,43f,18f,40f)
        close()
    }
    private val ocean = LinearGradient(9f,6f,35f,41f,0xff58e5df.toInt(),0xff103768.toInt(),Shader.TileMode.CLAMP)
    private val corona = RadialGradient(24f,24f,23f,
        intArrayOf(0xffe98331.toInt(),0xbaf09945.toInt(),0x00ffaf32),null,Shader.TileMode.CLAMP)

    private fun ink(value: Int, stroke: Float = 0f, shader: Shader? = null): Paint = brush.apply {
        this.shader = shader
        color = value
        style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = stroke
    }

    private fun Canvas.spark(x: Float, y: Float, r: Float, color: Int) {
        val k = r * .16f
        path.rewind()
        path.moveTo(x, y - r)
        path.quadTo(x+k, y-k, x+r, y)
        path.quadTo(x+k, y+k, x, y+r)
        path.quadTo(x-k, y+k, x-r, y)
        path.quadTo(x-k, y-k, x, y-r)
        drawPath(path, ink(color))
    }

    private fun Canvas.crescent(x: Float, y: Float, r: Float) {
        path.rewind()
        path.arcTo(x-r,y-r,x+r,y+r,6f,263f,true)
        path.cubicTo(x-r*.23f,y-r*.36f,x+r*.31f,y+r*.26f,x+r,y+.10f*r)
        path.close()
        drawPath(path, ink(0xffffefbe.toInt()))
    }

    private fun Canvas.outlined(shape: Path, color: Int, shader: Shader? = null) {
        drawPath(shape, ink(0x80112243.toInt(), 5f))
        drawPath(shape, ink(Color.WHITE, 3f))
        drawPath(shape, ink(color, shader = shader))
    }

    fun paint(
        c: Canvas, style: ArtworkStyle, pointer: Boolean, phase: PhonePhase = PhonePhase.ACTIVE,
        time: Float = 0f, change: Float = 0f,
    ) = with(c) {
        val animated = phase == PhonePhase.ACTIVE
        val review = phase == PhonePhase.REVIEW || phase == PhonePhase.WAITING
        val paused = phase == PhonePhase.PAUSED || phase == PhonePhase.HANDOFF
        val gold = 0xffffdf96.toInt()
        when (style) {
            ArtworkStyle.MOONSWELL -> {
                if (pointer) {
                    outlined(drop, Color.WHITE, ocean)
                    crescent(26f,26f,9f)
                    spark(31f,21f,3.1f,Color.WHITE)
                } else {
                    drawCircle(24f,24f,21f,ink(0x354cd9cf))
                    crescent(23f,20.5f,12.5f)
                    spark(31f,13f,3.8f,Color.WHITE)
                    for (i in 0..1) {
                        val y = 33f + i * 4f
                        val swing = if (animated) sin(time+i) * 1.6f else 0f
                        path.rewind()
                        path.moveTo(7f+3f*i,y)
                        path.cubicTo(16f,y-7f+swing,27f,y+7f+swing,41f-3f*i,y-2f)
                        drawPath(path,ink(if (i == 0) 0xff98fff1.toInt() else 0xff57c7dc.toInt(),2.6f))
                    }
                }
            }
            ArtworkStyle.EXPRESSIVE -> {
                if (pointer) {
                    outlined(arrow,0xff5830c2.toInt())
                    withTranslation(20f,18f) { withScale(.32f,.32f) { drawPath(flower,ink(Color.WHITE)) } }
                } else {
                    val saved = save()
                    translate(24f,24f)
                    rotate(change * 42f + if (review) 18f else 0f)
                    drawPath(flower,ink(if (review) 0xff8b4600.toInt() else 0xff5535ac.toInt()))
                    rotate(-change * 42f - if (review) 18f else 0f)
                    if (review || paused) {
                        drawRoundRect(-5f,-8f,-1f,8f,2f,2f,ink(Color.WHITE))
                        drawRoundRect(1f,-8f,5f,8f,2f,2f,ink(Color.WHITE))
                    } else spark(0f,0f,11f,Color.WHITE)
                    restoreToCount(saved)
                }
            }
            ArtworkStyle.ORBIT -> {
                if (pointer) {
                    drawCircle(24f,24f,16f,ink(Color.WHITE,4.2f))
                    drawCircle(24f,24f,16f,ink(0xff502c85.toInt(),2.6f))
                }
                val saved = save()
                rotate(-29f,24f,24f)
                val track = if (pointer) 0xff5c398e.toInt() else 0xffd9baff.toInt()
                drawOval(1.8f,15f,46.2f,33f,ink(track,2.05f))
                val theta = if (animated) time else .72f
                val sx = 24f+22.2f*cos(theta)
                val sy = 24f+9f*sin(theta)
                drawCircle(sx,sy,4.1f,ink(track))
                drawCircle(sx,sy,2.9f,ink(gold))
                restoreToCount(saved)
                spark(24f,24f,16f,0xff49336d.toInt())
                spark(24f,24f,12f,gold)
                drawCircle(24f,24f,2.8f,ink(Color.WHITE))
            }
            ArtworkStyle.ECLIPSE -> {
                drawCircle(24f,24f,23f,ink(Color.WHITE,shader=corona))
                if (pointer) drawCircle(24f,24f,16f,ink(0xff302424.toInt(),4f))
                drawCircle(24f,24f,16f,ink(gold))
                drawCircle(22.6f,25.2f,14f,ink(0xff1f1820.toInt()))
                if (pointer) drawCircle(24f,24f,2.9f,ink(gold))
                if (change > 0f) drawCircle(24f,24f,22f-4f*change,ink(gold.opacity(.6f*change),1.7f))
                spark(35f,12f,5f+change*2f,Color.WHITE)
            }
        }
    }
}

/** One cached coverage mask and one moving shader. No blur of the app underneath. */
internal class PhoneRim(private val density: Float) {
    private val outline = Path()
    private val transform = Matrix()
    private val sweep = SweepGradient(0f, 0f, intArrayOf(
        0xff7197ef.toInt(), 0xff55b7e5.toInt(), 0xff67cbbc.toInt(),
        0xff65a8ee.toInt(), 0xff9482df.toInt(), 0xffd58bc6.toInt(),
        0xff9788e5.toInt(), 0xff7197ef.toInt(),
    ), null)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var cx = 0f
    private var cy = 0f
    private var elapsed = 0L
    private var previous = 0L

    fun bounds(width: Float, height: Float, corners: FloatArray) {
        outline.rewind()
        if (width <= 0f || height <= 0f) return
        cx = width / 2f
        cy = height / 2f
        val radii = FloatArray(4) { corners[it].coerceIn(0f, min(cx, cy)) }
        outline.fillType = Path.FillType.EVEN_ODD
        outline.addRoundRect(0f, 0f, width, height, FloatArray(8) { radii[it / 2] }, Path.Direction.CW)
        // Restrict shading to the narrow perimeter, including on large tablets.
        val inset = RimProfile.DEPTH + 1f
        if (min(cx, cy) > inset) {
            outline.addRoundRect(inset, inset, width - inset, height - inset,
                FloatArray(8) { (radii[it / 2] - inset).coerceAtLeast(0f) }, Path.Direction.CW)
        }
        // A nested BitmapShader can ignore Paint filtering. Sample the fade at physical
        // pixel centres so high-density screens do not acquire one flat band per dp.
        // Cap the cached ALPHA_8 texture on oversized external displays.
        val samples = min(density, sqrt(4_194_304f / (width * height)))
        val mask = createBitmap((width * samples).roundToInt().coerceAtLeast(1),
            (height * samples).roundToInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
        mask.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(
            RimProfile.mask(mask.width, mask.height, mask.rowBytes, radii, samples)))
        val fade = BitmapShader(mask, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        fade.setLocalMatrix(Matrix().apply { setScale(width / mask.width, height / mask.height) })
        paint.shader = ComposeShader(sweep, fade, PorterDuff.Mode.DST_IN)
    }

    fun paint(canvas: Canvas, phase: PhonePhase, now: Long, still: Boolean, dark: Boolean) {
        if (outline.isEmpty) return
        val moving = !still && phase == PhonePhase.ACTIVE
        if (moving && previous != 0L) elapsed += (now - previous).coerceIn(0L, 120L)
        previous = if (moving) now else 0L
        transform.setRotate((elapsed % 30000L) * .012f)
        transform.postScale(cx, cy)
        transform.postTranslate(cx, cy)
        sweep.setLocalMatrix(transform)
        paint.alpha = when (phase) {
            PhonePhase.ACTIVE -> ((if (dark) 157 else 191) * RimProfile.pulse(elapsed)).roundToInt()
            PhonePhase.HANDOFF, PhonePhase.PAUSED -> 55
            else -> 109
        }
        canvas.drawPath(outline, paint)
    }
}

/** Rendering only. The settings preview cannot resolve an approval, inject a gesture or start a service. */
internal class PhoneStage(context: Context) : View(context) {
    private val glyph = PhoneGlyph()
    private val d = resources.displayMetrics.density
    private val rim = PhoneRim(d)
    private var radii = FloatArray(4) { 32f }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dest = RectF()
    private var visual = VisualBrandingConfig()
    private var bitmap: Bitmap? = null
    private var reduced = false
    private var active = false
    private var sx = 0f
    private var sy = 0f
    private var ex = 0f
    private var ey = 0f
    private var down = 0L
    private var duration = 0L
    private var swipe = false
    var phase = PhonePhase.ACTIVE
        set(value) {
            if (value != field) {
                field = value
                if (value == PhonePhase.PAUSED || value == PhonePhase.HANDOFF || value == PhonePhase.WAITING) active = false
                invalidate()
            }
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
    }

    fun configure(value: VisualBrandingConfig, reduceMotion: Boolean) {
        reduced = reduceMotion
        if (value.phoneCursorStyle == PhoneCursorStyle.CUSTOM_ICON &&
            (visual.customCursorPath != value.customCursorPath || visual.customCursorRevision != value.customCursorRevision ||
                bitmap == null)) bitmap = PersonalizationStorage.loadCursorBitmap(value.customCursorPath)
        if (value.phoneCursorStyle != PhoneCursorStyle.CUSTOM_ICON) bitmap = null
        visual = value
        invalidate()
    }

    fun corners(dp: FloatArray) {
        if (radii.contentEquals(dp)) return
        radii = dp
        rim.bounds(width/d,height/d,radii)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        rim.bounds(w/d, h/d, radii)
    }

    fun tap(x: Float, y: Float) {
        sx = if (active) ex else (x/d + 54f).coerceAtMost(width/d)
        sy = if (active) ey else (y/d + 75f).coerceAtMost(height/d)
        ex = x/d
        ey = y/d
        active = true
        swipe = false
        down = SystemClock.uptimeMillis()
        duration = 265L
        invalidate()
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        sx = x1/d
        sy = y1/d
        ex = x2/d
        ey = y2/d
        swipe = true
        active = true
        down = SystemClock.uptimeMillis() + 110L
        duration = ms.coerceAtLeast(1L)
        invalidate()
    }

    private fun pointer(c: Canvas, now: Long, still: Boolean) {
        val time = now - down
        val value = if (still) 1f else (time.toFloat()/duration).coerceIn(0f,1f)
        val step = if (swipe) value else value*value*(3f-2*value)
        fun x(f: Float) = sx + (ex-sx)*f + if (swipe) 0f else 32f*f*(1f-f)
        fun y(f: Float) = sy + (ey-sy)*f - if (swipe) 0f else 59f*f*(1f-f)
        val pointX = x(step)
        val pointY = y(step)
        val age = ((time-duration)/450f).coerceIn(0f,1f)
        val color = PhonePalette.of(visual.cursorArt).lead
        paint.style = Paint.Style.FILL
        if (!still && value < 1f) {
            for (i in 1..9) {
                val f = (step - i*.026f).coerceAtLeast(0f)
                paint.color = color.opacity((10-i)*.056f)
                c.drawCircle(x(f),y(f),5.4f-i*.45f,paint)
            }
        }
        if (!still && time in duration..duration+449) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.55f
            paint.color = color.opacity(1-age)
            c.drawCircle(pointX,pointY,5f + 26f*age,paint)
            paint.color = Color.WHITE.opacity(1-age)
            c.drawCircle(pointX,pointY,2f + 18f*age,paint)
        }
        paint.style = Paint.Style.FILL
        c.withTranslation(pointX, pointY) {
            val scale = if (still) 1f else 1f - .17f * sin(PI * age).toFloat()
            c.scale(scale,scale)
            val custom = bitmap
            if (visual.phoneCursorStyle == PhoneCursorStyle.CUSTOM_ICON && custom != null && !custom.isRecycled) {
                val left = -32f*visual.customCursorHotspotX.coerceIn(0f,1f)
                val top = -32f*visual.customCursorHotspotY.coerceIn(0f,1f)
                dest.set(left,top,left+32f,top+32f)
                paint.color = Color.WHITE
                c.drawBitmap(custom,null,dest,paint)
            } else if (visual.phoneCursorStyle == PhoneCursorStyle.LUMINOUS_ORB) {
                paint.color = 0x6638c6ed
                c.drawCircle(0f,0f,17f,paint)
                paint.color = Color.WHITE
                c.drawCircle(0f,0f,11f,paint)
                paint.color = 0xff35a6d1.toInt()
                c.drawCircle(0f,0f,8f,paint)
            } else {
                val crest = visual.phoneCursorStyle == PhoneCursorStyle.MOONSWELL_CREST
                val art = if (crest) ArtworkStyle.MOONSWELL else visual.cursorArt
                val tip = !crest && (art == ArtworkStyle.MOONSWELL || art == ArtworkStyle.EXPRESSIVE)
                c.scale(.86f,.86f)
                c.translate(if (tip) -5f else -24f, if (tip) -3f else -24f)
                for (i in 0..3) {
                    paint.color = color.opacity(.07f)
                    c.drawCircle(24f,24f,19f+3f*i,paint)
                }
                glyph.paint(c,art,!crest)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val still = reduced || !ValueAnimator.areAnimatorsEnabled()
        canvas.withScale(d, d) {
            rim.paint(this, phase, now, still, resources.configuration.isNightModeActive)
            if (active && (phase == PhonePhase.ACTIVE || phase == PhonePhase.REVIEW)) {
                pointer(this, now, still || phase != PhonePhase.ACTIVE)
            }
        }
        if (!still && isShown && windowVisibility == VISIBLE && phase == PhonePhase.ACTIVE) {
            if (active && now < down+duration+450) postInvalidateOnAnimation()
            else postInvalidateDelayed(64L)
        }
    }
}
