package com.moonswell.app.ui.components

import android.graphics.Canvas
import androidx.core.graphics.withScale
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.moonswell.app.data.ArtworkStyle
import com.moonswell.app.data.ThinkingThumbStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAU = 6.2831855f

/** Painted in dp at the actual track width. The same stop centres drive touch, labels and artwork. */
internal class LevelArtwork {
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val outline = Path()
    private val curve = Path()
    private var w = 0f
    private var h = 0f
    private var dark = false
    private var design: ArtworkStyle? = null
    private var count = 0
    private var p = 0f
    private var x = 0f
    private var r = 0f
    private var press = 0f
    private var angle = 0f
    private lateinit var sky: Shader
    private lateinit var glow: Shader
    private lateinit var disc: Shader
    private lateinit var reflection: Shader

    private fun rgb(hex: Int, alpha: Float = 1f) =
        (hex and 0xffffff) or ((255 * alpha.coerceIn(0f, 1f)).roundToInt() shl 24)

    private fun ink(hex: Int, alpha: Float = 1f, stroke: Float = 0f, effect: Shader? = null) = brush.apply {
        shader = effect
        color = rgb(hex, alpha)
        style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = stroke
    }

    private fun stop(i: Int) = (i + .5f) * w / count
    private fun at(value: Float) = stop(0) + value * (w - 2f * stop(0))
    private fun gradient(a: Int, b: Int, c: Int) = LinearGradient(
        0f, 0f, w * .98f, h * 1.6f, intArrayOf(rgb(a), rgb(b), rgb(c)), null, Shader.TileMode.CLAMP,
    )

    private fun configure(style: ArtworkStyle, width: Float, height: Float, night: Boolean, n: Int) {
        if (design == style && w == width && h == height && night == dark && n == count) return
        design = style
        w = width
        h = height
        count = n
        dark = night
        // Even at eight levels and a 280 dp window the outer two stops retain a complete outline.
        r = min(h * .214f, stop(0) * .76f).coerceAtLeast(.1f)
        sky = when (style) {
            ArtworkStyle.MOONSWELL -> if (dark) gradient(0x08162d,0x133c5a,0x226b7a)
                else gradient(0x142c56,0x285e7f,0x57abab)
            ArtworkStyle.EXPRESSIVE -> if (dark) gradient(0x27223b,0x2d2742,0x282539)
                else gradient(0xf2ecff,0xeae2fc,0xe5eafb)
            ArtworkStyle.ORBIT -> if (dark) gradient(0x161430,0x302354,0x24234c)
                else gradient(0x26204f,0x493975,0x313365)
            ArtworkStyle.ECLIPSE -> if (dark) gradient(0x100f13,0x211a21,0x211b22)
                else gradient(0x201d26,0x35242a,0x28222c)
        }
        val tint = when (style) {
            ArtworkStyle.MOONSWELL -> 0x9cfcf2
            ArtworkStyle.EXPRESSIVE -> 0xab8cf8
            ArtworkStyle.ORBIT -> 0xefadff
            ArtworkStyle.ECLIPSE -> 0xff943b
        }
        // Shaders stay in the local coordinates of the thumb and follow with a canvas translation.
        glow = RadialGradient(0f, 0f, r * 2.75f, intArrayOf(rgb(tint, .87f), rgb(tint, .3f), rgb(tint, 0f)),
            floatArrayOf(0f,.37f,1f), Shader.TileMode.CLAMP)
        disc = LinearGradient(-r, -r, r, r, intArrayOf(rgb(0xfffdee), rgb(0xfff2ca), rgb(0xffd68c)),
            null, Shader.TileMode.CLAMP)
        reflection = LinearGradient(-r*2, 0f, r*2, 0f,
            intArrayOf(rgb(0x92ffff,0f), rgb(0xffefbf,.77f), rgb(0x92ffff,0f)), null, Shader.TileMode.CLAMP)
    }

