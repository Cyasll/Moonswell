package com.antigravity.companion.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatsTimeRange(val id: String, val label: String) {
    HOUR_24("hour", "小时"),
    DAY_14("day", "日"),
    WEEK_12("week", "周"),
    MONTH_12("month", "月"),
}

enum class StatsMetric(val id: String, val label: String) {
    TOKENS("tokens", "Tokens"),
    COST("cost", "开销"),
    CACHE("cache", "缓存"),
}

enum class StatsChartType(val id: String, val label: String) {
    BAR("bar", "柱状"),
    AREA("area", "折线"),
    DONUT("donut", "分布"),
}

data class StatsBucket(
    val label: String,
    val tokens: Long,
    val costUsd: Double,
    val cacheReadTokens: Long,
    val totalInputTokens: Long,
) {
    val cacheHitRate: Float
        get() = if (totalInputTokens <= 0L) 0f else (cacheReadTokens.toFloat() / totalInputTokens.toFloat()).coerceIn(0f, 1f)

    fun valueFor(metric: StatsMetric): Double = when (metric) {
        StatsMetric.TOKENS -> tokens.toDouble()
        StatsMetric.COST -> costUsd
        StatsMetric.CACHE -> (cacheHitRate * 100.0)
    }
}

data class HeatmapCell(
    val dateLabel: String,
    val dayStartMs: Long,
    val tokens: Long,
    val costUsd: Double,
    val level: Int, // 0..4 GitHub intensity level
)

data class ProviderBreakdownSlice(
    val provider: ProviderType,
    val tokens: Long,
    val costUsd: Double,
    val share: Float,
)

data class TodayUsageSummary(
    val tokens: Long,
    val costUsd: Double,
    val cacheHitRate: Float,
    val turns: Int,
)

/**
 * Pure Kotlin usage analytics & GitHub-style contribution heatmap engine.
 */
object UsageAnalytics {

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

    fun summarizeToday(records: List<UsageRecord>, nowMs: Long = System.currentTimeMillis()): TodayUsageSummary {
        val startOfDay = startOfDayMs(nowMs)
        val today = records.filter { it.timestampMs >= startOfDay }
        val totalTok = today.sumOf { it.totalTokens.toLong() }
        val totalCost = today.sumOf { it.costUsd }
        val cacheRead = today.sumOf { it.cacheReadTokens.toLong() }
        val denom = today.sumOf { (it.inputTokens + it.cacheReadTokens).toLong() }
        val hit = if (denom > 0L) (cacheRead.toFloat() / denom.toFloat()).coerceIn(0f, 1f) else 0f
        return TodayUsageSummary(tokens = totalTok, costUsd = totalCost, cacheHitRate = hit, turns = today.size)
    }

    fun aggregateSeries(
        records: List<UsageRecord>,
        range: StatsTimeRange,
        nowMs: Long = System.currentTimeMillis(),
    ): List<StatsBucket> {
        val cal = Calendar.getInstance()
        return when (range) {
            StatsTimeRange.HOUR_24 -> {
                val fmt = SimpleDateFormat("HH", Locale.getDefault())
                cal.timeInMillis = nowMs
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val endHour = cal.timeInMillis
                val hourMs = 3_600_000L
                (23 downTo 0).map { offset ->
                    val start = endHour - offset * hourMs
                    val end = start + hourMs
                    buildBucket(fmt.format(Date(start)), records, start, end)
                }
            }

            StatsTimeRange.DAY_14 -> {
                val fmt = SimpleDateFormat("MM/dd", Locale.getDefault())
                val todayStart = startOfDayMs(nowMs)
                val dayMs = 86_400_000L
                (13 downTo 0).map { offset ->
                    val start = todayStart - offset * dayMs
                    val end = start + dayMs
                    buildBucket(fmt.format(Date(start)), records, start, end)
                }
            }

            StatsTimeRange.WEEK_12 -> {
                val fmt = SimpleDateFormat("M/d", Locale.getDefault())
                val todayStart = startOfDayMs(nowMs)
                val weekMs = 7L * 86_400_000L
                (11 downTo 0).map { offset ->
                    val end = todayStart + 86_400_000L - offset * weekMs
                    val start = end - weekMs
                    buildBucket(fmt.format(Date(start)), records, start, end)
                }
            }

            StatsTimeRange.MONTH_12 -> {
                val fmt = SimpleDateFormat("yy/MM", Locale.getDefault())
                (11 downTo 0).map { offset ->
                    cal.timeInMillis = nowMs
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    cal.add(Calendar.MONTH, -offset)
                    val start = cal.timeInMillis
                    cal.add(Calendar.MONTH, 1)
                    val end = cal.timeInMillis
                    buildBucket(fmt.format(Date(start)), records, start, end)
                }
            }
        }
    }

    /**
     * Generates a GitHub-style contribution calendar grid (columns = weeks, 7 rows = Mon..Sun).
     */
    fun buildGithubHeatmap(
        records: List<UsageRecord>,
        weeks: Int = 14,
        nowMs: Long = System.currentTimeMillis(),
    ): List<List<HeatmapCell>> {
        val dayMs = 86_400_000L
        val fmt = SimpleDateFormat("M月d日", Locale.getDefault())
        val todayStart = startOfDayMs(nowMs)

        // Align end of grid to Sunday of current week
        val cal = Calendar.getInstance().apply { timeInMillis = todayStart }
        val dowMonZero = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0..Sun=6
        val weekStartMonday = todayStart - dowMonZero * dayMs
        val gridStart = weekStartMonday - (weeks - 1).toLong() * 7L * dayMs

        val dailyTokens = HashMap<Long, Long>()
        val dailyCost = HashMap<Long, Double>()
        for (r in records) {
            if (r.timestampMs < gridStart) continue
            val dayKey = startOfDayMs(r.timestampMs)
            dailyTokens[dayKey] = (dailyTokens[dayKey] ?: 0L) + r.totalTokens.toLong()
            dailyCost[dayKey] = (dailyCost[dayKey] ?: 0.0) + r.costUsd
        }

        val maxTok = dailyTokens.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L

        return (0 until weeks).map { w ->
            (0 until 7).map { d ->
                val dayStart = gridStart + (w * 7L + d) * dayMs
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
            Triple(prov, list.sumOf { it.totalTokens.toLong() }, list.sumOf { it.costUsd })
        }
        val grand = totals.sumOf {
            if (metric == StatsMetric.COST) it.third else it.second.toDouble()
        }.coerceAtLeast(1e-9)

        return totals.map { (prov, tok, cost) ->
            val v = if (metric == StatsMetric.COST) cost else tok.toDouble()
            ProviderBreakdownSlice(
                provider = prov,
                tokens = tok,
                costUsd = cost,
                share = (v / grand).toFloat().coerceIn(0f, 1f),
            )
        }.sortedByDescending { it.share }
    }

    private fun buildBucket(
        label: String,
        records: List<UsageRecord>,
        startMs: Long,
        endMs: Long,
    ): StatsBucket {
        var tok = 0L
        var cost = 0.0
        var cacheRead = 0L
        var totalIn = 0L
        for (r in records) {
            if (r.timestampMs in startMs until endMs) {
                tok += r.totalTokens.toLong()
                cost += r.costUsd
                cacheRead += r.cacheReadTokens.toLong()
                totalIn += (r.inputTokens + r.cacheReadTokens).toLong()
            }
        }
        return StatsBucket(label, tok, cost, cacheRead, totalIn)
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
