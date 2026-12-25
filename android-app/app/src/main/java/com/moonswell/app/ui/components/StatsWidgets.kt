package com.moonswell.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import com.moonswell.app.data.UsageCoverage
import com.moonswell.app.ui.i18n.localizedLabel
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moonswell.app.R
import com.moonswell.app.data.HeatmapCell
import com.moonswell.app.data.ProviderBreakdownSlice
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.StatsBucket
import com.moonswell.app.data.StatsMetric
import com.moonswell.app.data.TodayUsageSummary
import com.moonswell.app.harness.TokenEstimator
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.MotionTiming
import com.moonswell.app.ui.theme.ProviderThemes
import kotlin.math.roundToInt

fun formatMetricValue(value: Double, metric: StatsMetric): String = when (metric) {
    StatsMetric.TOKENS -> TokenEstimator.formatCompactCount(value.toLong())
    StatsMetric.REQUESTS -> java.text.NumberFormat.getIntegerInstance().format(value.toLong())
    StatsMetric.COST -> "$${String.format(java.util.Locale.US, "%.4f", value)}"
    StatsMetric.CACHE -> "${value.roundToInt()}%"
}

@Composable
internal fun UsageCoverage.priceLabel(cost: Double): String = when {
    count > 0 && subscriptions == count -> tr(R.string.usage_sub)
    count > 0 && free == count -> tr(R.string.usage_free)
    cost == 0.0 && pending > 0 -> tr(R.string.usage_pending)
    cost == 0.0 && unpriced > 0 -> tr(R.string.usage_price_unknown)
    else -> formatMetricValue(cost, StatsMetric.COST)
}

internal fun UsageCoverage.requestLabel(): String = if (legacy > 0 && requests == 0) "—"
    else formatMetricValue(requests.toDouble(), StatsMetric.REQUESTS)

@Composable
internal fun UsageCoverage.costNote(amount: Double): String? = when {
    pending > 0 && amount > 0 -> tr(R.string.usage_part_cost)
    unpriced > 0 && amount > 0 -> tr(R.string.usage_part_unknown)
    else -> null
}

internal fun UsageCoverage.tokenLabel(tokens: Long): String = when {
    count > 0 && count == unmeasured -> "—"
    else -> TokenEstimator.formatCompactCount(tokens)
}

@Composable
private fun StatsBucket.labelFor(metric: StatsMetric) = when (metric) {
    StatsMetric.REQUESTS -> coverage.requestLabel()
    StatsMetric.COST -> listOfNotNull(coverage.priceLabel(costUsd), coverage.costNote(costUsd)).joinToString(" · ")
    StatsMetric.TOKENS -> coverage.tokenLabel(tokens)
    StatsMetric.CACHE -> if (totalInputTokens > 0L) formatMetricValue(valueFor(metric), metric) else "—"
}

@Composable
private fun List<StatsBucket>.peakLabel(metric: StatsMetric): String {
    val peak = maxOfOrNull { it.valueFor(metric) } ?: 0.0
    val coverage = remember(this) { fold(UsageCoverage()) { result, bucket -> result + bucket.coverage } }
    return when (metric) {
        StatsMetric.REQUESTS -> if (coverage.legacy > 0 && coverage.requests == 0) "—" else formatMetricValue(peak, metric)
        StatsMetric.COST -> coverage.priceLabel(peak)
        StatsMetric.TOKENS -> coverage.tokenLabel(peak.toLong())
        StatsMetric.CACHE -> if (any { it.totalInputTokens > 0 }) formatMetricValue(peak, metric) else "—"
    }
}

