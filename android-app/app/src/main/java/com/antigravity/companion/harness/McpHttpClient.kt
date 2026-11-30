package com.antigravity.companion.harness

import com.antigravity.companion.BuildConfig

import com.antigravity.companion.data.McpServerConfig
import com.antigravity.companion.data.McpToolInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Standard MCP Streamable HTTP (JSON-RPC 2.0 over HTTP / SSE response) client for Android.
 * Performs `initialize`, `tools/list`, and `tools/call` against remote MCP servers.
 */
object McpHttpClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun discoverTools(
        server: McpServerConfig,
        bearerToken: String,
    ): Result<List<McpToolInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val initParams = buildJsonObject {
                put("protocolVersion", "2025-03-26")
                put("capabilities", buildJsonObject {})
                put(
                    "clientInfo",
                    buildJsonObject {
                        put("name", "moonswell-android")
                        put("version", BuildConfig.VERSION_NAME)
                    },
                )
            }
            val (_, sessionId) = sendRpc(server.url, bearerToken, null, "initialize", initParams)

            // Best-effort initialized notification
            runCatching {
                sendNotification(server.url, bearerToken, sessionId, "notifications/initialized")
            }

            val (listResp, _) = sendRpc(server.url, bearerToken, sessionId, "tools/list", buildJsonObject {})
            val toolsArr = listResp["result"]?.jsonObject?.get("tools")?.jsonArray ?: JsonArray(emptyList())
            toolsArr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val schema = obj["inputSchema"]?.toString()
                    ?: """{"type":"object","properties":{}}"""
                McpToolInfo(name = name, description = desc, inputSchemaJson = schema)
            }
        }
    }

    suspend fun callTool(
        server: McpServerConfig,
        bearerToken: String,
        toolName: String,
        argumentsJson: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val argsObj = runCatching {
                json.parseToJsonElement(argumentsJson.ifBlank { "{}" }).jsonObject
            }.getOrDefault(JsonObject(emptyMap()))

            val params = buildJsonObject {
                put("name", toolName)
                put("arguments", argsObj)
            }
            val (respObj, _) = sendRpc(server.url, bearerToken, null, "tools/call", params)
            val errObj = respObj["error"] as? JsonObject
            if (errObj != null) {
                error("MCP Error ${errObj["code"]}: ${errObj["message"]?.jsonPrimitive?.contentOrNull}")
            }
            val resultObj = respObj["result"] as? JsonObject ?: return@runCatching respObj.toString()
            val contentArr = resultObj["content"] as? JsonArray
            if (contentArr != null && contentArr.isNotEmpty()) {
                contentArr.mapNotNull { item ->
                    val o = item as? JsonObject ?: return@mapNotNull null
                    o["text"]?.jsonPrimitive?.contentOrNull ?: o.toString()
                }.joinToString("\n")
            } else {
                resultObj.toString()
            }
        }
    }

    private fun sendRpc(
        url: String,
        bearerToken: String,
        sessionId: String?,
        method: String,
        params: JsonObject,
    ): Pair<JsonObject, String?> {
        val reqId = "mcp_${UUID.randomUUID().toString().take(8)}"
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", reqId)
            put("method", method)
            put("params", params)
        }
        val reqBuilder = Request.Builder()
            .url(url.trim())
            .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
        if (bearerToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.header("Mcp-Session-Id", sessionId)
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code}: ${raw.take(200)}")
            }
            val nextSessionId = resp.header("Mcp-Session-Id") ?: sessionId
            val parsed = parseJsonOrSse(raw)
            return parsed to nextSessionId
        }
    }

    private fun sendNotification(
        url: String,
        bearerToken: String,
        sessionId: String?,
        method: String,
    ) {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
        }
        val reqBuilder = Request.Builder()
            .url(url.trim())
            .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
        if (bearerToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.header("Mcp-Session-Id", sessionId)
        }
        httpClient.newCall(reqBuilder.build()).execute().close()
    }

    /** Handles both plain JSON and MCP Streamable HTTP `text/event-stream` responses. */
    internal fun parseJsonOrSse(raw: String): JsonObject {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            return json.parseToJsonElement(trimmed).jsonObject
        }
        // Extract last JSON `data:` line from SSE stream
        val dataLines = trimmed.lines()
            .filter { it.startsWith("data:") }
            .map { it.removePrefix("data:").trim() }
            .filter { it.startsWith("{") }
        val lastJson = dataLines.lastOrNull() ?: error("无法从 MCP 响应中解析 JSON: ${trimmed.take(120)}")
        return json.parseToJsonElement(lastJson).jsonObject
    }
}
