package com.moonswell.app.data

import kotlinx.serialization.Serializable

@Serializable enum class CallSource { API, COMPUTER }
@Serializable enum class Billing { API, SUBSCRIPTION, UNKNOWN }
@Serializable enum class RequestState { RUNNING, COMPLETED, FAILED, CANCELLED, INTERRUPTED }
@Serializable enum class Measurement { REPORTED, ESTIMATED, UNKNOWN, LEGACY, THREAD }
@Serializable enum class PriceState { PENDING, ESTIMATED, FREE, SUBSCRIPTION, UNKNOWN }

internal fun priceKey(provider: String, model: String, card: String?) =
    "${card.orEmpty().length}:${card.orEmpty()}:$provider:$model"

fun PricingCatalogSnapshot.exactPrice(provider: ProviderType, model: String, card: String? = null): ModelPricing? {
    val normalized = if (provider == ProviderType.GOOGLE) model.trim().removePrefix("models/") else model.trim()
    if (normalized.isEmpty()) return null
    val id = aliases[priceKey(provider.id, normalized, card)]
        ?: aliases[priceKey(provider.id, normalized, null)] ?: normalized
    val candidates = listOfNotNull(
        card?.let { models[priceKey(provider.id, id, it)] },
        models[priceKey(provider.id, id, null)], models[id],
    )
    return candidates.firstOrNull {
        it.modelId == id && it.providerId == provider.id && (it.cardId == null || it.cardId == card) &&
            listOf(it.inputPerMillion, it.outputPerMillion, it.cacheReadPerMillion, it.cacheWritePerMillion)
                .all { cost -> cost.isFinite() && cost >= 0.0 }
    }
}

fun UsageRecord.priceWith(catalog: PricingCatalogSnapshot, reprice: Boolean = false): UsageRecord {
    if (measurement == Measurement.UNKNOWN || state == RequestState.RUNNING) return copy(
        priceState = if (billing == Billing.SUBSCRIPTION) PriceState.SUBSCRIPTION else PriceState.UNKNOWN,
        costUsd = 0.0, equivalentUsd = null,
    )
    if (!reprice && (priceState == PriceState.ESTIMATED || priceState == PriceState.FREE ||
            (priceState == PriceState.SUBSCRIPTION && equivalentUsd != null))) return this
    val price = catalog.exactPrice(provider, modelId, cardId)
    val estimate = price?.let {
        PricingCalculator.calculateTurnCostUsd(it, inputTokens, outputTokens, cacheReadTokens, cacheWriteTokens)
    }
    if (billing == Billing.UNKNOWN) return copy(priceState = PriceState.UNKNOWN, costUsd = 0.0)
    if (price == null && reprice && (priceState == PriceState.ESTIMATED || priceState == PriceState.FREE ||
            (priceState == PriceState.SUBSCRIPTION && equivalentUsd != null))) return this
    val priceStatus = when {
        billing == Billing.SUBSCRIPTION -> PriceState.SUBSCRIPTION
        price == null -> PriceState.PENDING
        price.inputPerMillion == 0.0 && price.outputPerMillion == 0.0 &&
            price.cacheReadPerMillion == 0.0 && price.cacheWritePerMillion == 0.0 -> PriceState.FREE
        else -> PriceState.ESTIMATED
    }
    return copy(
        costUsd = if (billing == Billing.API) estimate ?: 0.0 else 0.0,
        equivalentUsd = estimate.takeIf { billing == Billing.SUBSCRIPTION }, priceState = priceStatus,
        priceSource = when {
            price == null -> ""
            price.isCustomOverride -> "override"
            else -> catalog.source
        },
        priceVersionMs = if (price != null) catalog.updatedAtMs else 0L,
    )
}

internal fun UsageRecord.toStats() = TurnUsageStats(
    inputTokens, outputTokens, cacheReadTokens, cacheWriteTokens, reasoningTokens, costUsd,
    pendingPricing = priceState == PriceState.PENDING, subscription = billing == Billing.SUBSCRIPTION,
    unknownTokens = measurement == Measurement.UNKNOWN,
)

/**
 * A killed turn can have settled requests without an assistant message to reconcile.
 * This projection is only used while that exact unanswered turn is shown in chat.
 */
internal fun List<UsageRecord>.interruptedUsage(sessionId: String, turnId: String): TurnUsageStats {
    val rows = filter { it.sessionId == sessionId && it.turnId == turnId && turnId.isNotBlank() }
    val incomplete = rows.isEmpty() || rows.any { it.state == RequestState.RUNNING }
    return TurnUsageStats(
        inputTokens = rows.sumOf { it.inputTokens },
        outputTokens = rows.sumOf { it.outputTokens },
        cacheReadTokens = rows.sumOf { it.cacheReadTokens },
        cacheWriteTokens = rows.sumOf { it.cacheWriteTokens },
        reasoningTokens = rows.sumOf { it.reasoningTokens },
        costUsd = rows.sumOf { if (it.billing == Billing.API) it.costUsd else 0.0 },
        pendingPricing = rows.any { it.priceState == PriceState.PENDING },
        subscription = rows.any { it.billing == Billing.SUBSCRIPTION },
        unknownTokens = incomplete || rows.any { it.measurement == Measurement.UNKNOWN },
        unknownCost = incomplete || rows.any { it.priceState == PriceState.UNKNOWN },
    )
}

