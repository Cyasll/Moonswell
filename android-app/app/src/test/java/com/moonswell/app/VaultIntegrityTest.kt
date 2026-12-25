package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.security.KeystoreCrypto
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors

class VaultIntegrityTest {
    @get:Rule val temp = TemporaryFolder()
    private val file get() = File(temp.root, "vault.json")
    private fun repo(encrypt: (String) -> String = { "enc_v1:test:sealed" }) =
        VaultRepository(file, { PermissionTemplate.STRICT }, encrypt)

    @Test fun upgradePreservesSealedCredentialsAndCoreToolSettings() {
        val oldCore = VaultRepository.defaultCoreMcpServer().copy(
            id = "moonflow_core",
            url = "local://moonflow-core-mcp",
            enabled = false,
            disabledTools = setOf("web_search"),
        )
        val legacy = VaultSnapshot(mcpServers = listOf(oldCore), webSearchApiKeyEncrypted = "enc_v1:test:sealed")
        file.writeText(Json.encodeToString(VaultSnapshot.serializer(), legacy))
        val vault = repo { error("Already sealed credentials must remain readable") }
        val state = vault.state.value
        assertEquals("enc_v1:test:sealed", state.webSearchApiKeyEncrypted)
        assertFalse(KeystoreCrypto.needsEncryption("enc_v2:test:sealed"))
        val core = state.mcpServers.single()
        assertEquals("moonswell_core", core.id)
        assertEquals("local://moonswell-core-mcp", core.url)
        assertFalse(core.enabled)
        assertEquals(setOf("web_search"), core.disabledTools)
    }

    @Test fun lateOrEmptyDiscoveryCannotReplaceExistingModels() {
        var serial = 0
        val vault = repo { "enc_v1:test:fixture_${++serial}" }
        fun card(id: String?, key: String) = vault.addOrUpdateApiCard(
            id, "Test", ProviderType.OPENAI, "", key, null, true, "manual",
        )!!
        val original = card(null, "fixture")
        assertTrue(vault.updateCardModels(original.id, listOf("one", "manual", "", "one"), original))
        assertFalse(vault.updateCardModels(original.id, listOf(" "), original))
        assertEquals(listOf("one", "manual"), vault.state.value.apiCards.single().availableModels)
        assertEquals("manual", vault.state.value.apiCards.single().selectedModelId)
        val current = card(original.id, "new-fixture")
        val before = vault.state.value
        assertFalse(vault.updateCardModels(current.id, listOf("stale"), original))
        assertEquals(before, vault.state.value)
        vault.deleteApiCard(current.id)
        assertFalse(vault.updateCardModels(current.id, listOf("late"), current))
        assertTrue(vault.state.value.apiCards.isEmpty())
    }

    @Test fun oldCursorStylesKeepTheirSelection() {
        assertEquals("moonswell_crest", PhoneCursorStyle.fromId("moonflow_crest").id)
        assertEquals("moonswell_droplet", PhoneCursorStyle.fromId("moonflow_droplet").id)
    }

    @Test fun missingKeystoreNeverReturnsPlaintext() {
        assertThrows(KeystoreCrypto.EncryptionUnavailable::class.java) { KeystoreCrypto.encrypt("fixture-only") }
    }

    @Test fun accountReplacementInvalidatesAllAffectedScopesWithoutDependingOnUrl() {
        var serial = 0
        val vault = repo { "enc_v1:test:fixture_${++serial}" }
        fun card(id: String?, label: String, token: String?) = vault.addOrUpdateApiCard(
            id, label, ProviderType.OPENAI, "", token, null, true, "mock",
        )!!
        val first = card(null, "A", "fixture")
        val active = vault.state.value.activeSession!!
        assertTrue(vault.setMode(active.id, PermissionTemplate.FULL_ACCESS, confirmed = true))
        val granted = vault.state.value.activeSession!!
        val key = com.moonswell.app.security.ReleasePrivacy.endpointKey(first)
        val renamed = card(first.id, "B", null)
        assertEquals(key, com.moonswell.app.security.ReleasePrivacy.endpointKey(renamed))
        vault.updateCardModels(first.id, listOf("mock", "mock-2"))
        assertEquals(granted.permissionRevision, vault.state.value.activeSession!!.permissionRevision)
        val replaced = card(first.id, "B", "fixture2")
        val after = vault.state.value.activeSession!!
        assertNotEquals(key, com.moonswell.app.security.ReleasePrivacy.endpointKey(replaced))
        assertTrue(after.permissionRevision > granted.permissionRevision)
        assertEquals(PermissionTemplate.STRICT, after.permissionTemplate)
        assertEquals(replaced.id, after.boundCardId)
        assertTrue(vault.setMode(active.id, PermissionTemplate.FULL_ACCESS, confirmed = true))
        vault.deleteApiCard(first.id)
        assertEquals(PermissionTemplate.STRICT, vault.state.value.activeSession!!.permissionTemplate)
    }

