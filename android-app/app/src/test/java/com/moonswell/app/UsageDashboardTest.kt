package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.ui.screens.parseUsageDate
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

class UsageDashboardTest {
    private val today = LocalDate.of(2026, 3, 10)
    private fun midnight(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val now get() = midnight(today) + 3600000
    private fun api(id: Int = 1, date: Long = now) = UsageRecord(
        id = "r$id", timestampMs = date, cardId = "key", cardLabel = "Lab",
        provider = ProviderType.OPENAI, modelId = "ms-a", sessionId = "chat", inputTokens = 15,
        outputTokens = 10, cacheReadTokens = 5, costUsd = .01, measurement = Measurement.REPORTED,
    )
    private fun report(
        rows: List<UsageRecord>, metric: StatsMetric = StatsMetric.REQUESTS, dates: UsageDates? = null,
        range: StatsTimeRange = StatsTimeRange.DAY_7, filters: UsageFilters = UsageFilters(),
    ) = UsageReport.compute(rows, range, metric, filters.provider, filters.source, filters.card, filters.search, now, dates)

    @Test fun compactDatesAreStrictAndRespectTheLocalEndDate() {
        assertEquals(today, parseUsageDate("20260310", today))
        assertEquals(LocalDate.of(2024, 2, 29), parseUsageDate("20240229", today))
        for (text in listOf("", "2026031", "20260229", "20260431", "20241301", "18991231", "20260311", "00000000")) {
            assertNull(text, parseUsageDate(text, today))
        }
    }

    @Test fun everyViewUsesTheSameLocalDatesAndExcludesFutureRows() {
        val first = today.minusDays(6)
        val rows = listOf(api(1, midnight(first) - 1), api(2, midnight(first)), api(3, now), api(4, now + 1))
        assertEquals(2, report(rows).count)
        assertEquals(3, report(rows, range = StatsTimeRange.MONTH_TO_DATE).count)
        assertEquals(10, report(rows, range = StatsTimeRange.MONTH_TO_DATE).series.size)
        assertEquals(30, report(rows, range = StatsTimeRange.DAY_30).series.size)
        val day = report(rows, dates = UsageDates(first, first))
        assertEquals(1, day.requests)
        assertEquals("3/4", day.series.single().label)
        assertEquals(1, day.heatmap.flatten().count { it.included })
        assertEquals(1, day.series.single().coverage.requests)
        assertEquals(1, day.heatmap.flatten().single { it.included }.coverage.requests)
        assertTrue(report(emptyList()).slices.isEmpty())
        assertTrue(report(emptyList()).ranking.isEmpty())
    }

    @Test fun springForwardAndFallBackUseCalendarDays() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            for (d in listOf(LocalDate.of(2026, 3, 8), LocalDate.of(2025, 11, 2))) {
                val end = midnight(d.plusDays(1))
                val rows = listOf(api(1, midnight(d) - 1), api(2, midnight(d)), api(3, end - 1), api(4, end))
                val result = report(rows, dates = UsageDates(d, d))
                assertEquals(2, result.count)
                assertEquals(2.0, result.series.single().valueFor(StatsMetric.REQUESTS), 0.0)
                assertEquals(60L, result.heatmap.flatten().sumOf { it.tokens })
            }
        } finally { TimeZone.setDefault(original) }
    }

    @Test fun importedAndComputerRowsDoNotInflateDirectRequestsOrSubscriptionSpend() {
        val legacy = api(1).copy(measurement = Measurement.LEGACY)
        val remote = api(2).copy(cardId = "bridge", source = CallSource.COMPUTER, provider = ProviderType.GOOGLE,
            billing = Billing.SUBSCRIPTION, measurement = Measurement.THREAD, equivalentUsd = .95)
        val other = api(3).copy(provider = ProviderType.ANTHROPIC, modelId = "ms-b", cardId = "alt")
        val failed = api(4).copy(state = RequestState.FAILED, priceState = PriceState.UNKNOWN,
            measurement = Measurement.UNKNOWN, costUsd = 0.0, inputTokens = 0, outputTokens = 0, cacheReadTokens = 0)
        val rows = listOf(api(), legacy.copy(id = "old"), remote, other, failed)
        val result = report(rows)
        assertEquals(3, result.requests)
        assertEquals(1, result.remote)
        assertEquals(1, result.legacy)
        assertEquals(1, result.unknown)
        assertEquals(3.0, result.series.sumOf { it.valueFor(StatsMetric.REQUESTS) }, 0.0)
        assertEquals(.03, result.cost, 1e-8)
        assertEquals(.03, result.heatmap.flatten().sumOf { it.costUsd }, 1e-8)
        assertEquals(.03, result.slices.sumOf { it.costUsd }, 1e-8)
        assertEquals(.03, result.ranking.sumOf { it.costUsd }, 1e-8)
        assertEquals(.95, result.equivalent!!, 1e-8)
        assertEquals(2.0 / 3, result.slices.first().share.toDouble(), 1e-6)
        assertEquals(0f, result.slices.last().share)
        assertEquals(2, result.ranking.first().coverage.requests)
        val f = UsageFilters(card = "key").withSource(CallSource.COMPUTER, result.accounts)
        assertNull(f.card)
        assertEquals(1, report(rows, filters = f).count)
        assertEquals("key", UsageFilters(card = "key").withSource(CallSource.API, result.accounts).card)
        assertTrue(report(listOf(remote, legacy)).slices.all { it.share == 0f })
    }

    @Test fun priceRefreshPreservesFiltersCacheAndUnpricedCoverageForLargeRanges() {
        val rows = List(10050) { i ->
            val date = today.minusDays(i % 360L)
            api(i, midnight(date)).copy(priceState = PriceState.PENDING, costUsd = 0.0)
        }
        val span = UsageDates(today.minusDays(370), today)
        val filters = UsageFilters(ProviderType.OPENAI, CallSource.API, "key", "ms-a")
        val before = report(rows, StatsMetric.COST, span, filters = filters)
        assertEquals(10050, before.missing)
        assertTrue(before.series.size <= 31)
        assertEquals(0.0, before.cost, 0.0)
        val priced = rows.mapIndexed { i, row ->
            if (i % 2 == 0) row.copy(priceState = PriceState.ESTIMATED, costUsd = .01) else row
        }
        val after = report(priced + api().copy(cardId = "other"), StatsMetric.COST, span, filters = filters)
        assertEquals(5025, after.coverage.pending)
        assertEquals(before.requests, after.requests)
        assertEquals(10050 * 30L, after.tokens)
        assertEquals(10050 * 5L, after.reads)
        assertEquals(after.reads, after.ranking.sumOf { it.readTokens })
        assertEquals(after.tokens, after.heatmap.flatten().sumOf { it.tokens })
        assertEquals(50.25, after.cost, 1e-8)
        assertEquals(after.cost, after.slices.sumOf { it.costUsd }, 1e-8)
        assertTrue(report(rows, filters = filters.copy(search = "missing")).count == 0)
        assertEquals(1, report(listOf(api().copy(priceState = PriceState.FREE))).free)
    }
}
