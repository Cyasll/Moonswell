package com.moonswell.app.harness

import com.moonswell.app.data.ToolCallRecord

/**
 * Bound the extra wire context from a long task without editing any stored chat message.
 * Always cut at a complete assistant/tool boundary. Avoid turning tool output into instructions.
 */
internal class TurnHistory(private val promptSize: Int) {
    private var elidedGroups = 0
    private val totals = linkedMapOf<String, Int>()
    private val name = Regex("[A-Za-z0-9_.-]{1,96}")

    fun trim(history: MutableList<WireMessage>, records: List<ToolCallRecord>) {
        if (history.size <= 6) return
        // Replace old wire entries in the owning list. A compact request copy alone pins the original
        // screenshots, trees and reasoning in the suspended coroutine for the whole task.
        val compact = DirectApiHarnessBackend.compactInFlightHistory(history)
        compact.forEachIndexed { i, value -> history[i] = value }
        val starts = history.indices.filter { it >= promptSize && history[it].role == "assistant" && history[it].toolCalls.isNotEmpty() }
        if (starts.size <= 12) return
        val chars = history.drop(promptSize).sumOf { it.content.length.toLong() + it.toolCalls.sumOf { tc -> tc.argumentsJson.length } }
        if (starts.size <= 22 && chars < 64_000L) return
        val keepFrom = starts[starts.size - 10]
        val byId = records.associateBy { it.id }
        val removed = history.subList(promptSize, keepFrom)
        removed.forEach { msg ->
            if (msg.toolCalls.isNotEmpty()) elidedGroups++
            msg.toolCalls.forEach { tc ->
                val record = byId[tc.id]
                val outcome = when {
                    record == null || record.needsVerification -> "verify"
                    record.deniedByUser -> "denied"
                    record.isError -> "failed"
                    else -> "completed"
                }
                val key = tc.name.takeIf { name.matches(it) && (totals.size < 64 || "$it/$outcome" in totals) }
                    .orEmpty().ifEmpty { "other" } + "/" + outcome
                totals[key] = (totals[key] ?: 0) + 1
            }
        }
        removed.clear()
        history.add(promptSize, WireMessage(role = "assistant", content =
            "Earlier $elidedGroups tool rounds summarized. Already attempted, do not repeat. " +
                totals.entries.joinToString { "${it.key}=${it.value}" }))
    }
}
