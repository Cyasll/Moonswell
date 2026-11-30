package com.antigravity.companion

import com.antigravity.companion.data.ModelPricing
import com.antigravity.companion.data.PricingCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingCalculatorTest {

    @Test
    fun calculatesExactTurnCostIncludingCacheReadAndWrite() {
        val claudePricing = ModelPricing(
            modelId = "claude-sonnet-4-6",
            providerId = "anthropic",
            displayName = "Claude Sonnet 4.6",
            inputPerMillion = 3.0,
            outputPerMillion = 15.0,
            cacheReadPerMillion = 0.3,
            cacheWritePerMillion = 3.75,
            contextWindow = 1_000_000,
        )
        // 100k input ($0.30) + 10k output ($0.15) + 500k cache read ($0.15) + 20k cache write ($0.075) = $0.675
        val cost = PricingCalculator.calculateTurnCostUsd(
            pricing = claudePricing,
            inputTokens = 100_000,
            outputTokens = 10_000,
            cacheReadTokens = 500_000,
            cacheWriteTokens = 20_000,
        )
        assertEquals(0.675, cost, 0.00001)
    }

    @Test
    fun parsesModelsDevApiJsonFormatAccurately() {
        val sampleJson = """
            {
              "openai": {
                "models": {
                  "gpt-6.2-astra": {
                    "name": "GPT-6.2 Astra",
                    "reasoning": true,
                    "tool_call": true,
                    "cost": { "input": 8, "output": 40, "cache_read": 0.4, "cache_write": 10 },
                    "limit": { "context": 1050000, "output": 128000 }
                  }
                }
              },
              "anthropic": {
                "models": {
                  "claude-opus-4-8": {
                    "name": "Claude Opus 4.8",
                    "reasoning": true,
                    "tool_call": true,
                    "cost": { "input": 5, "output": 25, "cache_read": 0.5, "cache_write": 6.25 },
                    "limit": { "context": 1000000, "output": 128000 }
                  }
                }
              },
              "google": {
                "models": {
                  "gemini-pro-latest": {
                    "name": "Gemini Pro Latest",
                    "cost": { "input": 2, "output": 12, "cache_read": 0.2 },
                    "limit": { "context": 1048576, "output": 65536 }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = PricingCalculator.parseModelsDevJson(sampleJson)
        assertEquals(3, parsed.size)

        val gpt = parsed["gpt-6.2-astra"]
        assertNotNull(gpt)
        assertEquals(8.0, gpt!!.inputPerMillion, 0.001)
        assertEquals(0.4, gpt.cacheReadPerMillion, 0.001)
        assertEquals(1_050_000, gpt.contextWindow)

        val gem = parsed["gemini-pro-latest"]
        assertNotNull(gem)
        assertEquals(2.0, gem!!.inputPerMillion, 0.001)
        assertEquals(1_048_576, gem.contextWindow)
        assertTrue(PricingCalculator.builtInFallbackModels().size >= 15)
    }
}
