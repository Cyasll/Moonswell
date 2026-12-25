package com.moonswell.app.security

import android.content.Context
import androidx.core.content.edit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.VaultRepository

object ReleasePrivacy {
    private fun preferences(context: Context) = context.getSharedPreferences("release_privacy", Context.MODE_PRIVATE)

    fun hasSeenWelcome(context: Context) = preferences(context).getBoolean("welcome_v1", false)
    fun sawWelcome(context: Context) = preferences(context).edit { putBoolean("welcome_v1", true) }

    fun recipient(endpoint: String): String {
        val url = endpoint.toHttpUrlOrNull() ?: return ""
        return url.newBuilder().username("").password("").encodedPath("/").query(null).fragment(null)
            .build().toString().removeSuffix("/")
    }

    internal fun endpointKey(card: ApiKeyCard): String {
        val binding = listOf(card.id, card.provider.id, card.baseUrl.trim(), card.encryptedApiKey).joinToString("\u0000")
        val hash = MessageDigest.getInstance("SHA-256").digest(binding.toByteArray(Charsets.UTF_8))
        return "card_v2_" + hash.joinToString("") { "%02x".format(it) }
    }

    fun permitsEndpoint(context: Context, card: ApiKeyCard) = preferences(context).getBoolean(endpointKey(card), false)
    fun allowEndpoint(context: Context, card: ApiKeyCard) =
        preferences(context).edit { putBoolean(endpointKey(card), true) }

    fun protectedTool(name: String) = name.startsWith("phone_") || name == "device_launch_app" ||
        name.startsWith("gallery_") || name.startsWith("mcp__") || name == "mcp_install_from_github" ||
        name == "pricing_sync_online" || name == "web_search" || name == "web_fetch_page"

    fun revoke(context: Context) {
        VaultRepository.get(context.applicationContext).revokeSessionAccess()
        preferences(context).edit {
            clear()
            putBoolean("welcome_v1", true)
        }
    }
}
