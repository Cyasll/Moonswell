package com.antigravity.companion.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antigravity.companion.R
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.data.ThinkingThumbStyle
import com.antigravity.companion.data.ThinkingTier
import com.antigravity.companion.ui.i18n.localizedDescription
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val sea = Color(0xFF77D3BE)
private val foam = Color(0xFFDAFBE2)
private val lilac = Color(0xFFBDADD9)
private val pearl = Color(0xFFFFF8DC)
private val settle = CubicBezierEasing(.22f, .80f, .26f, 1f)
private val starPoints = listOf(.12f to .26f, .28f to .17f, .42f to .65f, .56f to .29f, .73f to .43f,
    .08f to .62f, .24f to .52f, .38f to .36f, .51f to .12f, .65f to .72f, .81f to .25f, .90f to .56f)

private fun positionAt(x: Float, width: Int, count: Int): Float =
    ((x / width.coerceAtLeast(1) * count - .5f) / (count - 1)).coerceIn(0f, 1f)

@Composable
fun ThinkingLevelSlider(
    tiers: List<ThinkingTier>,
    selectedTier: ThinkingTier,
    onSelectTier: (ThinkingTier, Int) -> Unit,
    thumbStyle: ThinkingThumbStyle = ThinkingThumbStyle.LUNAR_PHASE,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (tiers.size < 2) return
    val last = tiers.lastIndex
    val selected = tiers.indexOfFirst { it.id == selectedTier.id || it.wireValue.equals(selectedTier.wireValue, true) }.coerceAtLeast(0)
    var drag by remember(tiers) { mutableStateOf<Float?>(null) }
    val active by remember(tiers, selected) { derivedStateOf { drag?.let { (it * last).roundToInt() } ?: selected } }
    val tier = tiers[active]
    val label = tier.localizedLabel()
    val title = tr(R.string.thinking_level_prefix)
    val feedback = rememberHapticTrigger()
    val commit by rememberUpdatedState<(Int) -> Unit> { next ->
        if (next != selected) {
            feedback()
            onSelectTier(tiers[next], next)
        }
    }

    val reduced = LocalAntigravityMotion.current.style == MotionStyle.REDUCED
    val fadeDuration = if (reduced) 0 else 460
    val position = animateFloatAsState(drag ?: selected.toFloat() / last,
        animationSpec = if (drag != null || reduced) snap() else tween(300, easing = settle), label = "moon position")
    val id = tier.id.lowercase()
    val wire = tier.wireValue.lowercase()
    val peak = id == "max" || wire == "max" || active == last && id !in setOf("off", "auto", "low", "medium")
    val extra = peak || id == "xhigh" || wire == "xhigh"
    val high = extra || id == "high" || wire == "high"
    val depth = animateFloatAsState(when { peak -> 1f; extra -> .85f; high -> .63f; id == "medium" -> .30f; else -> .06f },
        tween(fadeDuration), label = "water depth")
    val tide = animateFloatAsState(if (high) 1f else 0f, tween(fadeDuration), label = "currents")
    val ribbon = animateFloatAsState(if (extra) 1f else 0f, tween(fadeDuration), label = "aurora")
    val glints = animateFloatAsState(if (peak) 1f else 0f, tween(fadeDuration), label = "moonlight")
    val moving by remember { derivedStateOf { tide.value > .001f } }
    val clock = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, reduced, lifecycle) {
        if (!moving || reduced) return@LaunchedEffect
        val duration = coroutineContext[MotionDurationScale]
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { duration?.scaleFactor ?: 1f }.collectLatest { scale ->
                if (scale <= 0f) return@collectLatest
                var previous = withFrameNanos { it }
                while (true) withFrameNanos { now ->
                    // Slow ambient currents move less than a pixel per tick at phone widths.
                    // Dragging and the snap animation keep the display's full frame cadence.
                    val elapsed = now - previous
                    if (elapsed >= 30_000_000L) {
                        clock.floatValue = (clock.floatValue + elapsed.coerceAtMost(120_000_000L) / (7_800_000_000f * scale)) % 1f
                        previous = now
                    }
                }
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = scheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("$title · $label", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    if (!compact) Text(tier.localizedDescription(), style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                    Text(tier.wireValue, Modifier.widthIn(max = 110.dp).padding(horizontal = 8.dp, vertical = 3.dp),
                        color = scheme.onSecondaryContainer, style = MaterialTheme.typography.labelSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.fillMaxWidth().height(if (compact) 48.dp else 60.dp).clip(CircleShape)
                .semantics {
                    contentDescription = title
                    stateDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(active.toFloat(), 0f..last.toFloat(), last - 1)
                    setProgress { value -> commit(value.roundToInt().coerceIn(0, last)); true }
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val next = when (event.key) {
                        Key.DirectionLeft, Key.DirectionDown -> active - 1
                        Key.DirectionRight, Key.DirectionUp -> active + 1
                        Key.MoveHome -> 0
                        Key.MoveEnd -> last
                        else -> return@onKeyEvent false
                    }
                    commit(next.coerceIn(0, last))
                    true
                }
                .focusable()
                .pointerInput(tiers) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        var sliding = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                val dx = abs(change.position.x - down.position.x)
                                val dy = abs(change.position.y - down.position.y)
                                if (!sliding && dy > slop && dy > dx) break
                                if (dx > slop) sliding = true
                                val value = positionAt(change.position.x, size.width, tiers.size)
                                if (!change.pressed) {
                                    change.consume()
                                    commit((value * last).roundToInt())
                                    break
                                }
                                if (sliding) {
                                    drag = value
                                    change.consume()
                                }
                            }
                        } finally {
                            drag = null
                        }
                    }
                }) {
                val layer = Modifier.matchParentSize()
                Canvas(layer) {
                    drawRect(Brush.linearGradient(listOf(
                        lerp(Color(0xFF294A51), Color(0xFF102F40), depth.value),
                        lerp(Color(0xFF17343E), Color(0xFF292F54), depth.value)), Offset.Zero, Offset(size.width, size.height)))
                    drawRect(Color(0xFF438E8E).copy(alpha = .12f + .22f * depth.value))
                }
                for (band in TideBand.entries) {
                    TideArtwork(layer, band, clock, depth, tide, ribbon, glints)
                }
                Box(layer.graphicsLayer {
                    alpha = .13f * glints.value
                    translationX = size.width * (clock.floatValue * 1.65f - .82f)
                }.drawWithCache {
                    val sheen = Brush.linearGradient(listOf(Color.Transparent, foam, Color.Transparent),
                        Offset(size.width * .38f, size.height), Offset(size.width * .62f, 0f))
                    onDrawBehind { drawRect(sheen) }
                })
                Canvas(layer.graphicsLayer()) {
                    drawControls(tiers.size, position.value, depth.value, thumbStyle, compact)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                tiers.forEachIndexed { index, item ->
                    val current = active == index
                    Box(Modifier.weight(1f).clip(CircleShape).bouncyClickable(pressedScale = .96f) { commit(index) }
                        .padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                        Text(item.localizedLabel(), style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            color = if (current) scheme.primary else scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private enum class TideBand { FAR, AURORA, NEAR, FILAMENTS, STARS, PEAK_STARS }

/** Rasterize each band once per size. During idle motion only layer transforms and opacity change. */
@Composable
private fun TideArtwork(
    modifier: Modifier, band: TideBand, clock: FloatState, depth: State<Float>, tide: State<Float>,
    ribbon: State<Float>, peak: State<Float>,
) {
    Box(modifier.graphicsLayer {
        val phase = clock.floatValue * (2 * PI).toFloat()
        val drift = sin(phase)
        val isStars = band == TideBand.STARS || band == TideBand.PEAK_STARS
        val direction = when (band) { TideBand.FAR, TideBand.FILAMENTS, TideBand.STARS -> 1f; else -> -1f }
        scaleX = if (isStars) 1f else 1.09f
        translationX = direction * drift * tide.value * size.width * (if (isStars) .008f else .038f)
        translationY = if (isStars) cos(phase) * 1.dp.toPx() else 0f
        alpha = when (band) {
            TideBand.FAR -> .23f + .63f * depth.value
            TideBand.NEAR -> .32f + .67f * depth.value
            TideBand.AURORA -> .78f * ribbon.value
            TideBand.FILAMENTS -> .65f * peak.value
            TideBand.STARS -> ribbon.value * (.72f + .22f * drift)
            TideBand.PEAK_STARS -> peak.value * (.73f - .20f * drift)
        }
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.drawWithCache {
        val bitmap = ImageBitmap(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
        CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bitmap), size) {
            fun wave(y: Float, amp: Float, frequency: Float, phase: Float, color: Color, fill: Boolean = true) {
                val path = Path()
                for (i in 0..48) {
                    val u = i / 48f
                    val v = y + amp * sin(u * frequency + phase) + .035f * sin(u * 11f - phase)
                    if (i == 0) path.moveTo(0f, size.height * v) else path.lineTo(size.width * u, size.height * v)
                }
                if (fill) {
                    val water = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                    drawPath(water, Brush.verticalGradient(listOf(color.copy(alpha = .70f), color.copy(alpha = .43f))))
                }
                drawPath(path, if (fill) lerp(color, foam, .6f) else color,
                    style = Stroke(if (fill) 1.15.dp.toPx() else .8.dp.toPx(), join = StrokeJoin.Round))
            }
            when (band) {
                TideBand.FAR -> wave(.49f, .15f, 8.6f, .8f, Color(0xFF7FCACD))
                TideBand.AURORA -> wave(.43f, .20f, 7.9f, 2.3f, lilac)
                TideBand.NEAR -> wave(.67f, .15f, 7.4f, 1.3f, sea)
                TideBand.FILAMENTS -> {
                    wave(.63f, .12f, 10.5f, -.4f, foam, false)
                    wave(.70f, .10f, 8.9f, .8f, sea, false)
                }
                TideBand.STARS, TideBand.PEAK_STARS -> starPoints.forEachIndexed { i, (x, y) ->
                    if ((i < 5) == (band == TideBand.STARS)) {
                        val center = Offset(size.width * x, size.height * y)
                        drawCircle(foam, (if (i % 3 == 0) 1.05.dp else .75.dp).toPx(), center)
                        if (i % 4 == 1) {
                            drawLine(foam, center - Offset(2.4.dp.toPx(), 0f), center + Offset(2.4.dp.toPx(), 0f), .65.dp.toPx())
                            drawLine(foam, center - Offset(0f, 2.2.dp.toPx()), center + Offset(0f, 2.2.dp.toPx()), .65.dp.toPx())
                        }
                    }
                }
            }
        }
        bitmap.prepareToDraw()
        onDrawBehind { drawImage(bitmap) }
    })
}

private fun DrawScope.drawControls(count: Int, position: Float, depth: Float, thumbStyle: ThinkingThumbStyle, compact: Boolean) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val inset = .5f / count
    val x = inset + position * (1f - 2f * inset)
    val finish = ((position - .78f) / .22f).coerceIn(0f, 1f)
    val solid = (x - .12f + (.12f + inset) * finish).coerceIn(0f, 1f)
    val tail = (x + .19f).coerceAtMost(1f)
    fun wet(at: Float) = if (at <= solid) 1f else ((tail - at) / (tail - solid).coerceAtLeast(.001f)).coerceIn(0f, 1f)
    if (solid < .999f) {
        val dry = lerp(Color(0xFF1B3841), Color(0xFF293352), depth)
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, solid to Color.Transparent, tail to dry, 1f to dry))
    }
    for (i in 0 until count) {
        val center = Offset(w * (i + .5f) / count, h * .5f)
        drawCircle(foam.copy(alpha = .28f + .40f * wet(center.x / w)), 1.55.dp.toPx(), center)
    }
    val center = Offset(w * x, h * .5f)
    val radius = minOf((if (compact) 15.dp else 18.dp).toPx(), w / count * .46f)
    drawCircle(Color.Black.copy(alpha = .22f), radius, center + Offset(0f, 1.5.dp.toPx()))
    drawCircle(Brush.linearGradient(listOf(Color(0xFF437C80), Color(0xFF153940)),
        center - Offset(radius, radius), center + Offset(radius, radius)), radius, center)
    drawCircle(foam.copy(alpha = .83f), radius - .5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
    val moon = radius * .69f
    drawCircle(Brush.linearGradient(listOf(pearl, foam, sea), center - Offset(moon, moon), center + Offset(moon, moon)), moon, center)
    if (thumbStyle == ThinkingThumbStyle.LUNAR_PHASE) {
        val disc = Path().apply { addOval(Rect(center, moon)) }
        clipPath(disc) { drawCircle(Color(0xFF245357), moon, center - Offset(moon * (.24f + 1.85f * position), moon * .13f)) }
    }
    drawRoundRect(Brush.verticalGradient(listOf(foam.copy(alpha = .56f), sea.copy(alpha = .14f), Color(0x99072235))),
        topLeft = Offset(.5.dp.toPx(), .5.dp.toPx()), size = Size(w - 1.dp.toPx(), h - 1.dp.toPx()),
        cornerRadius = CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
}
