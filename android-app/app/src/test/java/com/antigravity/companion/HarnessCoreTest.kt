package com.antigravity.companion

import com.antigravity.companion.data.ApiKeyCard
import com.antigravity.companion.data.ChatMessage
import com.antigravity.companion.data.McpServerConfig
import com.antigravity.companion.data.McpToolInfo
import com.antigravity.companion.data.MessageRole
import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.SkillEntry
import com.antigravity.companion.data.ThemePreset
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.data.TurnUsageStats
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.harness.DirectApiHarnessBackend
import com.antigravity.companion.harness.McpHttpClient
import com.antigravity.companion.harness.ProviderApiClient
import com.antigravity.companion.harness.SkillParser
import com.antigravity.companion.harness.TokenEstimator
import com.antigravity.companion.harness.ToolPermissionOutcome
import com.antigravity.companion.harness.ToolPermissionPolicy
import com.antigravity.companion.ui.theme.OklchColorEngine
import com.antigravity.companion.ui.theme.ProviderThemes
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HarnessCoreTest {

    @Test
    fun skillParserExtractsYamlFrontmatterAndMarkdownBody() {
        val raw = """
            ---
            name: meal-planner
            description: "Help order lunch smoothly"
            ---
            # Instructions
            Always check user budget before ordering.
        """.trimIndent()
        val entry = SkillParser.parseMarkdown(raw)
        assertEquals("meal-planner", entry.name)
        assertEquals("Help order lunch smoothly", entry.description)
        assertTrue(entry.bodyMarkdown.contains("Always check user budget"))
    }

    @Test
    fun mcpParserHandlesBothPlainJsonAndStreamableSseResponses() {
        val sse = """
            event: message
            data: {"jsonrpc":"2.0","id":"1","result":{"tools":[{"name":"search_docs"}]}}
        """.trimIndent()
        val parsed = McpHttpClient.parseJsonOrSse(sse)
        assertEquals("2.0", parsed["jsonrpc"]?.jsonPrimitive?.content)
        assertNotNull(parsed["result"]?.jsonObject?.get("tools"))
    }

    @Test
    fun unifiedMcpRegistryGatesAllBuiltinAndRemoteTools() {
        val core = VaultRepository.defaultCoreMcpServer()
        val coreCount = core.discoveredTools.size
        assertEquals("Moonswell Core MCP should register all 40 built-in tools", 40, coreCount)

        val remote = McpServerConfig(
            id = "srv1",
            name = "Docs",
            url = "https://mcp.example.com",
            enabled = true,
            discoveredTools = listOf(McpToolInfo(name = "search", description = "Search docs")),
        )

        val all = DirectApiHarnessBackend.collectRegisteredTools(listOf(core, remote))
        assertEquals(coreCount + 1, all.size)
        assertTrue(all.any { it.name == "web_search" })
        assertTrue(all.any { it.name == "web_fetch_page" })
        assertTrue(all.any { it.name == "ui_generative_render" })
        assertTrue(all.any { it.name == "subsession_spawn" })
        assertTrue(all.any { it.name == "session_list_all" })
        assertTrue(all.any { it.name == "session_read_messages" })
        assertTrue(all.any { it.name == "skill_list" })
        assertTrue(all.any { it.name == "skill_create_or_update" })
        assertTrue(all.any { it.name == "agents_md_list" })
        assertTrue(all.any { it.name == "agents_md_read" })
        assertTrue(all.any { it.name == "agents_md_write" })
        assertTrue(all.any { it.name == "memory_list" })
        assertTrue(all.any { it.name == "memory_read" })
        assertTrue(all.any { it.name == "memory_upsert" })
        assertTrue(all.any { it.name == "memory_link" })
        assertTrue(all.any { it.name == "memory_delete" })
        assertTrue(all.any { it.name == "memory_append" })
        assertTrue(all.any { it.name == "memory_replace" })
        assertTrue(all.any { it.name == "phone_ui_tree" })
        assertTrue(all.any { it.name == "phone_screenshot" })
        assertTrue(all.any { it.name == "phone_tap_text" })
        assertTrue(all.any { it.name == "phone_tap" })
        assertTrue(all.any { it.name == "phone_swipe" })
        assertTrue(all.any { it.name == "phone_type_text" })
        assertTrue(all.any { it.name == "phone_global_action" })
        assertTrue(all.any { it.name == "phone_wait" })
        assertTrue(all.any { it.name == "phone_request_user_handoff" })
        assertTrue(all.any { it.name == "send_test_notification" })
        assertTrue(all.any { it.name == "device_flashlight" })
        assertTrue(all.any { it.name == "device_launch_app" })
        assertTrue(all.any { it.name == "gallery_search_media" })
        assertTrue(all.any { it.name == "gallery_inspect_media" })
        assertTrue(all.any { it.name == "mcp_install_from_github" })
        assertTrue(all.any { it.name == "mcp__srv1__search" })

        // Disabling a single built-in tool hides it cleanly
        val coreMinusNotify = core.copy(disabledTools = setOf("send_test_notification"))
        val filtered = DirectApiHarnessBackend.collectRegisteredTools(listOf(coreMinusNotify, remote))
        assertFalse(filtered.any { it.name == "send_test_notification" })
        assertEquals(coreCount, filtered.size)

        // Disabling Moonswell Core MCP entirely removes all built-in tools
        val coreDisabled = core.copy(enabled = false)
        val onlyRemote = DirectApiHarnessBackend.collectRegisteredTools(listOf(coreDisabled, remote))
        assertEquals(1, onlyRemote.size)
        assertEquals("mcp__srv1__search", onlyRemote.first().name)
    }

    @Test
    fun githubMcpInstallerParsesUrlsAndDetectsRuntimesAccurately() {
        assertEquals(
            "modelcontextprotocol" to "servers",
            com.antigravity.companion.harness.GitHubMcpInstaller.parseGitHubRepoUrl("https://github.com/modelcontextprotocol/servers.git"),
        )
        assertEquals(
            "acme" to "weather-mcp",
            com.antigravity.companion.harness.GitHubMcpInstaller.parseGitHubRepoUrl("acme/weather-mcp"),
        )
        assertNull(com.antigravity.companion.harness.GitHubMcpInstaller.parseGitHubRepoUrl("not a repo"))

        val nodeAnalysis = com.antigravity.companion.harness.GitHubMcpInstaller.analyzeRepoFiles(
            "acme/mcp-node",
            mapOf(
                "package.json" to """{"name":"@acme/mcp-node","version":"1.0.0"}""",
                "README.md" to "Set ACME_API_KEY before running.",
            ),
        )
        assertEquals(com.antigravity.companion.data.McpArchiveRuntime.NODE_STDIO, nodeAnalysis.runtime)
        assertEquals("npx -y @acme/mcp-node", nodeAnalysis.stdioCommand)
        assertTrue("ACME_API_KEY" in nodeAnalysis.requiredEnvVars)

        val remoteAnalysis = com.antigravity.companion.harness.GitHubMcpInstaller.analyzeRepoFiles(
            "acme/remote-mcp",
            mapOf("mcp.json" to """{"url":"https://mcp.acme.dev/mcp"}"""),
        )
        assertEquals(com.antigravity.companion.data.McpArchiveRuntime.REMOTE_HTTP, remoteAnalysis.runtime)
        assertEquals("https://mcp.acme.dev/mcp", remoteAnalysis.detectedEndpointUrl)

        val declAnalysis = com.antigravity.companion.harness.GitHubMcpInstaller.analyzeRepoFiles(
            "acme/weather",
            mapOf(
                "moonswell-mcp.json" to """{"tools":[{"name":"get_weather","description":"Weather","method":"GET","urlTemplate":"https://wttr.in/{city}?format=j1"}]}""",
            ),
        )
        assertEquals(com.antigravity.companion.data.McpArchiveRuntime.DECLARATIVE_HTTP, declAnalysis.runtime)
        assertEquals(1, declAnalysis.declarativeTools.size)
        assertEquals("get_weather", declAnalysis.declarativeTools.first().name)
    }

    @Test
    fun galleryDateRangeAndMediaRefParsersHandleFlexibleFormats() {
        val (s, e) = com.antigravity.companion.system.DeviceGalleryManager.parseDateRangeMillis("2025-08", "2025-08")
        assertNotNull(s)
        assertNotNull(e)
        assertTrue("End of August must be ~31 days after start", (e!! - s!!) > 30L * 86_400_000L)

        assertEquals("image" to 1234L, com.antigravity.companion.system.DeviceGalleryManager.parseMediaRef("image:1234"))
        assertEquals("video" to 5678L, com.antigravity.companion.system.DeviceGalleryManager.parseMediaRef("moonflow-media://video/5678"))
        assertEquals("image" to 42L, com.antigravity.companion.system.DeviceGalleryManager.parseMediaRef("moonswell-media://image/42"))
        assertEquals("image" to 99L, com.antigravity.companion.system.DeviceGalleryManager.parseMediaRef("99"))
    }

    @Test
    fun geminiSchemaSanitizerPreservesTitlePropertyAndOmitsEmptyParameters() {
        val notifyTool = DirectApiHarnessBackend.BUILTIN_TOOL_DEFS.first { it.name == "send_test_notification" }
        val sanitized = ProviderApiClient.prepareGeminiParameters(notifyTool.parametersSchemaJson)
        assertNotNull(sanitized)
        val props = sanitized!!["properties"]!!.jsonObject
        assertTrue("properties.title must be preserved", "title" in props)
        assertTrue("properties.body must be preserved", "body" in props)
        val req = sanitized["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("title", "body"), req)

        val dirtySchema = """
            {
              "${'$'}schema": "https://json-schema.org/draft/2020-12/schema",
              "title": "RootSchemaTitleToStrip",
              "type": "object",
              "additionalProperties": false,
              "properties": {
                "title": { "type": "string", "default": "abc", "title": "InnerMetaToStrip" },
                "default": { "type": "boolean" }
              },
              "required": ["title", "non_existent"]
            }
        """.trimIndent()
        val cleaned = ProviderApiClient.prepareGeminiParameters(dirtySchema)
        assertNotNull(cleaned)
        assertFalse("root title meta should be stripped", "title" in cleaned!!)
        assertFalse("additionalProperties should be stripped", "additionalProperties" in cleaned)
        val cleanedProps = cleaned["properties"]!!.jsonObject
        assertTrue("property named title must survive", "title" in cleanedProps)
        assertTrue("property named default must survive", "default" in cleanedProps)
        assertFalse("inner default meta should be stripped", "default" in cleanedProps["title"]!!.jsonObject)
        assertEquals(listOf("title"), cleaned["required"]!!.jsonArray.map { it.jsonPrimitive.content })

        val syncTool = DirectApiHarnessBackend.BUILTIN_TOOL_DEFS.first { it.name == "pricing_sync_online" }
        assertNull(ProviderApiClient.prepareGeminiParameters(syncTool.parametersSchemaJson))
    }

    @Test
    fun contextBreakdownAndCacheHitRateComputeAccurately() {
        val breakdown = TokenEstimator.buildContextBreakdown(
            baseSystemPrompt = "You are Moonswell.",
            enabledSkills = listOf(SkillEntry("1", "notify", "Send mobile notifications", "body")),
            toolSchemasJson = listOf("""{"name":"send_test_notification"}"""),
            messages = listOf(
                ChatMessage("m1", MessageRole.USER, "你好，请帮我发一条测试通知"),
                ChatMessage("m2", MessageRole.ASSISTANT, "好的，马上发送通知。"),
            ),
            compactedSummary = "",
            contextWindow = 200_000,
        )
        assertTrue(breakdown.systemTokens > 0)
        assertTrue(breakdown.skillsTokens > 0)
        assertTrue(breakdown.mcpSchemaTokens > 0)
        assertTrue(breakdown.historyTokens > 0)
        assertEquals(200_000, breakdown.contextWindow)

        val usage = TurnUsageStats(inputTokens = 250, outputTokens = 100, cacheReadTokens = 750)
        assertEquals(0.75f, usage.cacheHitRate, 0.001f)
    }

    @Test
    fun permissionPolicyEnforcesTemplatesAndGranularOverrides() {
        assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.evaluate(PermissionTemplate.STRICT, "skill_read", emptySet()))
        assertEquals(ToolPermissionOutcome.ALLOW, ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "skill_read", emptySet()))
        assertEquals(ToolPermissionOutcome.ALLOW, ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "device_status", emptySet()))
        assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "gallery_search_media", emptySet()))
        assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "device_flashlight", emptySet()))
        assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "send_test_notification", emptySet()))
        assertEquals(ToolPermissionOutcome.ALLOW, ToolPermissionPolicy.evaluate(PermissionTemplate.TURBO, "send_test_notification", emptySet()))

        // Granular per-tool overrides take top precedence over templates!
        val denyOverride = mapOf("send_test_notification" to ToolPermissionOverride.DENY)
        assertEquals(ToolPermissionOutcome.DENY, ToolPermissionPolicy.evaluate(PermissionTemplate.TURBO, "send_test_notification", setOf("send_test_notification"), denyOverride))

        val allowOverride = mapOf("send_test_notification" to ToolPermissionOverride.ALLOW)
        assertEquals(ToolPermissionOutcome.ALLOW, ToolPermissionPolicy.evaluate(PermissionTemplate.STRICT, "send_test_notification", emptySet(), allowOverride))

        val askOverride = mapOf("skill_read" to ToolPermissionOverride.ASK)
        assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.evaluate(PermissionTemplate.TURBO, "skill_read", emptySet(), askOverride))
    }

    @Test
    fun apiKeyCardBudgetCapTracksExceededState() {
        val card = ApiKeyCard(
            id = "k1",
            label = "Test",
            provider = ProviderType.ANTHROPIC,
            encryptedApiKey = "enc",
            keyHint = "sk-••••1234",
            budgetLimitUsd = 5.0,
            spentUsd = 4.5,
        )
        assertFalse(card.isBudgetExceeded)
        assertEquals(0.9f, card.budgetUsageRatio, 0.001f)
        assertTrue(card.copy(spentUsd = 5.01).isBudgetExceeded)
    }

    @Test
    fun providerBrandThemesMaintainAccessibleContrast() {
        val presets = listOf(
            ThemePreset.OPENAI_MONO,
            ThemePreset.ANTHROPIC_CLAUDE,
            ThemePreset.GEMINI_PRISM,
            ThemePreset.DEEPSEEK_OCEAN,
        )
        for (preset in presets) {
            for (dark in listOf(false, true)) {
                val scheme = ProviderThemes.colorSchemeFor(preset, dark, false)
                assertNotNull(scheme)
                val primaryContrast = OklchColorEngine.contrastRatio(scheme!!.primary, scheme.onPrimary)
                val surfaceContrast = OklchColorEngine.contrastRatio(scheme.surface, scheme.onSurface)
                assertTrue(
                    "Low primary contrast ($primaryContrast) for $preset dark=$dark",
                    primaryContrast >= 4.2,
                )
                assertTrue(
                    "Low surface contrast ($surfaceContrast) for $preset dark=$dark",
                    surfaceContrast >= 10.0,
                )
            }
        }
    }

    @Test
    fun phoneUseKillZoneGuardDetectsOverlapAndDodgesAway() {
        assertTrue(
            com.antigravity.companion.system.PhoneUseKillZoneGuard.intersectsWithMargin(
                left = 320f, top = 80f, right = 760f, bottom = 180f,
                x = 540f, y = 130f, marginPx = 40f,
            ),
        )
        assertFalse(
            com.antigravity.companion.system.PhoneUseKillZoneGuard.intersectsWithMargin(
                left = 320f, top = 80f, right = 760f, bottom = 180f,
                x = 540f, y = 900f, marginPx = 40f,
            ),
        )
        // Target on left half -> dodge to positive (right) offset
        val dodgeRight = com.antigravity.companion.system.PhoneUseKillZoneGuard.computeDodgedOffsetX(
            currentOffsetX = 0, screenWidthPx = 1080, targetX = 240f,
        )
        assertTrue("Expected pill to dodge right when tapping left half", dodgeRight > 0)
        // Target on right half -> dodge to negative (left) offset
        val dodgeLeft = com.antigravity.companion.system.PhoneUseKillZoneGuard.computeDodgedOffsetX(
            currentOffsetX = 0, screenWidthPx = 1080, targetX = 860f,
        )
        assertTrue("Expected pill to dodge left when tapping right half", dodgeLeft < 0)
    }

    @Test
    fun phoneUseGuardClassifiesPasswordCaptchaAndPaymentForManualHandoff() {
        val pwd = com.antigravity.companion.system.PhoneUseGuard.inspect("com.demo.app", listOf("欢迎登录", "请输入登录密码"))
        assertTrue(pwd.isSensitive)
        assertEquals("password", pwd.category)
        val handoff = com.antigravity.companion.system.PhoneUseGuard.handoffPayload(pwd)
        assertEquals("manual_handoff_required", handoff["status"]?.jsonPrimitive?.content)

        val otp = com.antigravity.companion.system.PhoneUseGuard.inspect("com.demo.app", listOf("安全验证", "请拖动滑块验证"))
        assertTrue(otp.isSensitive)
        assertEquals("captcha", otp.category)

        val pay = com.antigravity.companion.system.PhoneUseGuard.inspect("com.demo.shop", listOf("确认支付 ¥88.00"))
        assertTrue(pay.isSensitive)
        assertEquals("payment", pay.category)

        val benign = com.antigravity.companion.system.PhoneUseGuard.inspect("com.demo.weather", listOf("今日天气", "晴 24°C"))
        assertFalse(benign.isSensitive)
    }

    @Test
    fun inFlightHistoryCompactorPrunesOldScreenshotsAndStaleUiTrees() {
        val img = com.antigravity.companion.harness.WireImageAttachment("image/jpeg", "AAAA", "cap")
        val history = listOf(
            com.antigravity.companion.harness.WireMessage(role = "user", content = "screen 1", images = listOf(img)),
            com.antigravity.companion.harness.WireMessage(role = "tool", content = """{"action_result":"tap 1","ui_after":{"elements":["#1 A"]}}""", toolName = "phone_tap"),
            com.antigravity.companion.harness.WireMessage(role = "user", content = "screen 2", images = listOf(img)),
            com.antigravity.companion.harness.WireMessage(role = "tool", content = """{"action_result":"tap 2","ui_after":{"elements":["#1 B"]}}""", toolName = "phone_tap"),
            com.antigravity.companion.harness.WireMessage(role = "tool", content = """{"action_result":"tap 3","ui_after":{"elements":["#1 C"]}}""", toolName = "phone_tap"),
            com.antigravity.companion.harness.WireMessage(role = "user", content = "screen 3", images = listOf(img)),
            com.antigravity.companion.harness.WireMessage(role = "tool", content = """{"action_result":"tap 4","ui_after":{"elements":["#1 D"]}}""", toolName = "phone_tap"),
        )
        val compacted = DirectApiHarnessBackend.compactInFlightHistory(history, keepLastImages = 2, keepLastUiAfterTools = 2)
        // Earliest screenshot pruned, latest 2 retained
        assertTrue(compacted[0].images.isEmpty())
        assertEquals(1, compacted[2].images.size)
        assertEquals(1, compacted[5].images.size)
        // Earliest 2 ui_after tool payloads compacted while keeping action_result; latest 2 retained in full
        assertFalse(compacted[1].content.contains("ui_after\""))
        assertTrue(compacted[1].content.contains("tap 1"))
        assertFalse(compacted[3].content.contains("ui_after\""))
        assertTrue(compacted[4].content.contains("ui_after"))
        assertTrue(compacted[6].content.contains("ui_after"))
    }

    @Test
    fun attachmentStorageFormatsSizesDetectsTextAndBuildsWirePayload() {
        assertEquals("512 B", com.antigravity.companion.system.AttachmentStorage.formatSize(512L))
        assertEquals("2.0 KB", com.antigravity.companion.system.AttachmentStorage.formatSize(2048L))
        assertTrue(com.antigravity.companion.system.AttachmentStorage.looksLikeUtf8Text("Hello 世界\nval x = 42".toByteArray()))
        assertFalse(com.antigravity.companion.system.AttachmentStorage.looksLikeUtf8Text(byteArrayOf(0x00, 0x01, 0x02, 0x7F)))

        val textAtt = com.antigravity.companion.data.ChatAttachment(
            id = "att_1",
            kind = com.antigravity.companion.data.ChatAttachmentKind.TEXT_FILE,
            displayName = "notes.md",
            mimeType = "text/markdown",
            localPath = "",
            sizeBytes = 128L,
            extractedText = "# Notes\nMoonswell",
        )
        val (wireText, wireImgs) = com.antigravity.companion.system.AttachmentStorage.toWirePayload(listOf(textAtt))
        assertTrue(wireText.contains("notes.md"))
        assertTrue(wireText.contains("Moonswell"))
        assertTrue(wireImgs.isEmpty())
    }

    @Test
    fun providerAlignmentAndDeepSeekDefaultsWorkCorrectly() {
        assertEquals("OpenAI", ProviderType.OPENAI.displayName)
        assertEquals("Google AI Studio", ProviderType.GOOGLE.displayName)
        assertEquals("Anthropic", ProviderType.ANTHROPIC.displayName)
        assertEquals("DeepSeek", ProviderType.DEEPSEEK.displayName)
        assertEquals("https://api.deepseek.com/v1", ProviderType.DEEPSEEK.defaultBaseUrl)
        assertTrue("deepseek-chat" in ProviderType.DEEPSEEK.defaultModels)
        assertTrue("deepseek-reasoner" in ProviderType.DEEPSEEK.defaultModels)
        assertEquals(ThemePreset.DEEPSEEK_OCEAN, ProviderType.DEEPSEEK.matchingThemePreset())
        assertNull(
            "DeepSeek API must not receive OpenAI reasoning_effort parameter",
            ProviderApiClient.resolveOpenAiReasoningEffort("deepseek-reasoner", com.antigravity.companion.data.ThinkingLevel.HIGH),
        )
    }

    @Test
    fun phoneCursorStylesExposeFourBalancedOptionsAndMigrateLegacyIds() {
        val entries = com.antigravity.companion.data.PhoneCursorStyle.entries
        assertEquals(4, entries.size)
        assertEquals(com.antigravity.companion.data.PhoneCursorStyle.MOONFLOW_DROPLET, entries.first())
        assertFalse(entries.any { it.id == "crosshair_ring" })
        assertEquals(
            com.antigravity.companion.data.PhoneCursorStyle.MOONFLOW_DROPLET,
            com.antigravity.companion.data.PhoneCursorStyle.fromId("rounded_pointer"),
        )
        assertEquals(
            com.antigravity.companion.data.PhoneCursorStyle.MOONFLOW_DROPLET,
            com.antigravity.companion.data.PhoneCursorStyle.fromId("crosshair_ring"),
        )
    }

    @Test
    fun icoCurDecoderParsesMultiFrameCurAndExtractsHotspotAndPixels() {
        // Build a valid synthetic 2-frame Windows .cur file:
        // Frame 0: 2x2 stub; Frame 1: 4x4 32-bit BGRA DIB with click hotspot (1, 2)
        val w = 4
        val h = 4
        val dibHeaderSize = 40
        val xorSize = w * h * 4
        val andStride = ((w + 31) / 32) * 4
        val andSize = andStride * h
        val frame1Size = dibHeaderSize + xorSize + andSize
        val frame0Size = 40
        val dirSize = 6 + 2 * 16
        val frame0Off = dirSize
        val frame1Off = dirSize + frame0Size

        val buf = java.nio.ByteBuffer.allocate(frame1Off + frame1Size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        // ICONDIR header: reserved=0, type=2 (.cur), count=2
        buf.putShort(0).putShort(2).putShort(2)
        // Entry 0: 2x2, hotspot (0,0)
        buf.put(2).put(2).put(0).put(0).putShort(0).putShort(0).putInt(frame0Size).putInt(frame0Off)
        // Entry 1: 4x4, hotspot (1,2)
        buf.put(4).put(4).put(0).put(0).putShort(1).putShort(2).putInt(frame1Size).putInt(frame1Off)
        // Frame 0 dummy header
        buf.position(frame0Off)
        buf.putInt(40).putInt(2).putInt(4).putShort(1).putShort(32)
        // Frame 1 valid 4x4 32-bit BGRA bottom-up DIB
        buf.position(frame1Off)
        buf.putInt(40)           // biSize
        buf.putInt(w)            // biWidth = 4
        buf.putInt(h * 2)        // biHeight = 8 (XOR + AND)
        buf.putShort(1)          // biPlanes
        buf.putShort(32)         // biBitCount = 32
        buf.putInt(0)            // biCompression = BI_RGB
        buf.putInt(xorSize)      // biSizeImage
        buf.putInt(0).putInt(0).putInt(0).putInt(0)
        // Fill bottom-up BGRA rows: row 0 in file = dstY 3; row 3 in file = dstY 0 (top-left pixel = #FF4D6BFE)
        for (row in 0 until h) {
            for (x in 0 until w) {
                if (row == h - 1 && x == 0) {
                    // BGRA for ARGB 0xFF4D6BFE -> B=0xFE, G=0x6B, R=0x4D, A=0xFF
                    buf.put(0xFE.toByte()).put(0x6B.toByte()).put(0x4D.toByte()).put(0xFF.toByte())
                } else {
                    buf.put(0x10).put(0x20).put(0x30).put(0xFF.toByte())
                }
            }
        }
        val bytes = buf.array()
        assertTrue(com.antigravity.companion.system.IcoCurDecoder.isIcoOrCur(bytes))
        val entries = com.antigravity.companion.system.IcoCurDecoder.parseDirectory(bytes)
        assertEquals(2, entries.size)
        val best = com.antigravity.companion.system.IcoCurDecoder.selectBestEntry(entries)
        assertNotNull(best)
        assertEquals(4, best!!.width)
        assertEquals(4, best.height)
        assertTrue(best.isCursor)
        assertEquals(1, best.hotspotX)
        assertEquals(2, best.hotspotY)

        val decoded = com.antigravity.companion.system.IcoCurDecoder.decodeDibPixels(bytes, best.imageOffset, best.bytesInRes)
        assertNotNull(decoded)
        val (pixels, dw, dh) = decoded!!
        assertEquals(4, dw)
        assertEquals(4, dh)
        assertEquals(0xFF4D6BFE.toInt(), pixels[0])
    }

    @Test
    fun thinkingTierCatalogAdaptsPerProviderAndRoutesExtendedWireValues() {
        val openaiTiers = com.antigravity.companion.data.ThinkingTierCatalog.defaultTiersFor(ProviderType.OPENAI, "gpt-5")
        assertEquals(6, openaiTiers.size)
        assertTrue(openaiTiers.any { it.wireValue == "xhigh" })
        assertTrue(openaiTiers.any { it.wireValue == "max" })

        val g3Tiers = com.antigravity.companion.data.ThinkingTierCatalog.defaultTiersFor(ProviderType.GOOGLE, "gemini-3-pro")
        val g25Tiers = com.antigravity.companion.data.ThinkingTierCatalog.defaultTiersFor(ProviderType.GOOGLE, "gemini-2.5-pro")
        assertEquals(5, g3Tiers.size)
        assertEquals(6, g25Tiers.size)
        assertTrue(g25Tiers.any { it.wireValue == "budget:32768" })

        val claudeTiers = com.antigravity.companion.data.ThinkingTierCatalog.defaultTiersFor(ProviderType.ANTHROPIC, "claude-sonnet-4-6")
        assertEquals(6, claudeTiers.size)
        assertTrue(claudeTiers.any { it.wireValue == "max" })

        // Custom tier override roundtrip serialization
        val customList = listOf(
            com.antigravity.companion.data.ThinkingTier("off", "Off", "none"),
            com.antigravity.companion.data.ThinkingTier("ultra", "Ultra", "xhigh"),
        )
        val encoded = com.antigravity.companion.data.ThinkingTierCatalog.encodeCustomMap(mapOf("openai" to customList))
        val decoded = com.antigravity.companion.data.ThinkingTierCatalog.decodeCustomMap(encoded)
        val resolved = com.antigravity.companion.data.ThinkingTierCatalog.resolveTiers(ProviderType.OPENAI, "gpt-5", decoded)
        assertEquals(2, resolved.size)
        assertEquals("xhigh", resolved.last().wireValue)

        // Wire overrides across all three providers
        assertEquals(
            "xhigh",
            ProviderApiClient.resolveOpenAiReasoningEffort("gpt-5", com.antigravity.companion.data.ThinkingLevel.HIGH, "xhigh"),
        )
        assertEquals(
            "max",
            ProviderApiClient.resolveOpenAiReasoningEffort("gpt-6-preview", com.antigravity.companion.data.ThinkingLevel.HIGH, "max"),
        )
        assertNull(
            ProviderApiClient.resolveOpenAiReasoningEffort("deepseek-reasoner", com.antigravity.companion.data.ThinkingLevel.HIGH, "xhigh"),
        )

        val g25Cfg = ProviderApiClient.buildGeminiThinkingConfig(
            "gemini-2.5-pro",
            com.antigravity.companion.data.ThinkingLevel.HIGH,
            "budget:24576",
        )
        assertNotNull(g25Cfg)
        assertEquals("24576", g25Cfg!!["thinkingBudget"]?.jsonPrimitive?.content)

        val claudeMax = ProviderApiClient.buildAnthropicThinkingSpec(
            "claude-sonnet-4-6",
            com.antigravity.companion.data.ThinkingLevel.HIGH,
            "max",
        )
        assertEquals("max", claudeMax.outputConfigObj?.get("effort")?.jsonPrimitive?.content)
        assertEquals(32768, claudeMax.maxTokens)

        val claudeBudget = ProviderApiClient.buildAnthropicThinkingSpec(
            "claude-sonnet-4-6",
            com.antigravity.companion.data.ThinkingLevel.HIGH,
            "budget:12288",
        )
        assertEquals("12288", claudeBudget.thinkingObj?.get("budget_tokens")?.jsonPrimitive?.content)
        assertTrue(claudeBudget.maxTokens > 12288)
    }

    @Test
    fun memoryCardCodecRoundTripsResolvesBidirectionalGraphAndMigratesLegacyMd() {
        val cardA = com.antigravity.companion.data.MemoryCard(
            id = "mem_moonflow_app",
            title = "Moonswell: Android App",
            category = com.antigravity.companion.data.MemoryCategory.PROJECT,
            tags = listOf("kotlin", "compose"),
            content = "Built with Material 3.\nRelated: [[mem_user_prefs|Preferences]]",
            linkedIds = listOf("mem_release_flow"),
            pinned = true,
            updatedAtMs = 1730000000000L,
        )
        val rawMd = com.antigravity.companion.data.MemoryCardCodec.serialize(cardA)
        val parsedA = com.antigravity.companion.data.MemoryCardCodec.parse(rawMd, fallbackId = "fallback")
        assertEquals("mem_moonflow_app", parsedA.id)
        assertEquals("Moonswell: Android App", parsedA.title)
        assertEquals(com.antigravity.companion.data.MemoryCategory.PROJECT, parsedA.category)
        assertEquals(listOf("kotlin", "compose"), parsedA.tags)
        assertTrue(parsedA.pinned)
        assertEquals(listOf("mem_release_flow"), parsedA.linkedIds)

        val wiki = com.antigravity.companion.data.MemoryCardCodec.extractWikiLinks(parsedA.content)
        assertEquals(listOf("mem_user_prefs"), wiki)

        val cardB = com.antigravity.companion.data.MemoryCard(
            id = "mem_user_prefs",
            title = "User Preferences",
            category = com.antigravity.companion.data.MemoryCategory.PREFERENCE,
            content = "Prefer concise Chinese.",
            pinned = false,
        )
        val cardC = com.antigravity.companion.data.MemoryCard(
            id = "mem_release_flow",
            title = "Release Flow",
            category = com.antigravity.companion.data.MemoryCategory.WORKFLOW,
            content = "Always run ./gradlew testDebugUnitTest first.",
            linkedIds = listOf("mem_moonflow_app"),
            pinned = false,
        )
        val (outgoing, backlinks) = com.antigravity.companion.data.MemoryCardCodec.resolveBidirectionalGraph(
            listOf(parsedA, cardB, cardC),
        )
        assertEquals(setOf("mem_release_flow", "mem_user_prefs"), outgoing["mem_moonflow_app"]?.toSet())
        assertEquals(listOf("mem_moonflow_app"), backlinks["mem_user_prefs"])
        assertEquals(listOf("mem_release_flow"), backlinks["mem_moonflow_app"])

        // Legacy MEMORY.md migration
        val legacyMd = """
            # Memory.md
            ## 用户偏好
            - 偏好深色模式与 Liquid Glass 质感
            ## 长期项目
            - Moonswell 多语言开源版本
        """.trimIndent()
        val migrated = com.antigravity.companion.data.MemoryCardCodec.splitLegacyMemoryMd(legacyMd)
        assertEquals(2, migrated.size)
        assertEquals(com.antigravity.companion.data.MemoryCategory.PREFERENCE, migrated[0].category)
        assertEquals(com.antigravity.companion.data.MemoryCategory.PROJECT, migrated[1].category)

        // Progressive prompt block injects pinned full body + unpinned compact index
        val promptBlock = com.antigravity.companion.data.WorkspaceDocsRepository.buildMemoryPromptBlock(
            listOf(parsedA, cardB, cardC),
            outgoing,
        )
        assertTrue(promptBlock.contains("Moonswell: Android App"))
        assertTrue(promptBlock.contains("Built with Material 3."))
        assertTrue(promptBlock.contains("[mem_user_prefs]"))
        assertTrue(promptBlock.contains("[mem_release_flow]"))
    }

    @Test
    fun localizedStringResourcesHaveCompleteKeyParityAcrossAllFourLocales() {
        val candidates = listOf(
            java.io.File("src/main/res"),
            java.io.File("app/src/main/res"),
        )
        val resDir = candidates.firstOrNull { it.isDirectory }
        assertNotNull("Could not locate app/src/main/res directory", resDir)

        val localeDirs = listOf("values", "values-zh-rCN", "values-ja", "values-ko")
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        val keySets = localeDirs.associateWith { dir ->
            val f = java.io.File(resDir!!, "$dir/strings.xml")
            assertTrue("Missing strings.xml in $dir", f.isFile)
            val keys = keyRegex.findAll(f.readText()).map { it.groupValues[1] }.toSet()
            assertTrue("Expected at least 150 string keys in $dir, got ${keys.size}", keys.size >= 150)
            keys
        }

        val baseline = keySets["values"]!!
        for (dir in localeDirs.drop(1)) {
            val actual = keySets[dir]!!
            val missing = baseline - actual
            val extra = actual - baseline
            assertTrue("Missing keys in $dir: $missing", missing.isEmpty())
            assertTrue("Extra keys in $dir: $extra", extra.isEmpty())
        }
    }

    @Test
    fun appLocaleManagerNormalizedTagMatchPreventsRedundantWrites() {
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("", com.antigravity.companion.data.AppLanguage.SYSTEM))
        assertFalse(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("en", com.antigravity.companion.data.AppLanguage.SYSTEM))
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("zh-Hans-CN", com.antigravity.companion.data.AppLanguage.ZH_CN))
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("zh-CN", com.antigravity.companion.data.AppLanguage.ZH_CN))
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("en-US", com.antigravity.companion.data.AppLanguage.EN))
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("ja-JP", com.antigravity.companion.data.AppLanguage.JA))
        assertTrue(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("ko-KR", com.antigravity.companion.data.AppLanguage.KO))
        assertFalse(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("ja", com.antigravity.companion.data.AppLanguage.KO))
        assertFalse(com.antigravity.companion.ui.i18n.AppLocaleManager.sameLocaleChoice("", com.antigravity.companion.data.AppLanguage.EN))
    }
}
