package com.moonswell.app

import com.moonswell.app.data.*
import com.moonswell.app.computer.ModelChoice
import com.moonswell.app.computer.chooseModel
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Conversation102Test {
    @get:Rule val temp = TemporaryFolder()
    private val file get() = File(temp.root, "vault.json")
    private fun open() = VaultRepository(file, { PermissionTemplate.ON_DEMAND }, { "enc_v1:test:sealed" })
    private val VaultRepository.active get() = state.value.activeSession!!
    private fun messages() = (1..8).map { i ->
        ChatMessage("m$i", if (i % 2 == 1) MessageRole.USER else MessageRole.ASSISTANT, "Original $i")
    }

    @Test fun readingResumesAtTheMessageUntilTheReaderReturnsToTheEnd() {
        val vault = open()
        val id = vault.active.id
        val draft = SessionDraft("keep this draft")
        vault.updateSession(id) { it.copy(messages = messages(), draft = draft) }
        val original = vault.active
        val mark = ReadingPosition("m5", 54)
        vault.rememberReading(id, mark)
        assertEquals(original.copy(scroll = mark), vault.active)
        val restored = open().active
        assertEquals(4 to 54, restored.readingStart())
        assertEquals(3 to 54, restored.copy(messages = restored.messages.drop(1)).readingStart())
        vault.rememberReading(id, null)
        assertNull(open().active.readingStart())
        assertEquals(original, vault.active)
    }

    @Test fun aStaleOrNonMessageAnchorCannotReplaceAValidPosition() {
        val vault = open()
        val id = vault.active.id
        vault.updateSession(id) { it.copy(messages = messages(), scroll = ReadingPosition("m4", 22)) }
        val before = vault.active
        vault.rememberReading(id, ReadingPosition("m3", 0)) { false }
        vault.rememberReading(id, ReadingPosition("m2", -5))
        vault.rememberReading(id, ReadingPosition("bottom_anchor", 0))
        vault.rememberReading("unknown", null)
        assertEquals(before, vault.active)
        assertEquals(3 to 22, open().active.readingStart())
        assertNull(before.copy(messages = messages().take(3)).readingStart())
        assertNull(before.copy(scroll = ReadingPosition("m2", -9)).readingStart())
    }

    @Test fun legacyAndroidOffersOnlyHandoffWithoutForgettingUserChoices() {
        val vault = open()
        val state = vault.state.value
        val session = vault.active
        val before = session.coreTools.orEmpty()
        fun names(sdk: Int, remote: Boolean) = state.serversFor(session, remote, sdk)
            .flatMap { server -> server.discoveredTools.map { it.name } }.toSet()
        for (remote in listOf(false, true)) {
            for (sdk in 30..33) {
                val tools = names(sdk, remote)
                assertEquals(listOf("phone_request_user_handoff"), tools.filter { it.startsWith("phone_") })
                assertTrue("device_launch_app" in tools)
                val prompt = com.moonswell.app.harness.toolInstructions(tools)
                assertTrue("Only user handoff" in prompt)
                assertFalse("phone_ui_tree" in prompt)
            }
            assertTrue("phone_ui_tree" in names(34, remote))
            assertTrue("phone_tap" in names(36, remote))
        }
        assertEquals(before, vault.active.coreTools)
    }

    @Test fun selectingASourceForNewChatNeverRebindsAnUnpairedChatOrMovesItsDraft() {
        val vault = open()
        val card = vault.addOrUpdateApiCard(null, "Test", ProviderType.OPENAI, "", "fixture", null, true, "test")!!
        val old = vault.createNewSession(groupName = "Source", remoteDeviceId = "revoked", remoteAccountId = "profile")!!
        assertNull(vault.state.value.resolveSessionCard(old))
        val choice = ModelChoice(card.selectedModelId, card = card.id)
        assertTrue(vault.chooseModel(choice, "Picked", newChatGroup = "Target"))
        val first = vault.active
        assertNotEquals(old.id, first.id)
        assertEquals("Target", first.groupName)
        assertEquals(card.id, first.boundCardId)
        assertNull(first.remoteDeviceId)
        assertEquals(old, vault.state.value.sessions.single { it.id == old.id })
        val draft = SessionDraft("unsent")
        vault.updateSession(old.id) { it.copy(draft = draft) }
        assertTrue(vault.chooseModel(choice, "Second", sessionId = old.id, newChatGroup = ""))
        assertTrue(vault.active.draft.isEmpty)
        assertEquals(draft, vault.state.value.sessions.single { it.id == old.id }.draft)
        assertEquals("", vault.active.groupName)
    }

    @Test fun migrationKeepsDenialsAndStableFoldersWithoutCarryingGrants() {
        val sessions = listOf(PermissionTemplate.BALANCED, PermissionTemplate.TURBO, PermissionTemplate.STRICT).mapIndexed { i, mode ->
            ChatSession("s$i", groupName = "Group", permissionTemplate = mode, sessionApprovedTools = setOf("phone_tap"),
                toolPermissionOverrides = mapOf("phone_tap" to ToolPermissionOverride.ALLOW, "web_search" to ToolPermissionOverride.DENY))
        }
        file.writeText(Json.encodeToString(VaultSnapshot(sessions = sessions)))
        val first = open()
        val id = first.state.value.folders.single().id
        assertEquals(id, open().state.value.folders.single().id)
        for (s in first.state.value.sessions) {
            assertTrue(s.sessionApprovedTools.isEmpty())
            assertEquals(mapOf("web_search" to ToolPermissionOverride.DENY), s.toolPermissionOverrides)
            assertEquals(PermissionTemplate.STRICT, s.permissionTemplate)
            assertFalse(first.state.value.allowsCore(s, "web_search"))
            assertEquals(id, s.folderId)
        }
        first.refreshCore(first.active.id)
        assertTrue(first.state.value.allowsCore(first.active, "web_search"))
        assertEquals(id, open().active.folderId)
    }

    @Test fun globalDisableImmediatelyShrinksSnapshotsAndReenableNeverWidensThem() {
        val vault = open()
        val core = VaultRepository.BUILTIN_CORE_MCP_ID
        val old = vault.active
        assertTrue(vault.state.value.allowsCore(old, "phone_ui_tree"))
        vault.toggleMcpTool(core, "phone_ui_tree", false)
        assertFalse(vault.state.value.allowsCore(old, "phone_ui_tree"))
        vault.toggleMcpTool(core, "phone_ui_tree", true)
        assertFalse(vault.state.value.allowsCore(vault.active, "phone_ui_tree"))
        assertFalse(open().state.value.allowsCore(open().active, "phone_ui_tree"))
        val next = vault.createNewSession()!!
        assertTrue(vault.state.value.allowsCore(next, "phone_ui_tree"))
        vault.toggleMcpServer(core, false)
        vault.toggleMcpServer(core, true)
        assertTrue(vault.active.coreTools!!.isEmpty())
        vault.refreshCore(next.id)
        assertTrue(vault.state.value.allowsCore(vault.active, "phone_ui_tree"))
    }

    @Test fun disablingAToolOutsideTheSnapshotDoesNotInterruptOrReauthorizeOtherWork() {
        val vault = open()
        val core = VaultRepository.BUILTIN_CORE_MCP_ID
        vault.toggleMcpTool(core, "gallery_search_media", false)
        val restricted = vault.createNewSession()!!
        vault.toggleMcpTool(core, "gallery_search_media", true)
        val fresh = vault.createNewSession()!!
        vault.toggleMcpTool(core, "gallery_search_media", false)
        assertEquals(restricted, vault.state.value.sessions.single { it.id == restricted.id })
        assertTrue(vault.active.permissionRevision > fresh.permissionRevision)
        assertFalse(vault.state.value.allowsCore(vault.active, "gallery_search_media"))
    }

    @Test fun fullAccessIsExplicitAndSessionScoped() {
        val vault = open()
        val id = vault.active.id
        assertEquals(PermissionTemplate.ON_DEMAND, vault.active.permissionTemplate)
        assertFalse(vault.setMode(id, PermissionTemplate.FULL_ACCESS))
        assertTrue(vault.setMode(id, PermissionTemplate.FULL_ACCESS, confirmed = true))
        assertEquals(PermissionTemplate.FULL_ACCESS, vault.active.permissionTemplate)
        assertEquals(PermissionTemplate.STRICT, open().active.permissionTemplate)
        val sub = vault.createSubSession(vault.active, "child", "model", "task")!!
        assertNotEquals(PermissionTemplate.FULL_ACCESS, sub.permissionTemplate)
        assertNull(vault.revise(sub, sub.messages.single().id, SessionDraft(), branch = false))
        val independent = vault.revise(sub, sub.messages.single().id, SessionDraft("edit"), true, true)!!
        assertFalse(independent.session.isReadOnly)
        assertNull(independent.session.branchRootId)
        assertNull(independent.session.parentSessionId)
    }

    @Test fun compactKeepsOriginalAndEditDropsOnlyInvalidSummaryAndThread() {
        val vault = open()
        vault.updateSession(vault.active.id) {
            it.copy(messages = messages(), remoteDeviceId = "mac", remoteThreadId = "thread").compactHistory()
        }
        val original = vault.active
        assertEquals(8, original.messages.size)
        assertEquals("m4", original.compactedThroughId)
        assertEquals(messages().map { it.id }.takeLast(4), original.contextMessages.map { it.id })
        assertEquals(original, original.compactHistory())
        val edit = vault.revise(original, "m3", SessionDraft("new"), branch = true)!!
        assertEquals(listOf("m1", "m2"), edit.session.messages.map { it.id })
        assertTrue(edit.session.compactedSummary.isEmpty())
        assertNull(edit.session.remoteThreadId)
        assertNull(vault.state.value.resolveSessionCard(edit.session))
        assertEquals(2, vault.state.value.branchesOf(edit.session).size)
        assertEquals(1, vault.state.value.conversations(ConversationView.ALL).size)
        assertEquals(original, vault.state.value.conversations(ConversationView.ALL, "original 8").single())
        assertEquals(original.compactedSummary, original.prefixBefore("m7", SessionDraft())!!.compactedSummary)
        assertEquals("new", open().active.draft.text)
    }

    @Test fun recallRestoresDraftAndRefusesStaleWrites() {
        val vault = open()
        val previous = SessionDraft("unsent", listOf("phone_use"))
        vault.updateSession(vault.active.id) { it.copy(messages = messages(), draft = previous) }
        val old = vault.active
        val edit = vault.revise(old, "m5", SessionDraft("Original 5"), false)!!
        assertEquals(4, vault.active.messages.size)
        assertFalse(vault.saveDraft(old.id, SessionDraft("stale"), "m8"))
        assertEquals("Original 5", vault.active.draft.text)
        assertNull(vault.revise(old, "m1", SessionDraft(), false))
        assertTrue(vault.undoRevision(edit))
        assertEquals(old.messages, vault.active.messages)
        assertEquals(previous, vault.active.draft)
        assertFalse(vault.undoRevision(edit))
    }

    @Test fun folderDeletionRetainsBranchesAndTrashIncludesChildren() {
        val vault = open()
        val root = vault.createNewSession(groupName = "Notes")!!
        vault.updateSession(root.id) { it.copy(messages = messages()) }
        val b = vault.revise(vault.active, "m5", SessionDraft("test"), branch = true)!!.session
        val sub = vault.createSubSession(b, "child", "model", "do")!!
        assertTrue(vault.saveFolder(root.folderId, "Edited"))
        assertEquals("Edited", vault.active.groupName)
        vault.manageFolder(root.folderId!!, FolderAction.UNGROUP)
        assertTrue(vault.state.value.folders.isEmpty())
        assertTrue(vault.state.value.sessions.all { it.folderId == null })
        val ids = setOf(root.id, b.id, sub.id)
        vault.manageSessions(setOf(b.id), SessionAction.TRASH)
        assertTrue(vault.active.id !in ids)
        assertEquals(3, vault.state.value.sessions.count { !it.visible })
        assertEquals(1, vault.state.value.conversations(ConversationView.TRASH).size)
        vault.manageSessions(setOf(root.id), SessionAction.RESTORE)
        vault.manageSessions(setOf(root.id), SessionAction.PURGE)
        assertTrue(vault.state.value.sessions.all { it.visible })
        assertEquals(3, vault.state.value.sessions.count { it.id in ids })
        vault.manageSessions(setOf(b.id), SessionAction.TRASH)
        vault.manageSessions(setOf(root.id), SessionAction.PURGE)
        assertTrue(open().state.value.sessions.none { it.id in ids })
    }

    @Test fun movingByMetadataIncludesSubsessionsAndFolderNameReuseIsUnambiguous() {
        val vault = open()
        val first = vault.createNewSession(groupName = "Trip")!!
        val child = vault.createSubSession(first, "Tickets", "model", "do")!!
        val media = ChatAttachment("file", ChatAttachmentKind.IMAGE, "test", "image/png", "local")
        vault.updateSession(child.id) {
            it.copy(messages = listOf(ChatMessage("mid", MessageRole.USER, "Private fork body", attachments = listOf(media))))
        }
        assertTrue(vault.saveFolder(first.folderId, "Old trip"))
        val second = vault.createNewSession(groupName = "Trip")!!
        assertNotEquals(first.folderId, second.folderId)
        assertEquals(2, vault.state.value.folders.size)
        vault.setSessionGroupAndTags(first.id, "trip", listOf("Ticket"))
        val restored = open().state.value
        assertEquals(2, restored.folders.size)
        assertEquals(3, restored.sessions.count { it.folderId == second.folderId })
        assertEquals(first.id, restored.conversations(ConversationView.ALL, "FORK BODY").single().id)
        assertEquals(first.id, restored.conversations(ConversationView.ATTACHMENTS).single().id)
        assertEquals("Trip", restored.sessions.first { it.id == child.id }.groupName)
        vault.manageFolder(second.folderId!!, FolderAction.TRASH)
        val trashed = vault.state.value
        assertEquals(3, trashed.sessions.count { !it.visible })
        assertTrue(trashed.conversations(ConversationView.ALL, "fork body").isEmpty())
        assertEquals(first.id, trashed.conversations(ConversationView.TRASH,"fork body").single().id)
    }

    @Test fun replacingAnOldMessagePreservesAnUnsentDraftEvenAfterRestartAndUndo() {
        val item = ChatAttachment("a", ChatAttachmentKind.IMAGE, "a.png", "image/png", "a.png")
        val draft = SessionDraft("still writing", listOf("memory"), listOf(item))
        val vault = open()
        val id = vault.active.id
        vault.updateSession(id) { it.copy(messages = messages()) }
        val edit = ChatMessage("replacement", MessageRole.USER, "revised")
        val revision = vault.revise(vault.active, "m5", SessionDraft(), false,
            replacement = edit, previousDraft = draft)!!
        assertEquals(draft, revision.session.draft)
        val reloaded = open()
        assertEquals(edit, reloaded.active.messages.last())
        assertEquals(draft, reloaded.active.draft)
        assertTrue(reloaded.undoRevision(revision))
        assertEquals(draft, open().active.draft)
        assertEquals("m8", reloaded.active.messages.last().id)
    }

    @Test fun branchesRetainAttachmentsDraftAndReadingWhileUndoRejectsUnrelatedEdits() {
        val attachment = ChatAttachment("file", ChatAttachmentKind.PDF, "test.pdf", "application/pdf", "document")
        val prior = SessionDraft("unsent", listOf("gallery"), listOf(attachment))
        val replacement = ChatMessage("revised", MessageRole.USER, "revised", mentionIds = listOf("phone_use"),
            attachments = listOf(attachment))
        val vault = open()
        val id = vault.active.id
        vault.updateSession(id) { it.copy(messages = messages(), scroll = ReadingPosition("m4", 35)) }
        val version = vault.revise(vault.active, "m5", SessionDraft(), true,
            replacement = replacement, previousDraft = prior)!!
        val parent = open().state.value.sessions.first { it.id == id }
        assertEquals(prior, parent.draft)
        assertEquals(ReadingPosition("m4",35), parent.scroll)
        assertEquals(replacement, vault.active.messages.last())
        assertNull(vault.active.scroll)
        assertTrue(vault.active.draft.isEmpty)
        assertEquals(version.session.id, vault.active.id)
        assertEquals(version.session.id, vault.state.value.copy(activeSessionId = id)
            .conversations(ConversationView.ALL, running = version.session.id).single().id)

        val overwrite = vault.revise(vault.active, "revised", SessionDraft(), false,
            replacement = replacement.copy(id = "next"))!!
        vault.updateSession(vault.active.id) { it.copy(messages = it.messages + ChatMessage("reply", MessageRole.ASSISTANT)) }
        assertTrue(vault.undoRevision(overwrite))
        assertEquals(replacement, vault.active.messages.last())
        val recall = vault.revise(vault.active, "revised", SessionDraft("revised"), false)!!
        assertTrue(vault.saveDraft(vault.active.id, prior, "m4"))
        assertFalse(vault.undoRevision(recall))
        assertEquals(prior, vault.active.draft)
        vault.updateSession(vault.active.id) { it.copy(messages = it.messages + replacement, draft = recall.session.draft) }
        assertFalse(vault.undoRevision(recall))
    }

    @Test fun firstMessageChangesOnlyItsGeneratedBranchTitleAndUndoRestoresIt() {
        val vault = open()
        val id = vault.active.id
        val first = messages().first()
        vault.updateSession(id) { it.copy(title = first.content, messages = messages()) }
        val replacement = first.copy(id = "revised", content = "New first message")
        val version = vault.revise(vault.active, first.id, SessionDraft(), branch = true, replacement = replacement)!!
        assertEquals(replacement.content, version.session.title)
        assertEquals(first.content, open().state.value.sessions.first { it.id == id }.title)
        assertEquals(replacement.content, open().active.title)
        val recall = vault.revise(vault.active, replacement.id, SessionDraft(replacement.content),
            false, emptyTitle = "New Chat")!!
        assertEquals("New Chat", open().active.title)
        assertTrue(vault.undoRevision(recall))
        assertEquals(replacement.content, open().active.title)
        assertEquals(replacement.content, open().active.messages.single().content)
    }

    @Test fun explicitTitleSurvivesRevisionEvenIfItMatchesAnOldSuggestion() {
        val vault = open()
        val id = vault.active.id
        val first = messages().first()
        vault.updateSession(id) { it.copy(messages = messages()) }
        vault.renameSession(id, first.content)
        assertFalse(open().active.followsFirstMessage)
        val version = vault.revise(vault.active, first.id, SessionDraft(), branch = false, replacement = first.copy(content = "Changed"))!!
        assertEquals(first.content, vault.active.title)
        vault.renameSession(id, "Manual after edit")
        assertTrue(vault.undoRevision(version))
        assertEquals("Manual after edit", open().active.title)
    }

    @Test fun automaticTitleAvoidsSplittingEmojiAndSupportsFileOnlyMessages() {
        val media = ChatAttachment("a", ChatAttachmentKind.IMAGE, "moon.png", "image/png", "local")
        val msg = ChatMessage("m", MessageRole.USER, attachments = listOf(media))
        assertEquals("moon.png", msg.suggestedTitle("empty"))
        val before = "a".repeat(23)
        assertEquals(before, msg.copy(content = before + "🌔").suggestedTitle("empty"))
        val custom = ChatSession("s", title = "user title", messages = listOf(msg))
        assertFalse(custom.followsFirstMessage)
        assertEquals(custom.title, custom.prefixBefore("m", SessionDraft())!!.title)
    }

    @Test fun missingSourceCannotSilentlySelectOtherCard() {
        val vault = open()
        val card = vault.addOrUpdateApiCard(null, "Test", ProviderType.OPENAI, "", "fixture", null, true, "test")!!
        assertEquals(card, vault.state.value.resolveSessionCard(vault.active))
        assertNull(vault.state.value.resolveSessionCard(vault.active.copy(boundCardId = "gone")))
        assertNull(vault.state.value.resolveSessionCard(vault.active.copy(remoteDeviceId = "mac")))
        assertNull(vault.createNewSession(boundCardId = "gone"))
    }
}
