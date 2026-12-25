package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import com.moonswell.app.system.AttachmentStorage
import com.moonswell.app.system.AttachmentImportFailure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class ReleaseProtocolTest {
    @Test fun usesResponsesOnlyForGatewayOrExplicitRoute() {
        assertTrue(ProviderApiClient.usesResponses("https://api.moonflow.store/v1/"))
        assertTrue(ProviderApiClient.usesResponses("http://localhost:9876/v1/responses/"))
        assertFalse(ProviderApiClient.usesResponses("https://api.openai.com/v1"))
        assertFalse(ProviderApiClient.usesResponses("https://api.deepseek.com/v1"))
        assertFalse(ProviderApiClient.usesResponses("https://api.moonflow.store.example/v1"))
        assertEquals("http://localhost/v1", ProviderApiClient.openAiBase("http://localhost/v1/responses/"))
    }

    @Test fun removedTierAndSwitchedModelResolveToVisibleValue() {
        val session = ChatSession("test", thinkingTierWire = "xhigh", thinkingLevel = ThinkingLevel.HIGH)
        val tiers = ThinkingTierCatalog.defaultTiersFor(ProviderType.OPENAI, "gpt-5")
        val custom = ThinkingTierCatalog.encodeCustomMap(mapOf("openai" to tiers.filterNot { it.id == "xhigh" }))
        fun resolve(provider: ProviderType, model: String, prefs: String) =
            ThinkingTierCatalog.effectiveRequest(provider, model, prefs, session)
        assertEquals(ThinkingLevel.HIGH to "high", resolve(ProviderType.OPENAI, "gpt-5", custom))
        assertEquals(ThinkingLevel.HIGH to "xhigh", resolve(ProviderType.OPENAI, "gpt-5", ""))
        assertEquals(ThinkingLevel.HIGH to "budget:16384", resolve(ProviderType.GOOGLE, "gemini-2.5-pro", custom))
    }

    @Test fun pdfCountsBytesWithoutTrustingSizeMetadata() {
        val output = ByteArrayOutputStream()
        AttachmentStorage.copyPdf(ByteArray(8192).inputStream(), output, 8192)
        assertEquals(8192, output.size())
        output.reset()
        val failure = assertThrows(AttachmentImportFailure::class.java) {
            AttachmentStorage.copyPdf(ByteArray(8193).inputStream(), output, 8192)
        }
        assertEquals(R.string.file_pdf_limit, failure.messageId)
        assertEquals(8192, output.size())
        assertThrows(CancellationException::class.java) {
            AttachmentStorage.copyPdf(ByteArray(2).inputStream(), output, 2) { throw CancellationException() }
        }
    }

    @Test fun responsesPreservesFunctionOutputsImagesAndStatelessReasoning() {
        val reasoning = Json.parseToJsonElement("""{"type":"reasoning","summary":[],"encrypted_content":"fixture"}""").jsonObject
        val body = ResponsesProtocol.request("gpt-5", "instructions", listOf(
            WireMessage("user", "look", images = listOf(WireImageAttachment("image/jpeg", "AA=="))),
            WireMessage("assistant", toolCalls = listOf(WireToolCall("c", "clock", "{}")), responseReasoning = listOf(reasoning)),
            WireMessage("tool", "12:00", toolCallId = "c"),
        ), listOf(WireToolDef("clock", "Reads the time", """{"type":"object","properties":{}}""")), "high")
        val input = body["input"]!!.jsonArray
        assertEquals("high", body["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertEquals("input_image", input[0].jsonObject["content"]!!.jsonArray.last().jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(reasoning, input[1])
        assertEquals("function_call_output", input[3].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("c", input[3].jsonObject["call_id"]!!.jsonPrimitive.content)
        assertEquals("clock", body["tools"]!!.jsonArray.single().jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test fun streamingDeltasTerminalSnapshotsAndUsageAreEmittedOnce() = runBlocking {
        val events = listOf(
            """{"type":"response.output_text.delta","delta":"he"}""",
            """{"type":"response.output_text.done","text":"hello"}""",
            """{"type":"response.output_item.added","output_index":1,"item":{"type":"function_call","call_id":"c","name":"clock"}}""",
            """{"type":"response.function_call_arguments.delta","output_index":1,"delta":"{}"}""",
            """{"type":"response.completed","response":{"output":[{"type":"message","content":[{"type":"output_text","text":"hello"}]}],"usage":{"input_tokens":11,"output_tokens":3,"input_tokens_details":{"cached_tokens":2}}}}""",
        )
        val stream = ResponsesProtocol.Stream()
        val chunks = mutableListOf<StreamChunk>()
        for (e in events + events.last()) stream.accept(Json.parseToJsonElement(e).jsonObject) { chunks.add(it) }
        assertTrue(stream.completed)
        assertEquals("hello", chunks.filterIsInstance<StreamChunk.TextDelta>().joinToString("") { it.text })
        assertEquals("{}", chunks.filterIsInstance<StreamChunk.ToolCallReady>().single().call.argumentsJson)
        assertEquals(RawTokenUsage(9, 3, 2), chunks.filterIsInstance<StreamChunk.UsageReport>().single().usage)
    }

    @Test fun truncatedOrFailedResponseCannotComplete() = runBlocking {
        val stream = ResponsesProtocol.Stream()
        val result = runCatching {
            stream.accept(Json.parseToJsonElement("""{"type":"response.incomplete","response":{"incomplete_details":{"reason":"max_output_tokens"}}}""").jsonObject) { }
        }
        assertTrue(result.isFailure)
        assertFalse(stream.completed)
    }

    @Test fun cancellingTurnClosesSocketWhileWaitingForHeadersOrBody() = runBlocking {
        for (headers in listOf(false, true)) {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                val ready = CountDownLatch(1)
                val closed = CountDownLatch(1)
                val peer = thread(isDaemon = true) {
                    server.accept().use { socket ->
                        socket.soTimeout = 6000
                        val reader = socket.getInputStream().bufferedReader()
                        var length = 0
                        while (true) {
                            val line = reader.readLine() ?: return@thread
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", true)) length = line.substringAfter(':').trim().toInt()
                        }
                        repeat(length) { reader.read() }
                        if (headers) {
                            socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n\r\n: idle\n\n".toByteArray())
                            socket.getOutputStream().flush()
                        }
                        ready.countDown()
                        if (runCatching { reader.read() }.getOrDefault(-1) == -1) closed.countDown()
                    }
                }
                val card = ApiKeyCard("mock", "mock", ProviderType.CUSTOM, "http://127.0.0.1:${server.localPort}/v1/responses", "", "")
                val turn = launch(Dispatchers.IO) {
                    ProviderApiClient.streamTurn(card, "fixture", "mock", "", listOf(WireMessage("user", "test")), emptyList()).collect()
                }
                try {
                    assertTrue(ready.await(4, TimeUnit.SECONDS))
                    withTimeout(2500) { turn.cancelAndJoin() }
                    assertTrue(closed.await(1, TimeUnit.SECONDS))
                } finally {
                    turn.cancel()
                    peer.join(1000)
                }
            }
        }
    }
}
