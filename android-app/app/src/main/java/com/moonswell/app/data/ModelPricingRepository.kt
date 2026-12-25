package com.moonswell.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

object PricingCalculator {

    fun calculateTurnCostUsd(
        pricing: ModelPricing?,
        inputTokens: Int,
        outputTokens: Int,
        cacheReadTokens: Int = 0,
        cacheWriteTokens: Int = 0,
    ): Double {
        if (pricing == null) return 0.0
        val inputCost = (inputTokens.coerceAtLeast(0) / 1_000_000.0) * pricing.inputPerMillion
        val outputCost = (outputTokens.coerceAtLeast(0) / 1_000_000.0) * pricing.outputPerMillion
        val cacheReadCost = (cacheReadTokens.coerceAtLeast(0) / 1_000_000.0) * pricing.cacheReadPerMillion
        val cacheWriteCost = (cacheWriteTokens.coerceAtLeast(0) / 1_000_000.0) * pricing.cacheWritePerMillion
        return (inputCost + outputCost + cacheReadCost + cacheWriteCost).coerceAtLeast(0.0)
    }

    /**
     * Parses https://models.dev/api.json extracting pricing & context windows for supported providers.
     */
    fun parseModelsDevJson(rawJson: String): Map<String, ModelPricing> {
        val codec = Json { ignoreUnknownKeys = true }
        val root = codec.parseToJsonElement(rawJson).jsonObject
        val targetProviders = listOf("openai", "anthropic", "google", "deepseek", "xai", "openrouter")
        val result = linkedMapOf<String, ModelPricing>()

        for (provKey in targetProviders) {
            val provObj = root[provKey]?.jsonObject ?: continue
            val modelsObj = provObj["models"]?.jsonObject ?: continue
            for ((modelId, elem) in modelsObj) {
                val obj = elem as? JsonObject ?: continue
                val costObj = obj["cost"] as? JsonObject
                val limitObj = obj["limit"] as? JsonObject

                val input = costObj?.get("input")?.jsonPrimitive?.doubleOrNull ?: continue
                val output = costObj["output"]?.jsonPrimitive?.doubleOrNull ?: continue
                val cacheRead = costObj["cache_read"]?.jsonPrimitive?.doubleOrNull ?: (input * 0.25)
                val cacheWrite = costObj["cache_write"]?.jsonPrimitive?.doubleOrNull ?: (input * 1.25)

                val ctx = limitObj?.get("context")?.jsonPrimitive?.intOrNull ?: 128_000
                val maxOut = limitObj?.get("output")?.jsonPrimitive?.intOrNull ?: 16_384
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: modelId
                val reasoning = obj["reasoning"]?.jsonPrimitive?.booleanOrNull ?: false
                val toolCall = obj["tool_call"]?.jsonPrimitive?.booleanOrNull ?: true

                if (listOf(input, output, cacheRead, cacheWrite).any { !it.isFinite() || it < 0.0 }) continue
                val key = if (modelId !in result) modelId else priceKey(provKey, modelId, null)
                result[key] = ModelPricing(
                    modelId = modelId,
                    providerId = provKey,
                    displayName = name,
                    inputPerMillion = input,
                    outputPerMillion = output,
                    cacheReadPerMillion = cacheRead,
                    cacheWritePerMillion = cacheWrite,
                    contextWindow = ctx,
                    maxOutput = maxOut,
                    supportsReasoning = reasoning,
                    supportsTools = toolCall,
                    isCustomOverride = false,
                )
            }
        }
        return result
    }