    fun draw(canvas: Canvas, width: Float, height: Float, density: Float, style: ArtworkStyle,
             thumb: ThinkingThumbStyle, n: Int, value: Float, pressure: Float,
             time: Float, from: Float, isDark: Boolean) {
        if (width <= 0f || height <= 0f || n < 2 || density <= 0f) return
        configure(style, width / density, height / density, isDark, n)
        p = value.coerceIn(0f, 1f)
        x = at(p)
        press = pressure.coerceIn(0f, 1f)
        angle = time * TAU
        canvas.withScale(density, density) {
            drawRect(0f, 0f, w, h, ink(0xffffff, effect = sky))
            when (style) {
                ArtworkStyle.MOONSWELL -> tide(thumb)
                ArtworkStyle.EXPRESSIVE -> expressive()
                ArtworkStyle.ORBIT -> orbit(from.coerceIn(0f, 1f))
                ArtworkStyle.ECLIPSE -> eclipse()
            }
        }
    }

    private fun Canvas.spark(cx: Float, cy: Float, radius: Float, color: Int, alpha: Float = 1f) {
        val k = radius * .18f
        outline.rewind()
        outline.moveTo(cx, cy - radius)
        outline.quadTo(cx + k, cy - k, cx + radius, cy)
        outline.quadTo(cx + k, cy + k, cx, cy + radius)
        outline.quadTo(cx - k, cy + k, cx - radius, cy)
        outline.quadTo(cx - k, cy - k, cx, cy - radius)
        drawPath(outline, ink(color, alpha))
    }

    private fun Canvas.graduations(cy: Float, color: Int) {
        drawLine(stop(0), cy, stop(count - 1), cy, ink(color, .27f, 1.35f))
        drawLine(stop(0), cy, x, cy, ink(color, .84f, 1.75f))
        for (i in 0 until count) {
            val sx = stop(i)
            val opacity = ((abs(sx - x) / r - 1f) * 2.5f).coerceIn(0f, 1f)
            if (opacity > 0f) {
                drawCircle(sx, cy, 3.5f, ink(color, opacity * .76f, 1.1f))
                drawCircle(sx, cy, 2.15f, ink(if (sx < x) color else 0x132740, opacity))
            }
        }
    }

    private fun Canvas.tide(thumb: ThinkingThumbStyle) {
        val y = h * .405f
        for (i in 0 until 14) {
            val sx = ((i * 17 + 5) % 47 + 1f) * w / 49f
            val sy = (.115f + .07f * ((i * 5) % 3)) * h
            if (abs(sx - x) < r * 1.3f) continue
            if (i % 5 == 1) spark(sx, sy, 2.4f, 0xf7f5dd, .87f)
            else drawCircle(sx, sy, .65f + .15f * (i % 3), ink(0xc4f1fb, .52f + .16f * sin(angle + i)))
        }
        graduations(y, 0xc5faff)
        val level = h * (.738f - .073f * p)
        wave(level, 2.5f, angle, 0x70ced1, .52f)
        wave(level + 2.7f, 1.9f, -angle + .8f, if (dark) 0x27688a else 0x3d91b5, 1f)
        wave(level + 6.7f, 2.6f, angle + 2f, if (dark) 0x123b61 else 0x176086, 1f)
        wave(level + 11f, 2.15f, -angle, if (dark) 0x0f2849 else 0x104a75, 1f)
        val local = save()
        translate(x, y)
        val phase = cos(.13f * TAU + .37f * TAU * p)
        val scale = 1f + press * .072f
        scale(scale + press * .036f, scale)
        drawCircle(0f, 0f, r * 2.75f, ink(0, .71f, effect = glow))
        drawCircle(0f, 0f, r + 1.6f, ink(0x0e2b48, .4f))
        drawCircle(0f, 0f, r, ink(0x153556))
        if (thumb == ThinkingThumbStyle.SOLID_ORB) {
            drawCircle(0f, 0f, r*.86f, ink(0, effect = disc))
        } else {
            // The terminator is a projected semicircle. The visible side grows continuously
            // from a crescent through half moon to full moon without swapping assets.
            outline.rewind()
            outline.arcTo(-r,-r,r,r,-90f,180f,true)
            val a = r * phase
            val k = .55228475f
            outline.cubicTo(a*k,r,a,k*r,a,0f)
            outline.cubicTo(a,-k*r,a*k,-r,0f,-r)
            outline.close()
            drawPath(outline, ink(0, effect = disc))
        }
        drawCircle(0f, 0f, r, ink(0xfff5d6, .99f, 1.1f))
        restoreToCount(local)
        val glint = save()
        translate(x, level + 1.4f)
        drawRect(-r*2, 0f, r*2, h - level, ink(0, .45f, effect = reflection))
        for (i in 0 until 7) {
            val t = i / 7f
            val offset = 2.7f * sin(angle + i * 1.8f)
            val length = (1.1f - .78f*t + .15f * cos(angle - i * 2f)) * r
            val sy = (h - level) * t + 1f
            drawLine(offset - length, sy, offset + length, sy, ink(0xfff1c7, .93f - t * .72f, 1.18f))
        }
        restoreToCount(glint)
    }

