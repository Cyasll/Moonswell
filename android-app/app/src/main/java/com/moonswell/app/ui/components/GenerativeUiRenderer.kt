package com.moonswell.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.MotionTiming
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.ui.i18n.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Track A Native Jetpack Compose Generative UI Renderer:
 * Zero-latency, Material 3 theme-cohesive interactive charts (Line/Bar/Donut/KPI/Timeline/Progress)
 * and native 60fps interactive Physics Lab simulations (Uniform Acceleration Cart, Projectile, Pendulum, Wave).
 */
@Composable
fun GenerativeUiCard(
    widget: GenerativeUiWidget,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = remember(scheme.primary, scheme.tertiary, scheme.secondary) {
        listOf(
            scheme.primary,
            Color(0xFF10B981),
            Color(0xFFF59E0B),
            Color(0xFFEC4899),
            Color(0xFF8B5CF6),
            scheme.tertiary,
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Crisp Native Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (widget is GenerativeUiWidget.PhysicsSim) Icons.Rounded.Science else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = widget.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (widget.subtitle.isNotBlank()) {
                        Text(
                            text = widget.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = if (widget is GenerativeUiWidget.PhysicsSim) tr(R.string.genui_physics_badge) else tr(R.string.genui_chart_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            when (widget) {
                is GenerativeUiWidget.LineChart -> NativeLineChartContent(widget, palette)
                is GenerativeUiWidget.BarChart -> NativeBarChartContent(widget, palette)
                is GenerativeUiWidget.DonutChart -> NativeDonutChartContent(widget, palette)
                is GenerativeUiWidget.MetricGrid -> NativeMetricGridContent(widget)
                is GenerativeUiWidget.Timeline -> NativeTimelineContent(widget)
                is GenerativeUiWidget.ProgressList -> NativeProgressListContent(widget, palette)
                is GenerativeUiWidget.PhysicsSim -> NativePhysicsSimContent(widget)
            }
        }
    }
}

@Composable
fun GenerativeUiStreamingSkeleton(
    isCanvas: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = if (isCanvas) tr(R.string.genui_building_canvas) else tr(R.string.genui_building_native),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                )
                Text(
                    text = tr(R.string.genui_auto_expand_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 1. Native Interactive Line / Area Chart
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeLineChartContent(
    chart: GenerativeUiWidget.LineChart,
    palette: List<Color>,
) {
    val scheme = MaterialTheme.colorScheme
    var revealTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(chart) { revealTarget = 1f }
    val reveal by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = tween(if (allowAmbientMotion()) MotionTiming.EXPAND else 0, easing = FastOutSlowInEasing),
        label = "line_reveal",
    )

    val pointCount = max(chart.xLabels.size, chart.series.maxOf { it.values.size }).coerceAtLeast(2)
    var selectedIdx by remember(chart) { mutableIntStateOf(pointCount - 1) }

    val allVals = chart.series.flatMap { it.values }
    val rawMin = allVals.minOrNull() ?: 0f
    val rawMax = allVals.maxOrNull() ?: 10f
    val span = (rawMax - rawMin).let { if (it < 0.01f) 10f else it }
    val minY = rawMin - span * 0.14f
    val maxY = rawMax + span * 0.14f

    // Interactive readout pill for tapped point
    val activeLabel = chart.xLabels.getOrElse(selectedIdx) { "#${selectedIdx + 1}" }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = scheme.surfaceContainerHigh,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = activeLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            chart.series.forEachIndexed { sIdx, s ->
                val col = parseHexColor(s.colorHex) ?: palette[sIdx % palette.size]
                val v = s.values.getOrNull(selectedIdx)
                if (v != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(col))
                        Text(
                            text = "${s.name} ${formatCompactNum(v)}${chart.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    val gridColor = scheme.outlineVariant.copy(alpha = 0.35f)
    val surfaceBg = scheme.surfaceContainerLow

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Y-axis compact numeric ticks
            Column(
                modifier = Modifier
                    .height(176.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatCompactNum(maxY) + chart.unit, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Text(formatCompactNum((maxY + minY) * 0.5f) + chart.unit, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Text(formatCompactNum(minY) + chart.unit, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }

            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .pointerInput(chart, pointCount) {
                            detectTapGestures { offset ->
                                val padX = 12.dp.toPx()
                                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                                val frac = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                                selectedIdx = (frac * (pointCount - 1)).roundToInt().coerceIn(0, pointCount - 1)
                            }
                        },
                ) {
                    val padX = 12.dp.toPx()
                    val padY = 10.dp.toPx()
                    val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val chartH = (size.height - padY * 2f).coerceAtLeast(1f)

                    // Horizontal reference gridlines
                    for (g in 0..2) {
                        val y = padY + chartH * (g / 2f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        )
                    }

                    // Active vertical guide line
                    val selX = padX + chartW * (selectedIdx.toFloat() / (pointCount - 1).coerceAtLeast(1).toFloat())
                    drawLine(
                        color = scheme.primary.copy(alpha = 0.35f),
                        start = Offset(selX, padY),
                        end = Offset(selX, size.height - padY),
                        strokeWidth = 1.2.dp.toPx(),
                    )

                    chart.series.forEachIndexed { sIdx, s ->
                        if (s.values.isEmpty()) return@forEachIndexed
                        val col = parseHexColor(s.colorHex) ?: palette[sIdx % palette.size]
                        val pts = s.values.mapIndexed { i, v ->
                            val x = padX + chartW * (i.toFloat() / (pointCount - 1).coerceAtLeast(1).toFloat())
                            val normY = ((v - minY) / (maxY - minY).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                            val y = padY + chartH * (1f - normY * reveal)
                            Offset(x, y)
                        }

                        val strokePath = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                val prev = pts[i - 1]
                                val cur = pts[i]
                                if (chart.smooth) {
                                    val midX = (prev.x + cur.x) * 0.5f
                                    cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                                } else {
                                    lineTo(cur.x, cur.y)
                                }
                            }
                        }

                        // Soft area gradient under first 2 series
                        if (sIdx < 2 && pts.size >= 2) {
                            val fillPath = Path().apply {
                                addPath(strokePath)
                                lineTo(pts.last().x, size.height - padY)
                                lineTo(pts.first().x, size.height - padY)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(col.copy(alpha = 0.22f), col.copy(alpha = 0.0f)),
                                    startY = padY,
                                    endY = size.height - padY,
                                ),
                            )
                        }

                        drawPath(
                            path = strokePath,
                            color = col,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        pts.forEachIndexed { i, pt ->
                            val isSel = i == selectedIdx
                            drawCircle(
                                color = if (isSel) col else surfaceBg,
                                radius = if (isSel) 5.5.dp.toPx() else 3.2.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = col,
                                radius = if (isSel) 5.5.dp.toPx() else 3.2.dp.toPx(),
                                center = pt,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                }

                // Compact X-axis labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val step = if (chart.xLabels.size > 7) 2 else 1
                    chart.xLabels.forEachIndexed { idx, lbl ->
                        if (idx % step == 0 || idx == chart.xLabels.lastIndex) {
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx == selectedIdx) scheme.primary else scheme.onSurfaceVariant,
                                fontWeight = if (idx == selectedIdx) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Native Interactive Bar Chart
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeBarChartContent(
    chart: GenerativeUiWidget.BarChart,
    palette: List<Color>,
) {
    val scheme = MaterialTheme.colorScheme
    var revealTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(chart) { revealTarget = 1f }
    val reveal by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = tween(if (allowAmbientMotion()) MotionTiming.EXPAND else 0, easing = FastOutSlowInEasing),
        label = "bar_reveal",
    )

    val count = max(chart.xLabels.size, chart.series.maxOf { it.values.size }).coerceAtLeast(1)
    var selectedIdx by remember(chart) { mutableIntStateOf(0) }
    val maxVal = chart.series.flatMap { it.values }.maxOrNull()?.coerceAtLeast(0.01f) ?: 10f

    Surface(shape = MaterialTheme.shapes.small, color = scheme.surfaceContainerHigh) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = chart.xLabels.getOrElse(selectedIdx) { "#${selectedIdx + 1}" },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            chart.series.forEachIndexed { sIdx, s ->
                val col = parseHexColor(s.colorHex) ?: palette[sIdx % palette.size]
                val v = s.values.getOrNull(selectedIdx)
                if (v != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(col))
                        Text(
                            text = "${s.name} ${formatCompactNum(v)}${chart.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    val gridColor = scheme.outlineVariant.copy(alpha = 0.3f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(166.dp)
            .pointerInput(chart, count) {
                detectTapGestures { offset ->
                    val slotW = size.width / count.toFloat()
                    selectedIdx = (offset.x / slotW).toInt().coerceIn(0, count - 1)
                }
            },
    ) {
        val padY = 10.dp.toPx()
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)
        val slotW = size.width / count.toFloat()
        val seriesCount = chart.series.size.coerceAtLeast(1)
        val groupW = slotW * 0.68f
        val barGap = 3.dp.toPx()
        val barW = ((groupW - barGap * (seriesCount - 1)) / seriesCount).coerceIn(6.dp.toPx(), 34.dp.toPx())

        for (g in 0..2) {
            val y = padY + chartH * (g / 2f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        for (i in 0 until count) {
            val startX = i * slotW + (slotW - (barW * seriesCount + barGap * (seriesCount - 1))) * 0.5f
            chart.series.forEachIndexed { sIdx, s ->
                val v = s.values.getOrNull(i) ?: 0f
                val h = (v / maxVal).coerceIn(0f, 1f) * chartH * reveal
                val col = parseHexColor(s.colorHex) ?: palette[sIdx % palette.size]
                val alpha = if (i == selectedIdx) 1f else 0.72f
                drawRoundRect(
                    color = col.copy(alpha = alpha),
                    topLeft = Offset(startX + sIdx * (barW + barGap), size.height - padY - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        chart.xLabels.take(count).forEachIndexed { idx, lbl ->
            Text(
                text = lbl,
                style = MaterialTheme.typography.labelSmall,
                color = if (idx == selectedIdx) scheme.primary else scheme.onSurfaceVariant,
                fontWeight = if (idx == selectedIdx) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Native Interactive Donut Chart
// ---------------------------------------------------------------------------

@Composable
private fun NativeDonutChartContent(
    chart: GenerativeUiWidget.DonutChart,
    palette: List<Color>,
) {
    val scheme = MaterialTheme.colorScheme
    var revealTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(chart) { revealTarget = 1f }
    val reveal by animateFloatAsState(
        targetValue = revealTarget,
        animationSpec = tween(if (allowAmbientMotion()) MotionTiming.EXPAND else 0, easing = FastOutSlowInEasing),
        label = "donut_reveal",
    )
    var selectedIdx by remember(chart) { mutableIntStateOf(0) }
    val total = chart.slices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.001f)
    val active = chart.slices.getOrNull(selectedIdx)

    @Composable fun Chart() {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(132.dp)) {
                val strokeW = 18.dp.toPx()
                val pad = strokeW * 0.6f
                val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                var startAngle = -90f
                chart.slices.forEachIndexed { idx, slice ->
                    val sweep = (slice.value / total) * 360f * reveal
                    val col = parseHexColor(slice.colorHex) ?: palette[idx % palette.size]
                    val width = if (idx == selectedIdx) strokeW * 1.15f else strokeW * 0.92f
                    drawArc(
                        color = col,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = width, cap = StrokeCap.Round),
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = active?.let { "${formatCompactNum(it.value)}${chart.unit}" } ?: chart.centerLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = active?.label ?: chart.centerLabel.ifBlank { tr(R.string.genui_total) },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    @Composable fun Legend(modifier: Modifier) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            chart.slices.forEachIndexed { idx, slice ->
                val col = parseHexColor(slice.colorHex) ?: palette[idx % palette.size]
                val pct = ((slice.value / total) * 100f).roundToInt()
                val sel = idx == selectedIdx
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { selected = sel }
                        .bouncyClickable(focusShape = MaterialTheme.shapes.small, pressedScale = 0.97f) { selectedIdx = idx }
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small,
                    color = if (sel) scheme.surfaceContainerHigh else Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(col))
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 314.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Chart()
                Legend(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Chart()
                Legend(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. Native KPI Metric Grid / Timeline / Progress List
// ---------------------------------------------------------------------------

@Composable
private fun NativeMetricGridContent(grid: GenerativeUiWidget.MetricGrid) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        grid.metrics.chunked(2).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { m ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(m.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = m.value,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                )
                                if (m.delta.isNotBlank()) {
                                    val deltaCol = when (m.positive) {
                                        true -> Color(0xFF10B981)
                                        false -> Color(0xFFEF4444)
                                        null -> scheme.primary
                                    }
                                    Text(
                                        text = m.delta,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = deltaCol,
                                    )
                                }
                            }
                            if (m.subtext.isNotBlank()) {
                                Text(m.subtext, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NativeTimelineContent(tl: GenerativeUiWidget.Timeline) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tl.steps.forEachIndexed { idx, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(if (step.done) scheme.primary else scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (step.done) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(13.dp))
                        } else {
                            Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    if (idx < tl.steps.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .background(scheme.outlineVariant.copy(alpha = 0.5f)),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (step.time.isNotBlank()) {
                            Text(step.time, style = MaterialTheme.typography.labelSmall, color = scheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                        Text(step.title, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                    }
                    if (step.detail.isNotBlank()) {
                        Text(step.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeProgressListContent(
    list: GenerativeUiWidget.ProgressList,
    palette: List<Color>,
) {
    val scheme = MaterialTheme.colorScheme
    var revealTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(list) { revealTarget = 1f }
    val reveal by animateFloatAsState(revealTarget, tween(if (allowAmbientMotion()) MotionTiming.EXPAND else 0, easing = FastOutSlowInEasing), label = "prog")

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        list.items.forEachIndexed { idx, item ->
            val col = parseHexColor(item.colorHex) ?: palette[idx % palette.size]
            val ratio = (item.value / item.max).coerceIn(0f, 1f) * reveal
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(item.label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface)
                    Text(
                        text = item.displayValue.ifBlank { "${formatCompactNum(item.value)}/${formatCompactNum(item.max)}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio.coerceAtLeast(0.02f))
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(col),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. Native 60fps Interactive Physics Lab (Uniform Acceleration Cart, Projectile, Pendulum, Wave)
// ---------------------------------------------------------------------------

@Composable
private fun NativePhysicsSimContent(sim: GenerativeUiWidget.PhysicsSim) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalMoonswellMotion.current.style == MotionStyle.REDUCED
    val autoPlay = allowAmbientMotion()
    var requested by remember(sim, reduced) { mutableStateOf<Boolean?>(null) }
    val playing = requested ?: autoPlay
    var onScreen by remember { mutableStateOf(false) }
    var simTime by remember(sim) { mutableFloatStateOf(0f) }

    // Interactive parameters with sensible defaults per physics model
    var param1 by remember(sim) {
        mutableFloatStateOf(
            when (sim.simType) {
                PhysicsSimType.UNIFORM_ACCEL -> (sim.params["v0"] ?: sim.params["initial_velocity"] ?: 1.5f).coerceIn(0f, 8f)
                PhysicsSimType.PROJECTILE -> (sim.params["v0"] ?: 18f).coerceIn(8f, 30f)
                PhysicsSimType.PENDULUM -> (sim.params["length"] ?: sim.params["l"] ?: 1.6f).coerceIn(0.6f, 3.0f)
                PhysicsSimType.WAVE -> (sim.params["amplitude"] ?: sim.params["a"] ?: 1.0f).coerceIn(0.3f, 1.8f)
            },
        )
    }
    var param2 by remember(sim) {
        mutableFloatStateOf(
            when (sim.simType) {
                PhysicsSimType.UNIFORM_ACCEL -> (sim.params["a"] ?: sim.params["acceleration"] ?: 2.0f).coerceIn(0.2f, 5.0f)
                PhysicsSimType.PROJECTILE -> (sim.params["angle"] ?: sim.params["theta"] ?: 45f).coerceIn(15f, 75f)
                PhysicsSimType.PENDULUM -> (sim.params["angle"] ?: sim.params["theta"] ?: 36f).coerceIn(10f, 65f)
                PhysicsSimType.WAVE -> (sim.params["frequency"] ?: sim.params["f"] ?: 1.2f).coerceIn(0.4f, 2.6f)
            },
        )
    }

    // 60fps simulation ticker
    val visible = visibleForMotion() && onScreen
    LaunchedEffect(playing, sim, visible) {
        if (!visible) return@LaunchedEffect
        var lastNs = 0L
        while (playing) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    simTime += dt
                }
                lastNs = now
            }
        }
    }

    val primaryCol = scheme.primary
    val secondaryCol = Color(0xFF10B981)
    val accentCol = Color(0xFFF59E0B)
    val trackCol = scheme.outlineVariant.copy(alpha = 0.5f)
    val stageBg = scheme.surfaceContainerHighest.copy(alpha = 0.55f)
    val onSurf = scheme.onSurface

    // Compute live telemetry & draw native 60fps simulation stage
    val telemetryLine = when (sim.simType) {
        PhysicsSimType.UNIFORM_ACCEL -> {
            val v0 = param1
            val a = param2
            val cycleDur = 5.5f
            val t = simTime % cycleDur
            val v = v0 + a * t
            val x = v0 * t + 0.5f * a * t * t
            "t = ${fmt2(t)} s   v = ${fmt2(v)} m/s   x = ${fmt2(x)} m"
        }
        PhysicsSimType.PROJECTILE -> {
            val v0 = param1
            val rad = param2 * (PI.toFloat() / 180f)
            val g = 9.8f
            val tFlight = (2f * v0 * sin(rad) / g).coerceAtLeast(0.5f)
            val t = simTime % (tFlight + 0.55f)
            val ct = t.coerceAtMost(tFlight)
            val vx = v0 * cos(rad)
            val vy = v0 * sin(rad) - g * ct
            val x = vx * ct
            val y = (v0 * sin(rad) * ct - 0.5f * g * ct * ct).coerceAtLeast(0f)
            "t = ${fmt2(ct)} s   x = ${fmt2(x)} m   y = ${fmt2(y)} m   vy = ${fmt2(vy)} m/s"
        }
        PhysicsSimType.PENDULUM -> {
            val l = param1
            val thetaMax = param2 * (PI.toFloat() / 180f)
            val omega = sqrt(9.8f / l)
            val theta = thetaMax * cos(omega * simTime)
            val vel = -thetaMax * omega * l * sin(omega * simTime)
            val degNow = theta * (180f / PI.toFloat())
            "θ = ${fmt1(degNow)}°   v = ${fmt2(abs(vel))} m/s   T = ${fmt2(2f * PI.toFloat() / omega)} s"
        }
        PhysicsSimType.WAVE -> {
            val amp = param1
            val freq = param2
            val y0 = amp * sin(2f * PI.toFloat() * freq * simTime)
            "A = ${fmt2(amp)} m   f = ${fmt2(freq)} Hz   y(0,t) = ${fmt2(y0)} m"
        }
    }

    // Live telemetry readout pill + Play/Reset controls
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.small,
            color = scheme.surfaceContainerHigh,
        ) {
            Text(
                text = telemetryLine,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalIconButton(
            onClick = { requested = !playing },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) tr(R.string.genui_pause) else tr(R.string.genui_play),
                modifier = Modifier.size(18.dp),
            )
        }
        FilledTonalIconButton(
            onClick = { simTime = 0f; requested = !reduced && autoPlay },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = tr(R.string.action_reset),
                modifier = Modifier.size(17.dp),
            )
        }
    }

    // Native 60fps Physics Canvas
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(186.dp)
            .onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty }
            .clip(MaterialTheme.shapes.medium)
            .background(stageBg),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            when (sim.simType) {
                PhysicsSimType.UNIFORM_ACCEL -> drawUniformAccelCart(
                    t = simTime % 5.5f,
                    v0 = param1,
                    a = param2,
                    primaryCol = primaryCol,
                    velCol = secondaryCol,
                    accCol = accentCol,
                    trackCol = trackCol,
                    inkCol = onSurf,
                )
                PhysicsSimType.PROJECTILE -> drawProjectileMotion(
                    simTime = simTime,
                    v0 = param1,
                    angleDeg = param2,
                    primaryCol = primaryCol,
                    vxCol = secondaryCol,
                    vyCol = accentCol,
                    trackCol = trackCol,
                )
                PhysicsSimType.PENDULUM -> drawPendulumMotion(
                    simTime = simTime,
                    lengthM = param1,
                    angleDeg = param2,
                    primaryCol = primaryCol,
                    keCol = secondaryCol,
                    peCol = accentCol,
                    trackCol = trackCol,
                )
                PhysicsSimType.WAVE -> drawHarmonicWave(
                    simTime = simTime,
                    amplitude = param1,
                    frequency = param2,
                    primaryCol = primaryCol,
                    particleCol = accentCol,
                    trackCol = trackCol,
                )
            }
        }
    }

    // Live Interactive Sliders
    val (lbl1, range1, disp1) = when (sim.simType) {
        PhysicsSimType.UNIFORM_ACCEL -> Triple(tr(R.string.genui_param_v0), 0f..8f, "${fmt1(param1)} m/s")
        PhysicsSimType.PROJECTILE -> Triple(tr(R.string.genui_param_v0), 8f..30f, "${fmt1(param1)} m/s")
        PhysicsSimType.PENDULUM -> Triple(tr(R.string.genui_param_length), 0.6f..3.0f, "${fmt2(param1)} m")
        PhysicsSimType.WAVE -> Triple(tr(R.string.genui_param_amplitude), 0.3f..1.8f, "${fmt2(param1)} m")
    }
    val (lbl2, range2, disp2) = when (sim.simType) {
        PhysicsSimType.UNIFORM_ACCEL -> Triple(tr(R.string.genui_param_accel), 0.2f..5.0f, "${fmt1(param2)} m/s²")
        PhysicsSimType.PROJECTILE -> Triple(tr(R.string.genui_param_angle), 15f..75f, "${param2.roundToInt()}°")
        PhysicsSimType.PENDULUM -> Triple(tr(R.string.genui_param_init_angle), 10f..65f, "${param2.roundToInt()}°")
        PhysicsSimType.WAVE -> Triple(tr(R.string.genui_param_freq), 0.4f..2.6f, "${fmt2(param2)} Hz")
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CompactSimSlider(label = lbl1, display = disp1, value = param1, range = range1) {
            param1 = it
        }
        CompactSimSlider(label = lbl2, display = disp2, value = param2, range = range2) {
            param2 = it
        }
    }

    if (sim.notes.isNotBlank()) {
        Text(
            text = sim.notes,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactSimSlider(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(display, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                color = scheme.primary)
        }
        ValueSlider(label, display, value, range, change = onChange)
    }
}

private fun DrawScope.drawUniformAccelCart(
    t: Float,
    v0: Float,
    a: Float,
    primaryCol: Color,
    velCol: Color,
    accCol: Color,
    trackCol: Color,
    inkCol: Color,
) {
    val padX = 24.dp.toPx()
    val groundY = size.height * 0.72f
    val maxDist = (v0 * 5.5f + 0.5f * a * 5.5f * 5.5f).coerceAtLeast(10f)
    val x = v0 * t + 0.5f * a * t * t
    val v = v0 + a * t
    val usableW = (size.width - padX * 2f - 54.dp.toPx()).coerceAtLeast(40f)
    val carLeft = padX + (x / maxDist).coerceIn(0f, 1f) * usableW

    // Mini v-t live graph in top-right corner
    val graphW = size.width * 0.30f
    val graphH = size.height * 0.28f
    val gx = size.width - graphW - 14.dp.toPx()
    val gy = 12.dp.toPx()
    drawRoundRect(
        color = trackCol.copy(alpha = 0.25f),
        topLeft = Offset(gx, gy),
        size = Size(graphW, graphH),
        cornerRadius = CornerRadius(8.dp.toPx()),
    )
    val vMax = (v0 + a * 5.5f).coerceAtLeast(1f)
    val vtPath = Path().apply {
        val startVy = gy + graphH - (v0 / vMax) * (graphH - 8.dp.toPx()) - 4.dp.toPx()
        moveTo(gx + 6.dp.toPx(), startVy)
        val curVx = gx + 6.dp.toPx() + (t / 5.5f) * (graphW - 12.dp.toPx())
        val curVy = gy + graphH - (v / vMax) * (graphH - 8.dp.toPx()) - 4.dp.toPx()
        lineTo(curVx, curVy)
    }
    drawPath(vtPath, color = velCol, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))

    // Road track + ruler ticks
    drawLine(trackCol, Offset(padX * 0.6f, groundY), Offset(size.width - padX * 0.6f, groundY), strokeWidth = 2.dp.toPx())
    val ticks = 10
    for (i in 0..ticks) {
        val tx = padX + (i / ticks.toFloat()) * (size.width - padX * 2f)
        val tickH = if (i % 2 == 0) 9.dp.toPx() else 5.dp.toPx()
        drawLine(trackCol, Offset(tx, groundY), Offset(tx, groundY + tickH), strokeWidth = 1.4.dp.toPx())
    }

    // Distance traveled glowing ribbon behind car
    drawLine(
        brush = Brush.horizontalGradient(listOf(primaryCol.copy(alpha = 0.08f), primaryCol.copy(alpha = 0.7f))),
        start = Offset(padX, groundY - 2.dp.toPx()),
        end = Offset(carLeft + 10.dp.toPx(), groundY - 2.dp.toPx()),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
    )

    // Sleek Lab Cart / Car Body
    val carW = 54.dp.toPx()
    val carH = 22.dp.toPx()
    val wheelR = 7.5.dp.toPx()
    val bodyTop = groundY - wheelR - carH

    // Cabin dome
    val cabinPath = Path().apply {
        moveTo(carLeft + carW * 0.18f, bodyTop + 2.dp.toPx())
        lineTo(carLeft + carW * 0.34f, bodyTop - 12.dp.toPx())
        lineTo(carLeft + carW * 0.68f, bodyTop - 12.dp.toPx())
        lineTo(carLeft + carW * 0.84f, bodyTop + 2.dp.toPx())
        close()
    }
    drawPath(cabinPath, color = primaryCol.copy(alpha = 0.32f))
    drawPath(cabinPath, color = primaryCol, style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))

    // Chassis rounded rectangle
    drawRoundRect(
        color = primaryCol,
        topLeft = Offset(carLeft, bodyTop),
        size = Size(carW, carH),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
    )

    // Headlight glow
    drawCircle(
        color = Color(0xFFFDE047),
        radius = 3.dp.toPx(),
        center = Offset(carLeft + carW - 3.dp.toPx(), bodyTop + carH * 0.42f),
    )

    // Rotating spoked wheels synchronized with displacement
    val wheelAngle = x * 1.9f
    listOf(carLeft + carW * 0.24f, carLeft + carW * 0.76f).forEach { wx ->
        val wy = groundY - wheelR
        drawCircle(color = inkCol.copy(alpha = 0.88f), radius = wheelR, center = Offset(wx, wy))
        drawCircle(color = primaryCol.copy(alpha = 0.9f), radius = wheelR * 0.45f, center = Offset(wx, wy))
        for (s in 0..2) {
            val ang = wheelAngle + s * (2f * PI.toFloat() / 3f)
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(wx, wy),
                end = Offset(wx + cos(ang) * wheelR * 0.82f, wy + sin(ang) * wheelR * 0.82f),
                strokeWidth = 1.4.dp.toPx(),
            )
        }
    }

    // Velocity vector arrow (green) proportional to live v
    val vArrowLen = (14.dp.toPx() + (v / vMax) * 44.dp.toPx()).coerceAtMost(size.width - (carLeft + carW) - 8.dp.toPx())
    if (vArrowLen > 8.dp.toPx()) {
        val vy = bodyTop + carH * 0.38f
        drawVectorArrow(Offset(carLeft + carW + 4.dp.toPx(), vy), Offset(carLeft + carW + 4.dp.toPx() + vArrowLen, vy), velCol)
    }

    // Acceleration vector arrow (amber) above cart
    val aArrowLen = (14.dp.toPx() + (a / 5f) * 32.dp.toPx())
    val ay = bodyTop - 22.dp.toPx()
    drawVectorArrow(Offset(carLeft + carW * 0.25f, ay), Offset(carLeft + carW * 0.25f + aArrowLen, ay), accCol)
}

private fun DrawScope.drawProjectileMotion(
    simTime: Float,
    v0: Float,
    angleDeg: Float,
    primaryCol: Color,
    vxCol: Color,
    vyCol: Color,
    trackCol: Color,
) {
    val g = 9.8f
    val rad = angleDeg * (PI.toFloat() / 180f)
    val tFlight = (2f * v0 * sin(rad) / g).coerceAtLeast(0.5f)
    val rangeM = (v0 * cos(rad) * tFlight).coerceAtLeast(1f)
    val maxH = (v0 * sin(rad) * v0 * sin(rad) / (2f * g)).coerceAtLeast(1f)

    val padX = 24.dp.toPx()
    val groundY = size.height * 0.82f
    val usableW = size.width - padX * 2f
    val usableH = size.height * 0.66f
    val scaleX = usableW / (rangeM * 1.08f)
    val scaleY = usableH / (maxH * 1.18f)

    // Ground baseline
    drawLine(trackCol, Offset(padX * 0.6f, groundY), Offset(size.width - padX * 0.6f, groundY), strokeWidth = 2.dp.toPx())

    // Parabolic dotted trajectory
    val traj = Path()
    for (i in 0..40) {
        val ti = tFlight * (i / 40f)
        val px = padX + (v0 * cos(rad) * ti) * scaleX
        val py = groundY - (v0 * sin(rad) * ti - 0.5f * g * ti * ti) * scaleY
        if (i == 0) traj.moveTo(px, py) else traj.lineTo(px, py)
    }
    drawPath(
        path = traj,
        color = primaryCol.copy(alpha = 0.45f),
        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
    )

    val t = (simTime % (tFlight + 0.55f)).coerceAtMost(tFlight)
    val cx = padX + (v0 * cos(rad) * t) * scaleX
    val cy = groundY - (v0 * sin(rad) * t - 0.5f * g * t * t).coerceAtLeast(0f) * scaleY

    // Decomposed velocity vectors vx, vy
    val vx = v0 * cos(rad)
    val vy = v0 * sin(rad) - g * t
    drawVectorArrow(Offset(cx, cy), Offset(cx + vx * 1.3f, cy), vxCol)
    drawVectorArrow(Offset(cx, cy), Offset(cx, cy - vy * 1.3f), vyCol)

    // Glowing projectile orb
    drawCircle(primaryCol.copy(alpha = 0.25f), radius = 13.dp.toPx(), center = Offset(cx, cy))
    drawCircle(primaryCol, radius = 6.5.dp.toPx(), center = Offset(cx, cy))
    drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(cx - 1.5.dp.toPx(), cy - 1.5.dp.toPx()))
}

private fun DrawScope.drawPendulumMotion(
    simTime: Float,
    lengthM: Float,
    angleDeg: Float,
    primaryCol: Color,
    keCol: Color,
    peCol: Color,
    trackCol: Color,
) {
    val thetaMax = angleDeg * (PI.toFloat() / 180f)
    val omega = sqrt(9.8f / lengthM)
    val theta = thetaMax * cos(omega * simTime)
    val pivot = Offset(size.width * 0.44f, 20.dp.toPx())
    val rodPx = (size.height * 0.42f + (lengthM / 3.0f) * size.height * 0.34f).coerceAtMost(size.height - 46.dp.toPx())

    val bobX = pivot.x + sin(theta) * rodPx
    val bobY = pivot.y + cos(theta) * rodPx

    // Ceiling mount + arc guide
    drawLine(trackCol, Offset(pivot.x - 36.dp.toPx(), pivot.y), Offset(pivot.x + 36.dp.toPx(), pivot.y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    drawArc(
        color = trackCol.copy(alpha = 0.5f),
        startAngle = 90f - angleDeg,
        sweepAngle = angleDeg * 2f,
        useCenter = false,
        topLeft = Offset(pivot.x - rodPx, pivot.y - rodPx),
        size = Size(rodPx * 2f, rodPx * 2f),
        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))),
    )

    // String & bob
    drawLine(primaryCol.copy(alpha = 0.75f), pivot, Offset(bobX, bobY), strokeWidth = 2.4.dp.toPx())
    drawCircle(primaryCol.copy(alpha = 0.25f), radius = 16.dp.toPx(), center = Offset(bobX, bobY))
    drawCircle(primaryCol, radius = 10.dp.toPx(), center = Offset(bobX, bobY))
    drawCircle(Color.White.copy(alpha = 0.7f), radius = 3.dp.toPx(), center = Offset(bobX - 2.5.dp.toPx(), bobY - 2.5.dp.toPx()))

    // Real-time KE / PE energy bars on the right
    val peRatio = ((1f - cos(theta)) / (1f - cos(thetaMax)).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    val keRatio = (1f - peRatio).coerceIn(0f, 1f)
    val barW = 14.dp.toPx()
    val barMaxH = size.height * 0.58f
    val baseY = size.height * 0.82f
    val keX = size.width * 0.80f
    val peX = size.width * 0.89f
    drawRoundRect(trackCol.copy(alpha = 0.25f), Offset(keX, baseY - barMaxH), Size(barW, barMaxH), CornerRadius(6.dp.toPx()))
    drawRoundRect(keCol, Offset(keX, baseY - barMaxH * keRatio), Size(barW, barMaxH * keRatio), CornerRadius(6.dp.toPx()))
    drawRoundRect(trackCol.copy(alpha = 0.25f), Offset(peX, baseY - barMaxH), Size(barW, barMaxH), CornerRadius(6.dp.toPx()))
    drawRoundRect(peCol, Offset(peX, baseY - barMaxH * peRatio), Size(barW, barMaxH * peRatio), CornerRadius(6.dp.toPx()))
}

private fun DrawScope.drawHarmonicWave(
    simTime: Float,
    amplitude: Float,
    frequency: Float,
    primaryCol: Color,
    particleCol: Color,
    trackCol: Color,
) {
    val midY = size.height * 0.5f
    val padX = 16.dp.toPx()
    val waveW = size.width - padX * 2f
    val ampPx = (size.height * 0.22f * amplitude).coerceAtMost(size.height * 0.42f)

    // Equilibrium axis
    drawLine(trackCol, Offset(padX, midY), Offset(size.width - padX, midY), strokeWidth = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))

    val path = Path()
    val samples = 80
    for (i in 0..samples) {
        val frac = i / samples.toFloat()
        val x = padX + frac * waveW
        val phase = 2f * PI.toFloat() * (frac * 2.2f - frequency * simTime)
        val y = midY - sin(phase) * ampPx
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color = primaryCol, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Tracked oscillating medium particle at x = 35%
    val px = padX + waveW * 0.35f
    val pPhase = 2f * PI.toFloat() * (0.35f * 2.2f - frequency * simTime)
    val py = midY - sin(pPhase) * ampPx
    drawLine(particleCol.copy(alpha = 0.45f), Offset(px, midY), Offset(px, py), strokeWidth = 1.8.dp.toPx())
    drawCircle(particleCol.copy(alpha = 0.25f), radius = 11.dp.toPx(), center = Offset(px, py))
    drawCircle(particleCol, radius = 5.5.dp.toPx(), center = Offset(px, py))
}

private fun DrawScope.drawVectorArrow(start: Offset, end: Offset, color: Color) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = sqrt(dx * dx + dy * dy)
    if (len < 4f) return
    drawLine(color, start, end, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
    val ux = dx / len
    val uy = dy / len
    val head = 6.5.dp.toPx()
    val wing = 4.dp.toPx()
    val p1 = Offset(end.x - ux * head - uy * wing, end.y - uy * head + ux * wing)
    val p2 = Offset(end.x - ux * head + uy * wing, end.y - uy * head - ux * wing)
    drawLine(color, end, p1, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, end, p2, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
}

private fun parseHexColor(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#") ?: return null
    return runCatching {
        when (clean.length) {
            6 -> Color(0xFF000000L or clean.toLong(16))
            8 -> Color(clean.toLong(16))
            else -> null
        }
    }.getOrNull()
}

private fun formatCompactNum(v: Float): String {
    val rounded = v.roundToInt().toFloat()
    return if (abs(v - rounded) < 0.05f) rounded.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
}

private fun fmt1(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)
private fun fmt2(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)
