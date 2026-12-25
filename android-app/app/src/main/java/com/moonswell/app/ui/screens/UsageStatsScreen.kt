package com.moonswell.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.R
import com.moonswell.app.ui.theme.LocalBackdropLabel
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.*
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalSurfaceFrosted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date

private data class StatsSelection(
    val range: StatsTimeRange, val dates: UsageDates?, val metric: StatsMetric, val filters: UsageFilters,
)

@Composable
fun UsageStatsScreen(
    vaultSnapshot: VaultSnapshot,
    isDarkTheme: Boolean,
    onStartChat: () -> Unit,
    onPricing: () -> Unit,
) {
    var range by rememberSaveable { mutableStateOf(StatsTimeRange.DAY_7) }
    var dates by rememberSaveable(stateSaver = DatesSaver) { mutableStateOf<UsageDates?>(null) }
    var metric by rememberSaveable { mutableStateOf(StatsMetric.TOKENS) }
    var chart by rememberSaveable { mutableStateOf(StatsChartType.BAR) }
    var filters by rememberSaveable(stateSaver = FiltersSaver) { mutableStateOf(UsageFilters()) }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current.applicationContext
    val ledger = remember(context) { UsageLedger.get(context) }
    val ready by ledger.ready.collectAsStateWithLifecycle()
    val pending by ledger.pending.collectAsStateWithLifecycle()
    val ledgerError by ledger.unavailable.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var retrying by remember { mutableStateOf(false) }
    val all = vaultSnapshot.usageRecords
    val selection = StatsSelection(range, dates, metric, filters)
    // Publish the selected metric, filters, chart and ranking atomically. Keep the old report
    // while prices or source data are being refreshed, including the current scroll position.
    val snapshot by produceState<Pair<StatsSelection, UsageReport>?>(null, all, selection, ready, ledgerError) {
        if (!ready && !ledgerError && all.isEmpty()) return@produceState
        val f = selection.filters
        val report = withContext(Dispatchers.Default) {
            UsageReport.compute(all, selection.range, selection.metric, f.provider, f.source, f.card, f.search,
                dates = selection.dates)
        }
        value = selection to report
    }
    val report = snapshot?.second
    val visibleMetric = snapshot?.first?.metric ?: metric
    val scheme = MaterialTheme.colorScheme
    val alpha = if (LocalSurfaceFrosted.current) .82f else .96f
    val surface = scheme.surfaceContainer.copy(alpha = alpha)
    val filtered = filters.count > 0

    // A short loading placeholder would clamp the restored list to its first item when
    // coming back from model pricing. Only let the completed dashboard measure that state.
    val dashboard = rememberLazyListState()
    val placeholder = remember { LazyListState() }
    LazyColumn(
        state = if (report == null) placeholder else dashboard,
        modifier = Modifier.fillMaxSize().primaryListInsets(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("heading") {
            PageHeading(tr(R.string.stats_title)) {
                Row(
                    Modifier.bouncyClickable { sheet = true }.heightIn(min = 48.dp)
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(20.dp))
                    Text(tr(R.string.usage_filter), style = MaterialTheme.typography.labelLarge)
                    if (filtered) Badge(containerColor = scheme.primary, contentColor = scheme.onPrimary) {
                        Text(filters.count.toString())
                    }
                }
            }
        }
        item("dates") {
            Column {
                RangeSelector(range, dates) { next, selected ->
                    range = next
                    dates = selected
                }
                if (filtered) {
                    val summary = listOfNotNull(filters.provider?.localizedLabel(), filters.source?.sourceLabel(),
                        filters.card?.let { report?.cards(filters.source)?.get(it) },
                        filters.search.takeIf { it.isNotBlank() }).joinToString(" · ")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        IconButton(onClick = { filters = UsageFilters() }) {
                            Icon(Icons.Rounded.Close, tr(R.string.usage_clear))
                        }
                    }
                }
            }
        }
        if (ledgerError) item("storage") {
            FlowRow(Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.usage_storage_warning), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                TextButton(enabled = !retrying, onClick = {
                    retrying = true
                    scope.launch { try { ledger.retry() } finally { retrying = false } }
                }) { Text(tr(R.string.usage_retry)) }
            }
        }
        when {
            report == null && !ledgerError -> item("loading") {
                Box(Modifier.fillMaxWidth().height(280.dp).background(surface, MaterialTheme.shapes.large),
                    contentAlignment = Alignment.Center) {
                    val label = tr(R.string.usage_loading)
                    CircularProgressIndicator(Modifier.semantics { contentDescription = label })
                }
            }
            report == null || report.count == 0 -> if (!ledgerError) item("empty") {
                val fresh = all.isEmpty()
                val last = all.maxOfOrNull { it.timestampMs }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
                Column(Modifier.fillMaxWidth().background(surface, MaterialTheme.shapes.large).padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.BarChart, null, Modifier.size(32.dp), tint = scheme.onSurfaceVariant)
                    Text(tr(when {
                        fresh -> R.string.usage_empty
                        filtered -> R.string.usage_empty_filters
                        else -> R.string.usage_empty_range
                    }), style = MaterialTheme.typography.titleMedium)
                    FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = {
                        when {
                            fresh -> onStartChat()
                            filtered -> filters = UsageFilters()
                            last != null -> dates = UsageDates(last.minusDays(6), last)
                        }
                    }) {
                        Text(tr(when {
                            fresh -> R.string.usage_start
                            filtered -> R.string.usage_clear
                            else -> R.string.usage_recent
                        }))
                    }
                }
            }
            else -> {
                item("numbers") { MetricTiles(report, visibleMetric) { metric = it } }
                item("chart") {
                    UsageChart(report, visibleMetric, chart, surface, { metric = it }, { chart = it })
                }
                item("providers") {
                    Column {
                        Text(tr(R.string.usage_provider), style = MaterialTheme.typography.titleMedium)
                        ProviderOptions(filters.provider) { filters = filters.copy(provider = it) }
                    }
                }
                item("models") { UsageRanking(report, visibleMetric, surface) }
                item("activity") {
                    GithubHeatmapCard(grid = report.heatmap, isDarkTheme = isDarkTheme, surfaceAlpha = alpha)
                }
                item("detail") {
                    UsageDetails(report, details, surface, onPricing) { details = !details }
                }
            }
        }
        if (pending > 0) item("pending") {
            Text(localizedQuantity(R.plurals.usage_repricing, pending, pending),
                color = scheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (sheet && report != null) UsageFilterSheet(filters, report, { sheet = false }) {
        filters = it
        sheet = false
    }
}

@Composable
private fun MetricTiles(report: UsageReport, current: StatsMetric, onSelect: (StatsMetric) -> Unit) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val labels = listOf(
        StatsMetric.TOKENS to report.coverage.tokenLabel(report.tokens),
        StatsMetric.COST to report.coverage.priceLabel(report.cost),
        StatsMetric.REQUESTS to report.coverage.requestLabel(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { (metric, value) ->
                val active = current == metric
                val color = if (active) c.onPrimary else c.onSurface
                val title = metric.localizedLabel()
                Column(Modifier.widthIn(min = (103 * density.fontScale.coerceAtLeast(1f)).dp).weight(1f)
                    .semantics { selected = active }
                    .bouncyClickable { onSelect(metric) }
                    .background(if (active) c.primary else c.surfaceContainer, MaterialTheme.shapes.medium)
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, color = color.copy(alpha = .85f), style = MaterialTheme.typography.labelMedium)
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
                }
            }
        }
        val notes = listOfNotNull(
            report.coverage.costNote(report.cost),
            if (report.coverage.unmeasured > 0) tr(if (report.coverage.unmeasured == report.count)
                R.string.usage_unknown else R.string.usage_incomplete) else null,
            if (current == StatsMetric.REQUESTS && report.legacy > 0) tr(R.string.usage_no_counts) else null,
        )
        if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = MaterialTheme.typography.labelMedium,
            color = LocalBackdropLabel.current, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun UsageChart(
    report: UsageReport, metric: StatsMetric, chart: StatsChartType, color: Color,
    onMetric: (StatsMetric) -> Unit, onChart: (StatsChartType) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val caption = when {
        metric == StatsMetric.CACHE && chart == StatsChartType.DONUT -> tr(R.string.stats_cache_reads)
        metric == StatsMetric.CACHE && report.input > 0 ->
            metric.localizedLabel() + " · " + formatMetricValue(100.0 * report.reads / report.input, metric)
        else -> metric.localizedLabel()
    }
    Column(Modifier.fillMaxWidth().background(color, MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Box {
                Row(Modifier.bouncyClickable { menu = true }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(caption, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Rounded.ExpandMore, tr(R.string.usage_graph_value), Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    StatsMetric.entries.forEach { option ->
                        DropdownMenuItem(text = { Text(option.localizedLabel()) },
                            trailingIcon = { if (option == metric) Icon(Icons.Rounded.Check, null) },
                            onClick = { menu = false; onMetric(option) })
                    }
                }
            }
            Row {
                StatsChartType.entries.forEach { item ->
                    val active = chart == item
                    val icon = when (item) {
                        StatsChartType.BAR -> Icons.Rounded.BarChart
                        StatsChartType.AREA -> Icons.AutoMirrored.Rounded.ShowChart
                        StatsChartType.DONUT -> Icons.Rounded.DonutLarge
                    }
                    Box(Modifier.size(48.dp).semantics { selected = active }.bouncyClickable { onChart(item) },
                        contentAlignment = Alignment.Center) {
                        Icon(icon, item.localizedLabel(),
                            Modifier.background(if (active) c.primary else Color.Transparent, MaterialTheme.shapes.small)
                                .padding(horizontal = 10.dp, vertical = 7.dp).size(21.dp),
                            tint = if (active) c.onPrimary else c.onSurfaceVariant)
                    }
                }
            }
        }
        when (chart) {
            StatsChartType.BAR -> InteractiveBarChart(report.series, metric)
            StatsChartType.AREA -> InteractiveAreaChart(report.series, metric)
            StatsChartType.DONUT -> ProviderDonutChart(report.slices, metric)
        }
    }
}

@Composable
private fun UsageRanking(report: UsageReport, metric: StatsMetric, color: Color) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(color, MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.stats_model_ranking), style = MaterialTheme.typography.titleMedium)
            Text(if (metric == StatsMetric.CACHE) tr(R.string.stats_cache_reads) else metric.localizedLabel(),
                style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
        report.ranking.forEach { row ->
            val amount = when (metric) {
                StatsMetric.TOKENS -> row.coverage.tokenLabel(row.tokens)
                StatsMetric.COST -> row.coverage.priceLabel(row.costUsd)
                StatsMetric.REQUESTS -> row.coverage.requestLabel()
                StatsMetric.CACHE -> row.coverage.tokenLabel(row.readTokens)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ProviderBrandLogo(provider = row.key.provider, size = 20.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(row.key.model, style = MaterialTheme.typography.bodyMedium)
                    Text(listOfNotNull(row.label, row.coverage.priceLabel(row.costUsd).takeIf { metric != StatsMetric.COST },
                        row.coverage.costNote(row.costUsd)).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
                Text(amount, Modifier.widthIn(max = (112 * LocalDensity.current.fontScale.coerceAtMost(1.35f)).dp),
                    style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun UsageDetails(
    report: UsageReport, expanded: Boolean, color: Color, onPricing: () -> Unit, toggle: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val state = tr(if (expanded) R.string.ui_expanded else R.string.ui_collapsed)
    Column(Modifier.fillMaxWidth().background(color, MaterialTheme.shapes.large)) {
        Row(Modifier.fillMaxWidth().semantics { stateDescription = state }.bouncyClickable(onClick = toggle)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.usage_more), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(tr(R.string.usage_count, report.count), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun Line(value: String) { Text(value, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
            Line(tr(R.string.usage_calls, report.turns, report.requests, report.remote))
            Line(tr(R.string.usage_detail, report.missing, report.unknown, report.failed))
            Line(tr(R.string.usage_breakdown, report.reported, report.estimated, report.threads))
            Line(tr(R.string.usage_all_amount) + " · " + report.coverage.priceLabel(report.cost))
            if (report.free > 0 || report.active > 0 || report.legacy > 0)
                Line(tr(R.string.usage_import_detail, report.free, report.active, report.legacy))
            if (report.subscriptions > 0) {
                val cost = report.equivalent?.let { formatMetricValue(it, StatsMetric.COST) }
                Line(if (cost == null) tr(R.string.usage_sub_amount) else tr(R.string.usage_equivalent, cost))
                if (cost != null && report.unpricedSubscription > 0) Line(tr(R.string.usage_part_unknown))
            }
            if (report.unknownBilling > 0) Line(tr(R.string.usage_billing_unknown) + " · " + report.unknownBilling)
            report.oldest?.let { Line(tr(R.string.usage_oldest, DateFormat.getDateInstance().format(Date(it)))) }
            TextButton(onClick = onPricing) { Text(tr(R.string.usage_prices)) }
        }
    }
}
