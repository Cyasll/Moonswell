package com.moonswell.app.security

import com.moonswell.app.data.ToolCallRecord
import kotlinx.serialization.json.*

/** Treat tool inputs and outputs as private by default. Only display bounded controls and counts.
 * The model gets the in-memory tool response, never a replay of this display record. */
object ToolHistory {
    private val numeric = setOf("limit", "count", "duration", "duration_ms", "x", "y", "x1", "x2", "y1", "y2",
        "timeout_ms", "max_nodes", "max_depth", "milliseconds", "ms", "steps", "offset", "index")
    private val flags = setOf("enabled", "include_text", "recursive", "append", "on", "read_after")
    private val actions = setOf("home", "back", "recents", "notifications", "up", "down", "left", "right")

    fun arguments(raw: String): String {
        val args = if (raw.length > 65_536) null else runCatching {
            Json.parseToJsonElement(raw) as? JsonObject
        }.getOrNull()
        if (args == null) return "{}"
        return buildJsonObject {
            for ((name, item) in args) {
                val value = item as? JsonPrimitive ?: continue
                when (name) {
                    in numeric -> if (!value.isString) value.intOrNull?.takeIf { it in -100000..100000 }?.let { put(name, it) }
                    in flags -> if (!value.isString) value.booleanOrNull?.let { put(name, it) }
                    "action", "direction" -> if (value.content.lowercase() in actions) put(name, value.content.lowercase())
                    "url" -> ReleasePrivacy.recipient(value.content).takeIf(String::isNotEmpty)?.let { put(name, it) }
                }
            }
        }.toString()
    }

    fun compact(record: ToolCallRecord): ToolCallRecord = record.copy(
        argumentsJson = arguments(record.argumentsJson),
        resultChars = record.resultText?.length ?: record.resultChars,
        resultText = null,
        problem = record.problem.takeIf { it in setOf("denied", "changed", "source", "verify", "unconfirmed", "stopped", "failed") }.orEmpty(),
    )
}
