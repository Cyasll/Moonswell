package com.moonswell.app.computer

import com.moonswell.app.data.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ComputerTurnTest {
    private val user = ChatMessage("q",MessageRole.USER,content="approved text",recipientId="peer")
    private val answer = ChatMessage("a",MessageRole.ASSISTANT,content="shared answer",
        recipientId="peer",computerThread="old",computerCursor="at1",thinking="hidden")
    private val chat = ChatSession("s", remoteDeviceId="peer",remoteThreadId="old",messages=listOf(user,answer))

    @Test fun datedForkUsesAnExactCursorInsteadOfTheTip() {
        assertEquals("session.resume",sessionPlan(chat,true).method)
        val fork = sessionPlan(chat.copy(remoteThreadId=null),true)
        assertEquals("session.fork",fork.method)
        assertEquals("at1",fork.options.str("after"))
        val fresh = sessionPlan(chat.copy(remoteThreadId=null),false)
        assertEquals("session.create",fresh.method)
        assertTrue(fresh.options.toString().contains("shared answer"))
        assertFalse(fresh.options.toString().contains("hidden"))
        assertEquals("session.create",sessionPlan(chat.copy(remotePendingTurn="verify"),true).method)
        val edited = chat.copy(messages = listOf(user,answer,user.copy(id="q2",content="dropped"))).prefixBefore("q2",SessionDraft())!!
        assertEquals(fork,sessionPlan(edited,true))
        assertFalse(sessionPlan(edited,false).options.toString().contains("dropped"))
    }

    @Test fun theRemoteOfferCannotAdvertiseThirdPartyServicesOrChildren() {
        val core = VaultRepository.defaultCoreMcpServer()
        val thirdParty = core.copy(id = "outside",isBuiltIn=false,encryptedBearerToken="secret")
        val snapshot = VaultSnapshot(mcpServers=listOf(core,thirdParty))
        val session = chat.copy(coreTools=setOf("phone_ui_tree","device_status","subsession_spawn"))
        val offered = coreOffer(snapshot,session,true)
        assertEquals(setOf("phone_ui_tree","device_status"),offered.map { it.name }.toSet())
        assertFalse(offered.offer().toString().contains("secret"))
        assertTrue(coreOffer(snapshot,session,false).isEmpty())
        assertTrue(coreOffer(snapshot,session.copy(remoteDeviceId=null),true).isEmpty())
        val restricted = snapshot.copy(mcpServers=listOf(core.copy(disabledTools=setOf("phone_ui_tree"))))
        assertEquals("device_status",coreOffer(restricted,session,true).single().name)
    }

    @Test fun textOnlyModelsCannotRequestScreensOrGalleryThumbnails() {
        val snapshot = VaultSnapshot(mcpServers = listOf(VaultRepository.defaultCoreMcpServer()))
        val session = chat.copy(coreTools = snapshot.coreEnabled())
        val text = coreOffer(snapshot, session, enabled = true, images = false).map { it.name }.toSet()
        val visual = coreOffer(snapshot, session, enabled = true, images = true).map { it.name }.toSet()
        assertEquals(setOf("phone_screenshot", "gallery_inspect_media"), visual - text)
        assertTrue("phone_ui_tree" in text && "gallery_search_media" in text)
    }

    @Test fun remoteActionsCannotIncludeScreenDataEvenInFullAccess() {
        val core = VaultRepository.defaultCoreMcpServer()
        val snapshot = VaultSnapshot(mcpServers = listOf(core))
        val remote = chat.copy(coreTools = snapshot.coreEnabled(), permissionTemplate = PermissionTemplate.FULL_ACCESS)
        val offer = coreOffer(snapshot, remote, true)
        val names = offer.mapTo(mutableSetOf()) { it.name }
        assertTrue("phone_ui_tree" in names)
        assertFalse(offer.offer().toString().contains("include_ui_after"))
        assertFalse(mayOfferInlineUi(remote = true, offersRead = true))
        val inline = core.discoveredTools.filter { "include_ui_after" in it.inputSchemaJson }
        assertEquals(6, inline.size)
        inline.forEach { tool ->
            val schema = Json.parseToJsonElement(offer.single { it.name == tool.name }.parametersSchemaJson).jsonObject
            val previous = Json.parseToJsonElement(tool.inputSchemaJson).jsonObject
            assertEquals(previous["required"], schema["required"])
            assertEquals(previous.getValue("properties").jsonObject - "include_ui_after", schema["properties"])
            fun event(read: JsonPrimitive) = buildJsonObject {
                put("tool", tool.name)
                put("call", "c")
                putJsonObject("arguments") { put("include_ui_after", read) }
            }
            assertEquals("c", boundCall(event(JsonPrimitive(false)), names).id)
            for (read in listOf(JsonPrimitive(true), JsonPrimitive("true"), JsonNull)) {
                assertEquals(LinkProblem.DENIED, assertThrows(LinkError::class.java) {
                    boundCall(event(read), names)
                }.problem)
            }
        }
    }

    @Test fun directActionSchemasOnlyOfferObservationsWhenReadingIsEnabled() {
        val core = VaultRepository.defaultCoreMcpServer()
        val snapshot = VaultSnapshot(mcpServers = listOf(core))
        val local = ChatSession("chat", coreTools = snapshot.coreEnabled())
        fun schema(v: VaultSnapshot, session: ChatSession) =
            v.serversFor(session).single().discoveredTools.single { it.name == "phone_wait" }.inputSchemaJson
        assertTrue(mayOfferInlineUi(remote = false, offersRead = true))
        assertFalse(mayOfferInlineUi(remote = false, offersRead = false))
        assertTrue(schema(snapshot, local).contains("include_ui_after"))
        val restricted = snapshot.copy(mcpServers = listOf(core.copy(disabledTools = setOf("phone_ui_tree"))))
        assertFalse(schema(restricted, local).contains("include_ui_after"))
        assertFalse(schema(snapshot, local.copy(coreTools = setOf("phone_wait"))).contains("include_ui_after"))
    }

    @Test fun aBlockedCallKeepsOnlyTheIdAndNativeLabelForTheTimeline() {
        val snapshot = VaultSnapshot(mcpServers = listOf(VaultRepository.defaultCoreMcpServer()))
        fun blocked(tool: String) = blockedCall(buildJsonObject {
            put("call","x")
            put("tool",tool)
            putJsonObject("arguments") { put("secret","omit") }
        }, snapshot)
        assertEquals("unavailable",blocked("mcp__private__read").name)
        assertEquals("gallery_search_media",blocked("gallery_search_media").name)
        assertEquals("{}",blocked("phone_tap").argumentsJson)
        assertEquals("x",blocked("phone_tap").id)
    }

    @Test fun inboundCallsCannotNameADifferentDeviceOrIssueAGrant() {
        fun call(name: String,key: String) = buildJsonObject {
            put("tool",name); put("call","id")
            putJsonObject("arguments") { put(key,"any") }
        }
        val allowed = setOf("phone_wait")
        listOf("device_id","phoneId","grant","permission","scope","generation","approval_id").forEach {
            assertThrows(LinkError::class.java) { boundCall(call("phone_wait",it),allowed) }
        }
        assertThrows(LinkError::class.java) { boundCall(call("mcp__custom__x","ms"),allowed) }
        assertEquals("id",boundCall(call("phone_wait","ms"),allowed).id)
    }

    @Test fun cumulativeCountsAreDeltasAgainstAVerifiedBaseline() {
        val row = UsageRecord("r",0,"peer","Lab",ProviderType.OPENAI,"model","s",0,0,
            source = CallSource.COMPUTER,billing = Billing.SUBSCRIPTION)
        fun event(input: Int,output: Int) = buildJsonObject {
            put("scope","thread"); put("input",input); put("output",output); put("reasoning",output/2)
        }
        val unproven = ComputerUsage(null)
        unproven.accumulate(event(5000,1000))
        assertEquals(Measurement.UNKNOWN,unproven.applyTo(row).measurement)
        val meter = ComputerUsage(event(5000,1000))
        meter.accumulate(event(5500,1200))
        meter.accumulate(event(6000,1800))
        meter.accumulate(event(6000,1800))
        meter.accumulate(event(5500,1300))
        val saved = meter.applyTo(row)
        assertEquals(Measurement.THREAD,saved.measurement)
        assertEquals(1000,saved.inputTokens)
        assertEquals(800,saved.outputTokens)
        assertEquals(400,saved.reasoningTokens)
        assertEquals(1800,saved.totalTokens)
    }
}
