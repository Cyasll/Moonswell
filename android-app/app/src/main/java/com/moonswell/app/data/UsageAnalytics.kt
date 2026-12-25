package com.moonswell.app.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.ZoneId
import java.time.ZonedDateTime

enum class StatsTimeRange(val id: String, val label: String) {
    HOUR_24("hour", "小时"),
    DAY_7("7d", "近 7 天"),
    DAY_14("day", "日"),
    DAY_30("30d", "近 30 天"),
    MONTH_TO_DATE("mtd", "本月"),
    WEEK_12("week", "周"),
    MONTH_12("month", "月"),
}

enum class StatsMetric(val id: String, val label: String) {
    TOKENS("tokens", "Tokens"),
    COST("cost", "开销"),
    REQUESTS("requests", "API 请求"),
    CACHE("cache", "缓存命中率"),
}

enum class StatsChartType(val id: String, val label: String) {
    BAR("bar", "柱状"),
    AREA("area", "折线"),
    DONUT("donut", "分布"),
}

/** DatePicker values represent UTC midnights. Ledger boundaries use the device's local date. */
data class UsageDates(val first: LocalDate, val last: LocalDate) {
    init { require(!last.isBefore(first)) }
    val endExclusive: LocalDate get() = last.plusDays(1)
}

internal val UsageRecord.isApiRequest: Boolean
    get() = source == CallSource.API && measurement != Measurement.LEGACY

// Guard against stale imported or estimated amounts on a subscription or unbilled row.
internal val UsageRecord.apiCost: Double
    get() = if (billing == Billing.API && priceState == PriceState.ESTIMATED) costUsd else 0.0

/** A graph point can have measured tokens while its cost remains unresolved. */
data class UsageCoverage(
    val count: Int = 0,
    val unmeasured: Int = 0,
    val unpriced: Int = 0,
    val pending: Int = 0,
    val subscriptions: Int = 0,
    val free: Int = 0,
    val requests: Int = 0,
    val legacy: Int = 0,
) {
    operator fun plus(other: UsageCoverage) = UsageCoverage(
        count + other.count, unmeasured + other.unmeasured, unpriced + other.unpriced,
        pending + other.pending, subscriptions + other.subscriptions, free + other.free,
        requests + other.requests, legacy + other.legacy,
    )
    companion object {
        fun of(records: List<UsageRecord>) = UsageCoverage(
            count = records.size,
            requests = records.count { it.isApiRequest },
            legacy = records.count { it.measurement == Measurement.LEGACY },
            unmeasured = records.count { it.measurement == Measurement.UNKNOWN },
            unpriced = records.count {
                it.billing == Billing.UNKNOWN || (it.billing == Billing.API &&
                    (it.priceState == PriceState.UNKNOWN || it.measurement == Measurement.UNKNOWN))
            },
            pending = records.count { it.billing == Billing.API && it.priceState == PriceState.PENDING },
            subscriptions = records.count { it.billing == Billing.SUBSCRIPTION },
            free = records.count { it.priceState == PriceState.FREE },
        )
    }
}

data class StatsBucket(
    val label: String,
    val tokens: Long,
    val costUsd: Double,
    val cacheReadTokens: Long,
    val totalInputTokens: Long,
    val coverage: UsageCoverage = UsageCoverage(),
) {
    val cacheHitRate: Float
        get() = if (totalInputTokens <= 0L) 0f else (cacheReadTokens.toFloat() / totalInputTokens.toFloat()).coerceIn(0f, 1f)

    fun valueFor(metric: StatsMetric): Double = when (metric) {
        StatsMetric.TOKENS -> tokens.toDouble()
        StatsMetric.COST -> costUsd
        StatsMetric.REQUESTS -> coverage.requests.toDouble()
        StatsMetric.CACHE -> (cacheHitRate * 100.0)
    }
}

data class HeatmapCell(
    val dateLabel: String,
    val dayStartMs: Long,
    val tokens: Long,
    val costUsd: Double,
    val level: Int, // 0..4 GitHub intensity level
    val coverage: UsageCoverage = UsageCoverage(),
    val included: Boolean = true,
)

data class ProviderBreakdownSlice(
    val provider: ProviderType,
    val tokens: Long,
    val costUsd: Double,
    val share: Float,
    val cacheReadTokens: Long = 0L,
    val coverage: UsageCoverage = UsageCoverage(),
)

data class TodayUsageSummary(
    val tokens: Long,
    val costUsd: Double,
    val cacheHitRate: Float,
    val turns: Int,
    val pending: Boolean = false,
    val subscriptionOnly: Boolean = false,
    val unknown: Boolean = false,
    val coverage: UsageCoverage = UsageCoverage(),
    val hasInput: Boolean = false,
)

/**
 * Pure Kotlin usage analytics & GitHub-style contribution heatmap engine.
 */
