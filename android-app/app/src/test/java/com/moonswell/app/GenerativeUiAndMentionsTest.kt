package com.moonswell.app

import com.moonswell.app.data.AgentDocFile
import com.moonswell.app.data.PermissionTemplate
import com.moonswell.app.data.SkillEntry
import com.moonswell.app.data.ThinkingLevel
import com.moonswell.app.harness.MentionDirectiveParser
import com.moonswell.app.harness.ProviderApiClient
import com.moonswell.app.harness.ToolPermissionOutcome
import com.moonswell.app.harness.ToolPermissionPolicy
import com.moonswell.app.harness.WebSearchEngine
import com.moonswell.app.system.MoonswellAccessibilityService
import com.moonswell.app.ui.components.GenerativeUiParser
import com.moonswell.app.ui.components.GenerativeUiWidget
import com.moonswell.app.ui.components.MarkdownBlock
import com.moonswell.app.ui.components.MarkdownParser
import com.moonswell.app.ui.components.PhysicsSimType
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerativeUiAndMentionsTest {
    @Test fun localizedMentionLabelsResolveAcrossLanguageSwitchesAndRespectRevocation() {
        val tools = setOf("ui_generative_render", "web_search", "phone_ui_tree", "memory_read", "device_status",
            "agents_md_read", "subsession_spawn", "gallery_search_media")
        val parser = MentionDirectiveParser
        val full = parser.availableCatalog(emptyList(), emptyList(), tools, remote = false)
        val reduced = parser.availableCatalog(emptyList(), emptyList(), tools - "web_search", remote = false)
        assertEquals(8, full.size)
        for (language in listOf("zh", "en", "ja", "ko")) {
            val entries = parser.localized(full, language)
            val text = entries.joinToString(" ") { it.tag }
            for (reader in listOf("zh", "en", "ja", "ko")) {
                val match = parser.inlineOptions(parser.localized(full, reader), text)
                assertEquals(entries.map { it.id }, match.map { it.id })
                val filtered = parser.resolveTurnDirectives(entries, text, emptyList(), emptyList(),
                    parser.localized(reduced, reader)).first
                assertFalse(filtered.any { it.id == "web_search" })
            }
        }
        assertTrue(parser.inlineOptions(full, "test@web.org test@PhoneUse").isEmpty())
        assertEquals(listOf("web_search"), parser.inlineOptions(full, "@Web @検索 @웹검색 @联网搜索").map { it.id })
    }


    @Test
    fun generativeUiParserHandlesChartsPhysicsAndTrailingCommas() {
        val tempJson = """
            {
              "type": "line_chart",
              "title": "最近7天平均气温变化",
              "unit": "°C",
              "labels": ["11/20", "11/21", "11/22"],
              "series": [
                {"name": "最高温", "values": [14, 16, 15,]},
                {"name": "最低温", "values": [5, 6, 4]},
              ],
            }
        """.trimIndent()
        val line = GenerativeUiParser.parse(tempJson) as? GenerativeUiWidget.LineChart
        assertNotNull(line)
        assertEquals("最近7天平均气温变化", line!!.title)
        assertEquals("°C", line.unit)
        assertEquals(2, line.series.size)
        assertEquals(listOf(14f, 16f, 15f), line.series[0].values)

        val carJson = """
            {
              "type": "physics_sim",
              "sim": "uniform_accel",
              "title": "匀加速运动小车演示",
              "params": {"v0": 2.0, "a": 1.5}
            }
        """.trimIndent()
        val sim = GenerativeUiParser.parse(carJson) as? GenerativeUiWidget.PhysicsSim
        assertNotNull(sim)
        assertEquals(PhysicsSimType.UNIFORM_ACCEL, sim!!.simType)
        assertEquals(2.0f, sim.params["v0"]!!, 0.01f)
        assertEquals(1.5f, sim.params["a"]!!, 0.01f)

        val donut = GenerativeUiParser.parse("""{"type":"donut_chart","title":"占比","slices":[{"label":"A","value":40},{"label":"B","value":60}]}""")
        assertTrue(donut is GenerativeUiWidget.DonutChart)
    }

    @Test
    fun markdownParserRecognizesClosedAndStreamingGenerativeBlocks() {
        val closedMd = """
            这是最近 7 天气温趋势：
            ```moonswell-ui
            {"type":"line_chart","title":"气温","labels":["D1","D2"],"series":[{"name":"温度","values":[12,15]}]}
            ```
            ```moonswell-canvas
            <canvas id="c"></canvas>
            ```
        """.trimIndent()
        val blocks = MarkdownParser.parse(closedMd)
        val uiBlock = blocks.filterIsInstance<MarkdownBlock.GenerativeUiBlock>().firstOrNull()
        val canvasBlock = blocks.filterIsInstance<MarkdownBlock.GenerativeCanvasBlock>().firstOrNull()
        assertNotNull(uiBlock)
        assertFalse(uiBlock!!.isStreaming)
        assertNotNull(canvasBlock)
        assertFalse(canvasBlock!!.isStreaming)

        val streamingMd = """
            正在生成：
            ```moonflow-ui
            {"type":"line_chart","title":"气温"
        """.trimIndent()
        val streamBlock = MarkdownParser.parse(streamingMd).filterIsInstance<MarkdownBlock.GenerativeUiBlock>().firstOrNull()
        assertNotNull(streamBlock)
        assertTrue("Unclosed fence must be flagged as streaming skeleton", streamBlock!!.isStreaming)
    }

    @Test
    fun mentionDirectiveParserHandlesAutocompleteEmailExclusionAndTurnDirectives() {
        assertNull("Email addresses must NOT trigger @ mention menu", MentionDirectiveParser.extractTrailingMentionQuery("send to alice@example.com"))
        assertEquals("", MentionDirectiveParser.extractTrailingMentionQuery("@"))
        assertEquals("phone", MentionDirectiveParser.extractTrailingMentionQuery("帮我用 @phone"))
        assertEquals("帮我用", MentionDirectiveParser.stripTrailingMentionToken("帮我用 @phone"))

        val skills = listOf(SkillEntry("s1", "daily-brief", "Summarize news", "body"))
        val docs = listOf(AgentDocFile("AGENTS.md", "# Primary", true, 0L))

        val (resolved, block) = MentionDirectiveParser.resolveTurnDirectives(
            selectedOptions = emptyList(),
            rawUserText = "@生成式UI @联网搜索 查一下北京最近7天平均气温并画折线图",
            enabledSkills = skills,
            agentDocs = docs,
        )
        assertEquals(2, resolved.size)
        assertTrue(block.contains("moonswell-ui"))
        assertTrue(block.contains("web_search"))

        val (skillResolved, skillBlock) = MentionDirectiveParser.resolveTurnDirectives(
            selectedOptions = emptyList(),
            rawUserText = "@skill:daily-brief 今日要闻",
            enabledSkills = skills,
            agentDocs = docs,
        )
        assertEquals(1, skillResolved.size)
        assertTrue(skillBlock.contains("skill_read"))
    }

    @Test
    fun providerThinkingMappersRespectModelFamiliesAndAvoidHttp400() {
        // Gemini 3/4 uses thinkingLevel (never thinkingBudget)
        val g3High = ProviderApiClient.buildGeminiThinkingConfig("gemini-3.5-flash", ThinkingLevel.HIGH)!!
        assertEquals("high", g3High["thinkingLevel"]!!.jsonPrimitive.content)
        assertNull(g3High["thinkingBudget"])
        assertTrue(g3High["includeThoughts"]!!.jsonPrimitive.boolean)

        val g3FlashOff = ProviderApiClient.buildGeminiThinkingConfig("gemini-3.6-flash", ThinkingLevel.OFF)!!
        assertEquals("minimal", g3FlashOff["thinkingLevel"]!!.jsonPrimitive.content)
        assertFalse(g3FlashOff["includeThoughts"]!!.jsonPrimitive.boolean)

        // Gemini 2.5 uses thinkingBudget (never thinkingLevel), with min 128 on 2.5 Pro
        val g25ProOff = ProviderApiClient.buildGeminiThinkingConfig("gemini-2.5-pro", ThinkingLevel.OFF)!!
        assertEquals(128, g25ProOff["thinkingBudget"]!!.jsonPrimitive.int)
        assertNull(g25ProOff["thinkingLevel"])

        val g25FlashOff = ProviderApiClient.buildGeminiThinkingConfig("gemini-2.5-flash", ThinkingLevel.OFF)!!
        assertEquals(0, g25FlashOff["thinkingBudget"]!!.jsonPrimitive.int)

        // Legacy Gemini 2.0 / 1.5 and AUTO omit thinkingConfig completely
        assertNull(ProviderApiClient.buildGeminiThinkingConfig("gemini-2.0-flash", ThinkingLevel.HIGH))
        assertNull(ProviderApiClient.buildGeminiThinkingConfig("gemini-3.5-pro", ThinkingLevel.AUTO))

        // OpenAI reasoning_effort only sent to reasoning models
        assertEquals("high", ProviderApiClient.resolveOpenAiReasoningEffort("o3-mini", ThinkingLevel.HIGH))
        assertEquals("minimal", ProviderApiClient.resolveOpenAiReasoningEffort("gpt-5", ThinkingLevel.OFF))
        assertNull(ProviderApiClient.resolveOpenAiReasoningEffort("gpt-4o", ThinkingLevel.HIGH))

        // Anthropic guarantees max_tokens > budget_tokens on 3.7/4.0 and uses adaptive effort on 4.6/5
        val claude4High = ProviderApiClient.buildAnthropicThinkingSpec("claude-sonnet-4-20250514", ThinkingLevel.HIGH)
        assertNotNull(claude4High.thinkingObj)
        val budget = claude4High.thinkingObj!!["budget_tokens"]!!.jsonPrimitive.int
        assertTrue("maxTokens (${claude4High.maxTokens}) must exceed budget_tokens ($budget)", claude4High.maxTokens > budget)

        val claude5Med = ProviderApiClient.buildAnthropicThinkingSpec("claude-sonnet-4-6", ThinkingLevel.MEDIUM)
        assertEquals("adaptive", claude5Med.thinkingObj!!["type"]!!.jsonPrimitive.content)
        assertEquals("medium", claude5Med.outputConfigObj!!["effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun readabilityLiteStripsBoilerplateAndFocusesOnQueryParagraphs() {
        val noisyHtml = """
            <html>
              <head><title>北京一周天气预报</title></head>
              <body>
                <header>首页 | 新闻 | 登录 | 注册</header>
                <aside class="sidebar">热门文章 猜你喜欢 点击下载APP</aside>
                <article>
                  <p>气象台发布最新一周天气预报摘要。</p>
                  <p>今天天气晴朗，北风三级，空气质量优。</p>
                  <p>未来7天北京平均气温走势：周一14°C、周二16°C、周三15°C、周四12°C、周五11°C、周六13°C、周日15°C。</p>
                  <p>出行建议：早晚温差较大，请注意防风保暖。</p>
                  <p>更多旅游景点推荐与周末美食攻略详情。</p>
                </article>
                <div class="comment-section">网友评论区：沙发！转发！点赞！</div>
                <footer>Copyright 2026 Weather Corp. All rights reserved.</footer>
              </body>
            </html>
        """.trimIndent()

        val (title, body) = WebSearchEngine.extractMainArticle(
            html = noisyHtml,
            focusQuery = "7天 平均气温",
            maxChars = 220,
        )
        assertEquals("北京一周天气预报", title)
        assertTrue("Focused extract must keep temperature forecast", body.contains("周一14°C"))
        assertFalse("Sidebar chrome must be stripped", body.contains("猜你喜欢"))
        assertFalse("Comment boilerplate must be stripped", body.contains("网友评论区"))
        assertFalse("Footer copyright must be stripped", body.contains("All rights reserved"))
    }

    @Test
    fun phoneTapTextGuardAndKillSwitchTurnResetWorkAccurately() {
        assertEquals(
            ToolPermissionOutcome.ASK,
            ToolPermissionPolicy.evaluate(
                template = PermissionTemplate.TURBO,
                toolName = "phone_tap_text",
                sessionApprovedTools = setOf("phone_tap_text"),
                forceAskForSensitiveScreen = true,
            ),
        )

        // Resetting for a new turn/session guarantees Kill Switch never sticks across sessions
        MoonswellAccessibilityService.resetForNewTurn("session_1", "turn_1")
        assertFalse(MoonswellAccessibilityService.isAbortedForActiveTurn())
        MoonswellAccessibilityService.resetForNewTurn("session_2", "turn_2")
        assertFalse(MoonswellAccessibilityService.isAbortedForActiveTurn())
    }
}
