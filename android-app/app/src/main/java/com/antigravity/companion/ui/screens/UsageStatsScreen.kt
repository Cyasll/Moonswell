package com.antigravity.companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.LayoutConfig
import com.antigravity.companion.data.NewSessionWidgetOption
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.StatsChartType
import com.antigravity.companion.data.StatsMetric
import com.antigravity.companion.data.StatsTimeRange
import com.antigravity.companion.data.UsageAnalytics
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.harness.TokenEstimator
import com.antigravity.companion.ui.components.GithubHeatmapCard
import com.antigravity.companion.ui.components.InteractiveAreaChart
import com.antigravity.companion.ui.components.InteractiveBarChart
import com.antigravity.companion.ui.components.MiniKpiTile
import com.antigravity.companion.ui.components.ProviderBrandLogo
import com.antigravity.companion.ui.components.ProviderDonutChart
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted
import kotlin.math.roundToInt

@Composable
fun UsageStatsScreen(
    vaultSnapshot: VaultSnapshot,
    layout: LayoutConfig,
    isDarkTheme: Boolean,
    onUpdateLayout: ((LayoutConfig) -> LayoutConfig) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val triggerHaptic = rememberHapticTrigger()
    val surfaceAlpha = if (frosted) 0.80f else 0.94f

    var selectedRange by remember { mutableStateOf(StatsTimeRange.DAY_14) }
    var selectedMetric by remember { mutableStateOf(StatsMetric.TOKENS) }
    var selectedChart by remember { mutableStateOf(StatsChartType.BAR) }
    var providerFilter by remember { mutableStateOf<ProviderType?>(null) }
    var query by remember { mutableStateOf("") }

    val filteredRecords = remember(vaultSnapshot.usageRecords, providerFilter, query) {
        UsageAnalytics.filterRecords(vaultSnapshot.usageRecords, providerFilter, query)
    }
    val series = remember(filteredRecords, selectedRange) {
        UsageAnalytics.aggregateSeries(filteredRecords, selectedRange)
    }
    val heatmap = remember(filteredRecords) {
        UsageAnalytics.buildGithubHeatmap(filteredRecords, weeks = 16)
    }
    val providerSlices = remember(filteredRecords, selectedMetric) {
        UsageAnalytics.aggregateByProvider(filteredRecords, selectedMetric)
    }

    val totalTokens = remember(series) { series.sumOf { it.tokens } }
    val totalCost = remember(series) { series.sumOf { it.costUsd } }
    val avgCacheHit = remember(series) {
        val cRead = series.sumOf { it.cacheReadTokens }
        val denom = series.sumOf { it.totalInputTokens }
        if (denom > 0L) ((cRead.toFloat() / denom.toFloat()) * 100f).roundToInt() else 0
    }

    val modelTotals = remember(filteredRecords) {
        filteredRecords
            .groupBy { it.modelId to it.provider }
            .map { (key, list) ->
                Triple(key, list.sumOf { it.totalTokens.toLong() }, list.sumOf { it.costUsd })
            }
            .sortedByDescending { it.second }
            .take(6)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.stats_title), style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                    contentColor = scheme.onSurfaceVariant,
                ) {
                    Text(
                        text = "${filteredRecords.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MiniKpiTile(
                    label = tr(R.string.stats_metric_tokens),
                    value = TokenEstimator.formatCompactCount(totalTokens.toInt()),
                    accent = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cost),
                    value = "$${String.format("%.4f", totalCost)}",
                    accent = scheme.secondary,
                    modifier = Modifier.weight(1f),
                )
                MiniKpiTile(
                    label = tr(R.string.stats_metric_cache),
                    value = "$avgCacheHit%",
                    accent = scheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Filter Chips + Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatsFilterPill(
                        label = tr(R.string.memory_cat_all),
                        selected = providerFilter == null,
                        provider = null,
                        showLogo = false,
                        onClick = {
                            triggerHaptic()
                            providerFilter = null
                        },
                    )
                    ProviderType.entries.forEach { pt ->
                        StatsFilterPill(
                            label = pt.localizedLabel(),
                            selected = providerFilter == pt,
                            provider = pt,
                            showLogo = true,
                            onClick = {
                                triggerHaptic()
                                providerFilter = if (providerFilter == pt) null else pt
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr(R.string.chat_search_models)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = CircleShape,
                )
            }
        }

        // Main Interactive Chart Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Range Segmented Row
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerLow,
                        contentColor = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            StatsTimeRange.entries.forEach { range ->
                                val sel = selectedRange == range
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.96f) { selectedRange = range },
                                    shape = CircleShape,
                                    color = if (sel) scheme.primaryContainer else Color.Transparent,
                                    contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                ) {
                                    Text(
                                        text = range.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sel) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 7.dp).let { mod -> mod },
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    // Metric & Chart Type aligned row with subtle divider
                    val noPad = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatsMetric.entries.forEach { m ->
                                val sel = selectedMetric == m
                                Surface(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .bouncyClickable(pressedScale = 0.95f) { selectedMetric = m },
                                    shape = CircleShape,
                                    color = if (sel) scheme.primary else scheme.surfaceContainerHigh,
                                    contentColor = if (sel) scheme.onPrimary else scheme.onSurface,
                                ) {
                                    androidx.compose.foundation.layout.Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                    ) {
                                        Text(
                                            text = m.localizedLabel(),
                                            style = MaterialTheme.typography.labelSmall.copy(platformStyle = noPad),
                                            color = if (sel) scheme.onPrimary else scheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(scheme.outlineVariant.copy(alpha = 0.55f)),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatsChartType.entries.forEach { ct ->
                                val sel = selectedChart == ct
                                Surface(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .bouncyClickable(pressedScale = 0.95f) { selectedChart = ct },
                                    shape = CircleShape,
                                    color = if (sel) scheme.secondaryContainer else scheme.surfaceContainerLow,
                                    contentColor = if (sel) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                ) {
                                    androidx.compose.foundation.layout.Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 9.dp),
                                    ) {
                                        Text(
                                            text = ct.localizedLabel(),
                                            style = MaterialTheme.typography.labelSmall.copy(platformStyle = noPad),
                                            color = if (sel) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (selectedChart) {
                        StatsChartType.BAR -> InteractiveBarChart(buckets = series, metric = selectedMetric)
                        StatsChartType.AREA -> InteractiveAreaChart(buckets = series, metric = selectedMetric)
                        StatsChartType.DONUT -> ProviderDonutChart(slices = providerSlices, metric = selectedMetric)
                    }
                }
            }
        }

        // GitHub-style Contribution Heatmap
        item {
            GithubHeatmapCard(
                grid = heatmap,
                isDarkTheme = isDarkTheme,
                compact = false,
                surfaceAlpha = surfaceAlpha,
            )
        }

        // Default New-Session Welcome Stats Widget Selector
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(tr(R.string.stats_default_widget_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        NewSessionWidgetOption.entries.forEach { opt ->
                            val sel = layout.newSessionWidget == opt
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .bouncyClickable(pressedScale = 0.95f) {
                                        onUpdateLayout { it.copy(newSessionWidget = opt) }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (sel) scheme.primaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (sel) 1.5.dp else 1.dp,
                                    if (sel) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Text(
                                    text = opt.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                    maxLines = 1,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Models Ranking
        if (modelTotals.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                    contentColor = scheme.onSurface,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr(R.string.stats_model_ranking), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        modelTotals.forEach { (key, tok, cost) ->
                            val (modelId, prov) = key
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ProviderBrandLogo(provider = prov, size = 18.dp)
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${TokenEstimator.formatCompactCount(tok.toInt())} · $${String.format("%.4f", cost)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsFilterPill(
    label: String,
    selected: Boolean,
    provider: ProviderType?,
    showLogo: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.bouncyClickable(pressedScale = 0.95f, onClick = onClick),
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showLogo) {
                ProviderBrandLogo(
                    provider = provider,
                    size = 15.dp,
                    openAiTint = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
