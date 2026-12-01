package com.moonswell.app.harness

import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.ThinkingLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.TimeUnit

data class WireToolDef(
    val name: String,
    val description: String,
    val parametersSchemaJson: String,
)

data class WireToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
    val thoughtSignature: String? = null,
)

data class WireImageAttachment(
    val mimeType: String = "image/jpeg",
    val base64Data: String,
    val caption: String = "",
)

data class WireThinkingBlock(
    val thinking: String,
    val signature: String,
)

data class WireMessage(
    val role: String, // "user", "assistant", "tool"
    val content: String = "",
    val toolCalls: List<WireToolCall> = emptyList(),
    val thinkingBlocks: List<WireThinkingBlock> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val images: List<WireImageAttachment> = emptyList(),
    val responseReasoning: List<JsonObject> = emptyList(),
)

data class RawTokenUsage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cacheReadTokens: Int = 0,
    val cacheWriteTokens: Int = 0,
    val reasoningTokens: Int = 0,
)

sealed interface StreamChunk {
    data class ThinkingDelta(val text: String) : StreamChunk
    data class ResponseReasoning(val item: JsonObject) : StreamChunk
    data class ThinkingBlockReady(val block: WireThinkingBlock) : StreamChunk
    data class TextDelta(val text: String) : StreamChunk
    data class ToolCallReady(val call: WireToolCall) : StreamChunk
    data class FinishReason(val reason: String) : StreamChunk
    data class UsageReport(val usage: RawTokenUsage) : StreamChunk
}

/**
 * Direct OkHttp SSE streaming & model discovery client supporting OpenAI, Google Gemini,
 * Anthropic Claude (with explicit prompt caching), and Custom OpenAI-compatible endpoints.
 */
object ProviderApiClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val NON_CHAT_MODEL_TOKENS = listOf(
        "embedding",
        "whisper",
        "tts",
        "dall-e",
        "moderation",
        "babbage",
        "davinci",
        "imagen",
        "veo",
        "aqa",
        "native-audio",
        "image-generation",
        "live-",
        "robotics",
    )

    private const val LEGACY_RESPONSES_HOST = "api.moonflow.store"

    internal fun usesResponses(base: String): Boolean {
        val url = base.toHttpUrl()
        val path = url.encodedPath.trimEnd('/')
        if (path.endsWith("/chat/completions")) return false
        return path.endsWith("/responses") || url.host == LEGACY_RESPONSES_HOST
    }

    internal fun openAiBase(base: String): String {
        val clean = base.trimEnd('/').removeSuffix("/responses").removeSuffix("/chat/completions")
        val url = clean.toHttpUrl()
        return if (url.host == LEGACY_RESPONSES_HOST && url.encodedPath == "/") "$clean/v1" else clean
    }

    suspend fun fetchModels(card: ApiKeyCard, apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "API Key 不能为空" }
            val base = card.baseUrl.trimEnd('/')
            when (card.provider) {
                ProviderType.OPENAI, ProviderType.DEEPSEEK, ProviderType.CUSTOM -> {
                    val modelBase = openAiBase(base)
                    val req = Request.Builder()
                        .url("$modelBase/models")
                        .header("Authorization", "Bearer $apiKey")
                        .get()
                        .build()
                    val body = executeForBody(req)
                    val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
                    data.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                        .filter { id ->
                            val low = id.lowercase()
                            NON_CHAT_MODEL_TOKENS.none { low.contains(it) }
                        }
                        .distinct()
                        .sortedDescending()
                        .ifEmpty { card.provider.defaultModels }
                }

                ProviderType.GOOGLE -> {
                    val req = Request.Builder()
                        .url("$base/models")
                        .header("x-goog-api-key", apiKey)
                        .get()
                        .build()
                    val body = executeForBody(req)
                    val arr = json.parseToJsonElement(body).jsonObject["models"]?.jsonArray ?: JsonArray(emptyList())
                    arr.mapNotNull { elem ->
                        val obj = elem.jsonObject
                        val methods = obj["supportedGenerationMethods"]?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                            .orEmpty()
                        if ("generateContent" !in methods) return@mapNotNull null
                        obj["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/")
                    }
                        .filter { id ->
                            val low = id.lowercase()
                            low.startsWith("gemini") && NON_CHAT_MODEL_TOKENS.none { low.contains(it) }
                        }
                        .distinct()
                        .sortedWith(
                            compareByDescending<String> { geminiSortScore(it) }
                                .thenByDescending { it },
                        )
                        .ifEmpty { card.provider.defaultModels }
                }

                ProviderType.ANTHROPIC -> {
                    val req = Request.Builder()
                        .url("$base/models")
                        .header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01")
                        .get()
                        .build()
                    val body = executeForBody(req)
                    val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
                    arr.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
                        .distinct()
                        .ifEmpty { card.provider.defaultModels }
                }
            }
        }
    }

    private fun geminiSortScore(modelId: String): Int {
        val low = modelId.lowercase()
        var score = 0
        if (low.startsWith("gemini-4")) score += 400
        else if (low.startsWith("gemini-3")) score += 300
        else if (low.startsWith("gemini-2.5")) score += 250
        else if (low.startsWith("gemini-2")) score += 200
        else if (low.contains("latest")) score += 180
        if (low.contains("pro") || low.contains("carbon") || low.contains("hydrogen")) score += 25
        if (low.contains("flash")) score += 15
        if (low.contains("exp") || low.contains("preview") || low.contains("lite")) score -= 10
        return score
    }

    /**
     * Pure Gemini thinkingConfig builder (unit-tested):
     * - Gemini 3 & 4 series use `thinkingLevel` (`minimal`/`low`/`medium`/`high` or custom wire);
     * - Gemini 2.5 series use `thinkingBudget` (never mix both!), supporting `budget:<N>` / numeric / `max`;
     * - Returns null for `AUTO` or non-thinking legacy models so HTTP 400 is never triggered.
     */
    internal fun buildGeminiThinkingConfig(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): JsonObject? {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) return null
        val low = modelId.removePrefix("models/").lowercase()
        val isGen3Or4 = low.startsWith("gemini-3") || low.startsWith("gemini-4")
        val isGen25 = low.startsWith("gemini-2.5") || low.contains("thinking")
        if (!isGen3Or4 && !isGen25) return null

        val isFlashOrLite = low.contains("flash") || low.contains("lite")
        val isOff = wire in listOf("off", "none", "0") || (wire.isEmpty() && level == ThinkingLevel.OFF)
        val explicitBudget = parseBudgetTokens(wire)

        return if (isGen3Or4) {
            val apiLevel = when {
                isOff -> if (isFlashOrLite) "minimal" else "low"
                wire in listOf("minimal", "low", "medium", "high") -> wire
                wire in listOf("xhigh", "max", "ultra") -> "high"
                explicitBudget != null -> when {
                    explicitBudget <= 0 -> if (isFlashOrLite) "minimal" else "low"
                    explicitBudget <= 2048 -> "low"
                    explicitBudget <= 8192 -> "medium"
                    else -> "high"
                }
                wire.isNotEmpty() -> wire
                level == ThinkingLevel.LOW -> "low"
                level == ThinkingLevel.MEDIUM -> "medium"
                level == ThinkingLevel.HIGH -> "high"
                else -> return null
            }
            buildJsonObject {
                put("thinkingLevel", apiLevel)
                put("includeThoughts", !isOff)
            }
        } else {
            val budget = when {
                isOff -> if (isFlashOrLite) 0 else 128 // Gemini 2.5 Pro minimum is 128
                explicitBudget != null -> explicitBudget.coerceIn(if (isFlashOrLite) 0 else 128, 65536)
                wire == "minimal" -> 1024
                wire == "low" -> 2048
                wire == "medium" -> 8192
                wire == "high" -> 16384
                wire in listOf("xhigh", "max", "ultra") -> 32768
                level == ThinkingLevel.LOW -> 1024
                level == ThinkingLevel.MEDIUM -> 4096
                level == ThinkingLevel.HIGH -> 16384
                else -> return null
            }
            buildJsonObject {
                put("thinkingBudget", budget)
                put("includeThoughts", !isOff)
            }
        }
    }

    /**
     * Pure OpenAI / OpenAI-compatible `reasoning_effort` mapper:
     * Supports standard & extended reasoning tiers (`none`, `minimal`, `low`, `medium`, `high`, `xhigh`, `max`)
     * as well as any user-defined custom tier string for relays/new GPT models.
     */
    internal fun resolveOpenAiReasoningEffort(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): String? {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) return null
        val low = modelId.lowercase()
        // DeepSeek native endpoint selects reasoning via model id (deepseek-reasoner vs deepseek-chat), not reasoning_effort
        if (low.startsWith("deepseek")) return null
        val isReasoning = low.startsWith("o1") || low.startsWith("o3") || low.startsWith("o4") ||
            low.startsWith("gpt-5") || low.startsWith("gpt-6") || low.contains("reason") ||
            low.contains("r1") || low.contains("qwq") || low.contains("thinking") ||
            low.contains("grok-3-mini") || low.contains("grok-4")
        if (!isReasoning) return null
        val isLegacyO = low.startsWith("o1") || low.startsWith("o3") || low.startsWith("o4")
        if (wire.isNotEmpty()) {
            return when (wire) {
                "off", "none", "0" -> if (isLegacyO) "low" else "none"
                "minimal", "low", "medium", "high", "xhigh", "max" -> wire
                else -> if (wire.startsWith("budget:")) "high" else wire
            }
        }
        return when (level) {
            ThinkingLevel.OFF -> if (isLegacyO) "low" else "minimal"
            ThinkingLevel.LOW -> "low"
            ThinkingLevel.MEDIUM -> "medium"
            ThinkingLevel.HIGH -> "high"
            ThinkingLevel.AUTO -> null
        }
    }

    internal data class AnthropicThinkingSpec(
        val thinkingObj: JsonObject? = null,
        val outputConfigObj: JsonObject? = null,
        val maxTokens: Int = 4096,
    )

    /** Pure Anthropic thinking & effort mapper guaranteeing `max_tokens > budget_tokens`, supporting `max` & `budget:<N>`. */
    internal fun buildAnthropicThinkingSpec(
        modelId: String,
        level: ThinkingLevel,
        wireOverride: String = "",
    ): AnthropicThinkingSpec {
        val wire = wireOverride.trim().lowercase()
        if (wire == "auto" || (wire.isEmpty() && level == ThinkingLevel.AUTO)) {
            return AnthropicThinkingSpec(maxTokens = 4096)
        }
        val low = modelId.lowercase()
        val isAdaptive = low.contains("-5") || low.contains("fable") ||
            low.contains("4-6") || low.contains("4-7") || low.contains("4-8") ||
            low.contains("4.6") || low.contains("4.7")
        val supportsExtended = isAdaptive || low.contains("3-7") || low.contains("3.7") ||
            low.contains("claude-4") || low.contains("sonnet-4") || low.contains("opus-4") || low.contains("haiku-4")
        if (!supportsExtended) return AnthropicThinkingSpec(maxTokens = 4096)

        val isOff = wire in listOf("off", "none", "0") || (wire.isEmpty() && level == ThinkingLevel.OFF)
        if (isOff) {
            return if (isAdaptive) {
                AnthropicThinkingSpec(
                    outputConfigObj = buildJsonObject { put("effort", "low") },
                    maxTokens = 4096,
                )
            } else {
                AnthropicThinkingSpec(maxTokens = 4096)
            }
        }

        val explicitBudget = parseBudgetTokens(wire)
        return if (isAdaptive && explicitBudget == null) {
            val effort = when {
                wire in listOf("minimal", "low") -> "low"
                wire == "medium" -> "medium"
                wire == "high" -> "high"
                wire in listOf("xhigh", "max", "ultra") -> "max"
                wire.isNotEmpty() -> wire
                level == ThinkingLevel.LOW -> "low"
                level == ThinkingLevel.MEDIUM -> "medium"
                level == ThinkingLevel.HIGH -> "high"
                else -> "medium"
            }
            val maxTok = when (effort) {
                "max" -> 32768
                "high" -> 16384
                else -> 8192
            }
            AnthropicThinkingSpec(
                thinkingObj = buildJsonObject { put("type", "adaptive") },
                outputConfigObj = buildJsonObject { put("effort", effort) },
                maxTokens = maxTok,
            )
        } else {
            val budget = when {
                explicitBudget != null -> explicitBudget.coerceIn(1024, 65536)
                wire in listOf("minimal", "low") -> 2048
                wire == "medium" -> 8192
                wire == "high" -> 16384
                wire in listOf("xhigh", "max", "ultra") -> 32768
                level == ThinkingLevel.LOW -> 1536
                level == ThinkingLevel.MEDIUM -> 4096
                level == ThinkingLevel.HIGH -> 10240
                else -> 4096
            }
            AnthropicThinkingSpec(
                thinkingObj = buildJsonObject {
                    put("type", "enabled")
                    put("budget_tokens", budget)
                },
                maxTokens = budget + 4096,
            )
        }
    }

    private fun parseBudgetTokens(wire: String): Int? {
        if (wire.isEmpty()) return null
        val cleaned = wire.removePrefix("budget:").trim()
        return cleaned.toIntOrNull()?.takeIf { it >= 0 }
    }

    fun streamTurn(
        card: ApiKeyCard,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<WireMessage>,
        tools: List<WireToolDef>,
        thinkingLevel: ThinkingLevel = ThinkingLevel.AUTO,
        thinkingTierWire: String = "",
    ): Flow<StreamChunk> = flow {
        require(apiKey.isNotBlank()) { "请先在密钥页配置有效 API Key" }
        require(modelId.isNotBlank()) { "请先选择模型" }

        when (card.provider) {
            ProviderType.OPENAI, ProviderType.DEEPSEEK, ProviderType.CUSTOM -> {
                val base = openAiBase(card.baseUrl)
                if (usesResponses(card.baseUrl)) {
                    val effort = resolveOpenAiReasoningEffort(modelId, thinkingLevel, thinkingTierWire)
                    val payload = ResponsesProtocol.request(modelId, systemPrompt, messages, tools, effort)
                    val req = Request.Builder().url("$base/responses")
                        .header("Authorization", "Bearer $apiKey")
                        .header("Accept", "text/event-stream")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    val stream = ResponsesProtocol.Stream()
                    executeSse(req, finished = { stream.completed }) { data ->
                        if (data != "[DONE]") stream.accept(json.parseToJsonElement(data).jsonObject) { emit(it) }
                    }
                    check(stream.completed) { "Responses stream ended before completion" }
                } else {
                    streamOpenAiCompatible(base, apiKey, modelId, systemPrompt, messages, tools, thinkingLevel, thinkingTierWire) {
                        emit(it)
                    }
                }
            }
            ProviderType.ANTHROPIC -> {
                streamAnthropic(card.baseUrl.trimEnd('/'), apiKey, modelId, systemPrompt, messages, tools, thinkingLevel, thinkingTierWire) {
                    emit(it)
                }
            }
            ProviderType.GOOGLE -> {
                streamGemini(card.baseUrl.trimEnd('/'), apiKey, modelId, systemPrompt, messages, tools, thinkingLevel, thinkingTierWire) {
                    emit(it)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<WireMessage>,
        tools: List<WireToolDef>,
        thinkingLevel: ThinkingLevel,
        thinkingTierWire: String,
        emit: suspend (StreamChunk) -> Unit,
    ) {
        val bodyJson = buildJsonObject {
            put("model", modelId)
            put("stream", true)
            put("stream_options", buildJsonObject { put("include_usage", true) })
            resolveOpenAiReasoningEffort(modelId, thinkingLevel, thinkingTierWire)?.let { effort ->
                put("reasoning_effort", effort)
            }
            put(
                "messages",
                buildJsonArray {
                    if (systemPrompt.isNotBlank()) {
                        add(
                            buildJsonObject {
                                put("role", "system")
                                put("content", systemPrompt)
                            },
                        )
                    }
                    for (m in messages) {
                        when (m.role) {
                            "user" -> add(
                                buildJsonObject {
                                    put("role", "user")
                                    if (m.images.isEmpty()) {
                                        put("content", m.content)
                                    } else {
                                        put(
                                            "content",
                                            buildJsonArray {
                                                if (m.content.isNotBlank()) {
                                                    add(buildJsonObject { put("type", "text"); put("text", m.content) })
                                                }
                                                m.images.forEach { img ->
                                                    if (img.caption.isNotBlank()) {
                                                        add(buildJsonObject { put("type", "text"); put("text", img.caption) })
                                                    }
                                                    add(
                                                        buildJsonObject {
                                                            put("type", "image_url")
                                                            put(
                                                                "image_url",
                                                                buildJsonObject {
                                                                    put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                            "assistant" -> add(
                                buildJsonObject {
                                    put("role", "assistant")
                                    if (m.content.isNotBlank()) put("content", m.content)
                                    if (m.toolCalls.isNotEmpty()) {
                                        put(
                                            "tool_calls",
                                            buildJsonArray {
                                                m.toolCalls.forEach { tc ->
                                                    add(
                                                        buildJsonObject {
                                                            put("id", tc.id)
                                                            put("type", "function")
                                                            put(
                                                                "function",
                                                                buildJsonObject {
                                                                    put("name", tc.name)
                                                                    put("arguments", tc.argumentsJson.ifBlank { "{}" })
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                            "tool" -> add(
                                buildJsonObject {
                                    put("role", "tool")
                                    put("tool_call_id", m.toolCallId ?: "call_unknown")
                                    put("content", m.content)
                                },
                            )
                        }
                    }
                },
            )
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    buildJsonArray {
                        tools.forEach { t ->
                            val paramsEl = runCatching {
                                json.parseToJsonElement(t.parametersSchemaJson)
                            }.getOrElse { buildJsonObject { put("type", "object"); put("properties", buildJsonObject {}) } }
                            add(
                                buildJsonObject {
                                    put("type", "function")
                                    put(
                                        "function",
                                        buildJsonObject {
                                            put("name", t.name)
                                            put("description", t.description)
                                            put("parameters", paramsEl)
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            }
        }

        val req = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(json.encodeToString(bodyJson).toRequestBody(jsonMediaType))
            .build()

        val pendingIds = mutableMapOf<Int, String>()
        val pendingNames = mutableMapOf<Int, String>()
        val pendingArgs = mutableMapOf<Int, StringBuilder>()

        executeSse(req) { data ->
            if (data == "[DONE]") return@executeSse
            val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@executeSse

            (obj["usage"] as? JsonObject)?.let { u ->
                val promptTotal = u["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                val cached = (u["prompt_tokens_details"] as? JsonObject)
                    ?.get("cached_tokens")?.jsonPrimitive?.intOrNull ?: 0
                val output = u["completion_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                val reasoning = (u["completion_tokens_details"] as? JsonObject)
                    ?.get("reasoning_tokens")?.jsonPrimitive?.intOrNull ?: 0
                emit(
                    StreamChunk.UsageReport(
                        RawTokenUsage(
                            inputTokens = (promptTotal - cached).coerceAtLeast(0),
                            outputTokens = output,
                            cacheReadTokens = cached,
                            reasoningTokens = reasoning,
                        ),
                    ),
                )
            }

            val choices = obj["choices"] as? JsonArray ?: return@executeSse
            val delta = (choices.firstOrNull() as? JsonObject)?.get("delta") as? JsonObject ?: return@executeSse

            delta["reasoning_content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                emit(StreamChunk.ThinkingDelta(it))
            }
            delta["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let {
                emit(StreamChunk.TextDelta(it))
            }
            (delta["tool_calls"] as? JsonArray)?.forEach { tcElem ->
                val tcObj = tcElem as? JsonObject ?: return@forEach
                val idx = tcObj["index"]?.jsonPrimitive?.intOrNull ?: 0
                tcObj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { pendingIds[idx] = it }
                val fn = tcObj["function"] as? JsonObject
                fn?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    pendingNames[idx] = (pendingNames[idx].orEmpty()) + it
                }
                fn?.get("arguments")?.jsonPrimitive?.contentOrNull?.let {
                    pendingArgs.getOrPut(idx) { StringBuilder() }.append(it)
                }
            }
        }

        pendingNames.keys.sorted().forEach { idx ->
            val name = pendingNames[idx].orEmpty()
            if (name.isNotBlank()) {
                emit(
                    StreamChunk.ToolCallReady(
                        WireToolCall(
                            id = pendingIds[idx] ?: "call_${UUID.randomUUID().toString().take(8)}",
                            name = name,
                            argumentsJson = pendingArgs[idx]?.toString()?.ifBlank { "{}" } ?: "{}",
                        ),
                    ),
                )
            }
        }
    }

    private suspend fun streamAnthropic(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<WireMessage>,
        tools: List<WireToolDef>,
        thinkingLevel: ThinkingLevel,
        thinkingTierWire: String,
        emit: suspend (StreamChunk) -> Unit,
    ) {
        val thinkSpec = buildAnthropicThinkingSpec(modelId, thinkingLevel, thinkingTierWire)
        val bodyJson = buildJsonObject {
            put("model", modelId)
            put("max_tokens", thinkSpec.maxTokens)
            put("stream", true)
            thinkSpec.thinkingObj?.let { put("thinking", it) }
            thinkSpec.outputConfigObj?.let { put("output_config", it) }
            if (systemPrompt.isNotBlank()) {
                put(
                    "system",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("type", "text")
                                put("text", systemPrompt)
                                put("cache_control", buildJsonObject { put("type", "ephemeral") })
                            },
                        )
                    },
                )
            }
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    buildJsonArray {
                        tools.forEachIndexed { idx, t ->
                            val schemaEl = runCatching {
                                json.parseToJsonElement(t.parametersSchemaJson)
                            }.getOrElse { buildJsonObject { put("type", "object"); put("properties", buildJsonObject {}) } }
                            add(
                                buildJsonObject {
                                    put("name", t.name)
                                    put("description", t.description)
                                    put("input_schema", schemaEl)
                                    if (idx == tools.lastIndex) {
                                        put("cache_control", buildJsonObject { put("type", "ephemeral") })
                                    }
                                },
                            )
                        }
                    },
                )
            }
            put(
                "messages",
                buildJsonArray {
                    var i = 0
                    while (i < messages.size) {
                        val m = messages[i]
                        when (m.role) {
                            "user" -> {
                                add(
                                    buildJsonObject {
                                        put("role", "user")
                                        if (m.images.isEmpty()) {
                                            put("content", m.content)
                                        } else {
                                            put(
                                                "content",
                                                buildJsonArray {
                                                    if (m.content.isNotBlank()) {
                                                        add(buildJsonObject { put("type", "text"); put("text", m.content) })
                                                    }
                                                    m.images.forEach { img ->
                                                        if (img.caption.isNotBlank()) {
                                                            add(buildJsonObject { put("type", "text"); put("text", img.caption) })
                                                        }
                                                        add(
                                                            buildJsonObject {
                                                                put("type", "image")
                                                                put(
                                                                    "source",
                                                                    buildJsonObject {
                                                                        put("type", "base64")
                                                                        put("media_type", img.mimeType)
                                                                        put("data", img.base64Data)
                                                                    },
                                                                )
                                                            },
                                                        )
                                                    }
                                                },
                                            )
                                        }
                                    },
                                )
                                i++
                            }
                            "assistant" -> {
                                add(
                                    buildJsonObject {
                                        put("role", "assistant")
                                        put(
                                            "content",
                                            buildJsonArray {
                                                m.thinkingBlocks.forEach { tb ->
                                                    if (tb.thinking.isNotEmpty() && tb.signature.isNotBlank()) {
                                                        add(
                                                            buildJsonObject {
                                                                put("type", "thinking")
                                                                put("thinking", tb.thinking)
                                                                put("signature", tb.signature)
                                                            },
                                                        )
                                                    }
                                                }
                                                if (m.content.isNotBlank()) {
                                                    add(buildJsonObject { put("type", "text"); put("text", m.content) })
                                                }
                                                m.toolCalls.forEach { tc ->
                                                    val inputObj = runCatching {
                                                        json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }).jsonObject
                                                    }.getOrDefault(JsonObject(emptyMap()))
                                                    add(
                                                        buildJsonObject {
                                                            put("type", "tool_use")
                                                            put("id", tc.id)
                                                            put("name", tc.name)
                                                            put("input", inputObj)
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    },
                                )
                                i++
                            }
                            "tool" -> {
                                val blockArr = buildJsonArray {
                                    while (i < messages.size && messages[i].role == "tool") {
                                        val tm = messages[i]
                                        add(
                                            buildJsonObject {
                                                put("type", "tool_result")
                                                put("tool_use_id", tm.toolCallId ?: "tool_unknown")
                                                put("content", tm.content)
                                            },
                                        )
                                        i++
                                    }
                                    // Merge adjacent vision-thumbnail user turn into the same user message for strict alternation
                                    if (i < messages.size && messages[i].role == "user" && messages[i].images.isNotEmpty()) {
                                        val imgTurn = messages[i]
                                        if (imgTurn.content.isNotBlank()) {
                                            add(buildJsonObject { put("type", "text"); put("text", imgTurn.content) })
                                        }
                                        imgTurn.images.forEach { img ->
                                            if (img.caption.isNotBlank()) {
                                                add(buildJsonObject { put("type", "text"); put("text", img.caption) })
                                            }
                                            add(
                                                buildJsonObject {
                                                    put("type", "image")
                                                    put(
                                                        "source",
                                                        buildJsonObject {
                                                            put("type", "base64")
                                                            put("media_type", img.mimeType)
                                                            put("data", img.base64Data)
                                                        },
                                                    )
                                                },
                                            )
                                        }
                                        i++
                                    }
                                }
                                add(
                                    buildJsonObject {
                                        put("role", "user")
                                        put("content", blockArr)
                                    },
                                )
                            }
                            else -> i++
                        }
                    }
                },
            )
        }

        val req = Request.Builder()
            .url("$baseUrl/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Accept", "text/event-stream")
            .post(json.encodeToString(bodyJson).toRequestBody(jsonMediaType))
            .build()

        var inTok = 0
        var cacheRead = 0
        var cacheWrite = 0
        var outTok = 0

        var activeToolId: String? = null
        var activeToolName: String? = null
        val activeToolJson = StringBuilder()
        var inThinkingBlock = false
        val activeThinkingText = StringBuilder()
        val activeThinkingSig = StringBuilder()

        executeSse(req) { data ->
            val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@executeSse
            when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                "message_start" -> {
                    val u = obj["message"]?.jsonObject?.get("usage") as? JsonObject
                    if (u != null) {
                        inTok = u["input_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                        cacheRead = u["cache_read_input_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                        cacheWrite = u["cache_creation_input_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                    }
                }
                "content_block_start" -> {
                    val block = obj["content_block"] as? JsonObject
                    when (block?.get("type")?.jsonPrimitive?.contentOrNull) {
                        "tool_use" -> {
                            activeToolId = block["id"]?.jsonPrimitive?.contentOrNull
                            activeToolName = block["name"]?.jsonPrimitive?.contentOrNull
                            activeToolJson.clear()
                        }
                        "thinking" -> {
                            inThinkingBlock = true
                            activeThinkingText.clear()
                            activeThinkingSig.clear()
                        }
                    }
                }
                "content_block_delta" -> {
                    val delta = obj["delta"] as? JsonObject ?: return@executeSse
                    when (delta["type"]?.jsonPrimitive?.contentOrNull) {
                        "thinking_delta" -> delta["thinking"]?.jsonPrimitive?.contentOrNull?.let {
                            if (inThinkingBlock) activeThinkingText.append(it)
                            emit(StreamChunk.ThinkingDelta(it))
                        }
                        "signature_delta" -> delta["signature"]?.jsonPrimitive?.contentOrNull?.let {
                            if (inThinkingBlock) activeThinkingSig.append(it)
                        }
                        "text_delta" -> delta["text"]?.jsonPrimitive?.contentOrNull?.let {
                            emit(StreamChunk.TextDelta(it))
                        }
                        "input_json_delta" -> delta["partial_json"]?.jsonPrimitive?.contentOrNull?.let {
                            activeToolJson.append(it)
                        }
                    }
                }
                "content_block_stop" -> {
                    if (inThinkingBlock) {
                        if (activeThinkingText.isNotEmpty() && activeThinkingSig.isNotEmpty()) {
                            emit(
                                StreamChunk.ThinkingBlockReady(
                                    WireThinkingBlock(
                                        thinking = activeThinkingText.toString(),
                                        signature = activeThinkingSig.toString(),
                                    ),
                                ),
                            )
                        }
                        inThinkingBlock = false
                        activeThinkingText.clear()
                        activeThinkingSig.clear()
                    }
                    val name = activeToolName
                    if (!name.isNullOrBlank()) {
                        emit(
                            StreamChunk.ToolCallReady(
                                WireToolCall(
                                    id = activeToolId ?: "toolu_${UUID.randomUUID().toString().take(8)}",
                                    name = name,
                                    argumentsJson = activeToolJson.toString().ifBlank { "{}" },
                                ),
                            ),
                        )
                        activeToolId = null
                        activeToolName = null
                        activeToolJson.clear()
                    }
                }
                "message_delta" -> {
                    (obj["delta"] as? JsonObject)?.get("stop_reason")?.jsonPrimitive?.contentOrNull?.let {
                        emit(StreamChunk.FinishReason(it))
                    }
                    val u = obj["usage"] as? JsonObject
                    if (u != null) {
                        outTok = u["output_tokens"]?.jsonPrimitive?.intOrNull ?: outTok
                    }
                }
            }
        }

        if (inTok + outTok + cacheRead + cacheWrite > 0) {
            emit(
                StreamChunk.UsageReport(
                    RawTokenUsage(
                        inputTokens = inTok,
                        outputTokens = outTok,
                        cacheReadTokens = cacheRead,
                        cacheWriteTokens = cacheWrite,
                    ),
                ),
            )
        }
    }

    private suspend fun streamGemini(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        messages: List<WireMessage>,
        tools: List<WireToolDef>,
        thinkingLevel: ThinkingLevel,
        thinkingTierWire: String,
        emit: suspend (StreamChunk) -> Unit,
    ) {
        val cleanModel = modelId.removePrefix("models/")
        val thinkingCfg = buildGeminiThinkingConfig(cleanModel, thinkingLevel, thinkingTierWire)
        val bodyJson = buildJsonObject {
            if (thinkingCfg != null) {
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("thinkingConfig", thinkingCfg)
                    },
                )
            }
            if (systemPrompt.isNotBlank()) {
                put(
                    "systemInstruction",
                    buildJsonObject {
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt) }) })
                    },
                )
            }
            put(
                "contents",
                buildJsonArray {
                    var i = 0
                    while (i < messages.size) {
                        val m = messages[i]
                        when (m.role) {
                            "user" -> {
                                add(
                                    buildJsonObject {
                                        put("role", "user")
                                        put(
                                            "parts",
                                            buildJsonArray {
                                                if (m.content.isNotBlank() || m.images.isEmpty()) {
                                                    add(buildJsonObject { put("text", m.content) })
                                                }
                                                m.images.forEach { img ->
                                                    if (img.caption.isNotBlank()) {
                                                        add(buildJsonObject { put("text", img.caption) })
                                                    }
                                                    add(
                                                        buildJsonObject {
                                                            put(
                                                                "inlineData",
                                                                buildJsonObject {
                                                                    put("mimeType", img.mimeType)
                                                                    put("data", img.base64Data)
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    },
                                )
                                i++
                            }
                            "assistant" -> {
                                add(
                                    buildJsonObject {
                                        put("role", "model")
                                        put(
                                            "parts",
                                            buildJsonArray {
                                                if (m.content.isNotBlank()) {
                                                    add(buildJsonObject { put("text", m.content) })
                                                }
                                                m.toolCalls.forEach { tc ->
                                                    val argsObj = runCatching {
                                                        json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }).jsonObject
                                                    }.getOrDefault(JsonObject(emptyMap()))
                                                    add(
                                                        buildJsonObject {
                                                            put(
                                                                "functionCall",
                                                                buildJsonObject {
                                                                    put("name", tc.name)
                                                                    put("args", argsObj)
                                                                },
                                                            )
                                                            tc.thoughtSignature?.takeIf { it.isNotBlank() }?.let { sig ->
                                                                put("thoughtSignature", sig)
                                                            }
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    },
                                )
                                i++
                            }
                            "tool" -> {
                                // Group consecutive tool responses (+ adjacent vision-thumbnail user turn) into a single Gemini user block
                                val respParts = buildJsonArray {
                                    while (i < messages.size && messages[i].role == "tool") {
                                        val tm = messages[i]
                                        add(
                                            buildJsonObject {
                                                put(
                                                    "functionResponse",
                                                    buildJsonObject {
                                                        put("name", tm.toolName ?: "tool")
                                                        put("response", buildJsonObject { put("result", tm.content) })
                                                    },
                                                )
                                            },
                                        )
                                        i++
                                    }
                                    if (i < messages.size && messages[i].role == "user" && messages[i].images.isNotEmpty()) {
                                        val imgTurn = messages[i]
                                        if (imgTurn.content.isNotBlank()) {
                                            add(buildJsonObject { put("text", imgTurn.content) })
                                        }
                                        imgTurn.images.forEach { img ->
                                            if (img.caption.isNotBlank()) {
                                                add(buildJsonObject { put("text", img.caption) })
                                            }
                                            add(
                                                buildJsonObject {
                                                    put(
                                                        "inlineData",
                                                        buildJsonObject {
                                                            put("mimeType", img.mimeType)
                                                            put("data", img.base64Data)
                                                        },
                                                    )
                                                },
                                            )
                                        }
                                        i++
                                    }
                                }
                                add(
                                    buildJsonObject {
                                        put("role", "user")
                                        put("parts", respParts)
                                    },
                                )
                            }
                            else -> i++
                        }
                    }
                },
            )
            if (tools.isNotEmpty()) {
                put(
                    "tools",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put(
                                    "functionDeclarations",
                                    buildJsonArray {
                                        tools.forEach { t ->
                                            val preparedParams = prepareGeminiParameters(t.parametersSchemaJson)
                                            add(
                                                buildJsonObject {
                                                    put("name", t.name)
                                                    put("description", t.description)
                                                    if (preparedParams != null) {
                                                        put("parameters", preparedParams)
                                                    }
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    },
                )
            }
        }

        val req = Request.Builder()
            .url("$baseUrl/models/$cleanModel:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(json.encodeToString(bodyJson).toRequestBody(jsonMediaType))
            .build()

        var lastUsage: RawTokenUsage? = null
        executeSse(req) { data ->
            val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@executeSse
            (obj["usageMetadata"] as? JsonObject)?.let { u ->
                val promptTotal = u["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
                val cached = u["cachedContentTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
                val out = u["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
                val thoughts = u["thoughtsTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
                lastUsage = RawTokenUsage(
                    inputTokens = (promptTotal - cached).coerceAtLeast(0),
                    outputTokens = out + thoughts,
                    cacheReadTokens = cached,
                    reasoningTokens = thoughts,
                )
            }

            val candidates = obj["candidates"] as? JsonArray ?: return@executeSse
            val firstCand = candidates.firstOrNull() as? JsonObject ?: return@executeSse
            firstCand["finishReason"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { fr ->
                emit(StreamChunk.FinishReason(fr))
            }
            val parts = firstCand["content"]?.jsonObject
                ?.get("parts") as? JsonArray ?: return@executeSse

            for (partEl in parts) {
                val part = partEl as? JsonObject ?: continue
                val isThought = part["thought"]?.jsonPrimitive?.booleanOrNull == true
                part["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { txt ->
                    if (isThought) emit(StreamChunk.ThinkingDelta(txt)) else emit(StreamChunk.TextDelta(txt))
                }
                (part["functionCall"] as? JsonObject)?.let { fc ->
                    val name = fc["name"]?.jsonPrimitive?.contentOrNull ?: return@let
                    val args = fc["args"]?.toString() ?: "{}"
                    val sig = part["thoughtSignature"]?.jsonPrimitive?.contentOrNull
                        ?: part["thought_signature"]?.jsonPrimitive?.contentOrNull
                    emit(
                        StreamChunk.ToolCallReady(
                            WireToolCall(
                                id = "gem_${UUID.randomUUID().toString().take(8)}",
                                name = name,
                                argumentsJson = args,
                                thoughtSignature = sig,
                            ),
                        ),
                    )
                }
            }
        }

        lastUsage?.let { emit(StreamChunk.UsageReport(it)) }
    }

    /**
     * Converts a standard JSON Schema into a Gemini-compliant `parameters` object:
     * 1. Strips unsupported schema-level meta-keywords (`$schema`, `additionalProperties`, `default`, `title`, etc.)
     *    WITHOUT stripping actual tool parameter names inside `"properties"` (e.g. a property literally named `"title"`!).
     * 2. Filters `"required"` to reference only defined property keys.
     * 3. Returns `null` when an `object` schema has zero properties, because Gemini rejects empty `properties: {}`.
     */
    internal fun prepareGeminiParameters(rawSchemaJson: String): JsonObject? {
        val parsed = runCatching { json.parseToJsonElement(rawSchemaJson) as? JsonObject }.getOrNull()
            ?: return null
        val sanitized = sanitizeGeminiSchema(parsed, insidePropertiesMap = false) as? JsonObject
            ?: return null
        val props = sanitized["properties"] as? JsonObject
        if (props == null || props.isEmpty()) return null
        return sanitized
    }

    private val GEMINI_UNSUPPORTED_SCHEMA_META_KEYS = setOf(
        "\$schema",
        "\$id",
        "\$defs",
        "definitions",
        "additionalProperties",
        "default",
        "title",
        "examples",
    )

    internal fun sanitizeGeminiSchema(
        element: JsonElement,
        insidePropertiesMap: Boolean = false,
    ): JsonElement = when (element) {
        is JsonObject -> {
            if (insidePropertiesMap) {
                // Keys here are tool argument names (like "title", "default", "id") — NEVER drop them!
                buildJsonObject {
                    for ((propName, propSchema) in element) {
                        put(propName, sanitizeGeminiSchema(propSchema, insidePropertiesMap = false))
                    }
                }
            } else {
                val sanitizedProps = (element["properties"] as? JsonObject)?.let { propsObj ->
                    sanitizeGeminiSchema(propsObj, insidePropertiesMap = true) as? JsonObject
                }
                buildJsonObject {
                    for ((k, v) in element) {
                        if (k in GEMINI_UNSUPPORTED_SCHEMA_META_KEYS) continue
                        when (k) {
                            "properties" -> {
                                if (sanitizedProps != null && sanitizedProps.isNotEmpty()) {
                                    put(k, sanitizedProps)
                                }
                            }
                            "required" -> {
                                val arr = v as? JsonArray
                                val validKeys = sanitizedProps?.keys.orEmpty()
                                val filtered = arr?.filter { reqEl ->
                                    val reqName = (reqEl as? JsonPrimitive)?.contentOrNull
                                    reqName != null && reqName in validKeys
                                }.orEmpty()
                                if (filtered.isNotEmpty()) {
                                    put(k, JsonArray(filtered))
                                }
                            }
                            else -> put(k, sanitizeGeminiSchema(v, insidePropertiesMap = false))
                        }
                    }
                }
            }
        }
        is JsonArray -> buildJsonArray {
            element.forEach { add(sanitizeGeminiSchema(it, insidePropertiesMap = false)) }
        }
        else -> element
    }

    private fun executeForBody(req: Request): String {
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code}: ${extractFriendlyError(raw)}")
            }
            return raw
        }
    }

    private suspend fun executeSse(req: Request, finished: () -> Boolean = { false }, onData: suspend (String) -> Unit) {
        val call = httpClient.newCall(req)
        val cancellation = Job(currentCoroutineContext()[Job])
        cancellation.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    error("HTTP ${resp.code}: ${extractFriendlyError(raw)}")
                }
                val body = resp.body ?: error("响应流为空")
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    val dataBuffer = StringBuilder()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        when {
                            line.startsWith("data:") -> {
                                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                                dataBuffer.append(line.removePrefix("data:").trim())
                            }
                            line.isBlank() -> {
                                if (dataBuffer.isNotEmpty()) {
                                    val payload = dataBuffer.toString()
                                    dataBuffer.clear()
                                    if (payload == "[DONE]") return
                                    onData(payload)
                                    if (finished()) return
                                }
                            }
                        }
                    }
                    if (dataBuffer.isNotEmpty()) {
                        onData(dataBuffer.toString())
                    }
                }
            }
        } catch (failure: java.io.IOException) {
            currentCoroutineContext().ensureActive()
            throw failure
        } finally {
            cancellation.complete()
        }
    }

    private fun extractFriendlyError(raw: String): String {
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val msg = (parsed?.get("error") as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            ?: parsed?.get("message")?.jsonPrimitive?.contentOrNull
        return (msg ?: raw).take(240).ifBlank { "请求失败" }
    }
}
