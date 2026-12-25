package com.moonswell.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal data class UsageFilters(
    val provider: ProviderType? = null, val source: CallSource? = null,
    val card: String? = null, val search: String = "",
) {
    val count get() = listOfNotNull(provider, source, card, search.takeIf { it.isNotBlank() }).size

    fun withSource(next: CallSource?, accounts: Map<CallSource, Map<String, String>>): UsageFilters =
        copy(source = next, card = card?.takeIf { next == null || accounts[next]?.containsKey(it) == true })
}

internal data class ModelUsageKey(
    val model: String, val provider: ProviderType, val connection: String, val billing: Billing,
)

internal data class ModelUsageRank(
    val key: ModelUsageKey, val tokens: Long, val costUsd: Double, val label: String,
    val readTokens: Long, val coverage: UsageCoverage,
)

internal data class UsageReport(
    val count: Int = 0,
    val series: List<StatsBucket> = emptyList(),
    val heatmap: List<List<HeatmapCell>> = emptyList(),
    val slices: List<ProviderBreakdownSlice> = emptyList(),
    val ranking: List<ModelUsageRank> = emptyList(),
    val missing: Int = 0, val unknown: Int = 0, val failed: Int = 0,
    val subscriptions: Int = 0, val equivalent: Double? = null, val unknownBilling: Int = 0,
    val reported: Int = 0, val estimated: Int = 0, val threads: Int = 0,
    val accounts: Map<CallSource, Map<String, String>> = emptyMap(), val oldest: Long? = null,
    val requests: Int = 0, val turns: Int = 0, val remote: Int = 0, val free: Int = 0,
    val unpricedSubscription: Int = 0, val legacy: Int = 0, val active: Int = 0,
) {
    val coverage = series.fold(UsageCoverage()) { total, bucket -> total + bucket.coverage }
    val tokens = series.sumOf { it.tokens }
    val cost = series.sumOf { it.costUsd }
    val input = series.sumOf { it.totalInputTokens }
    val reads = series.sumOf { it.cacheReadTokens }
    fun cards(source: CallSource?) = if (source != null) accounts[source].orEmpty()
        else accounts.values.flatMap { it.entries }.associate { it.key to it.value }

    companion object {
        fun compute(
            all: List<UsageRecord>, range: StatsTimeRange, metric: StatsMetric,
            provider: ProviderType? = null, source: CallSource? = null, key: String? = null,
            query: String = "", now: Long = System.currentTimeMillis(), dates: UsageDates? = null,
        ): UsageReport {
            val data = UsageAnalytics.select(all, range, provider, query, source, key, now, dates)
            val edges = UsageAnalytics.buckets(range, now, dates)
            val start = edges.first().toLocalDate()
            val lastMs = minOf(now, edges.last().toInstant().toEpochMilli() - 1)
            val last = Instant.ofEpochMilli(lastMs).atZone(ZoneId.systemDefault()).toLocalDate()
            val weeks = (ChronoUnit.WEEKS.between(start.with(java.time.DayOfWeek.MONDAY),
                last.with(java.time.DayOfWeek.MONDAY)) + 1).coerceIn(1, 54).toInt()
            val estimates = data.mapNotNull { it.equivalentUsd }
            val rank = data.groupBy { ModelUsageKey(it.modelId, it.provider, it.cardId, it.billing) }.entries
                .sortedByDescending { entry ->
                    entry.value.sumOf { when (metric) {
                        StatsMetric.TOKENS -> it.totalTokens.toDouble()
                        StatsMetric.CACHE -> it.cacheReadTokens.toDouble()
                        StatsMetric.COST -> it.apiCost
                        StatsMetric.REQUESTS -> if (it.isApiRequest) 1.0 else 0.0
                    } }
                }.take(6).map { (sourceKey, rows) ->
                    ModelUsageRank(sourceKey, rows.sumOf { it.totalTokens.toLong() }, rows.sumOf { it.apiCost },
                        rows.last().cardLabel, rows.sumOf { it.cacheReadTokens.toLong() }, UsageCoverage.of(rows))
                }
            return UsageReport(
                count = data.size, turns = UsageAnalytics.turnCount(data),
                requests = data.count { it.isApiRequest },
                remote = data.count { it.source == CallSource.COMPUTER },
                series = UsageAnalytics.aggregateSeries(data, range, now, dates),
                heatmap = UsageAnalytics.buildGithubHeatmap(data, weeks, lastMs, start),
                slices = UsageAnalytics.aggregateByProvider(data, metric), ranking = rank,
                missing = data.count { it.billing == Billing.API && it.priceState == PriceState.PENDING },
                unknown = data.count { it.measurement == Measurement.UNKNOWN && it.state != RequestState.RUNNING },
                active = data.count { it.state == RequestState.RUNNING },
                failed = data.count { it.state != RequestState.COMPLETED && it.state != RequestState.RUNNING },
                subscriptions = data.count { it.billing == Billing.SUBSCRIPTION },
                equivalent = estimates.takeIf { it.isNotEmpty() }?.sum(),
                unpricedSubscription = data.count { it.billing == Billing.SUBSCRIPTION && it.equivalentUsd == null },
                unknownBilling = data.count { it.billing == Billing.UNKNOWN },
                reported = data.count { it.measurement == Measurement.REPORTED },
                estimated = data.count { it.measurement == Measurement.ESTIMATED },
                threads = data.count { it.measurement == Measurement.THREAD },
                legacy = data.count { it.measurement == Measurement.LEGACY },
                free = data.count { it.priceState == PriceState.FREE },
                accounts = all.groupBy { it.source }.mapValues { (_, rows) -> rows.associate { it.cardId to it.cardLabel } },
                oldest = all.asSequence().filter { it.measurement == Measurement.LEGACY }.minOfOrNull { it.timestampMs },
            )
        }
    }
}