    private fun Canvas.wave(y: Float, height: Float, phase: Float, color: Int, alpha: Float) {
        curve.rewind()
        for (i in 0..60) {
            val t = i / 60f
            val b = y + height * (.77f * sin(t * TAU * 2 + phase) + .23f * cos(t * TAU * 4 - phase))
            if (i == 0) curve.moveTo(0f, b) else curve.lineTo(w * t, b)
        }
        drawPath(curve, ink(0xc3fffa, .46f * alpha, 1.35f))
        curve.lineTo(w,h)
        curve.lineTo(0f,h)
        curve.close()
        drawPath(curve, ink(color, alpha))
    }

    private fun Canvas.expressive() {
        val active = if (dark) 0xd9c7ff else 0x5836ac
        val quiet = if (dark) 0x514660 else 0xd3c5eb
        val center = h * .5f
        val width = min(17f, r * 1.28f)
        // Round the outer ends only. The small gutters and the pivot mark the discrete levels.
        val margin = r * 1.27f
        for (i in 0 until count) {
            val a = if (i == 0) (stop(i) - margin).coerceAtLeast(1f) else i * w / count + 1.3f
            val b = if (i == count - 1) (stop(i) + margin).coerceAtMost(w-1f) else (i+1) * w / count - 1.3f
            val hi = center - width * .5f
            val lo = center + width * .5f
            val corner = if (i == 0 || i == count - 1) width * .5f else 3f
            drawRoundRect(a, hi, b, lo, corner, corner, ink(quiet))
            if (a < x) {
                val clip = save()
                clipRect(a, hi - 1f, min(x, b), lo + 1f)
                drawRoundRect(a, hi, b, lo, corner, corner, ink(active))
                restoreToCount(clip)
            }
            drawCircle(stop(i), center, 2.25f,
                ink(if (stop(i) < x) (if (dark) 0x34225a else 0xffffff) else active))
        }
        val local = save()
        translate(x,center)
        rotate(p * 84f + press * 13f)
        val radius = min(r * 1.33f, stop(0) * .9f) * (1f + press * .072f)
        // A ten-lobed rosette rounds out while held. The grip stays vertical as the petals turn.
        outline.rewind()
        for (i in 0..120) {
            val t = i * TAU / 120
            val length = radius * (1f - .053f * (1f - press * .82f) * (1f + cos(t * 10f)))
            if (i == 0) outline.moveTo(length, 0f) else outline.lineTo(length * cos(t), length * sin(t))
        }
        outline.close()
        drawPath(outline, ink(if (dark) 0x282039 else 0xf5edff, 1f, 5.2f))
        drawPath(outline, ink(if (dark) 0xe7daff else 0x47249b))
        rotate(-p * 84f - press * 13f)
        drawRoundRect(-2.05f, -radius*.46f, 2.05f, radius*.46f, 2f, 2f,
            ink(if (dark) 0x46298c else 0xffffff))
        restoreToCount(local)
    }

    private fun orbitalY(sx: Float): Float =
        h * (.5f + .125f * sin((sx / w) * TAU + .52f))

