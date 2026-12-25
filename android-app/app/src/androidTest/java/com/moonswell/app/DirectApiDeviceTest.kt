package com.moonswell.app

import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.LoopbackApi.Reply
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.McpServerConfig
import com.moonswell.app.data.ProviderType
import com.moonswell.app.harness.*
import com.moonswell.app.system.AttachmentStorage
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** All media and responses are synthetic, including the one-page PDF rendered by Android. */
@RunWith(AndroidJUnit4::class)
class DirectApiDeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val key = "fixture-only-key"

    private suspend fun withMedia(test: suspend (WireMessage) -> Unit) {
        val original = File.createTempFile("fixture", ".png", app.cacheDir)
        val pdf = File.createTempFile("fixture", ".pdf", app.cacheDir)
        val media = mutableListOf<ChatAttachment>()
        try {
            val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.BLUE)
            original.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val doc = PdfDocument()
            try {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(80, 80, 1).create())
                page.canvas.drawColor(android.graphics.Color.GREEN)
                doc.finishPage(page)
                pdf.outputStream().use { doc.writeTo(it) }
            } finally {
                doc.close()
            }
            for (file in listOf(original, pdf)) {
                media += AttachmentStorage.importFromUri(app, Uri.fromFile(file)).getOrThrow()
            }
            val (text, images) = AttachmentStorage.toWirePayload(media)
            assertTrue(text.contains(pdf.name))
            assertEquals(2, images.size)
            assertTrue(images.all { it.mimeType == "image/jpeg" && it.base64Data.isNotBlank() })
            test(WireMessage("user", text, images = images))
        } finally {
            listOf(original, pdf).forEach { it.delete() }
            media.flatMap { it.pageImagePaths + it.localPath }.forEach { File(it).delete() }
        }
    }

    private fun sse(vararg frames: String) =
        Reply(frames.joinToString("") { "data: $it\n\n" }, "text/event-stream")

    private fun stream(path: String) = when {
        path.endsWith("/messages") -> sse(
            """{"type":"message_start","message":{"usage":{"input_tokens":9,"cache_read_input_tokens":3}}}""",
            """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hi"}}""",
            """{"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":5}}""",
            """{"type":"message_stop"}""",
        )
        "streamGenerateContent" in path -> sse(
            """{"candidates":[{"content":{"parts":[{"text":"Hi"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":12,"cachedContentTokenCount":3,"candidatesTokenCount":3,"thoughtsTokenCount":2}}""",
        )
        path.endsWith("/responses") -> sse(
            """{"type":"response.output_text.delta","output_index":0,"content_index":0,"delta":"Hi"}""",
            """{"type":"response.completed","response":{"output":[],"usage":{"input_tokens":12,"input_tokens_details":{"cached_tokens":3},"output_tokens":5}}}""",
        )
        path.endsWith("/chat/completions") -> sse(
            """{"choices":[{"delta":{"content":"Hi"},"finish_reason":"stop"}]}""",
            """{"choices":[],"usage":{"prompt_tokens":12,"prompt_tokens_details":{"cached_tokens":3},"completion_tokens":5}}""",
            "[DONE]",
        )
        else -> error("Wrong path")
    }

    @Test fun discoveryNeverPresentsDefaultsOrRawErrorBodiesAsResults() = runBlocking<Unit> {
        for (provider in ProviderType.entries) {
            LoopbackApi { Reply("""{"data":[],"models":[]}""") }.use { api ->
                val card = ApiKeyCard("test", "Sample", provider, api.url, "", "")
                assertTrue(ProviderApiClient.fetchModels(card, "fixture").getOrThrow().isEmpty())
            }
        }
        LoopbackApi { Reply("""{"error":"fixture text"}""", code = 401) }.use { api ->
            val card = ApiKeyCard("test", "Sample", ProviderType.OPENAI, api.url, "", "")
            val error = ProviderApiClient.fetchModels(card, "fixture").exceptionOrNull()
            assertEquals(401, (error as? ProviderApiClient.DiscoveryFailure)?.status)
            assertFalse(error?.message.orEmpty().contains("fixture"))
        }
        LoopbackApi { Reply("{}") }.use { api ->
            val card = ApiKeyCard("test", "Sample", ProviderType.OPENAI, api.url, "", "")
            assertTrue(ProviderApiClient.fetchModels(card, "fixture").isFailure)
        }
    }

    @Test fun providerDiscoveryStreamingAndMediaStaySeparateFromComputerMode() = runBlocking<Unit> {
        val discovery = Reply("""{"data":[{"id":"fixture-model"}],"models":[{"name":"models/gemini-fixture","supportedGenerationMethods":["generateContent"]}]}""")
        val discoveryApi = LoopbackApi { if (it.path == "/v1/models") discovery else stream(it.path) }
        discoveryApi.use { api ->
            withMedia { user ->
                val cases = ProviderType.entries + ProviderType.OPENAI
                for ((index, provider) in cases.withIndex()) {
                    val responses = index == cases.lastIndex
                    val base = api.url + if (responses) "/v1/responses" else "/v1"
                    val card = ApiKeyCard("test", "Sample", provider, base, "", "")
                    val models = ProviderApiClient.fetchModels(card, key).getOrThrow()
                    assertEquals(if (provider == ProviderType.GOOGLE) "gemini-fixture" else "fixture-model", models.single())
                    val chunks = ProviderApiClient.streamTurn(card, key, models.single(), "Test", listOf(user), emptyList()).toList()
                    assertEquals("Hi", chunks.filterIsInstance<StreamChunk.TextDelta>().joinToString("") { it.text })
                    val usage = chunks.filterIsInstance<StreamChunk.UsageReport>().last().usage
                    assertEquals(9, usage.inputTokens)
                    assertEquals(3, usage.cacheReadTokens)
                    assertEquals(5, usage.outputTokens)
                    for (request in api.requests.takeLast(2)) {
                        assertFalse(request.path.contains(key))
                        assertFalse(request.body.contains(key))
                        assertFalse(request.body.contains("mcp__"))
                        when (provider) {
                            ProviderType.ANTHROPIC -> assertEquals(key, request.headers["x-api-key"])
                            ProviderType.GOOGLE -> assertEquals(key, request.headers["x-goog-api-key"])
                            else -> assertEquals("Bearer $key", request.headers["authorization"])
                        }
                    }
                    val sent = api.requests.last().body
                    user.images.forEach { assertTrue("$provider lost image", it.base64Data in sent) }
                }
            }
            assertTrue(api.requests.any { it.path.endsWith("/responses") })
            assertEquals((ProviderType.entries.size + 1) * 2, api.requests.size)
        }
    }

    @Test fun unfinishedCallsAreNotDispatchedEvenWithCompleteArguments() = runBlocking<Unit> {
        val openAi = """{"choices":[{"delta":{"tool_calls":[{"id":"one","index":0,"function":{"name":"device_status","arguments":"{}"}}]}}]}"""
        val google = """{"candidates":[{"content":{"parts":[{"functionCall":{"name":"device_status","args":{}}}]}}]}"""
        val anthropic = """{"type":"content_block_start","content_block":{"type":"tool_use","id":"one","name":"device_status"}}"""
        for ((provider, reply) in listOf(
            ProviderType.OPENAI to sse(openAi),
            ProviderType.CUSTOM to sse(openAi, """{"choices":[{"finish_reason":"length","delta":{}}]}""", "[DONE]"),
            ProviderType.DEEPSEEK to sse(openAi, """{"error":{"message":"failed"}}""", "[DONE]"),
            ProviderType.ANTHROPIC to sse(anthropic, """{"type":"content_block_stop"}"""),
            ProviderType.GOOGLE to sse(google),
        )) {
            LoopbackApi { reply }.use { api ->
                val seen = mutableListOf<WireToolCall>()
                val card = ApiKeyCard("test", "Sample", provider, api.url, "", "")
                val result = runCatching {
                    ProviderApiClient.streamTurn(card, key, "test", "Hi",
                        listOf(WireMessage("user", "test")), emptyList())
                        .onEach { if (it is StreamChunk.ToolCallReady) seen.add(it.call) }.toList()
                }
                assertTrue(provider.name, result.exceptionOrNull() is IncompleteProviderStream)
                assertTrue(provider.name, seen.isEmpty())
                assertEquals(1, api.requests.size)
            }
        }
    }

    @Test fun completedCallsKeepProviderIdsAndReportedCacheHits() = runBlocking<Unit> {
        val ready = sse(
            """{"choices":[{"delta":{"tool_calls":[{"id":"one","index":0,"function":{"name":"device_status","arguments":"{}"}}]},"finish_reason":"tool_calls"}]}""",
            """{"choices":[],"usage":{"prompt_tokens":10,"prompt_cache_hit_tokens":4,"completion_tokens":5}}""",
            "[DONE]",
        )
        LoopbackApi { ready }.use { api ->
            val card = ApiKeyCard("test", "Sample", ProviderType.DEEPSEEK, api.url, "", "")
            val response = ProviderApiClient.streamTurn(card, key, "test", "Hi",
                listOf(WireMessage("user", "test")), emptyList()).toList()
            assertEquals("one", response.filterIsInstance<StreamChunk.ToolCallReady>().single().call.id)
            val usage = response.filterIsInstance<StreamChunk.UsageReport>().single().usage
            assertEquals(4, usage.cacheReadTokens)
            assertEquals(6, usage.inputTokens)
        }
        val gemini = sse("""{"candidates":[{"finishReason":"STOP","content":{"parts":[{"functionCall":{"id":"model-id","name":"device_status","args":{}}}]}}]}""")
        LoopbackApi { gemini }.use { api ->
            val card = ApiKeyCard("test", "Sample", ProviderType.GOOGLE, api.url, "", "")
            val history = mutableListOf(WireMessage("user", "sample"))
            suspend fun invoke() = ProviderApiClient.streamTurn(card, key, "test", "Hi", history, emptyList()).toList()
            val call = invoke().filterIsInstance<StreamChunk.ToolCallReady>().single().call
            history.add(WireMessage("assistant", toolCalls = listOf(call)))
            history.add(WireMessage("tool", "sample", toolCallId = call.id, toolName = call.name))
            invoke()
            assertEquals(2, api.requests.last().body.split("model-id").size - 1)
        }
    }

    @Test fun webPageAndStatefulPluginUseIndependentTransports() = runBlocking<Unit> {
        val allowed = AtomicBoolean(true)
        var sessions = 0
        var calls = 0
        val fixture = LoopbackApi { request ->
            if (request.path == "/article") {
                return@LoopbackApi Reply("<title>Example</title><article><p>Sample article about the tidal range in a small coastal town.</p></article><script>ignore-me</script>", "text/html")
            }
            check(request.headers["authorization"] == "Bearer $key")
            if (request.method == "DELETE") return@LoopbackApi Reply(code = 204)
            val payload = Json.parseToJsonElement(request.body).jsonObject
            val id = payload["id"]
            val method = payload.getValue("method").jsonPrimitive.content
            if (method != "initialize") {
                check(request.headers["mcp-session-id"] == "session-$sessions")
                check(request.headers["mcp-protocol-version"] == "2025-03-26")
            }
            when (method) {
                "initialize" -> {
                    check("mcp-session-id" !in request.headers)
                    sessions++
                    Reply("""{"jsonrpc":"2.0","id":$id,"result":{"protocolVersion":"2025-03-26","capabilities":{}}}""",
                        headers = mapOf("Mcp-Session-Id" to "session-$sessions"))
                }
                "notifications/initialized" -> {
                    if (sessions == 5) allowed.set(false)
                    Reply(code = 202)
                }
                "tools/list" -> {
                    val next = "cursor" in payload.getValue("params").jsonObject
                    val page = if (!next) """{"tools":[{"name":"lookup"}],"nextCursor":"next"}"""
                        else """{"tools":[{"name":"more"}]}"""
                    sse("""{"jsonrpc":"2.0","method":"progress"}""", """{"jsonrpc":"2.0","id":$id,"result":$page}""")
                }
                "tools/call" -> {
                    calls++
                    check(payload.getValue("params").jsonObject["name"]?.jsonPrimitive?.content == "lookup")
                    val result = when (calls) {
                        1 -> """{"content":[{"type":"text","text":"ok"}]}"""
                        2 -> """{"isError":true,"content":[{"type":"text","text":"failed"}]}"""
                        else -> """{"content":[{"type":"text","text":"$key"}]}"""
                    }
                    sse("""{"jsonrpc":"2.0","id":"ignored","result":{}}""", """{"jsonrpc":"2.0","id":$id,"result":$result}""")
                }
                else -> error("Unexpected RPC")
            }
        }
        fixture.use { api ->
            val server = McpServerConfig("qa", "QA", "${api.url}/mcp")
            val tools = McpHttpClient.discoverTools(server, key).getOrThrow()
            assertEquals(listOf("lookup", "more"), tools.map { it.name })
            suspend fun invoke() = McpHttpClient.callTool(server, key, "lookup", "{}", allowed::get)
            assertEquals("ok", invoke().getOrThrow())
            assertTrue(invoke().isFailure)
            val echo = invoke()
            assertTrue(echo.isFailure)
            assertFalse(echo.exceptionOrNull().toString().contains(key))
            assertTrue(invoke().isFailure)
            assertEquals(5, sessions)
            assertEquals(3, calls)
            val article = WebSearchEngine.fetchPage("${api.url}/article").getOrThrow()
            assertTrue(article.contains("tidal range"))
            assertFalse(article.contains("ignore-me"))
            assertFalse("authorization" in api.requests.last().headers)
        }
    }
}
