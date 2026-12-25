package com.moonswell.app

import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.VaultSnapshot
import com.moonswell.app.data.McpServerConfig
import com.moonswell.app.harness.SessionGrants
import com.moonswell.app.harness.ToolAccess
import com.moonswell.app.harness.WireToolCall
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.PermissionTemplate
import com.moonswell.app.data.ProviderType
import com.moonswell.app.data.ToolPermissionOverride
import com.moonswell.app.harness.ToolPermissionOutcome
import com.moonswell.app.harness.ToolPermissionPolicy
import com.moonswell.app.security.ReleasePrivacy
import com.moonswell.app.system.PhoneUseGuard
import org.junit.Assert.*
import org.junit.Test

class ReleasePrivacyTest {
    @Test fun sensitiveScreenReturnsOnlyHandoffMetadata() {
        val marker = "MF-QA-OTP-613804"
        for (label in listOf("验证码", "Verification code", "認証コード", "인증번호")) {
            val result = PhoneUseGuard.inspect("dev.moonswell.fixture", listOf(label, marker))
            assertTrue(result.isSensitive)
            val payload = PhoneUseGuard.handoffPayload(result)
            assertEquals(setOf("status", "sensitive_screen", "category"), payload.keys)
            assertFalse(payload.toString().contains(marker))
        }
        assertFalse(PhoneUseGuard.inspect("dev.moonswell.fixture", listOf("Weather forecast")).isSensitive)
    }

    @Test fun fullAutoCoversRoutinePhoneUseInPrimarySession() {
        val routineTools = listOf(
            "device_launch_app", "phone_ui_tree", "phone_screenshot", "phone_tap_text",
            "phone_tap", "phone_swipe", "phone_type_text", "phone_global_action",
            "phone_wait", "phone_request_user_handoff",
        )
        for (name in routineTools) {
            assertTrue(ReleasePrivacy.protectedTool(name))
            for (template in PermissionTemplate.entries) {
                val policy = ToolPermissionPolicy.evaluate(template, name, emptySet())
                val automatic = ToolPermissionPolicy.usesAutomaticPhoneUse(template, name, subSessionDepth = 0)
                val expected = if (template == PermissionTemplate.TURBO) ToolPermissionOutcome.ALLOW else ToolPermissionOutcome.ASK
                assertEquals(name, expected, ToolPermissionPolicy.forRecipient(policy, true, false, null, automatic))
            }
            assertFalse(ToolPermissionPolicy.usesAutomaticPhoneUse(PermissionTemplate.TURBO, name, subSessionDepth = 1))
        }

        for (name in listOf("mcp__example__write", "gallery_search_media", "web_fetch_page", "phone_future_tool")) {
            assertTrue(ReleasePrivacy.protectedTool(name))
            assertFalse(ToolPermissionPolicy.usesAutomaticPhoneUse(PermissionTemplate.TURBO, name, subSessionDepth = 0))
            assertEquals(
                ToolPermissionOutcome.ASK,
                ToolPermissionPolicy.forRecipient(ToolPermissionOutcome.ALLOW, true, false, null),
            )
        }
    }

    @Test fun fullAutoPreservesExplicitRestrictionsAndSensitiveScreenDecision() {
        val name = "phone_type_text"
        for ((override, expected) in listOf(
            ToolPermissionOverride.ASK to ToolPermissionOutcome.ASK,
            ToolPermissionOverride.DENY to ToolPermissionOutcome.DENY,
        )) {
            val base = ToolPermissionPolicy.evaluate(PermissionTemplate.TURBO, name, emptySet(), mapOf(name to override))
            assertEquals(expected, ToolPermissionPolicy.forRecipient(base, true, true, override, automaticPhoneUse = true))
        }
        val sensitive = ToolPermissionPolicy.evaluate(
            PermissionTemplate.TURBO, name, setOf(name),
            overrides = mapOf(name to ToolPermissionOverride.ALLOW),
            forceAskForSensitiveScreen = true,
        )
        assertEquals(
            ToolPermissionOutcome.ASK,
            ToolPermissionPolicy.forRecipient(sensitive, true, true, null, automaticPhoneUse = true),
        )
    }

