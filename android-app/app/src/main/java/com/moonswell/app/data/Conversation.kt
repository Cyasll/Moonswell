package com.moonswell.app.data

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

@Serializable
data class ConversationFolder(
    val id: String,
    val name: String,
    val collapsed: Boolean = false,
)

@Serializable
data class SessionDraft(
    val text: String = "",
    val mentionIds: List<String> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
) {
    val isEmpty get() = text.isBlank() && mentionIds.isEmpty() && attachments.isEmpty()
}

@Serializable
data class ReadingPosition(val messageId: String, val offset: Int = 0)

@Serializable
data class ExecutionLimits(
    val rounds: Int? = null,
    val unlimited: Boolean = false,
    val minutes: Int? = null,
    val costUsd: Double? = null,
) {
    fun roundLimit(phone: Boolean, child: Boolean = false): Int? = when {
        child -> 6
        unlimited -> null
        rounds != null && rounds > 0 -> rounds
        phone -> 28
        else -> 24
    }

    fun isValid() = (rounds == null || rounds > 0) && (minutes == null || minutes > 0) &&
        (costUsd == null || (costUsd.isFinite() && costUsd > 0.0))
}

enum class EditBehavior { ASK, BRANCH, OVERWRITE }
enum class ConversationView { RECENT, ALL, PINNED, ACTIVE, APPROVAL, ATTACHMENTS, PHONE, REMOTE, ARCHIVE, TRASH, TASKS }
enum class FolderAction { UP, DOWN, COLLAPSE, UNGROUP, TRASH }
enum class SessionAction { PIN, UNPIN, ARCHIVE, RESTORE, TRASH, PURGE }

val ChatSession.rootId: String get() = branchRootId ?: id
val ChatSession.visible: Boolean get() = trashedAtMs == null
val ChatSession.contextMessages: List<ChatMessage>
    get() = compactedThroughId?.let { boundary ->
        val end = messages.indexOfFirst { it.id == boundary }
        if (end < 0) null else messages.drop(end + 1)
    } ?: messages

fun ChatSession.compactHistory(): ChatSession {
    val history = contextMessages
    if (history.size <= 4) return this
    val archive = history.dropLast(4)
    val summary = buildString {
        if (compactedSummary.isNotBlank()) appendLine(compactedSummary)
        for (m in archive) {
            val snippet = m.content.replace("\n", " ").take(120)
            if (snippet.isNotBlank()) appendLine("- ${m.role.name}: $snippet")
        }
    }.trim().takeLast(2400)
    return copy(compactedSummary = summary, compactedThroughId = archive.last().id)
}

/** The tool catalogue is always the intersection of the opening snapshot and current switches. */
fun VaultSnapshot.coreEnabled(): Set<String> = mcpServers
    .firstOrNull { it.id == VaultRepository.BUILTIN_CORE_MCP_ID && it.enabled && it.isBuiltIn }
    ?.let { core -> core.discoveredTools.mapNotNullTo(linkedSetOf()) { it.name.takeUnless(core.disabledTools::contains) } }
    .orEmpty()

// Android 11–13 cannot verify capture protection for a single window. They support user
// handoff only. Keep the original Core selection intact across a future system upgrade.
internal fun availableOnAndroid(name: String, sdk: Int): Boolean =
    sdk !in 30..33 || !name.startsWith("phone_") || name == "phone_request_user_handoff"

/**
 * A computer authorizes one MCP tool at a time. An approved tap cannot also authorize a tree
 * read. Direct API calls may attach observations only if the read tool is in this turn's offer.
 */
internal fun mayOfferInlineUi(remote: Boolean, offersRead: Boolean) = !remote && offersRead

private fun McpToolInfo.withoutInlineUi(): McpToolInfo {
    if (!name.startsWith("phone_") || "include_ui_after" !in inputSchemaJson) return this
    val root = Json.parseToJsonElement(inputSchemaJson).jsonObject
    val properties = root.getValue("properties").jsonObject
    val schema = JsonObject(root + ("properties" to JsonObject(properties - "include_ui_after")))
    return copy(inputSchemaJson = schema.toString())
}