    fun builtInFallbackModels(): Map<String, ModelPricing> = listOf(
        // OpenAI
        ModelPricing("gpt-6.2-astra", "openai", "GPT-6.2 Astra", 8.0, 40.0, 0.4, 10.0, 1_050_000, 128_000, true),
        ModelPricing("gpt-5", "openai", "GPT-5", 1.25, 10.0, 0.125, 1.25, 400_000, 128_000, true),
        ModelPricing("gpt-5-mini", "openai", "GPT-5 Mini", 0.25, 2.0, 0.025, 0.25, 400_000, 128_000, true),
        ModelPricing("gpt-4.1", "openai", "GPT-4.1", 2.0, 8.0, 0.5, 2.0, 1_047_576, 32_768, false),
        ModelPricing("gpt-4.1-mini", "openai", "GPT-4.1 Mini", 0.4, 1.6, 0.1, 0.4, 1_047_576, 32_768, false),
        ModelPricing("gpt-4o", "openai", "GPT-4o", 2.5, 10.0, 1.25, 2.5, 128_000, 16_384, false),
        ModelPricing("o4-mini", "openai", "o4-mini", 1.1, 4.4, 0.275, 1.1, 200_000, 100_000, true),
        // Anthropic
        ModelPricing("claude-opus-4-8", "anthropic", "Claude Opus 4.8", 5.0, 25.0, 0.5, 6.25, 1_000_000, 128_000, true),
        ModelPricing("claude-sonnet-4-6", "anthropic", "Claude Sonnet 4.6", 3.0, 15.0, 0.3, 3.75, 1_000_000, 64_000, true),
        ModelPricing("claude-haiku-4-5", "anthropic", "Claude Haiku 4.5", 1.0, 5.0, 0.1, 1.25, 200_000, 64_000, true),
        ModelPricing("claude-3-7-sonnet-latest", "anthropic", "Claude 3.7 Sonnet", 3.0, 15.0, 0.3, 3.75, 200_000, 64_000, true),
        // Google Gemini
        ModelPricing("gemini-pro-latest", "google", "Gemini Pro Latest", 2.0, 12.0, 0.2, 2.0, 1_048_576, 65_536, true),
        ModelPricing("gemini-2.5-pro", "google", "Gemini 2.5 Pro", 1.25, 10.0, 0.31, 1.25, 1_048_576, 65_536, true),
        ModelPricing("gemini-2.5-flash", "google", "Gemini 2.5 Flash", 0.3, 2.5, 0.075, 0.3, 1_048_576, 65_536, true),
        ModelPricing("gemini-2.5-flash-lite", "google", "Gemini 2.5 Flash-Lite", 0.1, 0.4, 0.025, 0.1, 1_048_576, 65_536, false),
        // Custom / DeepSeek
        ModelPricing("deepseek-chat", "deepseek", "DeepSeek Chat", 0.27, 1.10, 0.07, 0.27, 128_000, 8_192, false),
        ModelPricing("deepseek-reasoner", "deepseek", "DeepSeek Reasoner", 0.55, 2.19, 0.14, 0.55, 128_000, 64_000, true),
    ).associateBy { it.modelId }
}

