package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ToolAccess102Test {
    private val core = VaultRepository.defaultCoreMcpServer()
    private val vault = VaultSnapshot(mcpServers = listOf(core))
    private val session = ChatSession("chat", permissionTemplate = PermissionTemplate.ON_DEMAND, coreTools = vault.coreEnabled())

    private fun request(tool: String, args: String = "{}", pkg: String = "app", s: ChatSession = session,
                        source: String = "card", url: String = "https://model.example/v1") =
        ToolAccess.request(s, vault, WireToolCall("call", tool, args), source, url, pkg, false)

    @Test fun aRetryCannotRestoreAnOldPermissionOrBypassANewChallenge() {
        val screen = request("phone_ui_tree")
        val ask = ToolPermissionOutcome.ASK
        val deny = ToolPermissionOutcome.DENY
        val allow = ToolPermissionOutcome.ALLOW
        val key = ReplayScope("arguments", screen, 0, ask, "review-1", 17)
        assertTrue(key.permits(key.copy(),ask))
        assertFalse(key.permits(key,deny))
        assertFalse(key.permits(key.copy(cli = deny),allow))
        assertFalse(key.permits(key.copy(challenge = "review-2"),ask))
        assertFalse(key.permits(key.copy(epoch = 1),allow))
        assertFalse(key.permits(key.copy(page = 18),ask))
        assertFalse(key.permits(key.copy(request = screen.copy(readAfter = true)),allow))
        assertFalse(key.permits(key.copy(request = request("phone_ui_tree", s = session.copy(permissionRevision = 7))),ask))
        assertFalse(key.permits(key.copy(request = request("phone_ui_tree", pkg = "other")),ask))
        assertFalse(key.permits(key.copy(request = request("phone_ui_tree", source = "other")),ask))
        assertFalse(key.permits(key.copy(digest = "different"),ask))
        val direct = key.copy(cli = allow, challenge = null)
        assertFalse(direct.permits(key,ask))
        assertTrue(direct.permits(direct,ask))
    }

    @Test fun launchWaitsForAStableWindowAndPageBeforeRequestingApproval() {
        val gate = com.moonswell.app.system.LaunchTarget("test.notes")
        val first = com.moonswell.app.system.PhoneTarget("test.notes", 1, 40)
        val second = first.copy(page = 42)
        assertNull(gate.observe(first, 0))
        assertNull(gate.observe(first, 110))
        assertNull(gate.observe(first, 220))
        assertNull(gate.observe(second, 410))
        assertNull(gate.observe(second, 712))
        assertNull(gate.observe(null, 990))
        assertNull(gate.observe(second, 1_100))
        assertNull(gate.observe(second.copy(packageName = "other"), 1_400))
        assertNull(gate.observe(second.copy(window = 2), 1_800))
        assertNull(gate.observe(second, 2_100))
        assertNull(gate.observe(second, 2_540))
        assertEquals(second, gate.observe(second, 2_701))
    }

    @Test fun reconnectionRequiresPreviousAppAndInvalidatesQueuedProposals() {
        val c = TurnControl("a", ExecutionLimits())
        val before = c.proposalEpoch()
        assertTrue(c.valid(before))
        c.lastPhonePackage = "notes"
        c.pause(HoldReason.DISCONNECTED)
        val during = c.proposalEpoch()
        assertFalse(c.canResumePhone(false, "notes"))
        assertFalse(c.canResumePhone(true, "wrong"))
        assertFalse(c.canResumePhone(true, null))
        assertTrue(c.canResumePhone(true, "notes"))
        c.resume()
        assertFalse(c.valid(before))
        assertFalse(c.valid(during))
        assertTrue(c.valid(c.proposalEpoch()))
        c.stop()
        assertFalse(c.valid(c.proposalEpoch()))
    }

    @Test fun serviceLossRevokesOnlyDeviceGrants() {
        val read = request("phone_ui_tree").scope
        val launch = request("device_launch_app").scope
        val unrelated = request("memory_read").scope
        try {
            listOf(read, launch, unrelated).forEach(SessionGrants::grant)
            SessionGrants.clearPhoneGrants()
            assertFalse(SessionGrants.allows(read))
            assertFalse(SessionGrants.allows(launch))
            assertTrue(SessionGrants.allows(unrelated))
        } finally {
            SessionGrants.clear(session.id)
        }
    }

    @Test fun bothApprovalSurfacesNeutralizeLineBreaksAndDirectionOverrides() {
        val safe = com.moonswell.app.system.DeviceControlManager
        assertEquals("A Yes Pay", safe.reviewLine("A\r\nYes\u202ePay\u2066"))
        assertEquals("设置 内部", safe.reviewLine("\u2028设置\u2029内部"))
        assertEquals("Name…", safe.reviewLine("Name🌙 ABC", limit = 6))
        assertEquals("Label", safe.reviewLine("Label"))
    }

    @Test fun anAmbiguousAppNameDoesNotDefaultToTheFirstInstalledPackage() {
        val apps = listOf("Tide Notes" to "test.tide", "Tide Notes Pro" to "test.tidepro", "Talk" to "chat.mobile")
        val controller = com.moonswell.app.system.DeviceControlManager
        assertEquals("test.tide", controller.uniquePackage("Tide Notes", apps))
        assertEquals("test.tidepro", controller.uniquePackage("test.tidepro", apps))
        assertEquals("chat.mobile", controller.uniquePackage("talk", apps))
        assertNull(controller.uniquePackage("tide", apps))
        assertNull(controller.uniquePackage("Tide Notes", apps + ("Tide Notes" to "second.notes")))
        assertNull(controller.uniquePackage("", apps))
        assertNull(controller.uniquePackage("missing", apps))
    }

    @Test fun allNineOutcomesComposeInEveryMode() {
        for (mode in PermissionTemplate.entries) {
            val active = session.copy(permissionTemplate = mode)
            val req = request("phone_screenshot",s = active)
            for (app in ToolPermissionOutcome.entries) for (cli in ToolPermissionOutcome.entries) {
                val actual = ToolAccess.resolve(active, req, app != ToolPermissionOutcome.DENY,
                    app == ToolPermissionOutcome.ALLOW, cli)
                val expected = when {
                    app == ToolPermissionOutcome.DENY || cli == ToolPermissionOutcome.DENY -> ToolPermissionOutcome.DENY
                    cli == ToolPermissionOutcome.ASK -> ToolPermissionOutcome.ASK
                    mode == PermissionTemplate.FULL_ACCESS || app == ToolPermissionOutcome.ALLOW -> ToolPermissionOutcome.ALLOW
                    else -> ToolPermissionOutcome.ASK
                }
                assertEquals(expected, actual)
            }
        }
    }

    @Test fun controlsUseActionAndReceiverNotJustToolName() {
        fun outcome(tool: String, args: String = "{}", s: ChatSession = session) =
            ToolAccess.resolve(s, request(tool, args, s = s), true, false)
        assertEquals(ToolPermissionOutcome.ALLOW, outcome("phone_tap_text", """{"query":"下一页"}"""))
        for (query in listOf("下一页并提交", "Submit", "送信", "결제", "Delete")) {
            assertEquals(ToolPermissionOutcome.ASK, outcome("phone_tap_text", """{"query":"$query"}"""))
        }
        for (name in listOf("memory_read", "phone_ui_tree", "phone_screenshot", "web_search", "phone_tap", "future_action")) {
            assertEquals(ToolPermissionOutcome.ASK, outcome(name))
        }
        val strict = session.copy(permissionTemplate = PermissionTemplate.STRICT)
        assertEquals(ToolPermissionOutcome.ALLOW, outcome("ui_generative_render", s = strict))
        assertEquals(ToolPermissionOutcome.ASK, outcome("phone_wait", s = strict))
        assertEquals(ToolPermissionOutcome.ALLOW, outcome("phone_wait"))
        assertEquals(ToolPermissionOutcome.DENY, outcome("phone_wait", "oops"))
    }

    @Test fun neitherPrincipalCanBroadenOtherSide() {
        val full = session.copy(permissionTemplate = PermissionTemplate.FULL_ACCESS)
        val req = request("phone_type_text", """{"text":"value"}""", s = full)
        assertEquals(ToolPermissionOutcome.ALLOW, ToolAccess.resolve(full, req, true, false))
        assertEquals(ToolPermissionOutcome.ASK, ToolAccess.resolve(full, req, true, true, ToolPermissionOutcome.ASK))
        assertEquals(ToolPermissionOutcome.DENY, ToolAccess.resolve(full, req, true, true, ToolPermissionOutcome.DENY))
        assertEquals(ToolPermissionOutcome.DENY, ToolAccess.resolve(full, req, false, true))
        assertEquals(ToolPermissionOutcome.DENY, ToolAccess.resolve(full.copy(permissionRevision = 2), req, true, true))
        assertEquals(ToolPermissionOutcome.DENY, ToolAccess.resolve(full.copy(trashedAtMs = 1), req, true, true))
        assertEquals(ToolPermissionOutcome.DENY, ToolAccess.resolve(full.copy(toolPermissionOverrides =
            mapOf("phone_type_text" to ToolPermissionOverride.DENY)), req, true, true))
    }

    @Test fun grantRequiresSameScopeAndCanBeRevoked() {
        val scope = request("phone_screenshot").scope
        SessionGrants.grant(scope)
        try {
            assertTrue(SessionGrants.allows(scope))
            assertFalse(SessionGrants.allows(request("phone_screenshot", pkg = "else").scope))
            assertFalse(SessionGrants.allows(request("phone_screenshot", url = "https://model.example/other").scope))
            assertFalse(SessionGrants.allows(request("phone_screenshot", source = "other-card").scope))
            assertFalse(SessionGrants.allows(request("phone_screenshot", s = session.copy(id = "branch")).scope))
            assertFalse(SessionGrants.allows(request("phone_screenshot", s = session.copy(permissionRevision = 1)).scope))
            assertFalse(SessionGrants.allows(request("phone_ui_tree").scope))
            assertNotEquals(request("phone_tap_text", """{"query":"Buy"}""").scope,
                request("phone_tap_text", """{"query":"Send"}""").scope)
        } finally { SessionGrants.clear(session.id) }
        assertFalse(SessionGrants.allows(scope))
    }

    @Test fun thirdPartyServersAreExcludedFromRemoteDiscovery() {
        val remote = McpServerConfig("remote", "Mock", "https://dev.invalid",
            discoveredTools = listOf(McpToolInfo("read")))
        val all = vault.copy(mcpServers = listOf(core, remote))
        assertEquals(2, all.serversFor(session).size)
        assertEquals(listOf(core.id), all.serversFor(session, true).map { it.id })
        val sessionSubset = session.copy(coreTools = setOf("phone_wait", "phone_screenshot"))
        val narrowed = all.copy(mcpServers = listOf(core.copy(disabledTools = setOf("phone_screenshot"))))
        assertEquals(listOf("phone_wait"), narrowed.serversFor(sessionSubset, true).single().discoveredTools.map { it.name })
    }

    @Test fun unlimitedRemovesRoundCapButNotBudgetDeadlineOrStop() = runBlocking {
        val original = ExecutionLimits()
        assertEquals(24, original.roundLimit(false))
        assertEquals(28, original.roundLimit(true))
        val unlimited = ExecutionLimits(28, true, 1, 0.1)
        assertNull(unlimited.roundLimit(true))
        assertNull(unlimited.roundLimit(false))
        assertEquals(6, unlimited.roundLimit(true, child = true))
        var now = 0L
        val control = TurnControl("turn", unlimited) { now }
        control.beforeRequest(400)
        val old = control.epoch
        control.pause(HoldReason.USER)
        assertFalse(control.valid(old))
        control.resume()
        assertFalse(control.valid(old))
        assertTrue(control.valid(control.epoch))
        assertEquals("missing_price", runCatching { control.beforeRequest(401, hasPrice = false) }.exceptionOrNull()?.message)
        control.account(TurnUsageStats(costUsd = 0.1))
        assertEquals("budget", runCatching { control.beforeRequest(402) }.exceptionOrNull()?.message)
        now = 60_000_000_001
        assertEquals("time", runCatching { control.awaitReady() }.exceptionOrNull()?.message)
        control.stop()
        assertFalse(control.valid(control.epoch))
        assertTrue(runCatching { control.awaitReady() }.exceptionOrNull() is java.util.concurrent.CancellationException)
    }
}
