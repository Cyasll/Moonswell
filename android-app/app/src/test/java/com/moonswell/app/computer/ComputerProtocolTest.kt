package com.moonswell.app.computer

import com.moonswell.app.data.Billing
import com.moonswell.app.harness.ToolPermissionOutcome
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ComputerProtocolTest {
    private fun status(login: String = "chatgpt", isolated: Boolean = true, quota: Int? = null) = buildJsonObject {
        put("harness","codex")
        put("login",login)
        put("account","opaque")
        put("isolated",isolated)
        put("tools",true)
        quota?.let { put("remainingPercent",it) }
    }
    private val models = codec.parseToJsonElement("""
        {"defaultModel":"m","models":[{"id":"m","reasoning":["low","high"],"defaultReasoning":"low","tools":true}]}
    """).jsonObject
    private val binding = TurnBinding("bridge","pair","phone","generation","account","session","branch","thread","turn")
    private fun address(text: String) = ComputerAddress("b","Lab",text,"A".repeat(200))

    @Test fun rejectPublicOrAmbiguousEndpointsAndExpiredTicketsBeforeDialing() {
        val valid = "wss://192.168.1.2:7345/moonswell/v1"
        assertEquals(7345,address(valid).validate(false).port)
        val bad = listOf(valid.replace("wss","ws"),valid+"?ticket=abc",valid+"#id",valid+"/../v1",
            valid.replace("192.","user@192."),valid.replace("192.168.1.2","example.com"),
            valid.replace("192.168.1.2","169.254.169.254"),valid.replace("192.168.1.2","10.0.0.256"),
            valid.replace("192.168.1.2","172.32.0.1"),valid.replace("192.168.1.2","127.0.0.1"))
        bad.forEach { assertThrows(LinkError::class.java) { address(it).validate(false) } }
        assertNotNull(address(bad.last()).validate(true))
        val ticket = PairingTicket(1,address(valid),"X".repeat(45),10_000L)
        ticket.checkTime(9_900L)
        assertThrows(LinkError::class.java) { ticket.checkTime(10_000L) }
        assertFalse(ticket.toString().contains(ticket.ticket))
        assertEquals(9,ticket.code().length)
        assertNotEquals(ticket.code(),PairingTicket(1,address(valid),"Y".repeat(45),10_000L).code())
        assertThrows(LinkError::class.java) { address(valid).identity() }
    }

    @Test fun acceptOnlyScopedEventsAndOrderedResumptions() {
        val fields = binding.fields()
        assertTrue(binding.accepts(fields))
        for (key in fields.keys) {
            assertFalse(binding.accepts(JsonObject(fields - key)))
            assertFalse(binding.accepts(JsonObject(fields + (key to JsonPrimitive("another")))))
        }
        val cursor = SequenceCursor()
        assertEquals(Delivery.ACCEPT,cursor.delivery(1))
        assertEquals(Delivery.GAP,cursor.delivery(2))
        assertThrows(LinkError::class.java) { cursor.complete(2) }
        cursor.complete(1)
        assertEquals(Delivery.REPEAT,cursor.delivery(1))
        assertEquals(Delivery.ACCEPT,cursor.delivery(2))
        assertThrows(LinkError::class.java) { cursor.delivery(0) }
    }

    @Test fun billingAndLoginCannotSwitchInPlace() {
        val chat = CodexAdapter.profile(status(),models,5L)
        val pay = CodexAdapter.profile(status("apiKey"),models,5L)
        assertEquals(Billing.SUBSCRIPTION,chat.login.billing)
        assertEquals(Billing.API,pay.login.billing)
        assertThrows(LinkError::class.java) { pay.check(chat.identity,"m") }
        assertThrows(LinkError::class.java) { chat.check(chat.identity,"gone") }
        assertEquals(LinkProblem.AUTH,CodexAdapter.profile(status("signedOut"),models,0).issue)
        assertEquals(LinkProblem.AUTH,CodexAdapter.profile(status("mystery"),models,0).issue)
        assertEquals(LinkProblem.ISOLATION,CodexAdapter.profile(status(isolated=false),models,0).issue)
        assertEquals(LinkProblem.QUOTA,CodexAdapter.profile(status(quota=0),models,0).issue)
        assertEquals(LinkProblem.EMPTY,CodexAdapter.profile(status(),emptyBody,0).issue)
        assertNull(chat.quotaRemaining)
        assertFalse(chat.forks)
        assertFalse(chat.models.first().images)
    }

    @Test fun capabilitiesAndWireLevelsComeOnlyFromTheBoundHarness() {
        val profile = CodexAdapter.profile(status(),models,0)
        val model = profile.check(profile.identity,"m")
        assertEquals(listOf("low","high"),model.tiers().map { it.wireValue })
        assertEquals("high",CodexAdapter.input(model,"high").str("reasoning"))
        assertEquals("low",CodexAdapter.input(model,"invented").str("reasoning"))
        assertEquals(ToolPermissionOutcome.ASK,cliPermission("ask"))
        assertEquals(ToolPermissionOutcome.ALLOW,cliPermission("allow"))
        listOf(null,"ALLOW","deny","other").forEach { assertEquals(ToolPermissionOutcome.DENY,cliPermission(it)) }
        assertSame(CodexAdapter,MobileAdapters.forKind(HarnessKind.CODEX))
        listOf(HarnessKind.CLAUDE_CODE,HarnessKind.ANTIGRAVITY).forEach {
            assertThrows(LinkError::class.java) { MobileAdapters.forKind(it) }
        }
    }
}
