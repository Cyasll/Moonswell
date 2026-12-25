package com.moonswell.app.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import com.moonswell.app.data.ArtworkStyle
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.moonswell.app.R
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.data.ThinkingThumbStyle
import com.moonswell.app.data.ThinkingTier
import com.moonswell.app.ui.i18n.localizedDescription
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

private val settle = CubicBezierEasing(.22f, .80f, .26f, 1f)

private fun positionAt(x: Float, width: Int, count: Int): Float =
    ((x / width.coerceAtLeast(1) * count - .5f) / (count - 1)).coerceIn(0f, 1f)

@Composable
fun ThinkingLevelSlider(
    tiers: List<ThinkingTier>,
    selectedTier: ThinkingTier,
    onSelectTier: (ThinkingTier, Int) -> Unit,
    modifier: Modifier = Modifier,
    thumbStyle: ThinkingThumbStyle = ThinkingThumbStyle.LUNAR_PHASE,
    compact: Boolean = false,
    style: ArtworkStyle = ArtworkStyle.MOONSWELL,
    animateAtRest: Boolean = true,
) {
    if (tiers.size < 2) {
        val reason = if (tiers.isEmpty()) tr(R.string.slider_single)
            else tr(R.string.slider_fixed, tiers.first().localizedLabel())
        Text(reason, modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val last = tiers.lastIndex
    val selected = tiers.indexOfFirst { it.id == selectedTier.id || it.wireValue.equals(selectedTier.wireValue, true) }.coerceAtLeast(0)
    var pressing by remember(tiers, style) { mutableStateOf(false) }
    var drag by remember(tiers, style) { mutableStateOf<Float?>(null) }
    val active by remember(tiers, selected, style) { derivedStateOf { drag?.let { (it * last).roundToInt() } ?: selected } }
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

    val reduced = LocalMoonswellMotion.current.style == MotionStyle.REDUCED
    val target = drag ?: (selected.toFloat() / last)
    val position = animateFloatAsState(target, animationSpec = when {
        drag != null || reduced -> snap()
        style == ArtworkStyle.EXPRESSIVE -> spring(dampingRatio = .68f, stiffness = 520f)
        else -> tween(270, easing = settle)
    }, label = "slider position")
    val pressure = animateFloatAsState(if (pressing) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(100), label = "thumb pressure")
    val trail = animateFloatAsState(target,
        animationSpec = if (reduced || style != ArtworkStyle.ORBIT) snap() else tween(310, easing = settle),
        label = "orbit trail")
    var visible by remember { mutableStateOf(false) }
    val moving = style != ArtworkStyle.EXPRESSIVE && visible && (animateAtRest || drag != null) &&
        allowAmbientMotion()
    val artwork = remember { LevelArtwork() }
    val clock = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, reduced, lifecycle) {
        if (!moving || reduced) return@LaunchedEffect
        val duration = coroutineContext[MotionDurationScale]
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { duration?.scaleFactor ?: 1f }.collectLatest { scale ->
                if (scale <= 0f) return@collectLatest
                var previous = withFrameNanos { it }
                while (true) withFrameNanos { now ->
                    // Slow ambient currents move less than a pixel per tick at phone widths.
                    // Dragging and the snap animation keep the display's full frame cadence.
                    val elapsed = now - previous
                    if (elapsed >= 40_000_000L) {
                        clock.floatValue = (clock.floatValue + elapsed.coerceAtMost(120_000_000L) / (7_800_000_000f * scale)) % 1f
                        previous = now
                    }
                }
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < .42f
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                val budget = tier.wireValue.startsWith("budget:", ignoreCase = true)
                Text(if (budget) tier.localizedDescription() else label,
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, color = scheme.primary, textAlign = TextAlign.End)
            }
            Box(Modifier.fillMaxWidth().height(if (compact) 56.dp else 74.dp)
                .clip(MaterialTheme.shapes.medium)
                .semantics {
                    contentDescription = title
                    stateDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(active.toFloat(), 0f..last.toFloat(), last - 1)
                    setProgress { value ->
                        if (!value.isFinite()) return@setProgress false
                        val next = value.roundToInt().coerceIn(0, last)
                        if (next == selected) return@setProgress false
                        commit(next)
                        true
                    }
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
                .pointerInput(tiers, style) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        var sliding = false
                        pressing = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                                if (change.isConsumed || change.position.y !in -slop..size.height + slop) break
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
                            pressing = false
                            drag = null
                        }
                    }
                }) {
                Canvas(Modifier.matchParentSize()
                    .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
                    .graphicsLayer {
                        // Keep inactive preview art in its own small layer. Replaying every ray
                        // and gradient whenever a neighbouring card ticks can dominate GPU work.
                        compositingStrategy = if (!animateAtRest && style != ArtworkStyle.EXPRESSIVE)
                            CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    }) {
                    drawIntoCanvas { canvas ->
                        artwork.draw(canvas.nativeCanvas, size.width, size.height, density, style, thumbStyle,
                            tiers.size, drag ?: position.value, pressure.value, if (reduced) 0f else clock.floatValue,
                            trail.value, dark)
                    }
                }
            }
            TierLabels(tiers, active, commit)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierLabels(tiers: List<ThinkingTier>, active: Int, commit: (Int) -> Unit) {
    val labels = tiers.map { it.localizedLabel() }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val measure = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val unit = maxWidth / tiers.size
        val compact = unit < 48.dp || labels.any { text ->
            with(density) { measure.measure(text, style.copy(fontWeight = FontWeight.Bold)).size.width.toDp() } > unit - 4.dp
        }
        val item: @Composable (Int, Modifier) -> Unit = { index, modifier ->
            val current = active == index
            Surface(
                modifier = modifier.semantics { selected = current; role = Role.RadioButton }
                    .bouncyClickable(focusShape = MaterialTheme.shapes.small, withHaptic = false) { commit(index) }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                color = if (current) colors.primaryContainer else Color.Transparent,
                shape = MaterialTheme.shapes.small,
            ) {
                Box(Modifier.padding(horizontal = if (compact) 9.dp else 1.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text(labels[index], style = style, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                }
            }
        }
        if (compact) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                tiers.indices.forEach { item(it, Modifier) }
            }
        } else {
            Row(Modifier.fillMaxWidth()) { tiers.indices.forEach { item(it, Modifier.weight(1f)) } }
        }
    }
}
