package com.moonswell.app.harness

import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.ManagedMcpArchive
import com.moonswell.app.data.MemoryCategory
import com.moonswell.app.data.WorkspaceDocsState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Listing and reading are separate capabilities, including when filtering a list. */
internal object ToolCatalogViews {
    private fun JsonObject.term(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty().trim()

    private fun page(key: String, entries: JsonArray) = buildJsonObject {
        put("count", entries.size)
        put(key, entries)
    }

    fun sessions(sessions: List<ChatSession>, args: JsonObject): JsonObject {
        val group = args.term("group")
        val tag = args.term("tag")
        val title = args.term("query")
        val found = sessions.asSequence().filter { session ->
            session.trashedAtMs == null && session.groupName.contains(group, ignoreCase = true) &&
                (tag.isEmpty() || session.tags.any { it.contains(tag, ignoreCase = true) }) &&
                session.title.contains(title, ignoreCase = true)
        }.take(30)
        return page("sessions", buildJsonArray {
            for (session in found) add(buildJsonObject {
                put("session_id", session.id)
                put("title", session.title)
                if (session.groupName.isNotBlank()) put("group", session.groupName)
                if (session.tags.isNotEmpty()) put("tags", session.tags.joinToString(", "))
                put("is_sub_session", session.isSubSession)
                put("message_count", session.messages.size)
                put("updated_at_ms", session.updatedAtMs)
            })
        })
    }

    fun memories(state: WorkspaceDocsState, args: JsonObject): JsonObject {
        val query = args.term("query")
        val category = args.term("category").takeIf { it.isNotBlank() }?.let { MemoryCategory.fromId(it) }
        return page("cards", buildJsonArray {
            for (card in state.memoryCards) {
                if (category != null && card.category != category) continue
                if (!card.id.contains(query, true) && !card.title.contains(query, true) &&
                    card.tags.none { it.contains(query, true) }) continue
                add(buildJsonObject {
                    put("id", card.id)
                    put("title", card.title)
                    put("category", card.category.id)
                    put("pinned", card.pinned)
                    put("tags", JsonArray(card.tags.map(::JsonPrimitive)))
                    put("links", JsonArray(state.outgoingLinks[card.id].orEmpty().map(::JsonPrimitive)))
                    put("backlinks", JsonArray(state.backlinks[card.id].orEmpty().map(::JsonPrimitive)))
                })
            }
        })
    }

    // Executable commands, private paths, URLs and tokens belong to the local plugin screen.
    fun archive(item: ManagedMcpArchive, status: String? = null) = buildJsonObject {
        put("id", item.id)
        put("repo", item.repoFullName)
        put("runtime", item.runtime.label)
        put("file_count", item.archivedFiles.size)
        put("registered", !item.linkedServerId.isNullOrBlank())
        status?.let { put("status", it) }
    }

    fun archives(items: List<ManagedMcpArchive>) = page("archives", JsonArray(items.map { archive(it) }))
}
