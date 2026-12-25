package com.moonswell.app.data

import java.util.UUID

internal fun VaultSnapshot.restrictSessions(): VaultSnapshot {
    val enabled = coreEnabled()
    return copy(sessions = sessions.map { s ->
        val remaining = s.coreTools.orEmpty().intersect(enabled)
        if (remaining == s.coreTools) s else s.copy(
            coreTools = remaining, permissionRevision = s.permissionRevision + 1,
        )
    })
}

fun VaultRepository.refreshCore(id: String) = mutate { cur ->
    val enabled = cur.coreEnabled()
    cur.copy(sessions = cur.sessions.map { s ->
        if (s.id != id || s.isReadOnly) s else s.copy(
            coreTools = enabled, sessionApprovedTools = emptySet(),
            toolPermissionOverrides = emptyMap(), migratedPermissions = false,
            permissionRevision = s.permissionRevision + 1,
            permissionTemplate = s.permissionTemplate.safeDefault(),
        )
    })
}

fun VaultRepository.setMode(id: String, mode: PermissionTemplate, confirmed: Boolean = false): Boolean {
    if (mode == PermissionTemplate.FULL_ACCESS && !confirmed) return false
    return updateSession(id) { s ->
        if (s.isReadOnly) s else s.copy(
            permissionRevision = s.permissionRevision + 1, permissionTemplate = mode,
            sessionApprovedTools = emptySet(), migratedPermissions = false,
        )
    }
}

fun VaultRepository.saveDraft(id: String, draft: SessionDraft, expectedLast: String?): Boolean {
    var applied = false
    return mutate { cur ->
        cur.copy(sessions = cur.sessions.map {
            if (it.id == id && it.visible && !it.isReadOnly && it.messages.lastOrNull()?.id == expectedLast) {
                applied = true
                it.copy(draft = draft)
            } else it
        })
    } && applied
}

internal fun ChatSession.readingStart(): Pair<Int, Int>? {
    val saved = scroll ?: return null
    if (saved.offset < 0) return null
    val index = messages.indexOfFirst { it.id == saved.messageId }
    return if (index < 0) null else index to saved.offset
}

fun VaultRepository.rememberReading(
    id: String,
    position: ReadingPosition?,
    stillCurrent: () -> Boolean = { true },
) = mutate { cur ->
    // A cancelled scroll save may have waited behind an edit, deletion or another session change.
    if (!stillCurrent()) return@mutate cur
    val session = cur.sessions.firstOrNull { it.id == id && it.visible } ?: return@mutate cur
    if (session.scroll == position) return@mutate cur
    if (position != null && (position.offset < 0 || session.messages.none { it.id == position.messageId })) {
        return@mutate cur
    }
    cur.copy(sessions = cur.sessions.map { if (it.id == id) it.copy(scroll = position) else it })
}

fun VaultRepository.setEditBehavior(value: EditBehavior) = mutate { it.copy(editBehavior = value) }

fun VaultRepository.saveFolder(id: String?, name: String): Boolean {
    val clean = name.trim()
    if (clean.isEmpty()) return false
    var valid = false
    return mutate { cur ->
        if (cur.folders.any { it.name.equals(clean, true) && it.id != id }) return@mutate cur
        if (id != null && cur.folders.none { it.id == id }) return@mutate cur
        valid = true
        if (id == null) cur.copy(folders = cur.folders + ConversationFolder("folder_" + UUID.randomUUID(), clean))
        else cur.copy(
            folders = cur.folders.map { if (it.id == id) it.copy(name = clean) else it },
            sessions = cur.sessions.map { if (it.folderId == id) it.copy(groupName = clean) else it },
        )
    } && valid
}

fun VaultRepository.manageFolder(id: String, action: FolderAction) = mutate { cur ->
    val list = cur.folders.toMutableList()
    val index = list.indexOfFirst { it.id == id }
    if (index < 0) return@mutate cur
    val folder = list[index]
    when (action) {
        FolderAction.UP -> if (index > 0) list.add(index - 1, list.removeAt(index))
        FolderAction.DOWN -> if (index < list.lastIndex) list.add(index + 1, list.removeAt(index))
        FolderAction.COLLAPSE -> list[index] = folder.copy(collapsed = !folder.collapsed)
        FolderAction.UNGROUP, FolderAction.TRASH -> {
            list.removeAt(index)
            return@mutate cur.copy(folders = list, sessions = cur.sessions.map {
                if (it.folderId != id) it else it.copy(folderId = null, groupName = "").let { child ->
                    if (action == FolderAction.TRASH) child.trash() else child
                }
            }).ensureActive()
        }
    }
    cur.copy(folders = list)
}

private fun VaultSnapshot.familyIds(selected: Set<String>): Set<String> {
    val roots = sessions.filter { it.id in selected && !it.isSubSession }.map { it.rootId }.toSet()
    val branches = sessions.filter { it.rootId in roots }.map { it.id }.toMutableSet()
    branches.addAll(sessions.filter { it.parentSessionId in branches }.map { it.id })
    return branches
}

internal fun VaultRepository.modifyFamily(ids: Set<String>, transform: (ChatSession) -> ChatSession) = mutate { cur ->
    val all = cur.familyIds(ids)
    cur.copy(sessions = cur.sessions.map {
        if (it.id in all && !it.isSubSession) transform(it) else it
    }).withFolders()
}

fun VaultRepository.moveToFolder(ids: Set<String>, folderId: String?) = mutate { cur ->
    val all = cur.familyIds(ids)
    val folder = cur.folders.firstOrNull { it.id == folderId }
    if (folderId != null && folder == null) return@mutate cur
    cur.copy(sessions = cur.sessions.map {
        if (it.id in all) it.copy(folderId = folder?.id, groupName = folder?.name.orEmpty()) else it
    })
}