object UsageAnalytics {

    internal fun buckets(range: StatsTimeRange, nowMs: Long, dates: UsageDates?): List<ZonedDateTime> {
        val now = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val day = now.toLocalDate().atStartOfDay(now.zone)
        if (dates != null) {
            val days = ChronoUnit.DAYS.between(dates.first, dates.endExclusive)
            // Keep a long custom range inspectable on a narrow screen. Always include both endpoints.
            val step = (days + 30) / 31
            return (0L until days step step).map { dates.first.plusDays(it).atStartOfDay(now.zone) } +
                dates.endExclusive.atStartOfDay(now.zone)
        }
        return when (range) {
            StatsTimeRange.DAY_7 -> (6L downTo -1L).map { day.minusDays(it) }
            StatsTimeRange.DAY_30 -> (29L downTo -1L).map { day.minusDays(it) }
            StatsTimeRange.MONTH_TO_DATE -> (0..day.dayOfMonth).map { day.withDayOfMonth(1).plusDays(it.toLong()) }
            StatsTimeRange.HOUR_24 -> (23L downTo -1L).map { now.withMinute(0).withSecond(0).withNano(0).minusHours(it) }
            StatsTimeRange.DAY_14 -> (13L downTo -1L).map { day.minusDays(it) }
            StatsTimeRange.WEEK_12 -> (12L downTo 0L).map { day.plusDays(1).minusWeeks(it) }
            StatsTimeRange.MONTH_12 -> (11L downTo -1L).map { day.withDayOfMonth(1).minusMonths(it) }
        }
    }

    fun select(
        records: List<UsageRecord>, range: StatsTimeRange, provider: ProviderType? = null, query: String = "",
        source: CallSource? = null, card: String? = null, nowMs: Long = System.currentTimeMillis(),
        dates: UsageDates? = null,
    ): List<UsageRecord> {
        val edges = buckets(range, nowMs, dates)
        val start = edges.first().toInstant().toEpochMilli()
        val last = minOf(nowMs, edges.last().toInstant().toEpochMilli() - 1)
        return filterRecords(records, provider, query).filter {
            it.timestampMs in start..last && (source == null || it.source == source) && (card == null || it.cardId == card)
        }
    }

    fun filterRecords(
        records: List<UsageRecord>,
        providerFilter: ProviderType?,
        query: String,
    ): List<UsageRecord> {
        val q = query.trim().lowercase()
        return records.filter { r ->
            (providerFilter == null || r.provider == providerFilter) &&
                (q.isEmpty() ||
                    r.modelId.lowercase().contains(q) ||
                    r.cardLabel.lowercase().contains(q) ||
                    r.provider.displayName.lowercase().contains(q))
        }
    }

    /** One user prompt can cause retries, child sessions and hundreds of API requests. */
    fun turnCount(records: List<UsageRecord>): Int = records.mapTo(hashSetOf()) {
        it.parentTurnId ?: it.turnId.ifBlank { it.id }
    }.size

    fun summarizeToday(records: List<UsageRecord>, nowMs: Long = System.currentTimeMillis()): TodayUsageSummary {
        val startOfDay = startOfDayMs(nowMs)
        val today = records.filter { it.timestampMs in startOfDay..nowMs }
        val totalTok = today.sumOf { it.totalTokens.toLong() }
        val totalCost = today.sumOf { it.apiCost }
        val cacheRead = today.sumOf { it.cacheReadTokens.toLong() }
        val denom = today.sumOf { it.inputTokens.toLong() + it.cacheReadTokens + it.cacheWriteTokens }
        val hit = if (denom > 0L) (cacheRead.toFloat() / denom.toFloat()).coerceIn(0f, 1f) else 0f
        return TodayUsageSummary(tokens = totalTok, costUsd = totalCost, cacheHitRate = hit, turns = turnCount(today),
            coverage = UsageCoverage.of(today), hasInput = denom > 0,
            pending = today.any { it.priceState == PriceState.PENDING },
            subscriptionOnly = today.isNotEmpty() && today.all { it.billing == Billing.SUBSCRIPTION },
            unknown = today.any { it.measurement == Measurement.UNKNOWN || it.billing == Billing.UNKNOWN })
    }

