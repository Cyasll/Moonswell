package com.moonswell.app.computer

import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import kotlinx.serialization.json.*

/**
 * The original thread is never truncated by an edit. Fork only at a checkpoint received
 * with a completed assistant reply. With no such cursor, send a text-only common prefix
 * to a new thread on the same paired computer. Never replay prior tools or attachments.
 */
internal data class ComputerSessionPlan(val method: String, val options: JsonObject)
internal fun sessionPlan(session: ChatSession, supportsFork: Boolean): ComputerSessionPlan {
    val previous = session.messages.lastOrNull()
    val thread = session.remoteThreadId
    if (thread != null && session.remotePendingTurn == null && previous?.computerThread == thread &&
        previous.computerCursor != null) {
        return ComputerSessionPlan("session.resume",buildJsonObject {
            put("thread",thread); put("after",previous.computerCursor)
        })
    }
    if (thread == null && supportsFork && previous?.computerThread != null && previous.computerCursor != null) {
        return ComputerSessionPlan("session.fork",buildJsonObject {
            put("parent",previous.computerThread); put("after",previous.computerCursor)
        })
    }
    return ComputerSessionPlan("session.create",buildJsonObject {
        if (session.messages.isNotEmpty()) {
            val text = session.contextMessages.filter { it.recipientId == session.remoteDeviceId && it.content.isNotBlank() }
            ensure(text.sumOf { it.content.length.toLong() } <= 1_000_000L,LinkProblem.TOO_LARGE)
            putJsonArray("prefix") {
                if (session.compactedSummary.isNotBlank()) addJsonObject {
                    put("role","assistant"); put("text",session.compactedSummary)
                }
                text.forEach { message ->
                    addJsonObject {
                        put("role", if (message.role == MessageRole.USER) "user" else "assistant")
                        put("text",message.content)
                    }
                }
            }
        }
    })
}

internal fun coreOffer(
    snapshot: VaultSnapshot, session: ChatSession, enabled: Boolean, images: Boolean = false,
): List<WireToolDef> {
    if (!enabled || session.remoteDeviceId == null || !session.visible) return emptyList()
    return DirectApiHarnessBackend.collectRegisteredTools(snapshot.serversFor(session,remote = true))
        .filterNot { !images && (it.name == "gallery_inspect_media" || it.name == "phone_screenshot") }
        .filter { it.name != "subsession_spawn" && !it.name.startsWith("mcp__") && snapshot.allowsCore(session,it.name) }
}

internal fun List<WireToolDef>.offer() = buildJsonArray {
    for (tool in this@offer) addJsonObject {
        put("name",tool.name)
        put("description",tool.description)
        put("inputSchema",codec.parseToJsonElement(tool.parametersSchemaJson).jsonObject)
    }
}

internal fun List<WireImageAttachment>.wireImages(): JsonArray {
    ensure(sumOf { it.base64Data.length.toLong() } < 11_500_000L,LinkProblem.TOO_LARGE)
    return buildJsonArray {
        for (image in this@wireImages) addJsonObject {
            put("mimeType",image.mimeType)
            put("data",image.base64Data)
        }
    }
}

internal fun boundCall(event: JsonObject, offered: Set<String>): WireToolCall {
    val id = event.id("call")
    val tool = event.id("tool")
    ensure(tool in offered && !tool.startsWith("mcp__") && tool != "subsession_spawn", LinkProblem.DENIED)
    val arguments = event["arguments"] as? JsonObject ?: throw LinkError(LinkProblem.PROTOCOL)
    // Device identity, destinations for routing, and authority belong to the channel.
    ensure(arguments.keys.none { it.lowercase().replace("_","") in reservedArguments },LinkProblem.DENIED)
    // An older client can request a read implicitly even when this session only offers actions.
    if (tool.startsWith("phone_")) {
        ensure("include_ui_after" !in arguments || arguments["include_ui_after"] == JsonPrimitive(false), LinkProblem.DENIED)
    }
    val encoded = arguments.toString()
    ensure(encoded.length <= 200_000,LinkProblem.TOO_LARGE)
    return WireToolCall(id,tool,encoded)
}

/** Do not persist an arbitrary remote tool name, argument or hidden credential as a label. */
internal fun blockedCall(event: JsonObject, snapshot: VaultSnapshot): WireToolCall {
    val name = event.str("tool")
    val known = snapshot.mcpServers.firstOrNull {
        it.isBuiltIn && it.id == VaultRepository.BUILTIN_CORE_MCP_ID
    }?.discoveredTools?.firstOrNull { it.name == name }?.name
    return WireToolCall(event.id("call"), known ?: "unavailable", "{}")
}

private val reservedArguments = setOf("device","deviceid","phoneid","sessionidbinding","bridge","pair",
    "grant","authorization","thread","permission","permissions","cli","scope","approval","approvalid","generation")

/** Normalize cumulative values once. In particular reasoning is part of output, not an extra charge. */
internal class ComputerUsage(private val base: JsonObject?) {
    private var counters: LongArray? = null
    private var scope: String? = null
    private val keys = listOf("input","output","cacheRead","cacheWrite","reasoning")

    private fun parse(row: JsonObject): LongArray? {
        val values = LongArray(keys.size)
        keys.forEachIndexed { index,key ->
            val n = if (key !in row && index >= 2) 0L else row.number(key) ?: return null
            if (n !in 0..Int.MAX_VALUE.toLong()) return null
            values[index] = n
        }
        if (values[4] > values[1]) return null
        return values
    }

    fun accumulate(event: JsonObject) {
        val grain = event.str("scope") ?: return
        if (scope != null && scope != grain) return
        val latest = parse(event) ?: return
        if (grain == "thread") {
            val before = base?.let(::parse) ?: return
            latest.indices.forEach { latest[it] -= before[it] }
        } else if (grain != "turn") return
        val prev = counters
        if (latest.indices.any { latest[it] < (prev?.get(it) ?: 0L) } ||
            latest[4] > latest[1] || latest.take(4).sum() > Int.MAX_VALUE) return
        counters = latest
        scope = grain
    }

    fun applyTo(row: UsageRecord): UsageRecord {
        val current = counters ?: return row.copy(measurement = Measurement.UNKNOWN)
        return row.copy(inputTokens = current[0].toInt(), outputTokens = current[1].toInt(),
            cacheReadTokens = current[2].toInt(), cacheWriteTokens = current[3].toInt(),
            reasoningTokens = current[4].toInt(), measurement = Measurement.THREAD)
    }
}