fun VaultSnapshot.serversFor(
    session: ChatSession,
    remote: Boolean = session.remoteDeviceId != null,
    sdk: Int = android.os.Build.VERSION.SDK_INT,
): List<McpServerConfig> {
    if (!session.visible) return emptyList()
    val allowed = session.coreTools.orEmpty()
    val denied = session.toolPermissionOverrides.filterValues { it == ToolPermissionOverride.DENY }.keys
    return mcpServers.mapNotNull { server ->
        when {
            !server.enabled -> null
            server.id == VaultRepository.BUILTIN_CORE_MCP_ID && server.isBuiltIn -> {
                val enabled = server.discoveredTools.filter {
                    it.name in allowed && it.name !in denied && it.name !in server.disabledTools && availableOnAndroid(it.name, sdk)
                }
                val tools = if (enabled.any { it.name == "gallery_search_media" }) enabled
                    else enabled.filterNot { it.name == "gallery_inspect_media" }
                val inlineUi = mayOfferInlineUi(remote, tools.any { it.name == "phone_ui_tree" })
                server.copy(discoveredTools = if (inlineUi) tools else tools.map { it.withoutInlineUi() })
            }
            remote || server.isBuiltIn -> null
            else -> server
        }
    }
}

fun VaultSnapshot.allowsCore(session: ChatSession, name: String): Boolean =
    availableOnAndroid(name, android.os.Build.VERSION.SDK_INT) && session.visible && name in session.coreTools.orEmpty() &&
        session.toolPermissionOverrides[name] != ToolPermissionOverride.DENY && name in coreEnabled()

internal fun ChatSession.restorePermissions(enabled: Set<String>): ChatSession {
    val legacy = coreTools == null
    return copy(
        permissionTemplate = if (legacy) PermissionTemplate.STRICT else permissionTemplate.safeDefault(),
        sessionApprovedTools = emptySet(),
        toolPermissionOverrides = toolPermissionOverrides.filterValues { it == ToolPermissionOverride.DENY },
        coreTools = (coreTools ?: enabled).intersect(enabled),
        migratedPermissions = migratedPermissions || legacy,
        subSessionStatus = if (subSessionStatus == SubSessionStatus.RUNNING) SubSessionStatus.FAILED else subSessionStatus,
    )
}

/** The ID is stable even if the first migrated write was interrupted and must be retried. */
internal fun folderKey(name: String) = "folder_" + UUID.nameUUIDFromBytes(name.trim().toByteArray())
internal fun newSessionId() = "sess_" + UUID.randomUUID()
internal fun VaultSnapshot.withFolders(): VaultSnapshot {
    val byId = folders.associateByTo(linkedMapOf()) { it.id }
    val byName = folders.associateBy { it.name.trim().lowercase() }.toMutableMap()
    fun normalize(session: ChatSession): ChatSession {
        val name = session.groupName.trim()
        val folder = session.folderId?.let { byId[it] } ?: name.takeIf { it.isNotEmpty() }?.let {
            byName.getOrPut(it.lowercase()) {
                // A renamed folder keeps its stable id. A new folder reusing the old name must
                // not acquire that id, including when the original came from a legacy migration.
                val id = folderKey(it).takeUnless(byId::containsKey) ?: "folder_" + UUID.randomUUID()
                ConversationFolder(id, it).also { created -> byId[id] = created }
            }
        }
        return session.copy(folderId = folder?.id, groupName = folder?.name.orEmpty())
    }
    val parents = sessions.filterNot { it.isSubSession }.associate { it.id to normalize(it) }
    val normalized = sessions.map { session ->
        if (!session.isSubSession) parents.getValue(session.id)
        else parents[session.parentSessionId]?.let { parent ->
            session.copy(folderId = parent.folderId, groupName = parent.groupName)
        } ?: normalize(session)
    }
    return copy(folders = byId.values.toList(), sessions = normalized)
}

internal fun ChatSession.matchesQuery(text: String) = text.isBlank() ||
    title.contains(text, true) || groupName.contains(text, true) ||
    tags.any { it.contains(text, true) } || messages.any { it.content.contains(text, true) }

fun VaultSnapshot.branchesOf(session: ChatSession): List<ChatSession> =
    sessions.filter { it.rootId == session.rootId && !it.isSubSession }.sortedBy { it.forkedAtMs }

