package com.moonswell.app

import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.StatsMetric
import com.moonswell.app.data.StatsTimeRange
import com.moonswell.app.data.UsageAnalytics
import com.moonswell.app.data.UsageRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAnalyticsTest {

    private val nowMs = 1_764_150_000_000L // Fixed reference timestamp
    private val dayMs = 86_400_000L

    @Test fun bucketsKeepUnknownPriceAndIncludeCacheWritesInInput() {
        val item = sampleRecords().first().copy(cacheReadTokens = 12, inputTokens = 24, cacheWriteTokens = 12,
            priceState = com.moonswell.app.data.PriceState.PENDING, costUsd = 0.0)
        val all = listOf(item)
        val points = UsageAnalytics.aggregateSeries(all, StatsTimeRange.DAY_14, nowMs)
        val hit = points.single { it.tokens > 0 }
        assertEquals(1, hit.coverage.pending)
        assertEquals(.25f, hit.cacheHitRate, .001f)
        assertEquals(.25f, UsageAnalytics.summarizeToday(all, nowMs).cacheHitRate, .001f)
        val slice = UsageAnalytics.aggregateByProvider(all, StatsMetric.CACHE).single()
        assertEquals(12L, slice.cacheReadTokens)
        val day = UsageAnalytics.buildGithubHeatmap(all, nowMs = nowMs).flatten().single { it.tokens > 0 }
        assertEquals(hit.coverage, day.coverage)
        assertEquals(day.coverage, slice.coverage)
    }

    private fun sampleRecords(): List<UsageRecord> = listOf(
        UsageRecord(
            id = "u1",
            timestampMs = nowMs - 1_000L,
            cardId = "c_openai",
            cardLabel = "OpenAI Pro",
            provider = ProviderType.OPENAI,
            modelId = "gpt-5",
            sessionId = "s1",
            inputTokens = 1000,
            outputTokens = 500,
            cacheReadTokens = 1000,
            costUsd = 0.025,
        ),
        UsageRecord(
            id = "u2",
            timestampMs = nowMs - 2 * dayMs,
            cardId = "c_claude",
            cardLabel = "Claude Code",
            provider = ProviderType.ANTHROPIC,
            modelId = "claude-sonnet-4-6",
            sessionId = "s2",
            inputTokens = 4000,
            outputTokens = 1000,
            cacheReadTokens = 0,
            costUsd = 0.050,
        ),
        UsageRecord(
            id = "u3",
            timestampMs = nowMs - 5 * dayMs,
            cardId = "c_gemini",
            cardLabel = "Gemini Studio",
            provider = ProviderType.GOOGLE,
            modelId = "gemini-2.5-pro",
            sessionId = "s3",
            inputTokens = 2000,
            outputTokens = 500,
            cacheReadTokens = 500,
            costUsd = 0.025,
        ),
    )

    @Test
    fun filterRecordsByProviderAndQuery() {
        val records = sampleRecords()
        val onlyClaude = UsageAnalytics.filterRecords(records, ProviderType.ANTHROPIC, "")
        assertEquals(1, onlyClaude.size)
        assertEquals("claude-sonnet-4-6", onlyClaude.first().modelId)

        val searchGpt = UsageAnalytics.filterRecords(records, null, "gpt-5")
        assertEquals(1, searchGpt.size)
        assertEquals(ProviderType.OPENAI, searchGpt.first().provider)
    }

    @Test
    fun aggregateSeriesProducesExpectedBucketCountsForAllGranularities() {
        val records = sampleRecords()
        val hours = UsageAnalytics.aggregateSeries(records, StatsTimeRange.HOUR_24, nowMs)
        val days = UsageAnalytics.aggregateSeries(records, StatsTimeRange.DAY_14, nowMs)
        val weeks = UsageAnalytics.aggregateSeries(records, StatsTimeRange.WEEK_12, nowMs)
        val months = UsageAnalytics.aggregateSeries(records, StatsTimeRange.MONTH_12, nowMs)

        assertEquals(24, hours.size)
        assertEquals(14, days.size)
        assertEquals(12, weeks.size)
        assertEquals(12, months.size)

        assertEquals(2500L, hours.sumOf { it.tokens })
        assertEquals(10_500L, days.sumOf { it.tokens })
        assertEquals(0.100, days.sumOf { it.costUsd }, 1e-6)
    }

    @Test
    fun githubHeatmapProducesSevenRowsPerWeekAndIntensityLevels() {
        val records = sampleRecords()
        val grid = UsageAnalytics.buildGithubHeatmap(records, weeks = 14, nowMs = nowMs)
        assertEquals(14, grid.size)
        assertTrue(grid.all { it.size == 7 })

        val nonZeroCells = grid.flatten().filter { it.tokens > 0L }
        assertEquals(3, nonZeroCells.size)
        assertTrue(nonZeroCells.any { it.level == 4 })
        assertTrue(grid.flatten().any { it.level == 0 })
    }

    @Test
    fun providerBreakdownAndTodaySummaryComputeAccurately() {
        val records = sampleRecords()
        val slices = UsageAnalytics.aggregateByProvider(records, StatsMetric.COST)
        assertEquals(3, slices.size)
        assertEquals(ProviderType.ANTHROPIC, slices.first().provider)
        assertEquals(0.50f, slices.first().share, 0.01f)
        assertEquals(1.0f, slices.sumOf { it.share.toDouble() }.toFloat(), 0.01f)

        val today = UsageAnalytics.summarizeToday(records, nowMs)
        assertEquals(1, today.turns)
        assertEquals(2500L, today.tokens)
        assertEquals(0.50f, today.cacheHitRate, 0.001f)
    }
}