    @Test fun apiKeyCanOnlyBeReusedAtTheSameModelEndpoint() {
        val card = ApiKeyCard(
            id = "test-card",
            label = "Test",
            provider = ProviderType.OPENAI,
            baseUrl = "https://example.test/v1",
            encryptedApiKey = "encrypted-placeholder",
            keyHint = "••••",
        )
        assertEquals(card.encryptedApiKey, card.reusableEncryptedKey(ProviderType.OPENAI, " https://example.test/v1/ "))
        assertNull(card.reusableEncryptedKey(ProviderType.OPENAI, "https://example.test/v1/responses"))
        assertNull(card.reusableEncryptedKey(ProviderType.ANTHROPIC, card.baseUrl))
        assertNull(card.copy(encryptedApiKey = "").reusableEncryptedKey(card.provider, card.baseUrl))
        val defaultCard = card.copy(baseUrl = ProviderType.OPENAI.defaultBaseUrl)
        assertEquals(card.encryptedApiKey, defaultCard.reusableEncryptedKey(ProviderType.OPENAI, " "))
    }

    @Test fun grantIsBoundToToolConversationAndBothRecipients() {
        fun request(session: String = "test-chat", model: String = "https://model.example/v1",
                    tool: String = "mcp__demo__tool", target: String = "https://tool.example/v1") =
            ToolAccess.request(ChatSession(id = session),
                VaultSnapshot(mcpServers = listOf(McpServerConfig("demo", "test", target))),
                WireToolCall("call", tool, "{}"), "card", model, null, false).scope
        SessionGrants.grant(request())
        try {
            assertTrue(SessionGrants.allows(request()))
            assertFalse(SessionGrants.allows(request(session = "other-chat")))
            assertFalse(SessionGrants.allows(request(model = "https://else.example/v1")))
            assertFalse(SessionGrants.allows(request(target = "https://else.example/v1")))
            assertFalse(SessionGrants.allows(request(tool = "phone_screenshot")))
        } finally {
            SessionGrants.clear("test-chat")
        }
    }

    @Test fun termuxOnlyLaunchesValidatedPackageArgumentsEvenForOldArchives() {
        val archive = com.moonswell.app.data.ManagedMcpArchive(
            id = "demo", repoFullName = "demo/example", repoUrl = "https://github.com/demo/example",
            displayName = "Example", localArchiveDir = "demo", runtime = com.moonswell.app.data.McpArchiveRuntime.NODE_STDIO,
            stdioCommand = "npx -y @demo/example", termuxBridgeCommand = "old command text",
        )
        val installer = com.moonswell.app.harness.GitHubMcpInstaller
        assertEquals(listOf("-y", "mcp-proxy", "--port", "8787", "--", "npx", "-y", "@demo/example"), installer.termuxArguments(archive))
        assertNull(installer.termuxArguments(archive.copy(stdioCommand = "npx -y two names")))
        assertNull(installer.termuxArguments(archive.copy(stdioCommand = "npx -y ../example")))
    }

    @Test fun transportAndBackupRulesCoverSupportedAndroidVersions() {
        val manifestDir = listOf(java.io.File("src/main"), java.io.File("app/src/main")).first { it.isDirectory }
        fun document(name: String) = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            .newDocumentBuilder().parse(java.io.File(manifestDir, name))
        val network = document("res/xml/network_security_config.xml")
        val base = network.getElementsByTagName("base-config").item(0) as org.w3c.dom.Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val domains = network.getElementsByTagName("domain")
        assertEquals(setOf("localhost", "127.0.0.1"), (0 until domains.length).map { domains.item(it).textContent }.toSet())
        for (i in 0 until domains.length) assertEquals("false", (domains.item(i) as org.w3c.dom.Element).getAttribute("includeSubdomains"))
        val application = document("AndroidManifest.xml").getElementsByTagName("application").item(0) as org.w3c.dom.Element
        assertEquals("false", application.getAttribute("android:allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.getAttribute("android:dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttribute("android:fullBackupContent"))
        val rules = document("res/xml/data_extraction_rules.xml")
        val expected = setOf("root", "file", "sharedpref", "database", "external", "device_root", "device_file", "device_sharedpref", "device_database")
        for (group in listOf(document("res/xml/backup_rules.xml").documentElement,
            rules.getElementsByTagName("cloud-backup").item(0), rules.getElementsByTagName("device-transfer").item(0))) {
            val excludes = (group as org.w3c.dom.Element).getElementsByTagName("exclude")
            val covered = (0 until excludes.length).map { excludes.item(it) as org.w3c.dom.Element }
            assertEquals(expected, covered.filter { it.getAttribute("path") == "." }.map { it.getAttribute("domain") }.toSet())
        }
    }

    @Test fun recipientLabelOmitsEmbeddedCredentialsAndQuery() {
        assertEquals("https://example.org:9010", ReleasePrivacy.recipient("https://user:demo@example.org:9010/v1?token=demo"))
    }
}
