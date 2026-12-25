package com.moonswell.app

import com.moonswell.app.data.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class Ledger102Test {
    private val model = ModelPricing("m", "openai", "M", 2.0, 8.0)
    private val catalog = PricingCatalogSnapshot(10L, "fixture", mapOf("m" to model))
    private val row = UsageRecord("r", 100L, "key", "sample", ProviderType.OPENAI, "m", "s", 10_000, 2_000,
        reasoningTokens = 300, measurement = Measurement.REPORTED, turnId = "t")
    private val card = ApiKeyCard("key", "sample", ProviderType.OPENAI, encryptedApiKey = "", keyHint = "")

    @Test fun anUnansweredTurnShowsItsOwnRequestsAndReflectsPriceSync() {
        val unrelated = listOf(row.copy(sessionId = "other"), row.copy(turnId = "other"), row.copy(turnId = ""))
        val pending = (unrelated + row).interruptedUsage("s", "t")
        assertEquals(12_000, pending.totalTokens)
        assertTrue(pending.pendingPricing)
        val priced = row.priceWith(catalog)
        val display = (unrelated + priced + priced.copy(id = "retry", attempt = 2)).interruptedUsage("s", "t")
        assertEquals(24_000, display.totalTokens)
        assertEquals(.072, display.costUsd, 1e-10)
        assertFalse(display.pendingPricing)
        assertFalse(display.unknownCost)
    }

    @Test fun missingMeasurementsAndSubscriptionsDoNotBecomeApiCharges() {
        assertTrue(emptyList<UsageRecord>().interruptedUsage("s", "t").unknownCost)
        assertTrue(listOf(row.copy(turnId = "")).interruptedUsage("s", "").unknownTokens)
        val unknown = listOf(row.copy(measurement = Measurement.UNKNOWN, priceState = PriceState.UNKNOWN))
            .interruptedUsage("s", "t")
        assertTrue(unknown.unknownCost && unknown.unknownTokens)
        val reported = listOf(row.copy(billing = Billing.SUBSCRIPTION, priceState = PriceState.SUBSCRIPTION,
            costUsd = 1.0, equivalentUsd = 1.0)).interruptedUsage("s", "t")
        assertTrue(reported.subscription)
        assertEquals(12_000, reported.totalTokens)
        assertEquals(0.0, reported.costUsd, 0.0)
    }

    @Test fun unknownPriceBackfillsExactlyOnceAndExcludesReasoningSubset() {
        val pending = row.priceWith(PricingCatalogSnapshot())
        assertEquals(PriceState.PENDING, pending.priceState)
        val priced = pending.priceWith(catalog)
        assertEquals(0.036, priced.costUsd, 1e-10)
        assertEquals(12_000, priced.totalTokens)
        assertEquals(priced, priced.priceWith(catalog))
        assertEquals(priced, Json.decodeFromString<UsageRecord>(Json.encodeToString(priced)))
        val changed = catalog.copy(models = mapOf("m" to model.copy(inputPerMillion = 4.0)))
        assertEquals(priced, priced.priceWith(changed))
        assertEquals(0.056, priced.priceWith(changed, reprice = true).costUsd, 1e-10)
    }

    @Test fun noFuzzyPrefixProviderOrCredentialMixing() {
        assertNull(catalog.exactPrice(ProviderType.OPENAI, "m-alt"))
        assertNull(catalog.exactPrice(ProviderType.CUSTOM, "m"))
        val aliases = catalog.copy(aliases = mapOf(priceKey("openai", "alias", "key") to "m"))
        assertEquals(model, aliases.exactPrice(ProviderType.OPENAI, "alias", "key"))
        assertNull(aliases.exactPrice(ProviderType.OPENAI, "alias", "key2"))
        val free = model.copy(inputPerMillion = 0.0, outputPerMillion = 0.0, cacheWritePerMillion = 0.0,
            cacheReadPerMillion = 0.0, isCustomOverride = true, cardId = "key")
        val local = catalog.copy(models = catalog.models + (priceKey("openai", "m", "key") to free))
        assertEquals(PriceState.FREE, row.priceWith(local).priceState)
        assertEquals(0.036, row.copy(cardId = "other").priceWith(local).costUsd, 1e-10)
    }

    @Test fun subscriptionAndUnknownAreNeverChargedToCard() {
        val subscription = row.copy(billing = Billing.SUBSCRIPTION, source = CallSource.COMPUTER).priceWith(catalog)
        assertEquals(PriceState.SUBSCRIPTION, subscription.priceState)
        assertEquals(0.036, subscription.equivalentUsd!!, 1e-10)
        assertEquals(0.0, subscription.costUsd, 0.0)
        val unknown = row.copy(billing = Billing.UNKNOWN).priceWith(catalog)
        assertEquals(PriceState.UNKNOWN, unknown.priceState)
        val cancelled = row.copy(measurement = Measurement.UNKNOWN, state = RequestState.CANCELLED).priceWith(catalog)
        assertEquals(PriceState.UNKNOWN, cancelled.priceState)
        assertEquals(0.0, card.reconcileSpend(listOf(unknown, subscription, cancelled)).spentUsd, 0.0)
    }

    @Test fun budgetCarriesHistoricalSpendAndRespectsReset() {
        val old = row.copy(id = "old", costUsd = 0.023).forLegacyImport()
        val rows = listOf(old, row.priceWith(catalog))
        val after = card.copy(spentUsd = 0.7).reconcileSpend(rows)
        assertEquals(0.736, after.spentUsd, 1e-10)
        assertEquals(after, after.reconcileSpend(rows))
        assertEquals(0.0, card.copy(budgetResetAtMs = 101L).reconcileSpend(rows).spentUsd, 0.0)
    }

    @Test fun pendingBudgetCanResetBeforeTheFirstKnownCost() {
        val pending = row.priceWith(PricingCatalogSnapshot())
        val unknown = row.copy(id = "failed", state = RequestState.FAILED,
            measurement = Measurement.UNKNOWN).priceWith(catalog)
        val unrelated = listOf(row.copy(billing = Billing.SUBSCRIPTION), row.copy(cardId = "other"),
            row.copy(state = RequestState.RUNNING))
        val received = card.withSettledAttempt(pending)
        assertEquals(PriceState.PENDING, received.unresolvedSpend)
        assertEquals(PriceState.UNKNOWN, card.withSettledAttempt(unknown).unresolvedSpend)
        assertEquals(received, card.reconcileSpend(unrelated + pending))
        assertNull(card.reconcileSpend(unrelated).unresolvedSpend)
        val mixed = received.withSettledAttempt(unknown)
        assertEquals(PriceState.PENDING, mixed.unresolvedSpend)
        assertEquals(mixed, card.reconcileSpend(listOf(unknown, pending)))
        val fresh = mixed.copy(budgetResetAtMs = 101L, unresolvedSpend = null, carriedSpendUsd = 0.0)
        assertEquals(fresh, fresh.reconcileSpend(listOf(unknown, pending.priceWith(catalog))))
        assertEquals(fresh, fresh.withSettledAttempt(pending))
        val settled = received.reconcileSpend(listOf(pending.priceWith(catalog)))
        assertNull(settled.unresolvedSpend)
        assertEquals(0.036, settled.spentUsd, 1e-10)
        assertEquals(0.036, settled.withSettledAttempt(pending.copy(id = "next")).spentUsd, 1e-10)
    }

    private fun history() = ChatSession("s", messages = listOf(
        ChatMessage("q", MessageRole.USER, timestampMs = 80L),
        ChatMessage("answer", MessageRole.ASSISTANT, usage = TurnUsageStats(20_000, 4_000, reasoningTokens = 75),
            modelId = "m", provider = row.provider, timestampMs = 120L),
    ), totalInputTokens = 20_000, totalOutputTokens = 4_000)

    @Test fun legacyRoundsReconcileWithoutLosingReasoningOrDoubleCharging() {
        val s = history()
        val r = row.copy(turnId = "", reasoningTokens = 0).forLegacyImport()
        val items = listOf(r, r.copy(id = "r2", timestampMs = 119L))
        val matched = matchLegacyTurns(listOf(s), items.reversed())
        assertEquals(2, matched.size)
        assertEquals(1, UsageAnalytics.turnCount(matched))
        assertTrue(matchLegacyTurns(listOf(s), matched).isEmpty())
        val pending = s.reconcileCosts(matched.groupBy { it.turnId }, checkLegacy = true)
        assertTrue(pending.messages.last().usage!!.pendingPricing)
        val priced = matched.map { it.priceWith(catalog) }.groupBy { it.turnId }
        val after = pending.reconcileCosts(priced)
        assertEquals(0.072, after.totalCostUsd, 1e-10)
        assertEquals(75, after.messages.last().usage!!.reasoningTokens)
        assertEquals(20_000, after.totalInputTokens)
        assertEquals(4_000, after.totalOutputTokens)
        assertFalse(after.messages.last().usage!!.pendingPricing)
        assertFalse(after.messages.last().usage!!.unknownCost)
        assertEquals(after, after.reconcileCosts(priced, checkLegacy = true))
        assertEquals(after.messages, s.copy(id = "branch", branchRootId = s.id).reconcileCosts(priced).messages)
        assertEquals(0.072, card.reconcileSpend(priced.values.flatten()).spentUsd, 1e-10)
    }

    @Test fun legacyRowsWithoutAnExactMatchKeepTheirUsageAndDoNotClaimZeroPrice() {
        val s = history()
        val r = row.copy(turnId = "").forLegacyImport()
        val second = r.copy(id = "r2")
        assertTrue(matchLegacyTurns(listOf(s), listOf(r)).isEmpty())
        for (bad in listOf(second.copy(modelId = "other"), second.copy(cardId = "another"),
            second.copy(sessionId = "another"), second.copy(provider = ProviderType.CUSTOM),
            second.copy(timestampMs = 79L), second.copy(timestampMs = 121L), second.copy(cacheReadTokens = 1),
            second.copy(turnId = "already linked"), second.copy(legacyCostUsd = 0.5))) {
            assertTrue(matchLegacyTurns(listOf(s), listOf(r,bad)).isEmpty())
        }
        val rows = listOf(r,second)
        assertTrue(matchLegacyTurns(listOf(s.copy(messages = s.messages.reversed())), rows).isEmpty())
        assertTrue(matchLegacyTurns(listOf(s,s.copy(id = "unrelated")), rows).isEmpty())
        val missing = s.reconcileCosts(emptyMap(), checkLegacy = true)
        assertTrue(missing.messages.last().usage!!.unknownCost)
        assertEquals(24_000, missing.messages.last().usage!!.totalTokens)
        val settled = missing.reconcileCosts(matchLegacyTurns(listOf(s), rows).groupBy { it.turnId })
        assertTrue(settled.messages.last().usage!!.pendingPricing)
        assertFalse(settled.messages.last().usage!!.unknownCost)
    }

    @Test fun sharedHistoryUpdatesWithoutCreatingAnotherBill() {
        val message = ChatMessage("t", MessageRole.ASSISTANT, usage = row.toStats())
        val s = ChatSession("s", messages = listOf(message))
        val prices = listOf(row.priceWith(catalog)).groupBy { it.turnId }
        val updated = s.reconcileCosts(prices)
        assertEquals(0.036, updated.totalCostUsd, 1e-10)
        assertEquals(updated, updated.reconcileCosts(prices))
        assertEquals(updated.messages, s.copy(id = "branch", branchRootId = s.id).reconcileCosts(prices).messages)
    }

    @Test fun equalNamesRemainSeparatedByDestinationAndBillingSource() {
        val now = 1_900_000_000_000L
        val direct = row.copy(timestampMs = now-1).priceWith(catalog)
        val again = direct.copy(id = "retry",attempt = 2)
        val child = direct.copy(id = "child",turnId = "child",parentTurnId = direct.turnId)
        val remote = row.copy(id = "thread",cardId = "other",timestampMs = now-2,turnId = "q",
            billing = Billing.SUBSCRIPTION,measurement = Measurement.THREAD,source = CallSource.COMPUTER).priceWith(catalog)
        assertEquals(remote,remote.priceWith(PricingCatalogSnapshot(),reprice = true))
        val values = listOf(direct, again, child, remote)
        val all = UsageReport.compute(values,StatsTimeRange.DAY_14,StatsMetric.TOKENS, now=now)
        assertEquals(2,all.turns)
        assertEquals(3,all.requests)
        assertEquals(1,all.remote)
        assertEquals(2,all.ranking.size)
        assertEquals(2,UsageAnalytics.summarizeToday(values,now).turns)
        assertEquals(0.108,all.series.sumOf { it.costUsd },1e-10)
        assertEquals(0.036,all.equivalent!!,1e-10)
        val only = UsageReport.compute(values,StatsTimeRange.DAY_14,StatsMetric.COST, source=CallSource.COMPUTER,now=now)
        assertEquals(0,only.requests)
        assertEquals(1,only.turns)
        assertEquals(1,only.threads)
        assertEquals(0.0,only.series.sumOf { it.costUsd },1e-10)
        assertEquals(12_000L,only.heatmap.flatten().sumOf { it.tokens })
    }

    @Test fun totalsCanExceedIntRange() {
        val now = 1_900_000_000_000L
        val items = List(10001) { row.copy(id = it.toString(),timestampMs = now-1,inputTokens = 300000) }
        val tokens = UsageAnalytics.summarizeToday(items,now).tokens
        assertEquals(3_020_302_000L, tokens)
        assertTrue(com.moonswell.app.harness.TokenEstimator.formatCompactCount(tokens).endsWith("B"))
    }

    @Test fun filtersApplyToEntireRangeAndMoreThanTenThousandRequests() {
        val now = 1_900_000_000_000L
        val recent = (0..10_001).map { row.copy(id = "r$it", timestampMs = now - it - 1) }
        val all = recent + row + row.copy(source = CallSource.COMPUTER, timestampMs = now - 1)
        val selected = UsageAnalytics.select(all, StatsTimeRange.DAY_14, ProviderType.OPENAI, "m", CallSource.API, "key", now)
        assertEquals(10002, selected.size)
        val series = UsageAnalytics.aggregateSeries(selected, StatsTimeRange.DAY_14, now)
        assertEquals(10_002L * 12_000, series.sumOf { it.tokens })
        assertEquals(series.sumOf { it.tokens }, UsageAnalytics.aggregateByProvider(selected, StatsMetric.TOKENS).sumOf { it.tokens })
    }
}
