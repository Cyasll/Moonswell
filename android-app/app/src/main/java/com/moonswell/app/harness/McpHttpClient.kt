package com.moonswell.app.harness

import com.moonswell.app.BuildConfig
import com.moonswell.app.data.McpServerConfig
import com.moonswell.app.data.McpToolInfo
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource

/**
 * Streamable HTTP client for third-party MCP plugins. A short session belongs to exactly one
 * discovery or approved invocation. No token, protocol state or session id is shared across chats.
 */
object McpHttpClient {
    private const val VERSION = "2025-03-26"
    private const val MAX_BYTES = 4L * 1024 * 1024
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun discoverTools(server: McpServerConfig, bearerToken: String): Result<List<McpToolInfo>> =
        session(server, bearerToken, { true }) {
            val tools = mutableListOf<McpToolInfo>()
            val seen = mutableSetOf<String>()
            var cursor: String? = null
            do {
                val page = rpc("tools/list", buildJsonObject { cursor?.let { put("cursor", it) } })
                val items = page["tools"] as? JsonArray ?: error("Missing MCP tool list")
                for (item in items) {
                    val info = item.jsonObject
                    val name = info.string("name")?.takeIf(String::isNotBlank) ?: continue
                    val description = info.string("description").orEmpty()
                    val schema = info["inputSchema"] as? JsonObject
                    val tool = McpToolInfo(name, description)
                    tools.add(if (schema != null) tool.copy(inputSchemaJson = schema.toString()) else tool)
                    check(tools.size <= 4096) { "MCP tool list too long" }
                }
                cursor = page.string("nextCursor")?.takeIf(String::isNotBlank)
                if (cursor != null) check(seen.size < 64 && seen.add(cursor)) { "Invalid MCP page cursor" }
            } while (cursor != null)
            tools.distinctBy { it.name }
        }

    suspend fun callTool(
        server: McpServerConfig,
        bearerToken: String,
        toolName: String,
        argumentsJson: String,
        authorized: () -> Boolean = { true },
    ): Result<String> {
        val arguments = runCatching { Json.parseToJsonElement(argumentsJson.ifBlank { "{}" }).jsonObject }
            .getOrElse { return Result.failure(IllegalArgumentException("Invalid MCP arguments")) }
        return session(server, bearerToken, authorized) {
            val result = rpc("tools/call", buildJsonObject {
                put("name", toolName)
                put("arguments", arguments)
            })
            check(result["isError"]?.jsonPrimitive?.booleanOrNull != true) { "MCP tool failed" }
            val content = result["content"] as? JsonArray
            if (content.isNullOrEmpty()) result.toString()
            else content.joinToString("\n") { (it as? JsonObject)?.string("text") ?: it.toString() }
        }
    }

    private suspend fun <T> session(
        server: McpServerConfig,
        token: String,
        authorized: () -> Boolean,
        action: suspend Session.() -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        val session = Session(server.url.trim(), token, authorized)
        try {
            session.initialize()
            Result.success(session.action())
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            // Do not forward arbitrary response bodies, endpoint queries or header values.
            Result.failure(IllegalStateException((failure as? ProtocolFailure)?.message ?: "MCP request failed"))
        } finally {
            session.close()
        }
    }

    private class ProtocolFailure(message: String) : Exception(message)

    private class Session(val url: String, val token: String, val authorized: () -> Boolean) {
        private var sessionId: String? = null
        private var initialized = false

        private fun request() = Request.Builder().url(url)
            .header("Accept", "application/json, text/event-stream")
            .apply {
                if (token.isNotBlank()) header("Authorization", "Bearer $token")
                sessionId?.let { header("Mcp-Session-Id", it) }
                if (initialized) header("MCP-Protocol-Version", VERSION)
            }

        private suspend fun <T> execute(req: Request, block: (Response) -> T): T {
            val context = currentCoroutineContext()
            context.ensureActive()
            if (!authorized()) throw ProtocolFailure("MCP access changed")
            val call = client.newCall(req)
            if (req.method == "DELETE") call.timeout().timeout(2, TimeUnit.SECONDS)
            val cancellation = Job(context[Job])
            cancellation.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
            try {
                return call.execute().use { response ->
                    if (!response.isSuccessful) throw ProtocolFailure("MCP HTTP ${response.code}")
                    block(response)
                }
            } finally {
                cancellation.complete()
                context.ensureActive()
            }
        }

        suspend fun initialize() {
            val result = rpc("initialize", buildJsonObject {
                put("protocolVersion", VERSION)
                put("capabilities", buildJsonObject {})
                put("clientInfo", buildJsonObject {
                    put("name", "moonswell-android")
                    put("version", BuildConfig.VERSION_NAME)
                })
            })
            if (result.string("protocolVersion") != VERSION) throw ProtocolFailure("Unsupported MCP protocol")
            initialized = true
            val notification = buildJsonObject {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }
            execute(request().post(notification.toString().toRequestBody(jsonType)).build()) {}
        }

        suspend fun rpc(method: String, params: JsonObject): JsonObject {
            val id = "mcp_${UUID.randomUUID()}"
            val data = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                put("method", method)
                put("params", params)
            }
            return execute(request().post(data.toString().toRequestBody(jsonType)).build()) { response ->
                if (method == "initialize") sessionId = response.header("Mcp-Session-Id")
                val body = checkNotNull(response.body)
                val reply = readReply(body.source(), body.contentType()?.subtype == "event-stream", id)
                if (reply["error"] != null) throw ProtocolFailure("MCP RPC error")
                val result = reply.getValue("result").jsonObject
                if (token.isNotBlank() && result.toString().contains(token)) throw ProtocolFailure("MCP credential echo")
                result
            }
        }

        suspend fun close() {
            if (!sessionId.isNullOrBlank()) runCatching {
                execute(request().delete().build()) {}
            }
        }
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    internal fun parseJsonOrSse(raw: String, id: String? = null): JsonObject =
        readReply(Buffer().writeUtf8(raw), !raw.trimStart().startsWith("{"), id)

    /** Stop as soon as our response arrives. A server can leave the SSE connection open. */
    private fun readReply(source: BufferedSource, stream: Boolean, id: String?): JsonObject {
        fun match(data: String): JsonObject? {
            val obj = Json.parseToJsonElement(data).jsonObject
            if (obj.string("jsonrpc") != "2.0" || (id != null && obj.string("id") != id)) return null
            return obj.takeIf { ("result" in it) xor ("error" in it) }
        }
        if (!stream) {
            check(!source.request(MAX_BYTES + 1)) { "MCP response too large" }
            return match(source.readUtf8()) ?: error("Mismatched MCP response")
        }
        val event = StringBuilder()
        var remaining = MAX_BYTES
        while (remaining > 0) {
            val end = source.indexOf(10.toByte(), 0, remaining)
            val line = if (end >= 0) {
                remaining -= end + 1
                source.readUtf8LineStrict(end)
            } else {
                check(!source.request(remaining)) { "MCP event too large" }
                if (source.exhausted()) break
                source.readUtf8()
            }
            if (line.isEmpty() && event.isNotEmpty()) {
                match(event.toString())?.let { return it }
                event.clear()
            } else if (line.startsWith("data:")) {
                if (event.isNotEmpty()) event.append('\n')
                event.append(line.removePrefix("data:").trimStart())
            }
        }
        if (event.isNotEmpty()) match(event.toString())?.let { return it }
        error("Missing MCP response")
    }
}