    @Test fun changedExternalDestinationDropsDiscoveryAndRequiresNewApproval() {
        val vault = repo()
        val server = vault.addOrUpdateMcpServer(null, "demo", "https://fixture.local/", "test")!!
        val original = McpToolInfo("lookup")
        assertTrue(vault.updateMcpDiscovery(server, listOf(original)))
        vault.toggleMcpServer(server.id, true)
        val session = vault.state.value.activeSession!!
        vault.setMode(session.id, PermissionTemplate.FULL_ACCESS, confirmed = true)
        val start = vault.state.value.activeSession!!
        assertTrue(vault.updateMcpDiscovery(server, listOf(original)))
        assertEquals(start.permissionRevision, vault.state.value.activeSession!!.permissionRevision)
        val next = vault.addOrUpdateMcpServer(server.id, "renamed", "https://changed.local/", null)!!
        assertFalse(next.enabled)
        assertTrue(next.encryptedBearerToken.isBlank())
        assertTrue(next.discoveredTools.isEmpty())
        assertFalse(vault.updateMcpDiscovery(server, listOf(original)))
        assertFalse(vault.updateMcpDiscovery(server, null))
        assertEquals(next, vault.state.value.mcpServers.single { it.id == server.id })
        assertTrue(vault.state.value.activeSession!!.permissionRevision > start.permissionRevision)
        assertEquals(PermissionTemplate.STRICT, vault.state.value.activeSession!!.permissionTemplate)
        assertNull(vault.addOrUpdateMcpServer(VaultRepository.BUILTIN_CORE_MCP_ID, "fake", next.url, null))
    }

    @Test fun failedDiscoveryKeepsToolsAndTimeAndIgnoresReplacedCredentials() {
        val vault = repo { value -> "enc_v1:test:$value" }
        val server = vault.addOrUpdateMcpServer(null, "demo", "https://fixture.local/", "demo")!!
        val tools = listOf(McpToolInfo("lookup"))
        fun current() = vault.state.value.mcpServers.single { it.id == server.id }
        assertTrue(vault.updateMcpDiscovery(server, tools))
        val success = current()
        assertNotNull(success.lastSyncMs)
        assertTrue(vault.updateMcpDiscovery(server, null))
        assertEquals(success.copy(lastError = "sync"), current())
        assertTrue(vault.updateMcpDiscovery(server, tools))
        assertNull(current().lastError)
        val replaced = vault.addOrUpdateMcpServer(server.id, "demo", server.url, "other")!!
        assertFalse(vault.updateMcpDiscovery(server, tools))
        assertEquals(replaced, current())
        vault.deleteMcpServer(server.id)
        assertFalse(vault.updateMcpDiscovery(replaced, null))
    }

    @Test fun globalRevokeDowngradesFullAccessAcrossInactiveChatsAndExpiresSessionGrants() {
        val vault = repo()
        val old = vault.state.value.activeSession!!
        assertTrue(vault.setMode(old.id, PermissionTemplate.FULL_ACCESS, confirmed = true))
        val enabled = vault.state.value.activeSession!!
        val request = com.moonswell.app.harness.ToolAccess.request(enabled, vault.state.value,
            com.moonswell.app.harness.WireToolCall("c", "phone_ui_tree", "{}"), "card", "https://test.local", "app", false)
        com.moonswell.app.harness.SessionGrants.grant(request.scope)
        vault.createNewSession()
        vault.revokeSessionAccess()
        val retired = vault.state.value.sessions.single { it.id == old.id }
        assertEquals(PermissionTemplate.STRICT, retired.permissionTemplate)
        assertTrue(retired.permissionRevision > enabled.permissionRevision)
        assertFalse(com.moonswell.app.harness.SessionGrants.allows(request.scope))
    }

    @Test fun failedEncryptionPreservesCardTokenAndSearchCredentials() {
        var available = true
        val vault = repo { if (available) "enc_v1:test:fixture" else throw KeystoreCrypto.EncryptionUnavailable(Exception()) }
        fun card(id: String?) = vault.addOrUpdateApiCard(id, "Local", ProviderType.OPENAI, "", "fixture-only", null, true, "mock")
        val original = requireNotNull(card(null))
        val remote = requireNotNull(vault.addOrUpdateMcpServer(null, "fixture", "http://localhost", "fixture-only"))
        assertTrue(vault.updateWebSearchConfig("brave", "fixture-only"))
        val saved = file.readText()
        available = false
        assertNull(card(original.id))
        assertNull(vault.addOrUpdateMcpServer(remote.id, "new", "http://localhost", "replacement"))
        assertFalse(vault.updateWebSearchConfig("tavily", "replacement"))
        assertEquals(saved, file.readText())
        assertEquals(original, vault.state.value.activeCard)
    }