/** A chart is one adjustable control for TalkBack and a physical keyboard. */
private fun Modifier.chartInspection(
    count: Int,
    index: Int,
    title: String,
    value: String,
    inspect: (Int) -> Unit,
): Modifier {
    if (count < 2) return semantics { contentDescription = title; stateDescription = value }.focusable()
    val current = index.takeIf { it in 0 until count } ?: (count - 1)
    fun move(next: Int): Boolean {
        if (next !in 0 until count || next == index) return false
        inspect(next)
        return true
    }
    return semantics {
        contentDescription = title
        stateDescription = value
        progressBarRangeInfo = ProgressBarRangeInfo(current.toFloat(), 0f..(count - 1).toFloat(), count - 2)
        setProgress { it.isFinite() && move(it.roundToInt().coerceIn(0, count - 1)) }
    }.onKeyEvent { event ->
        event.type == KeyEventType.KeyDown && when (event.key) {
            Key.DirectionLeft -> move(current - 1)
            Key.DirectionRight -> move(current + 1)
            Key.MoveHome -> move(0)
            Key.MoveEnd -> move(count - 1)
            else -> false
        }
    }.focusable()
}

@Composable
private fun Modifier.seriesInspection(
    buckets: List<StatsBucket>, index: Int, metric: StatsMetric, inspect: (Int) -> Unit,
): Modifier {
    val item = buckets.getOrNull(index) ?: buckets.lastOrNull() ?: return this
    return chartInspection(buckets.size, index, metric.localizedLabel(),
        "${item.label} · ${item.labelFor(metric)}", inspect)
}

fun providerChartColor(provider: ProviderType, fallback: Color): Color = when (provider) {
    ProviderType.OPENAI -> Color(0xFF10A37F)
    ProviderType.GOOGLE -> Color(0xFFF0A11E)
    ProviderType.ANTHROPIC -> ProviderThemes.ClaudeCoralDark
    ProviderType.DEEPSEEK -> ProviderThemes.DeepSeekBlue
    ProviderType.CUSTOM -> fallback
}