fun VaultSnapshot.conversations(
    view: ConversationView,
    query: String = "",
    running: String? = null,
    approval: String? = null,
    tasks: Set<String> = emptySet(),
): List<ChatSession> {
    val text = query.trim()
    val children = sessions.filter { it.isSubSession && it.visible == (view != ConversationView.TRASH) }
        .groupBy { it.parentSessionId }
    fun ChatSession.anyMember(match: (ChatSession) -> Boolean) = match(this) || children[id].orEmpty().any(match)
    val all = view == ConversationView.ALL
    return sessions.asSequence().filter { session ->
        !session.isSubSession && (session.visible == (view != ConversationView.TRASH)) &&
            (!session.archived || view in setOf(ConversationView.ARCHIVE, ConversationView.TRASH, ConversationView.TASKS,
                ConversationView.ACTIVE, ConversationView.APPROVAL) || all) &&
            session.anyMember { it.matchesQuery(text) } && when (view) {
                ConversationView.PINNED -> session.isPinned
                ConversationView.ARCHIVE -> session.archived
                ConversationView.ACTIVE -> session.id == running
                ConversationView.APPROVAL -> session.id == approval
                ConversationView.TASKS -> session.id in tasks || session.id == running
                ConversationView.ATTACHMENTS -> session.anyMember { it.messages.any { m -> m.attachments.isNotEmpty() } }
                ConversationView.PHONE -> session.anyMember { member ->
                    member.messages.any { m -> m.toolCalls.any { it.name.startsWith("phone_") || it.name == "device_launch_app" } }
                }
                ConversationView.REMOTE -> session.remoteDeviceId != null
                else -> true
            }
    }.groupBy { it.rootId }.values.map { versions ->
        versions.firstOrNull { it.id == approval || it.id == running }
            ?: versions.firstOrNull { version -> version.id == activeSessionId || children[version.id].orEmpty().any { it.id == activeSessionId } }
            ?: versions.maxBy { maxOf(it.lastOpenedMs, it.updatedAtMs) }
    }.sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending {
        if (view == ConversationView.TRASH) it.trashedAtMs ?: 0L else maxOf(it.updatedAtMs, it.lastOpenedMs)
    })
}

internal fun ChatMessage.suggestedTitle(fallback: String): String =
    content.ifBlank { attachments.firstOrNull()?.displayName.orEmpty().ifBlank { fallback } }
        .take(24).dropLastWhile { it.isHighSurrogate() }

internal val ChatSession.followsFirstMessage: Boolean
    get() = !isSubSession && (automaticTitle ?: messages.firstOrNull { it.role == MessageRole.USER }
        ?.let { title == it.suggestedTitle("") } ?: true)

/** Only a prefix is copied. The original message and all later responses remain solely in the old branch. */
internal fun ChatSession.prefixBefore(
    messageId: String, draft: SessionDraft, replacement: ChatMessage? = null, emptyTitle: String = "新会话",
): ChatSession? {
    val index = messages.indexOfFirst { it.id == messageId && it.role == MessageRole.USER }
    if (index < 0) return null
    val prefix = messages.take(index)
    val keepSummary = compactedThroughId != null && prefix.any { it.id == compactedThroughId }
    val usage = prefix.mapNotNull { it.usage }
    return copy(
        title = if (followsFirstMessage && prefix.none { it.role == MessageRole.USER })
            replacement?.suggestedTitle(emptyTitle) ?: emptyTitle else title,
        automaticTitle = followsFirstMessage,
        messages = prefix,
        compactedSummary = if (keepSummary) compactedSummary else "",
        compactedThroughId = if (keepSummary) compactedThroughId else null,
        remoteThreadId = null, remotePendingTurn = null, scroll = null, draft = draft,
        sessionApprovedTools = emptySet(), permissionRevision = permissionRevision + 1,
        permissionTemplate = permissionTemplate.safeDefault(),
        totalCostUsd = usage.sumOf { it.costUsd },
        totalInputTokens = usage.sumOf { it.inputTokens },
        totalCacheReadTokens = usage.sumOf { it.cacheReadTokens },
        totalOutputTokens = usage.sumOf { it.outputTokens },
        updatedAtMs = System.currentTimeMillis(),
    )
}