    @Test fun migrationNeverCopiesLegacySecretsToBackupAndCanRetry() {
        val old = """{"apiCards":[{"id":"a","label":"old","provider":"OPENAI","encryptedApiKey":"old-fixture","keyHint":"hint"}],"mcpServers":[{"id":"m","name":"m","url":"http://localhost","encryptedBearerToken":"old-token"}],"webSearchApiKeyEncrypted":"old-search"}"""
        file.writeText(old)
        var unlocked = false
        val vault = repo { if (unlocked) "enc_v1:test:sealed" else throw KeystoreCrypto.EncryptionUnavailable(Exception()) }
        assertEquals(old, file.readText())
        val session = vault.state.value.activeSession!!
        assertFalse(vault.updateSession(session.id) { it.copy(title = "blocked") })
        assertEquals(old, file.readText())
        unlocked = true
        assertTrue(vault.updateSession(session.id) { it.copy(title = "recovered") })
        for (generation in listOf(file, File(file.parentFile, file.name + ".previous"))) {
            val text = generation.readText()
            for (plain in listOf("old-fixture", "old-token", "old-search")) assertFalse(text.contains(plain))
            assertTrue(text.contains("enc_v1:"))
        }
        assertEquals("recovered", repo().state.value.activeSession!!.title)
    }

    @Test fun corruptPrimaryRecoversPreviousAndUnreadableGenerationsArePreserved() {
        val vault = repo()
        val sid = vault.state.value.activeSession!!.id
        vault.renameSession(sid, "first")
        vault.renameSession(sid, "second")
        file.writeText("{")
        assertEquals("first", repo().state.value.activeSession!!.title)
        File(file.parentFile, file.name + ".previous").writeText("unreadable")
        val broken = repo()
        assertFalse(broken.updateSession(sid) { it.copy(title = "replacement") })
        assertEquals("{", file.readText())
    }

    @Test fun editingCredentialsRetainsModelsDiscoveredAtTheSameEndpoint() {
        val vault = repo()
        val original = vault.addOrUpdateApiCard(null, "Local", ProviderType.OPENAI, "http://localhost/v1", "fixture", null, true, "mock")!!
        vault.updateCardModels(original.id, listOf("mock", "second"))
        val updated = vault.addOrUpdateApiCard(original.id, "Renamed", ProviderType.OPENAI, original.baseUrl, "local-test-placeholder", null, true, "mock")!!
        assertEquals(listOf("mock", "second"), updated.availableModels)
        val renamed = vault.addOrUpdateApiCard(original.id, "Renamed again", ProviderType.OPENAI, original.baseUrl, null, null, true, "mock")!!
        assertEquals(updated.encryptedApiKey, renamed.encryptedApiKey)
        assertEquals(updated.availableModels, renamed.availableModels)

        val beforeEdit = file.readText()
        assertNull(vault.addOrUpdateApiCard(original.id, "Other", ProviderType.OPENAI, "http://localhost/other", null, null, true, "mock"))
        assertEquals(beforeEdit, file.readText())
        assertEquals(renamed, vault.state.value.activeCard)
        val other = vault.addOrUpdateApiCard(original.id, "Other", ProviderType.OPENAI, "http://localhost/other", "new-fixture", null, true, "mock")!!
        assertFalse("second" in other.availableModels)
        assertTrue(other.encryptedApiKey.isNotBlank())
        assertNotEquals(updated.keyHint, other.keyHint)
    }

    @Test fun failedWriteDoesNotPublishAndConcurrentChangesSurviveRestart() {
        val vault = repo()
        val id = vault.state.value.activeSession!!.id
        val backup = File(temp.root, "vault.json.previous")
        backup.mkdir()
        assertFalse(vault.updateSession(id) { it.copy(title = "unsaved") })
        assertNotEquals("unsaved", vault.state.value.activeSession!!.title)
        assertTrue(backup.delete())
        val pool = Executors.newFixedThreadPool(4)
        try {
            val writes = (1..20).map { n -> pool.submit<Boolean> {
                vault.updateSession(id) { it.copy(tags = it.tags + "tag$n") }
            } }
            assertTrue(writes.all { it.get() })
        } finally { pool.shutdownNow() }
        val saved = Json.decodeFromString<VaultSnapshot>(file.readText())
        assertEquals((1..20).map { "tag$it" }.toSet(), saved.activeSession!!.tags.toSet())
        assertEquals(saved.activeSession, vault.state.value.activeSession)
    }
}
