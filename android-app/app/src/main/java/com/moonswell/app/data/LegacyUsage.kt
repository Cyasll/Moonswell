package com.moonswell.app.data

/** Copies of a message in a new branch keep the same identity. No new charge is created. */
internal val ChatMessage.legacyUsageKey: String
    get() = "legacy:$timestampMs:$id"

/**
 * 1.0.1 wrote a row after each round, then a single assistant reply with the totals.
 * It never wrote a turn ID or the per-round reasoning subset. Only accept the entire
 * window between adjacent user and assistant messages. Incomplete, ambiguous and
 * truncated history remains in the ledger, without assigning it to a reply.
 */
internal fun matchLegacyTurns(sessions: List<ChatSession>, records: Collection<UsageRecord>): List<UsageRecord> {
    val legacy = records.filter { it.measurement == Measurement.LEGACY }
    if (legacy.none { it.turnId.isBlank() }) return emptyList()
    val bySession = legacy.groupBy { it.sessionId }
    val candidates = mutableListOf<UsageRecord>()
    val owners = mutableMapOf<String, String>()
    val ambiguous = mutableSetOf<String>()
    for (session in sessions) {
        for (message in session.messages) {
            if (message.role != MessageRole.ASSISTANT || message.turnId != null) continue
            val key = message.legacyUsageKey
            val owner = owners.put(key, session.rootId)
            if (owner != null && owner != session.rootId) ambiguous += key
        }
    }
    for (session in sessions) {
        val rows = bySession[session.id]?.sortedBy { it.timestampMs } ?: continue
        val messages = session.messages
        // Equal boundary times or a clock rollback can assign the same row to two prompts.
        if ((1 until messages.size).any { messages[it].timestampMs <= messages[it-1].timestampMs }) continue
        var cursor = 0
        for (i in 1 until messages.size) {
            val prompt = messages[i-1]
            val reply = messages[i]
            val stats = reply.usage ?: continue
            if (prompt.role != MessageRole.USER || reply.role != MessageRole.ASSISTANT ||
                reply.turnId != null || reply.id.isBlank() || reply.legacyUsageKey in ambiguous) continue
            while (cursor < rows.size && rows[cursor].timestampMs < prompt.timestampMs) cursor++
            val first = cursor
            while (cursor < rows.size && rows[cursor].timestampMs <= reply.timestampMs) cursor++
            if (first == cursor) continue
            val window = rows.subList(first, cursor)
            if (window.any {
                    it.turnId.isNotBlank() || it.legacyCostUsd == null || it.billing != Billing.API ||
                        it.source != CallSource.API || it.provider != reply.provider || it.modelId != reply.modelId ||
                        it.cardId != window.first().cardId
                }) continue
            if (window.sumOf { it.inputTokens.toLong() } != stats.inputTokens.toLong() ||
                window.sumOf { it.outputTokens.toLong() } != stats.outputTokens.toLong() ||
                window.sumOf { it.cacheReadTokens.toLong() } != stats.cacheReadTokens.toLong() ||
                window.sumOf { it.cacheWriteTokens.toLong() } != stats.cacheWriteTokens.toLong() ||
                window.sumOf { it.legacyCostUsd!! } != stats.costUsd) continue
            window.mapTo(candidates) { it.copy(turnId = reply.legacyUsageKey) }
        }
    }
    return candidates
}
