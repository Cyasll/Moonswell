package com.antigravity.companion.security

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

object ReleasePrivacy {
    private val conversationGrants = ConcurrentHashMap.newKeySet<List<String>>()

    private fun preferences(context: Context) = context.getSharedPreferences("release_privacy", Context.MODE_PRIVATE)

    fun hasSeenWelcome(context: Context) = preferences(context).getBoolean("welcome_v1", false)
    fun sawWelcome(context: Context) = preferences(context).edit().putBoolean("welcome_v1", true).apply()

    fun recipient(endpoint: String): String {
        val url = endpoint.toHttpUrlOrNull() ?: return ""
        return url.newBuilder().username("").password("").encodedPath("/").query(null).fragment(null)
            .build().toString().removeSuffix("/")
    }

    private fun endpointKey(endpoint: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(endpoint.trim().toByteArray(Charsets.UTF_8))
        return "endpoint_" + hash.joinToString("") { "%02x".format(it) }
    }

    fun permitsEndpoint(context: Context, endpoint: String) = preferences(context).getBoolean(endpointKey(endpoint), false)
    fun allowEndpoint(context: Context, endpoint: String) = preferences(context).edit().putBoolean(endpointKey(endpoint), true).apply()

    fun protectedTool(name: String) = name.startsWith("phone_") || name == "device_launch_app" ||
        name.startsWith("gallery_") || name.startsWith("mcp__") || name == "mcp_install_from_github" ||
        name == "pricing_sync_online" || name == "web_search" || name == "web_fetch_page"

    fun hasToolGrant(session: String, endpoint: String, name: String, target: String) =
        listOf(session, endpoint, name, target) in conversationGrants

    fun allowTool(session: String, endpoint: String, name: String, target: String) {
        conversationGrants.add(listOf(session, endpoint, name, target))
    }

    fun revoke(context: Context) {
        conversationGrants.clear()
        preferences(context).edit().clear().putBoolean("welcome_v1", true).apply()
    }
}