class ModelPricingRepository private constructor(context: Context) {
    companion object {
        @Volatile private var instance: ModelPricingRepository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: ModelPricingRepository(context.applicationContext).also { instance = it }
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cacheFile = File(File(context.filesDir, "vault").apply { mkdirs() }, "pricing_catalog.json")

    private val _catalog = MutableStateFlow(loadInitialCatalog())
    val catalog: StateFlow<PricingCatalogSnapshot> = _catalog.asStateFlow()

    fun lookup(modelId: String, provider: ProviderType? = null, cardId: String? = null): ModelPricing? =
        if (provider == null) _catalog.value.models[modelId.trim()] else _catalog.value.exactPrice(provider, modelId, cardId)

    @Synchronized
    fun setAlias(card: ApiKeyCard, modelId: String, catalogId: String) {
        val key = priceKey(card.provider.id, modelId.trim(), card.id)
        val snapshot = _catalog.value
        val aliases = if (catalogId.isBlank()) snapshot.aliases - key else snapshot.aliases + (key to catalogId.trim())
        val next = snapshot.copy(aliases = aliases, updatedAtMs = System.currentTimeMillis())
        saveCatalog(next)
        _catalog.value = next
    }

    suspend fun syncFromModelsDev(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://models.dev/api.json")
                .header("Accept", "application/json")
                .build()

            val bodyStr = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("models.dev 返回 HTTP ${resp.code}")
                resp.body?.string() ?: error("空响应体")
            }

            val parsed = PricingCalculator.parseModelsDevJson(bodyStr)
            require(parsed.isNotEmpty()) { "未能解析到模型定价条目" }

            // Preserve user / Agent custom overrides on top of fresh synced catalog
            val merged = LinkedHashMap(PricingCalculator.builtInFallbackModels())
            merged.putAll(parsed)
            _catalog.value.models.values
                .filter { it.isCustomOverride }
                .forEach { merged[priceKey(it.providerId, it.modelId, it.cardId)] = it }

            val snapshot = PricingCatalogSnapshot(
                updatedAtMs = System.currentTimeMillis(),
                source = "models.dev",
                models = merged,
                aliases = _catalog.value.aliases,
            )
            saveCatalog(snapshot)
            _catalog.value = snapshot
            parsed.size
        }
    }

    @Synchronized
    fun setModelOverride(
        modelId: String,
        inputPerMillion: Double,
        outputPerMillion: Double,
        cacheReadPerMillion: Double? = null,
        cacheWritePerMillion: Double? = null,
        contextWindow: Int? = null,
        providerId: String = "custom",
        cardId: String? = null,
    ): ModelPricing {
        require(modelId.isNotBlank() && inputPerMillion.isFinite() && outputPerMillion.isFinite())
        val existing = lookup(modelId)?.takeIf { it.providerId == providerId }
        val updated = ModelPricing(
            modelId = modelId.trim(),
            providerId = existing?.providerId ?: providerId,
            displayName = existing?.displayName ?: modelId.trim(),
            inputPerMillion = inputPerMillion.coerceAtLeast(0.0),
            outputPerMillion = outputPerMillion.coerceAtLeast(0.0),
            cacheReadPerMillion = (cacheReadPerMillion ?: existing?.cacheReadPerMillion ?: (inputPerMillion * 0.25))
                .coerceAtLeast(0.0),
            cacheWritePerMillion = (cacheWritePerMillion ?: existing?.cacheWritePerMillion ?: (inputPerMillion * 1.25))
                .coerceAtLeast(0.0),
            contextWindow = (contextWindow ?: existing?.contextWindow ?: 128_000).coerceAtLeast(4_096),
            maxOutput = existing?.maxOutput ?: 16_384,
            supportsReasoning = existing?.supportsReasoning ?: false,
            supportsTools = existing?.supportsTools ?: true,
            isCustomOverride = true, cardId = cardId,
        )

        val nextMap = LinkedHashMap(_catalog.value.models)
        nextMap[priceKey(updated.providerId, updated.modelId, cardId)] = updated
        val nextSnap = _catalog.value.copy(
            updatedAtMs = System.currentTimeMillis(),
            models = nextMap,
        )
        saveCatalog(nextSnap)
        _catalog.value = nextSnap
        return updated
    }

    private fun loadInitialCatalog(): PricingCatalogSnapshot {
        if (cacheFile.exists()) {
            val loaded = runCatching {
                json.decodeFromString<PricingCatalogSnapshot>(cacheFile.readText())
            }.getOrNull()
            if (loaded != null && loaded.models.isNotEmpty()) {
                return loaded
            }
        }
        return PricingCatalogSnapshot(
            updatedAtMs = System.currentTimeMillis(),
            source = "builtin-offline",
            models = PricingCalculator.builtInFallbackModels(),
        )
    }

    private fun saveCatalog(snapshot: PricingCatalogSnapshot) {
        val tmp = File.createTempFile("pricing", ".tmp", cacheFile.parentFile)
        try {
            tmp.writeText(json.encodeToString(snapshot))
            java.nio.file.Files.move(tmp.toPath(), cacheFile.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
}