    private fun Canvas.orbitalArc(a: Float, b: Float, width: Float, color: Int, alpha: Float) {
        if (abs(b - a) < .1f) return
        curve.rewind()
        curve.moveTo(a, orbitalY(a))
        for (i in 1..64) {
            val sx = a + (b - a) * i / 64f
            curve.lineTo(sx, orbitalY(sx))
        }
        drawPath(curve, ink(color, alpha, width))
    }

    private fun Canvas.orbit(from: Float) {
        val y = orbitalY(x)
        val star = 0xffedac
        val airy = 0xdcbffe
        for (i in 1..23) {
            val sx = w * ((i * 11) % 29) / 29f
            val sy = h * ((i * 7) % 13 + 2) / 17f
            if (abs(sy - orbitalY(sx)) > h * .18f && abs(sx - x) > r) {
                drawCircle(sx, sy, if (i % 3 == 1) 1.12f else .68f, ink(airy, .58f + .17f * cos(angle+i)))
            }
        }
        orbitalArc(0f, w, 1.3f, airy, .55f)
        orbitalArc(stop(0), x, 1.7f, star, .98f)
        val tail = (at(from) - x).coerceIn(-3.25f * r, 3.25f * r)
        if (abs(tail) > r) {
            for (i in 0..6) {
                val t = i / 7f
                orbitalArc(x + tail * t, x + tail * (i+1) / 7f, 6.5f - 5f * t, star, .56f * (1f-t))
            }
        }
        for (i in 0 until count) {
            val sx = stop(i)
            if (abs(x - sx) < r) continue
            drawCircle(sx,orbitalY(sx),3.85f,ink(0x302451))
            drawCircle(sx,orbitalY(sx),3.5f,ink(if (sx < x) star else airy,1f,1.5f))
        }
        val local = save()
        translate(x,y)
        drawCircle(0f,0f,r*2.75f,ink(0,.7f,effect=glow))
        val size = r * (1.04f + press * .13f + .025f * sin(angle))
        val tilt = 5f * sin(angle) + 10f * p
        rotate(-24f)
        drawOval(-size*1.42f, -size*.52f, size*1.42f, size*.52f, ink(0x9080ce, .83f, 1.2f))
        val a = angle
        drawCircle(size * 1.42f * cos(a),size * .52f * sin(a),2.15f,ink(star))
        rotate(24f + tilt)
        spark(0f,0f,size*1.31f,0x37275b)
        spark(0f,0f,size*1.15f,star)
        spark(0f,0f,size*.62f,0xffffff)
        drawCircle(0f,0f,size*.19f,ink(0xd2824b))
        restoreToCount(local)
    }

    private fun Canvas.eclipse() {
        val y = h/2f
        val sun = 0xffbd76
        val local = save()
        translate(x,y)
        val radius = r * (1.06f + .062f * press)
        val pulse = .5f + .5f * cos(angle)
        // Concentric contours fade into the track. All of the highlights belong to one disc.
        for (i in 1..4) {
            drawCircle(0f,0f,radius * (1.55f + .61f*i), ink(sun, .18f - .03f*i,.88f))
        }
        restoreToCount(local)
        graduations(y, sun)
        val thumb = save()
        translate(x,y)
        drawCircle(0f,0f,r*2.75f,ink(0,.66f + .1f*pulse,effect=glow))
        drawCircle(0f,0f,radius + 1.3f,ink(0xffab54))
        drawCircle(0f,0f,radius,ink(0, effect=disc))
        // Increasing occultation ends in an annular eclipse. Rotate the brightest edge with
        // the thumb, while leaving enough contrast to read both end positions at rest.
        rotate(145f + p * 150f)
        val shift = radius * (.43f - .43f * p)
        drawCircle(-shift,0f,radius * .9f,ink(0x15141c))
        drawCircle(-shift,0f,radius * .9f,ink(0x56383c,.64f,.8f))
        val glowSize = radius * (.38f + .13f*pulse)
        spark(radius,0f,glowSize,0xffffef)
        drawCircle(radius,0f,1.8f,ink(0xffffff))
        restoreToCount(thumb)
    }
}