internal fun UsageRecord.forLegacyImport() = copy(
    legacyCostUsd = costUsd,
    priceSource = "legacy", measurement = Measurement.LEGACY,
    priceState = if (costUsd > 0.0) PriceState.ESTIMATED else PriceState.PENDING,
)

private fun ApiKeyCard.inBudget(item: UsageRecord) =
    item.cardId == id && item.billing == Billing.API && item.timestampMs > budgetResetAtMs &&
        item.state != RequestState.RUNNING

private fun PriceState?.include(price: PriceState): PriceState? = when {
    this == PriceState.PENDING || price == PriceState.PENDING -> PriceState.PENDING
    this == PriceState.UNKNOWN || price == PriceState.UNKNOWN -> PriceState.UNKNOWN
    else -> null
}

/** Stored 1.0.1 spend already includes old priced rows and may reflect an earlier budget reset. */
internal fun ApiKeyCard.reconcileSpend(records: List<UsageRecord>): ApiKeyCard {
    val carry = carriedSpendUsd ?: spentUsd
    var unresolved: PriceState? = null
    var delta = 0.0
    for (item in records) if (inBudget(item)) {
        unresolved = unresolved.include(item.priceState)
        delta += item.costUsd - (item.legacyCostUsd ?: 0.0)
    }
    return copy(carriedSpendUsd = carry, spentUsd = (carry + delta).coerceAtLeast(0.0), unresolvedSpend = unresolved)
}

/** Called only for a newly settled request. Repricing always rebuilds the whole projection. */
internal fun ApiKeyCard.withSettledAttempt(item: UsageRecord): ApiKeyCard {
    if (!inBudget(item)) return this
    return copy(
        carriedSpendUsd = carriedSpendUsd ?: spentUsd,
        spentUsd = spentUsd + item.costUsd,
        unresolvedSpend = unresolvedSpend.include(item.priceState),
    )
}

internal fun ChatSession.reconcileCosts(
    totals: Map<String, List<UsageRecord>>, checkLegacy: Boolean = false,
): ChatSession {
    var delta = 0.0
    var changeIn = 0
    var changeRead = 0
    var changeOut = 0
    var changed = false
    val updated = messages.map { message ->
        if (message.role != MessageRole.ASSISTANT) return@map message
        val previous = message.usage ?: TurnUsageStats()
        val legacy = if (message.turnId == null) totals[message.legacyUsageKey] else null
        val rows = legacy ?: totals[message.turnId ?: message.id]
        if (rows == null) {
            if (checkLegacy && message.turnId == null && message.usage != null &&
                previous.costUsd == 0.0 && !previous.unknownCost && !previous.subscription) {
                changed = true
                return@map message.copy(usage = previous.copy(unknownCost = true))
            }
            return@map message
        }
        val next = previous.copy(
            inputTokens = rows.sumOf { it.inputTokens }, outputTokens = rows.sumOf { it.outputTokens },
            cacheReadTokens = rows.sumOf { it.cacheReadTokens }, cacheWriteTokens = rows.sumOf { it.cacheWriteTokens },
            // The legacy ledger omitted reasoning. The reply is the only source for it.
            reasoningTokens = if (legacy == null) rows.sumOf { it.reasoningTokens } else previous.reasoningTokens,
            unknownCost = false,
            costUsd = rows.sumOf { it.costUsd }, pendingPricing = rows.any { it.priceState == PriceState.PENDING },
            subscription = rows.any { it.billing == Billing.SUBSCRIPTION },
            unknownTokens = rows.any { it.measurement == Measurement.UNKNOWN },
        )
        if (previous == next) return@map message
        changed = true
        delta += next.costUsd - previous.costUsd
        changeIn += next.inputTokens - previous.inputTokens
        changeRead += next.cacheReadTokens - previous.cacheReadTokens
        changeOut += next.outputTokens - previous.outputTokens
        message.copy(usage = next)
    }
    return if (!changed) this else copy(messages = updated, totalCostUsd = (totalCostUsd + delta).coerceAtLeast(0.0),
        totalInputTokens = (totalInputTokens + changeIn).coerceAtLeast(0),
        totalCacheReadTokens = (totalCacheReadTokens + changeRead).coerceAtLeast(0),
        totalOutputTokens = (totalOutputTokens + changeOut).coerceAtLeast(0))
}
