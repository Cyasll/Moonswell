package com.moonswell.app

import com.moonswell.app.computer.*
import com.moonswell.app.data.*
import com.moonswell.app.harness.ProviderApiClient
import org.junit.Assert.*
import org.junit.Test

class ThinkingCapabilitiesTest {
    private val catalog = ThinkingTierCatalog

    @Test fun modelsWithoutAWireParameterCannotSubmitAnInvisibleValue() {
        val previous = ChatSession("test", thinkingTierWire = "max", thinkingLevel = ThinkingLevel.HIGH)
        for ((provider, id) in listOf(ProviderType.OPENAI to "tidal-test",
                ProviderType.GOOGLE to "gemini-2.0", ProviderType.ANTHROPIC to "claude-3-haiku",
                ProviderType.DEEPSEEK to "deepseek-reasoner", ProviderType.CUSTOM to "basic-chat")) {
            assertTrue(catalog.resolveTiers(provider, id, emptyMap()).isEmpty())
            assertEquals(ThinkingLevel.AUTO to "", catalog.effectiveRequest(provider,id,"",previous))
        }
        assertTrue(catalog.resolveTiers(null, "", emptyMap()).isEmpty())
        assertEquals(listOf("low","medium","high"),
            catalog.resolveTiers(ProviderType.OPENAI,"o3",emptyMap()).map { it.wireValue })
    }

    @Test fun allArtworkUsesTheSameStoredValueForEveryStop() {
        for (size in listOf(1,3,5,6,8)) {
            val tiers = (1..size).map { ThinkingTier("test$it","Long label ".repeat(10),"level-$it") }
            val json = catalog.encodeCustomMap(mapOf("custom" to tiers))
            assertEquals(tiers,catalog.resolveTiers(ProviderType.CUSTOM,"qa-reasoner",catalog.decodeCustomMap(json)))
            for (style in ArtworkStyle.entries) for (tier in tiers) {
                val session = ChatSession("test",thinkingTierWire = tier.wireValue)
                val (level,wire) = catalog.effectiveRequest(ProviderType.CUSTOM,"qa-reasoner",json,session)
                assertEquals(style.name,tier.wireValue,ProviderApiClient.resolveOpenAiReasoningEffort("qa-reasoner",level,wire))
            }
        }
    }

    @Test fun onlyDistinctEncodingsCanBeSelectedAndAnUnspecifiedDefaultIsNotInvented() {
        val custom = listOf(ThinkingTier("a","A","medium"),ThinkingTier("b","B","budget:8192"),
            ThinkingTier("c","C","high"), ThinkingTier("d","D","invalid"))
        assertEquals(listOf("medium","high"),catalog.resolveTiers(ProviderType.GOOGLE,"gemini-2.5-pro",
            mapOf("google_g25" to custom)).map { it.wireValue })
        val model = ModelDescriptor("qa","Test",listOf("low","medium"),null,true,true,null)
        assertEquals("auto", model.tiers().first().wireValue)
        assertNull(CodexAdapter.input(model,"auto").str("reasoning"))
        assertEquals("low", CodexAdapter.input(model.copy(levels = listOf("low")),null).str("reasoning"))
    }
}