    fun aggregateSeries(
        records: List<UsageRecord>,
        range: StatsTimeRange,
        nowMs: Long = System.currentTimeMillis(),
        dates: UsageDates? = null,
    ): List<StatsBucket> {
        val pattern = when {
            dates != null -> if (dates.first.year == dates.last.year) "M/d" else "yy/M/d"
            range == StatsTimeRange.HOUR_24 -> "HH"
            range == StatsTimeRange.MONTH_12 -> "yy/MM"
            else -> "M/d"
        }
        val format = SimpleDateFormat(pattern, Locale.getDefault())
        val bounds = buckets(range, nowMs, dates)
        val edges = bounds.map { it.toInstant().toEpochMilli() }
        val rows = List(edges.lastIndex) { mutableListOf<UsageRecord>() }
        for (row in records) {
            if (row.timestampMs > nowMs) continue
            val match = edges.binarySearch(row.timestampMs)
            val index = if (match < 0) -match - 2 else match
            rows.getOrNull(index)?.add(row)
        }
        return rows.mapIndexed { index, list ->
            val first = format.format(Date(edges[index]))
            val last = if (dates != null && bounds[index].plusDays(1) < bounds[index + 1])
                format.format(Date(edges[index + 1] - 1)) else null
            StatsBucket(
                label = if (last == null) first else "$first–$last",
                tokens = list.sumOf { it.totalTokens.toLong() },
                costUsd = list.sumOf { it.apiCost },
                cacheReadTokens = list.sumOf { it.cacheReadTokens.toLong() },
                totalInputTokens = list.sumOf { it.inputTokens.toLong() + it.cacheReadTokens + it.cacheWriteTokens },
                coverage = UsageCoverage.of(list),
            )
        }
    }

    /**
     * Generates a GitHub-style contribution calendar grid (columns = weeks, 7 rows = Mon..Sun).
     */
    fun buildGithubHeatmap(
        records: List<UsageRecord>,
        weeks: Int = 14,
        nowMs: Long = System.currentTimeMillis(),
        start: LocalDate? = null,
    ): List<List<HeatmapCell>> {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        val today = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val first = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks((weeks - 1).toLong())
        fun gridDay(offset: Long) = first.plusDays(offset).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val gridStart = gridDay(0)
        val dailyRows = HashMap<Long, MutableList<UsageRecord>>()
        val dailyTokens = HashMap<Long, Long>()
        val dailyCost = HashMap<Long, Double>()
        for (r in records) {
            if (r.timestampMs !in gridStart..nowMs) continue
            val dayKey = startOfDayMs(r.timestampMs)
            dailyRows.getOrPut(dayKey) { mutableListOf() }.add(r)
            dailyTokens[dayKey] = (dailyTokens[dayKey] ?: 0L) + r.totalTokens.toLong()
            dailyCost[dayKey] = (dailyCost[dayKey] ?: 0.0) + r.apiCost
        }

        val maxTok = dailyTokens.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L

        return (0 until weeks).map { w ->
            (0 until 7).map { d ->
                val dayStart = gridDay(w * 7L + d)
                val tok = dailyTokens[dayStart] ?: 0L
                val cost = dailyCost[dayStart] ?: 0.0
                val level = when {
                    tok <= 0L -> 0
                    tok >= maxTok * 0.75 -> 4
                    tok >= maxTok * 0.45 -> 3
                    tok >= maxTok * 0.18 -> 2
                    else -> 1
                }
                HeatmapCell(
                    dateLabel = fmt.format(Date(dayStart)),
                    dayStartMs = dayStart,
                    tokens = tok,
                    costUsd = cost,
                    level = level,
                    included = dayStart <= nowMs && (start == null || first.plusDays(w * 7L + d) >= start),
                    coverage = UsageCoverage.of(dailyRows[dayStart].orEmpty()),
                )
            }
        }
    }

    fun aggregateByProvider(
        records: List<UsageRecord>,
        metric: StatsMetric,
    ): List<ProviderBreakdownSlice> {
        val grouped = records.groupBy { it.provider }
        val totals = grouped.map { (prov, list) ->
            Triple(prov, list.sumOf { it.totalTokens.toLong() }, list.sumOf { it.apiCost })
        }
        fun shareValue(provider: ProviderType, tokens: Long, cost: Double) = when (metric) {
            StatsMetric.COST -> cost
            StatsMetric.REQUESTS -> grouped.getValue(provider).count { it.isApiRequest }.toDouble()
            StatsMetric.TOKENS -> tokens.toDouble()
            StatsMetric.CACHE -> grouped.getValue(provider).sumOf { it.cacheReadTokens.toLong() }.toDouble()
        }
        val grand = totals.sumOf { shareValue(it.first, it.second, it.third) }

        return totals.map { (prov, tok, cost) ->
            val v = shareValue(prov, tok, cost)
            ProviderBreakdownSlice(
                provider = prov,
                tokens = tok,
                costUsd = cost,
                share = if (grand > 0.0) (v / grand).toFloat().coerceIn(0f, 1f) else 0f,
                coverage = UsageCoverage.of(grouped.getValue(prov)),
                cacheReadTokens = grouped.getValue(prov).sumOf { it.cacheReadTokens.toLong() },
            )
        }.sortedByDescending { it.share }
    }

    internal fun startOfDayMs(ts: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = ts
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
