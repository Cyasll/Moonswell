package com.moonswell.app

import com.moonswell.app.harness.McpHttpClient
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class McpStreamTest {
    @Test fun responseMustBelongToCallerAmidNotificationsAndOtherResponses() {
        val events = """
            : keep-alive

            data: {"jsonrpc":"2.0","method":"progress"}

            data: {"jsonrpc":"2.0","id":"other","result":{"value":"first"}}

            event: message
            data: {"jsonrpc":"2.0","id":"mine",
            data: "result":{"value":"actual"}}

            data: {"jsonrpc":"2.0","id":"other","result":{"value":"last"}}
        """.trimIndent().replace("\n", "\r\n")
        val result = McpHttpClient.parseJsonOrSse(events, "mine").getValue("result").jsonObject
        assertEquals("actual", result.getValue("value").jsonPrimitive.content)
        assertTrue(runCatching { McpHttpClient.parseJsonOrSse(events, "absent") }.isFailure)
    }

    @Test fun plainJsonMustHaveOneMatchingResultOrError() {
        val reply = """{"jsonrpc":"2.0","id":"test","result":{}}"""
        assertTrue(McpHttpClient.parseJsonOrSse(reply, "test").containsKey("result"))
        assertTrue(runCatching { McpHttpClient.parseJsonOrSse(reply, "another") }.isFailure)
        val invalid = """{"jsonrpc":"2.0","id":"test","result":{},"error":{}}"""
        assertTrue(runCatching { McpHttpClient.parseJsonOrSse(invalid, "test") }.isFailure)
    }
}
