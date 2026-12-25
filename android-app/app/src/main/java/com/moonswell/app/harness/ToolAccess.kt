package com.moonswell.app.harness

import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.PermissionTemplate
import com.moonswell.app.data.ToolPermissionOverride
import com.moonswell.app.data.VaultSnapshot
import com.moonswell.app.data.visible
import com.moonswell.app.security.ReleasePrivacy
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

enum class ToolRisk { LOCAL, ROUTINE, NETWORK, PRIVATE, WRITE, EXTERNAL, UNKNOWN }

data class AccessScope(
    val sessionId: String,
    val revision: Long,
    val sourceId: String,
    val recipient: String,
    val tool: String,
    val target: String,
    val risk: ToolRisk,
    val operation: String,
)

data class AccessRequest(
    val scope: AccessScope,
    val displayRecipient: String,
    val readAfter: Boolean,
    val phone: Boolean,
    val autoDenied: Boolean = false,
)

/** Volatile and revision-bound. No capability token, arbitrary argument or chat content is persisted. */
object SessionGrants {
    private val mutable = MutableStateFlow(emptySet<AccessScope>())
    val entries = mutable.asStateFlow()
    fun allows(scope: AccessScope) = scope in mutable.value
    fun grant(scope: AccessScope) = mutable.update { set ->
        set.filterNot { it.sessionId == scope.sessionId && it.revision != scope.revision }.toSet() + scope
    }
    fun expire(session: String, revision: Long) = mutable.update { entries ->
        entries.filterNot { it.sessionId == session && it.revision == revision }.toSet()
    }
    fun clearPhoneGrants() = mutable.update { set ->
        set.filterNot { it.tool.startsWith("phone_") || it.tool == "device_launch_app" }.toSet()
    }
    fun invalidateSource(id: String) = mutable.update { entries -> entries.filterNot { it.sourceId == id }.toSet() }
    fun clear(session: String? = null) = mutable.update { set ->
        if (session == null) emptySet() else set.filterNot { it.sessionId == session }.toSet()
    }
}

internal fun digest(text: String): String = MessageDigest.getInstance("SHA-256")
    .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