@Composable
fun GithubHeatmapCard(
    grid: List<List<HeatmapCell>>,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    surfaceAlpha: Float = 0.94f,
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

    val days = remember(grid) {
        grid.flatten().filter { it.included }
    }
    fun HeatmapCell.tokensLabel() = coverage.tokenLabel(tokens)
    val current = selectedCell ?: days.lastOrNull()
    val detail = current?.let { "${it.dateLabel} · ${it.tokensLabel()} · ${it.coverage.priceLabel(it.costUsd)}" }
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr(R.string.stats_heatmap_title),
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                val info = detail.takeIf { selectedCell != null } ?: when {
                    days.isEmpty() -> ""
                    days.size == 1 -> days.first().dateLabel
                    else -> "${days.first().dateLabel} – ${days.last().dateLabel}"
                }
                Text(
                    text = info,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedCell != null) scheme.primary else scheme.onSurfaceVariant,
                )
            }

            val inspection = Modifier.fillMaxWidth()
                .chartInspection(days.size, days.indexOfFirst { it.dayStartMs == current?.dayStartMs }, tr(R.string.stats_heatmap_title), detail.orEmpty()) {
                    selectedCell = days[it]
                }
            if (days.size in 1..42) {
                CalendarHeatmap(days, levelColors, selectedCell, inspection) { selectedCell = it }
            } else BoxWithConstraints(modifier = inspection) {
                val factor = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val labelColWidth = 18.dp * factor
                val gridAvailWidth = (maxWidth - labelColWidth - 6.dp).coerceAtLeast(160.dp)
                val fittedCell = ((gridAvailWidth - cellGap * (cols - 1)) / cols)
                    .coerceIn(13.dp * factor, 17.dp * factor)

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
                                            .background(if (cell.included) levelColors[cell.level.coerceIn(0, 4)] else Color.Transparent)
                                            .then(
                                                if (isSel) Modifier.background(scheme.primary.copy(alpha = 0.28f))
                                                else Modifier,
                                            )
                                            .pointerInput(cell) {
                                                detectTapGestures { if (cell.included) selectedCell = cell }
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

/** For a short range the calendar runs left-to-right. A seven-day span fills a single row. */
@Composable
private fun CalendarHeatmap(
    days: List<HeatmapCell>, palette: List<Color>, selected: HeatmapCell?, modifier: Modifier,
    onSelect: (HeatmapCell) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val digits = remember(locale) { java.text.SimpleDateFormat("d", locale) }
    val weekdays = remember(locale) { java.text.SimpleDateFormat("EEEEE", locale) }
    val columns = minOf(7, days.size)
    val factor = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.take(columns).forEach { day ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(weekdays.format(java.util.Date(day.dayStartMs)), style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        days.chunked(columns).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { cell ->
                    val color = palette[cell.level.coerceIn(0, 4)]
                    val outline = if (selected == cell) Modifier.border(2.dp, c.onSurface, MaterialTheme.shapes.small)
                        else Modifier
                    Box(
                        Modifier.weight(1f).height(36.dp * factor).then(outline)
                            .background(color, MaterialTheme.shapes.small)
                            .pointerInput(cell) { detectTapGestures { onSelect(cell) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(digits.format(java.util.Date(cell.dayStartMs)),
                            color = if (color.luminance() > .18f) Color.Black else Color.White,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
                repeat(columns - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun TodaySummaryCard(
    summary: TodayUsageSummary,
    modifier: Modifier = Modifier,
    surfaceAlpha: Float = 0.94f,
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_today_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(tr(R.string.stats_today_turns, summary.turns), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            val tile = Modifier.widthIn(min = (99 * LocalDensity.current.fontScale).dp)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MiniKpiTile(
                    label = tr(R.string.stats_metric_tokens),
                    value = summary.coverage.tokenLabel(summary.tokens),
                    accent = scheme.primary,
                    modifier = tile.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cost),
                    value = listOfNotNull(summary.coverage.priceLabel(summary.costUsd),
                        summary.coverage.costNote(summary.costUsd)).joinToString(" · "),
                    accent = scheme.secondary,
                    modifier = tile.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cache),
                    value = if (summary.hasInput) "${(summary.cacheHitRate * 100f).roundToInt()}%" else "—",
                    accent = scheme.tertiary,
                    modifier = tile.weight(1f),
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
                modifier = Modifier.heightIn(min = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(platformStyle = noFontPad),
                    color = scheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier.heightIn(min = 22.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = noFontPad,
                    ),
                    color = scheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun MiniSevenDayTrendCard(
    buckets: List<StatsBucket>,
    modifier: Modifier = Modifier,
    surfaceAlpha: Float = 0.94f,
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_trend_7d), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(
                    text = "${TokenEstimator.formatCompactCount(totalTokens)} · $${String.format(java.util.Locale.US, "%.3f", totalCost)}",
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
    var selectedIdx by remember(buckets, metric) { mutableIntStateOf(-1) }
    val maxVal = remember(buckets, metric) {
        buckets.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1e-6) ?: 1.0
    }
    // Updating prices or receiving a new row must never collapse a visible chart to zero.
    val animate = allowAmbientMotion()
    val animProgress = remember(metric) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate, metric) {
        if (!animate) animProgress.snapTo(1f)
        else if (animProgress.value < 1f) animProgress.animateTo(1f, tween(MotionTiming.EXPAND, easing = FastOutSlowInEasing))
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val inspected = buckets.getOrNull(selectedIdx)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = inspected?.let { "${it.label} · ${it.labelFor(metric)}" }
                    ?: buckets.lastOrNull()?.let { "${it.label} · ${it.labelFor(metric)}" } ?: "—",
                style = MaterialTheme.typography.labelMedium,
                color = if (inspected != null) scheme.primary else scheme.onSurfaceVariant,
            )
            Text(
                text = tr(R.string.stats_peak, buckets.peakLabel(metric)),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .seriesInspection(buckets, selectedIdx, metric) { selectedIdx = it }
                .pointerInput(buckets, metric) {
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
                if (buckets.size > 1) Text(buckets.last().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun InteractiveAreaChart(
    buckets: List<StatsBucket>,
    metric: StatsMetric,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    var selectedIdx by remember(buckets, metric) { mutableIntStateOf(-1) }
    val maxVal = remember(buckets, metric) {
        buckets.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1e-6) ?: 1.0
    }
    val hasData = remember(buckets, metric) { buckets.any { it.valueFor(metric) > 0.0 } }

    // Updating prices or receiving a new row must never collapse a visible chart to zero.
    val animate = allowAmbientMotion()
    val animProgress = remember(metric) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate, metric) {
        if (!animate) animProgress.snapTo(1f)
        else if (animProgress.value < 1f) animProgress.animateTo(1f, tween(MotionTiming.EXPAND, easing = FastOutSlowInEasing))
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compact) {
            val inspected = buckets.getOrNull(selectedIdx)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = inspected?.let { "${it.label} · ${it.labelFor(metric)}" }
                        ?: buckets.lastOrNull()?.let { "${it.label} · ${it.labelFor(metric)}" } ?: "—",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (inspected != null) scheme.primary else scheme.onSurfaceVariant,
                )
                Text(
                    text = tr(R.string.stats_peak, buckets.peakLabel(metric)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 76.dp else 156.dp)
                .seriesInspection(buckets, selectedIdx, metric) { selectedIdx = it }
                .pointerInput(buckets, metric) {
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
            if (buckets.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            val padY = 10.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val stepX = w / (buckets.size - 1).coerceAtLeast(1)
            val progress = animProgress.value

            val pts = buckets.mapIndexed { i, b ->
                val r = if (hasData) (b.valueFor(metric) / maxVal).toFloat().coerceIn(0f, 1f) * progress else 0f
                Offset(if (buckets.size == 1) w / 2 else i * stepX, h - padY - r * usableH)
            }

            if (pts.size == 1) {
                drawCircle(scheme.primary.copy(alpha = 0.15f), 10.dp.toPx(), pts.first())
                drawCircle(scheme.primary, 4.dp.toPx(), pts.first())
                return@Canvas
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
                if (!compact && buckets.size >= 3 && buckets.first().label.length <= 5) {
                    Text(buckets[buckets.size / 2].label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                if (buckets.size > 1) Text(buckets.last().label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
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
    val fallback = Color(0xFF926AD8)

    if (slices.none { it.share > 0f }) {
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

    // Updating prices or receiving a new row must never collapse a visible chart to zero.
    val animate = allowAmbientMotion()
    val animProgress = remember(metric) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate, metric) {
        if (!animate) animProgress.snapTo(1f)
        else if (animProgress.value < 1f) animProgress.animateTo(1f, tween(MotionTiming.EXPAND, easing = FastOutSlowInEasing))
    }

    val coverage = slices.fold(UsageCoverage()) { total, item -> total + item.coverage }
    val totalLabel = when (metric) {
        StatsMetric.REQUESTS -> coverage.requestLabel()
        StatsMetric.COST -> coverage.priceLabel(slices.sumOf { it.costUsd })
        StatsMetric.CACHE -> coverage.tokenLabel(slices.sumOf { it.cacheReadTokens })
        StatsMetric.TOKENS -> coverage.tokenLabel(slices.sumOf { it.tokens })
    }
    val title = tr(when (metric) {
        StatsMetric.REQUESTS -> R.string.usage_requests
        StatsMetric.COST -> R.string.usage_cost
        StatsMetric.CACHE -> R.string.stats_cache_reads
        StatsMetric.TOKENS -> R.string.stats_total_tokens
    })
    val big = LocalDensity.current.fontScale > 1.25f || totalLabel.length > 9

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        itemVerticalAlignment = Alignment.CenterVertically,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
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
                    if (s.share <= 0f) return@forEach
                    val sweep = s.share * 360f * progress
                    drawArc(
                        color = providerChartColor(s.provider, fallback),
                        startAngle = startAngle,
                        sweepAngle = if (s.share == 1f) sweep else sweep - minOf(1.5f, sweep * 0.08f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
            if (!big) Column(Modifier.width(95.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = totalLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier.widthIn(min = 188.dp).weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (big) Text("$title · $totalLabel", style = MaterialTheme.typography.titleMedium)
            slices.filter { it.share > 0f }.forEach { s ->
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
