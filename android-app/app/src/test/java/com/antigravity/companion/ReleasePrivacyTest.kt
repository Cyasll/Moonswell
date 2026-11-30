package com.antigravity.companion

import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.harness.ToolPermissionOutcome
import com.antigravity.companion.harness.ToolPermissionPolicy
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.system.PhoneUseGuard
import org.junit.Assert.*
import org.junit.Test

class ReleasePrivacyTest {
    @Test fun sensitiveScreenReturnsOnlyHandoffMetadata() {
        val marker = "MF-QA-OTP-613804"
        for (label in listOf("验证码", "Verification code", "認証コード", "인증번호")) {
            val result = PhoneUseGuard.inspect("dev.moonflow.fixture", listOf(label, marker))
            assertTrue(result.isSensitive)
            val payload = PhoneUseGuard.handoffPayload(result)
            assertEquals(setOf("status", "sensitive_screen", "category"), payload.keys)
            assertFalse(payload.toString().contains(marker))
        }
        assertFalse(PhoneUseGuard.inspect("dev.moonflow.fixture", listOf("Weather forecast")).isSensitive)
    }

    @Test fun screenAccessRequiresSeparateConsentInEveryPolicy() {
        for (name in listOf("phone_ui_tree", "phone_wait", "phone_screenshot", "device_launch_app")) {
            assertTrue(ReleasePrivacy.protectedTool(name))
            for (template in PermissionTemplate.entries) {
                val base = ToolPermissionPolicy.evaluate(template, name, setOf(name))
                assertEquals(ToolPermissionOutcome.ASK, ToolPermissionPolicy.forRecipient(base, true, false, null))
                assertEquals(ToolPermissionOutcome.ALLOW, ToolPermissionPolicy.forRecipient(base, true, true, null))
                assertEquals(ToolPermissionOutcome.DENY, ToolPermissionPolicy.forRecipient(ToolPermissionOutcome.DENY, true, true, ToolPermissionOverride.DENY))
            }
        }
    }

    @Test fun grantIsBoundToToolConversationAndBothRecipients() {
        ReleasePrivacy.allowTool("test-chat", "https://model.example/v1", "mcp__tool", "https://tool.example/v1")
        assertTrue(ReleasePrivacy.hasToolGrant("test-chat", "https://model.example/v1", "mcp__tool", "https://tool.example/v1"))
        assertFalse(ReleasePrivacy.hasToolGrant("other-chat", "https://model.example/v1", "mcp__tool", "https://tool.example/v1"))
        assertFalse(ReleasePrivacy.hasToolGrant("test-chat", "https://else.example/v1", "mcp__tool", "https://tool.example/v1"))
        assertFalse(ReleasePrivacy.hasToolGrant("test-chat", "https://model.example/v1", "mcp__tool", "https://else.example/v1"))
        assertFalse(ReleasePrivacy.hasToolGrant("test-chat", "https://model.example/v1", "phone_screenshot", "https://tool.example/v1"))
    }

    @Test fun termuxOnlyLaunchesValidatedPackageArgumentsEvenForOldArchives() {
        val archive = com.antigravity.companion.data.ManagedMcpArchive(
            id = "demo", repoFullName = "demo/example", repoUrl = "https://github.com/demo/example",
            displayName = "Example", localArchiveDir = "demo", runtime = com.antigravity.companion.data.McpArchiveRuntime.NODE_STDIO,
            stdioCommand = "npx -y @demo/example", termuxBridgeCommand = "old command text",
        )
        val installer = com.antigravity.companion.harness.GitHubMcpInstaller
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