internal object ToolAccess {
    private val navigation = setOf(
        "next page", "previous page", "go back", "scroll down", "scroll up", "下一页", "上一页", "返回",
        "前のページ", "次のページ", "이전 페이지", "다음 페이지",
    )
    fun navigationLabel(query: String) = query.trim().lowercase() in navigation
    private val local = setOf("ui_generative_render", "phone_request_user_handoff")
    private val privateReads = setOf(
        "phone_ui_tree", "phone_screenshot", "gallery_search_media", "gallery_inspect_media",
        "session_read_messages", "session_list_all", "device_list_apps", "memory_read", "memory_list",
        "agents_md_read", "agents_md_list", "skill_read", "skill_list", "mcp_list_managed_archives",
    )
    private val writes = setOf(
        "memory_link", "memory_append", "memory_delete", "memory_upsert", "memory_replace", "agents_md_write",
        "skill_create_or_update", "pricing_set_override", "phone_type_text", "device_flashlight",
        "send_test_notification", "mcp_install_from_github",
    )
    private fun JsonObject.arg(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty().trim()

    fun classify(name: String, args: JsonObject): ToolRisk = when {
        name in local -> ToolRisk.LOCAL
        name in privateReads -> ToolRisk.PRIVATE
        name in writes -> ToolRisk.WRITE
        name == "phone_tap_text" && args.arg("query").lowercase() in navigation -> ToolRisk.ROUTINE
        name == "phone_global_action" && args.arg("action").lowercase() == "back" -> ToolRisk.ROUTINE
        name in setOf("phone_wait", "phone_swipe", "device_status") -> ToolRisk.ROUTINE
        name in setOf("web_fetch_page", "web_search", "pricing_sync_online") -> ToolRisk.NETWORK
        name in setOf("phone_tap_text", "phone_tap", "phone_global_action", "device_launch_app",
            "device_connectivity_panel", "subsession_spawn") || name.startsWith("mcp__") -> ToolRisk.EXTERNAL
        else -> ToolRisk.UNKNOWN
    }

    fun request(
        s: ChatSession, snapshot: VaultSnapshot, call: WireToolCall, source: String, endpoint: String,
        foreground: String?, readAfter: Boolean, deviceName: String? = null,
    ): AccessRequest {
        val name = call.name
        val args = runCatching { Json.parseToJsonElement(call.argumentsJson.ifBlank { "{}" }).jsonObject }.getOrNull()
            ?: return AccessRequest(AccessScope(s.id, s.permissionRevision, source, "", name, "", ToolRisk.UNKNOWN, ""),
                "", readAfter = false, phone = false, autoDenied = true)
        val phone = name.startsWith("phone_") || name == "device_launch_app"
        val target = when {
            name == "device_launch_app" -> args.arg("target")
            phone -> foreground.orEmpty()
            name == "session_read_messages" -> args.arg("session_id")
            name == "web_fetch_page" -> ReleasePrivacy.recipient(args.arg("url"))
            else -> listOf("name", "doc_name", "memory_id", "media_id", "key", "model_id").firstNotNullOfOrNull {
                args.arg(it).takeIf { value -> value.isNotBlank() }
            }.orEmpty()
        }
        val server = snapshot.mcpServers.firstOrNull { name.startsWith("mcp__${it.id}__") }
        val archive = server?.archiveId?.let { id -> snapshot.mcpArchives.find { it.id == id } }
        val destinations = when (name) {
            "web_fetch_page" -> listOf(args.arg("url"))
            "web_search" -> listOfNotNull(
                when (snapshot.webSearchProvider) {
                    "tavily" -> "https://api.tavily.com"
                    "brave" -> "https://api.search.brave.com"
                    else -> null
                },
                "https://www.bing.com", "https://html.duckduckgo.com", "https://news.google.com",
            )
            "pricing_sync_online" -> listOf("https://models.dev")
            "mcp_install_from_github" -> listOf("https://api.github.com", "https://raw.githubusercontent.com")
            else -> listOfNotNull(archive?.declarativeTools?.find { name.endsWith("__" + it.name) }?.urlTemplate ?: server?.url)
        }
        val origin = deviceName ?: ReleasePrivacy.recipient(endpoint)
        val display = (listOf(origin) + destinations.map(ReleasePrivacy::recipient))
            .filter { it.isNotBlank() }.distinct().joinToString(" · ")
        val risk = classify(name, args)
        val matchArguments = risk in setOf(ToolRisk.WRITE, ToolRisk.EXTERNAL, ToolRisk.UNKNOWN) ||
            name in setOf("gallery_inspect_media", "gallery_search_media", "memory_read", "session_read_messages", "agents_md_read")
        val key = if (matchArguments) digest(args.toSortedMap().toString()) else ""
        val audience = digest((listOf(endpoint) + destinations).joinToString("\u0000"))
        return AccessRequest(
            AccessScope(s.id, s.permissionRevision, source, audience, name, target.take(120), risk, key),
            display, readAfter, phone,
        )
    }

    /** A CLI can narrow the scope, never issue a grant on behalf of Android. */
    fun resolve(
        session: ChatSession, request: AccessRequest, available: Boolean, userGrant: Boolean,
        cli: ToolPermissionOutcome = ToolPermissionOutcome.ALLOW,
    ): ToolPermissionOutcome {
        val scope = request.scope
        if (!available || !session.visible || request.autoDenied || scope.sessionId != session.id ||
            scope.revision != session.permissionRevision || cli == ToolPermissionOutcome.DENY ||
            session.toolPermissionOverrides[scope.tool] == ToolPermissionOverride.DENY) return ToolPermissionOutcome.DENY
        if (cli == ToolPermissionOutcome.ASK) return ToolPermissionOutcome.ASK
        if (scope.risk == ToolRisk.LOCAL || userGrant) return ToolPermissionOutcome.ALLOW
        return when (session.permissionTemplate) {
            PermissionTemplate.FULL_ACCESS -> ToolPermissionOutcome.ALLOW
            PermissionTemplate.ON_DEMAND -> if (scope.risk == ToolRisk.ROUTINE) ToolPermissionOutcome.ALLOW else ToolPermissionOutcome.ASK
            PermissionTemplate.STRICT -> ToolPermissionOutcome.ASK
        }
    }
}