private fun ChatSession.trash() = copy(
    trashedAtMs = System.currentTimeMillis(), permissionTemplate = permissionTemplate.safeDefault(),
    permissionRevision = permissionRevision + 1,
)

private fun VaultSnapshot.ensureActive(defaultMode: PermissionTemplate = PermissionTemplate.STRICT): VaultSnapshot {
    val active = activeSession
    if (active != null && !active.archived) return copy(activeSessionId = active.id)
    val next = sessions.firstOrNull { it.visible && !it.isSubSession && !it.archived }
    if (next != null) return copy(activeSessionId = next.id)
    val fresh = ChatSession(
        id = newSessionId(), coreTools = coreEnabled(), permissionTemplate = defaultMode.safeDefault(),
        boundCardId = activeCard?.id, boundModelId = activeCard?.selectedModelId.orEmpty(),
    )
    return copy(sessions = listOf(fresh) + sessions, activeSessionId = fresh.id)
}

fun VaultRepository.manageSessions(
    ids: Set<String>, action: SessionAction, defaultMode: PermissionTemplate = PermissionTemplate.STRICT,
) = mutate { cur ->
    val all = cur.familyIds(ids)
    cur.copy(sessions = cur.sessions.mapNotNull { s ->
        if (s.id !in all) s else when (action) {
            SessionAction.PIN -> s.copy(isPinned = true)
            SessionAction.UNPIN -> s.copy(isPinned = false)
            SessionAction.ARCHIVE -> s.copy(archived = true)
            SessionAction.RESTORE -> s.copy(archived = false, trashedAtMs = null)
            SessionAction.TRASH -> s.trash()
            SessionAction.PURGE -> s.takeIf { it.visible }
        }
    }).ensureActive(defaultMode)
}

data class RevisionResult(
    val session: ChatSession,
    val before: ChatSession? = null,
    val replacement: ChatMessage? = null,
)

/**
 * One durable transaction for an edit, including the optional replacement message. Optimistic
 * comparison avoids cutting off a late reply that was not shown in the confirmation dialog.
 */
fun VaultRepository.revise(
    source: ChatSession,
    messageId: String,
    draft: SessionDraft,
    branch: Boolean,
    standalone: Boolean = false,
    replacement: ChatMessage? = null,
    previousDraft: SessionDraft? = null,
    emptyTitle: String = "新会话",
): RevisionResult? {
    var result: RevisionResult? = null
    val saved = mutate { cur ->
        val current = cur.sessions.firstOrNull { it.id == source.id && it.visible } ?: return@mutate cur
        if (current.messages != source.messages || (current.isReadOnly && !standalone)) return@mutate cur
        val previous = if (previousDraft != null && !current.isReadOnly) current.copy(draft = previousDraft) else current
        // An edited message is separate from what the user was composing before opening it.
        // Keep that draft with its original conversation, including on an in-place edit.
        val retained = when {
            replacement == null -> draft
            branch || standalone -> SessionDraft()
            else -> previous.draft
        }
        val prefix = previous.prefixBefore(messageId, retained, replacement, emptyTitle) ?: return@mutate cur
        val beforeTurn = if (branch || standalone) prefix.copy(
            id = newSessionId(), branchRootId = if (standalone) null else current.rootId,
            forkMessageId = if (standalone) null else messageId,
            forkedAtMs = if (standalone) 0L else System.currentTimeMillis(),
            parentSessionId = null, isReadOnly = false, isSubSession = false,
            subSessionStatus = SubSessionStatus.NONE, archived = false,
        ) else prefix
        val updated = if (replacement == null) beforeTurn
            else beforeTurn.copy(messages = beforeTurn.messages + replacement)
        result = RevisionResult(beforeTurn, previous.takeIf { updated.id == it.id }, replacement)
        cur.copy(
            sessions = if (updated.id == current.id) cur.sessions.map { if (it.id == updated.id) updated else it }
                else listOf(updated) + cur.sessions.map { if (it.id == previous.id) previous else it },
            activeSessionId = updated.id,
        )
    }
    return result.takeIf { saved }
}

fun VaultRepository.undoRevision(revision: RevisionResult): Boolean {
    val previous = revision.before ?: return false
    var restored = false
    return mutate { cur ->
        val id = revision.session.id
        val current = cur.sessions.firstOrNull { it.id == id && it.visible } ?: return@mutate cur
        val prefix = revision.session.messages
        val tail = current.messages.drop(prefix.size)
        val expected = revision.replacement
        if (current.messages.take(prefix.size) != prefix || current.draft != revision.session.draft ||
            current.permissionRevision != revision.session.permissionRevision) return@mutate cur
        if (expected == null && tail.isNotEmpty()) return@mutate cur
        if (expected != null && (tail.firstOrNull() != expected || tail.drop(1).any { it.role == MessageRole.USER })) {
            return@mutate cur
        }
        restored = true
        cur.copy(sessions = cur.sessions.map {
            if (it.id != id) it else it.copy(
                title = if (it.followsFirstMessage) previous.title else it.title,
                automaticTitle = it.followsFirstMessage && previous.followsFirstMessage,
                messages = previous.messages, draft = previous.draft, scroll = previous.scroll,
                compactedSummary = previous.compactedSummary, compactedThroughId = previous.compactedThroughId,
                totalInputTokens = previous.totalInputTokens, totalOutputTokens = previous.totalOutputTokens,
                totalCacheReadTokens = previous.totalCacheReadTokens, totalCostUsd = previous.totalCostUsd,
                permissionRevision = it.permissionRevision + 1, remoteThreadId = null, remotePendingTurn = null,
            )
        })
    } && restored
}
