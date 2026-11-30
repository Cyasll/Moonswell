package com.antigravity.companion.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.companion.R
import com.antigravity.companion.data.HeatmapCell
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.data.ProviderBreakdownSlice
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.StatsBucket
import com.antigravity.companion.data.StatsMetric
import com.antigravity.companion.data.TodayUsageSummary
import com.antigravity.companion.harness.TokenEstimator
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.ProviderThemes
import kotlin.math.roundToInt

fun formatMetricValue(value: Double, metric: StatsMetric): String = when (metric) {
    StatsMetric.TOKENS -> TokenEstimator.formatCompactCount(value.roundToInt())
    StatsMetric.COST -> "$${String.format("%.4f", value)}"
    StatsMetric.CACHE -> "${value.roundToInt()}%"
}

fun providerChartColor(provider: ProviderType, fallback: Color): Color = when (provider) {
    ProviderType.OPENAI -> Color(0xFF10A37F)
    ProviderType.GOOGLE -> Color(0xFF3186FF)
    ProviderType.ANTHROPIC -> ProviderThemes.ClaudeCoralDark
    ProviderType.DEEPSEEK -> ProviderThemes.DeepSeekBlue
    ProviderType.CUSTOM -> fallback
}

@Composable
fun GithubHeatmapCard(
    grid: List<List<HeatmapCell>>,
    isDarkTheme: Boolean,
    compact: Boolean = false,
    surfaceAlpha: Float = 0.94f,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    var selectedCell by remember(grid) { mutableStateOf<HeatmapCell?>(null) }

    LaunchedEffect(grid.size) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    val levelColors = remember(isDarkTheme, scheme.surfaceContainerHighest, scheme.surfaceContainerHigh) {
        if (isDarkTheme) {
            listOf(
                scheme.surfaceContainerHighest,
                Color(0xFF0E4429),
                Color(0xFF006D32),
                Color(0xFF26A641),
                Color(0xFF39D353),
            )
        } else {
            listOf(
                scheme.surfaceContainerHigh,
                Color(0xFF9BE9A8),
                Color(0xFF40C463),
                Color(0xFF30A14E),
                Color(0xFF216E39),
            )
        }
    }

    val cellGap = 3.dp
    val cols = grid.size.coerceAtLeast(1)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr(R.string.stats_heatmap_title),
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                val info = selectedCell?.let { cell ->
                    "${cell.dateLabel} · ${TokenEstimator.formatCompactCount(cell.tokens.toInt())} · $${String.format("%.3f", cell.costUsd)}"
                } ?: tr(R.string.stats_heatmap_weeks, grid.size)
                Text(
                    text = info,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedCell != null) scheme.primary else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val labelColWidth = 18.dp
                val gridAvailWidth = (maxWidth - labelColWidth - 6.dp).coerceAtLeast(160.dp)
                val fittedCell = ((gridAvailWidth - cellGap * (cols - 1)) / cols)
                    .coerceIn(13.dp, 17.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Clean unclipped Mon / Wed / Fri / Sun weekday column
                    val weekdayLabels = listOf(
                        tr(R.string.stats_weekday_mon),
                        "",
                        tr(R.string.stats_weekday_wed),
                        "",
                        tr(R.string.stats_weekday_fri),
                        "",
                        tr(R.string.stats_weekday_sun),
                    )
                    Column(
                        modifier = Modifier.width(labelColWidth),
                        verticalArrangement = Arrangement.spacedBy(cellGap),
                        horizontalAlignment = Alignment.End,
                    ) {
                        weekdayLabels.forEach { day ->
                            Box(
                                modifier = Modifier.height(fittedCell),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                if (day.isNotEmpty()) {
                                    Text(
                                        text = day,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp,
                                        ),
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scrollState),
                        horizontalArrangement = Arrangement.spacedBy(cellGap),
                    ) {
                        grid.forEach { weekCol ->
                            Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                                weekCol.forEach { cell ->
                                    val isSel = selectedCell?.dayStartMs == cell.dayStartMs
                                    Box(
                                        modifier = Modifier
                                            .size(fittedCell)
                                            .clip(RoundedCornerShape(3.5.dp))
                                            .background(levelColors[cell.level.coerceIn(0, 4)])
                                            .then(
                                                if (isSel) Modifier.background(scheme.primary.copy(alpha = 0.28f))
                                                else Modifier,
                                            )
                                            .pointerInput(cell.dayStartMs) {
                                                detectTapGestures { selectedCell = cell }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_less), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.width(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    levelColors.forEach { col ->
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(col),
                        )
                    }
                }
                Spacer(Modifier.width(5.dp))
                Text(tr(R.string.stats_more), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TodaySummaryCard(
    summary: TodayUsageSummary,
    surfaceAlpha: Float = 0.94f,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_today_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(tr(R.string.stats_today_turns, summary.turns), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MiniKpiTile(
                    label = tr(R.string.stats_metric_tokens),
                    value = TokenEstimator.formatCompactCount(summary.tokens.toInt()),
                    accent = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cost),
                    value = "$${String.format("%.4f", summary.costUsd)}",
                    accent = scheme.secondary,
                    modifier = Modifier.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cache),
                    value = "${(summary.cacheHitRate * 100f).roundToInt()}%",
                    accent = scheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun MiniKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val noFontPad = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.height(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(platformStyle = noFontPad),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier.height(22.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = noFontPad,
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MiniSevenDayTrendCard(
    buckets: List<StatsBucket>,
    surfaceAlpha: Float = 0.94f,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val last7 = remember(buckets) { buckets.takeLast(7) }
    val totalTokens = remember(last7) { last7.sumOf { it.tokens } }
    val totalCost = remember(last7) { last7.sumOf { it.costUsd } }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_trend_7d), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(
                    text = "${TokenEstimator.formatCompactCount(totalTokens.toInt())} · $${String.format("%.3f", totalCost)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                )
            }
            InteractiveAreaChart(
                buckets = last7,
                metric = StatsMetric.TOKENS,
                compact = true,
            )
        }
    }
}

@Composable
fun InteractiveBarChart(
    buckets: List<StatsBucket>,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    var selectedIdx by remember(buckets, metric) { mutableIntStateOf(-1) }
    val maxVal = remember(buckets, metric) {
        buckets.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1e-6) ?: 1.0
    }
    val hasData = remember(buckets, metric) { buckets.any { it.valueFor(metric) > 0.0 } }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(buckets, metric) {
        if (motion.style == MotionStyle.REDUCED) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val inspected = buckets.getOrNull(selectedIdx)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = inspected?.let { "${it.label} · ${formatMetricValue(it.valueFor(metric), metric)}" }
                    ?: if (hasData) tr(R.string.stats_tap_bar_hint) else tr(R.string.stats_no_records),
                style = MaterialTheme.typography.labelMedium,
                color = if (inspected != null) scheme.primary else scheme.onSurfaceVariant,
            )
            Text(
                text = tr(R.string.stats_peak, formatMetricValue(if (hasData) maxVal else 0.0, metric)),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .pointerInput(buckets) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty() && size.width > 0) {
                            val idx = ((offset.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                            selectedIdx = idx
                        }
                    }
                },
        ) {
            if (buckets.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            val slotW = w / buckets.size
            val barW = (slotW * 0.58f).coerceIn(4.dp.toPx(), 26.dp.toPx())
            val progress = animProgress.value

            val gridColor = scheme.outlineVariant.copy(alpha = 0.35f)
            drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, h - 1f), Offset(w, h - 1f), strokeWidth = 1f)

            buckets.forEachIndexed { idx, bucket ->
                val v = bucket.valueFor(metric)
                val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f) * progress
                val barH = if (v > 0.0) (ratio * (h - 14.dp.toPx())).coerceAtLeast(3.dp.toPx()) else 2.dp.toPx()
                val left = idx * slotW + (slotW - barW) / 2f
                val top = h - barH
                val isSel = idx == selectedIdx
                val col = when {
                    v <= 0.0 -> scheme.surfaceContainerHighest
                    isSel -> scheme.tertiary
                    else -> scheme.primary
                }
                drawRoundRect(
                    color = col,
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }

        if (buckets.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(buckets.first().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                if (buckets.size >= 3) {
                    Text(buckets[buckets.size / 2].label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                Text(buckets.last().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun InteractiveAreaChart(
    buckets: List<StatsBucket>,
    metric: StatsMetric,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    var selectedIdx by remember(buckets, metric) { mutableIntStateOf(-1) }
    val maxVal = remember(buckets, metric) {
        buckets.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1e-6) ?: 1.0
    }
    val hasData = remember(buckets, metric) { buckets.any { it.valueFor(metric) > 0.0 } }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(buckets, metric) {
        if (motion.style == MotionStyle.REDUCED) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compact) {
            val inspected = buckets.getOrNull(selectedIdx)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = inspected?.let { "${it.label} · ${formatMetricValue(it.valueFor(metric), metric)}" }
                        ?: if (hasData) tr(R.string.stats_tap_node_hint) else tr(R.string.stats_no_records),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (inspected != null) scheme.primary else scheme.onSurfaceVariant,
                )
                Text(
                    text = tr(R.string.stats_peak, formatMetricValue(if (hasData) maxVal else 0.0, metric)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 76.dp else 156.dp)
                .pointerInput(buckets) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty() && size.width > 0) {
                            val idx = ((offset.x / size.width) * (buckets.size - 1).coerceAtLeast(1))
                                .roundToInt()
                                .coerceIn(0, buckets.lastIndex)
                            selectedIdx = idx
                        }
                    }
                },
        ) {
            if (buckets.size < 2) return@Canvas
            val w = size.width
            val h = size.height
            val padY = 10.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val stepX = w / (buckets.size - 1).coerceAtLeast(1)
            val progress = animProgress.value

            val pts = buckets.mapIndexed { i, b ->
                val r = if (hasData) (b.valueFor(metric) / maxVal).toFloat().coerceIn(0f, 1f) * progress else 0f
                Offset(i * stepX, h - padY - r * usableH)
            }

            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 0 until pts.lastIndex) {
                    val p0 = pts[i]
                    val p1 = pts[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(pts.last().x, h)
                lineTo(pts.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(scheme.primary.copy(alpha = 0.25f * progress), Color.Transparent),
                    startY = 0f,
                    endY = h,
                ),
            )
            drawPath(
                path = linePath,
                color = scheme.primary,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
            )

            if (selectedIdx in pts.indices) {
                val p = pts[selectedIdx]
                drawLine(
                    color = scheme.primary.copy(alpha = 0.35f),
                    start = Offset(p.x, 0f),
                    end = Offset(p.x, h),
                    strokeWidth = 1.dp.toPx(),
                )
                drawCircle(color = scheme.background, radius = 5.5.dp.toPx(), center = p)
                drawCircle(color = scheme.primary, radius = 3.8.dp.toPx(), center = p)
            }
        }

        if (buckets.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(buckets.first().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                if (!compact && buckets.size >= 3) {
                    Text(buckets[buckets.size / 2].label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                Text(buckets.last().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ProviderDonutChart(
    slices: List<ProviderBreakdownSlice>,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    val fallback = scheme.secondary

    if (slices.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr(R.string.stats_no_distribution), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        return
    }

    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(slices, metric) {
        if (motion.style == MotionStyle.REDUCED) {
            animProgress.snapTo(1f)
        } else {
            animProgress.snapTo(0f)
            animProgress.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        }
    }

    val totalLabel = if (metric == StatsMetric.COST) {
        "$${String.format("%.3f", slices.sumOf { it.costUsd })}"
    } else {
        TokenEstimator.formatCompactCount(slices.sumOf { it.tokens }.toInt())
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(132.dp)) {
                val strokeW = 18.dp.toPx()
                val inset = strokeW / 2f
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                val progress = animProgress.value
                var startAngle = -90f
                slices.forEach { s ->
                    val sweep = (s.share * 360f * progress).coerceAtLeast(2f)
                    drawArc(
                        color = providerChartColor(s.provider, fallback),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                )
                Text(
                    text = if (metric == StatsMetric.COST) tr(R.string.stats_total_cost) else tr(R.string.stats_total_tokens),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            slices.forEach { s ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(providerChartColor(s.provider, fallback)),
                    )
                    ProviderBrandLogo(provider = s.provider, size = 15.dp)
                    Text(
                        text = s.provider.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${(s.share * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
