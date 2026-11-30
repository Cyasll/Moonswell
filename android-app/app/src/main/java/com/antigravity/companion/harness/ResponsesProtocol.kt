package com.antigravity.companion.harness

import kotlinx.serialization.json.*

internal object ResponsesProtocol {
    fun request(
        model: String, instructions: String, messages: List<WireMessage>, tools: List<WireToolDef>, effort: String?,
    ): JsonObject = buildJsonObject {
        put("model", model)
        put("stream", true)
        put("store", false)
        put("include", buildJsonArray { add("reasoning.encrypted_content") })
        if (instructions.isNotBlank()) put("instructions", instructions)
        if (effort != null) put("reasoning", buildJsonObject { put("effort", effort) })
        put("input", buildJsonArray {
            for (message in messages) {
                when (message.role) {
                    "tool" -> add(buildJsonObject {
                        put("type", "function_call_output")
                        put("call_id", requireNotNull(message.toolCallId))
                        put("output", message.content)
                    })
                    "assistant" -> {
                        message.responseReasoning.forEach { add(it) }
                        if (message.content.isNotEmpty()) add(buildJsonObject {
                            put("role", "assistant")
                            put("content", message.content)
                        })
                        message.toolCalls.forEach { call ->
                            add(buildJsonObject {
                                put("type", "function_call")
                                put("call_id", call.id)
                                put("name", call.name)
                                put("arguments", call.argumentsJson.ifBlank { "{}" })
                            })
                        }
                    }
                    "user" -> add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            if (message.content.isNotEmpty()) add(inputText(message.content))
                            message.images.forEach { image ->
                                if (image.caption.isNotBlank()) add(inputText(image.caption))
                                add(buildJsonObject {
                                    put("type", "input_image")
                                    put("image_url", "data:${image.mimeType};base64,${image.base64Data}")
                                })
                            }
                        })
                    })
                }
            }
        })
        if (tools.isNotEmpty()) put("tools", buildJsonArray {
            for (tool in tools) add(buildJsonObject {
                put("type", "function")
                put("name", tool.name)
                put("description", tool.description)
                put("parameters", Json.parseToJsonElement(tool.parametersSchemaJson))
                put("strict", false)
            })
        })
    }

    private fun inputText(text: String) = buildJsonObject { put("type", "input_text"); put("text", text) }
    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.count(key: String) = (get(key) as? JsonPrimitive)?.intOrNull ?: 0

    class Stream {
        private val seenText = mutableMapOf<Pair<Int, Int>, Int>()
        private val items = sortedMapOf<Int, JsonObject>()
        private val arguments = mutableMapOf<Int, StringBuilder>()
        var completed = false
            private set

        suspend fun accept(event: JsonObject, emit: suspend (StreamChunk) -> Unit) {
            if (completed) return
            val index = event.count("output_index")
            val part = index to event.count("content_index")
            when (event.string("type")) {
                "response.output_text.delta", "response.refusal.delta" -> {
                    val delta = event.string("delta")
                    seenText[part] = (seenText[part] ?: 0) + delta.length
                    emit(StreamChunk.TextDelta(delta))
                }
                "response.output_text.done", "response.refusal.done" ->
                    finishText(part, event.string("text").ifEmpty { event.string("refusal") }, emit)
                "response.reasoning_summary_text.delta", "response.reasoning_text.delta" ->
                    emit(StreamChunk.ThinkingDelta(event.string("delta")))
                "response.output_item.added", "response.output_item.done" ->
                    (event["item"] as? JsonObject)?.let { items[index] = it }
                "response.function_call_arguments.delta" ->
                    arguments.getOrPut(index) { StringBuilder() }.append(event.string("delta"))
                "response.function_call_arguments.done" -> arguments[index] = StringBuilder(event.string("arguments"))
                "error", "response.failed", "response.incomplete" -> {
                    val response = event["response"] as? JsonObject
                    val error = (response?.get("error") ?: event["error"]) as? JsonObject
                    val details = response?.get("incomplete_details") as? JsonObject
                    error(error?.string("message") ?: details?.string("reason") ?: event.string("message").ifEmpty { event.string("type") })
                }
                "response.completed" -> {
                    val response = event["response"] as? JsonObject ?: error("Missing response")
                    (response["output"] as? JsonArray)?.forEachIndexed { i, item ->
                        if (item is JsonObject) items[i] = item
                    }
                    for ((i, item) in items) when (item.string("type")) {
                        "message" -> (item["content"] as? JsonArray)?.forEachIndexed { j, content ->
                            if (content is JsonObject) finishText(i to j, content.string("text").ifEmpty { content.string("refusal") }, emit)
                        }
                        "function_call" -> {
                            val id = item.string("call_id")
                            val name = item.string("name")
                            check(id.isNotBlank() && name.isNotBlank()) { "Incomplete function call" }
                            val args = item.string("arguments").ifEmpty { arguments[i]?.toString().orEmpty() }
                            emit(StreamChunk.ToolCallReady(WireToolCall(id, name, args.ifBlank { "{}" })))
                        }
                        "reasoning" -> if (item.string("encrypted_content").isNotEmpty()) {
                            emit(StreamChunk.ResponseReasoning(JsonObject(item.filterKeys { it in setOf("type", "id", "summary", "encrypted_content") })))
                        }
                    }
                    (response["usage"] as? JsonObject)?.let { usage ->
                        val cached = (usage["input_tokens_details"] as? JsonObject)?.count("cached_tokens") ?: 0
                        val reasoning = (usage["output_tokens_details"] as? JsonObject)?.count("reasoning_tokens") ?: 0
                        emit(StreamChunk.UsageReport(RawTokenUsage(
                            inputTokens = (usage.count("input_tokens") - cached).coerceAtLeast(0),
                            outputTokens = usage.count("output_tokens"), cacheReadTokens = cached, reasoningTokens = reasoning,
                        )))
                    }
                    completed = true
                    emit(StreamChunk.FinishReason(if (items.values.any { it.string("type") == "function_call" }) "tool_calls" else "stop"))
                }
            }
        }

        private suspend fun finishText(key: Pair<Int, Int>, text: String, emit: suspend (StreamChunk) -> Unit) {
            val sent = seenText[key] ?: 0
            if (text.length > sent) {
                emit(StreamChunk.TextDelta(text.substring(sent)))
                seenText[key] = text.length
            }
        }
    }
}
