package com.antigravity.companion.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.antigravity.companion.R

data class CustomTabsProviderInfo(
    val packageName: String?,
    val displayName: String,
)

object CustomTabsHelper {

    private val preferredPackages = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.microsoft.emmx",
        "com.brave.browser",
        "org.mozilla.firefox",
    )

    fun detectProvider(context: Context): CustomTabsProviderInfo {
        val pkg = CustomTabsClient.getPackageName(context, preferredPackages, false)
            ?: CustomTabsClient.getPackageName(context, null)
        val label = when (pkg) {
            "com.android.chrome" -> "Google Chrome"
            "com.chrome.beta" -> "Chrome Beta"
            "com.microsoft.emmx" -> "Microsoft Edge"
            "com.brave.browser" -> "Brave"
            "org.mozilla.firefox" -> "Firefox"
            null -> context.getString(R.string.browser_system_default)
            else -> pkg
        }
        return CustomTabsProviderInfo(pkg, label)
    }

    /**
     * Launches the URL using Chrome Custom Tabs synced with the user's custom Material 3 theme.
     * Reuses the default browser's logged-in Google account without WebView OAuth 403 blocks.
     */
    fun launchThemedCustomTab(
        context: Context,
        rawUrl: String,
        colorScheme: ColorScheme,
        isDarkTheme: Boolean,
    ): Result<Unit> = runCatching {
        val normalized = normalizeUrl(rawUrl, context.getString(R.string.browser_set_url_first))
        val uri = Uri.parse(normalized)

        val schemeParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(colorScheme.surfaceContainer.toArgb())
            .setNavigationBarColor(colorScheme.surface.toArgb())
            .setSecondaryToolbarColor(colorScheme.primaryContainer.toArgb())
            .build()

        val builder = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(schemeParams)
            .setColorScheme(
                if (isDarkTheme) CustomTabsIntent.COLOR_SCHEME_DARK
                else CustomTabsIntent.COLOR_SCHEME_LIGHT,
            )
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_ON)
            .setStartAnimations(context, R.anim.slide_in_up_fade, android.R.anim.fade_out)
            .setExitAnimations(context, android.R.anim.fade_in, R.anim.slide_out_down_fade)

        val customTabsIntent = builder.build()
        val provider = detectProvider(context)
        if (provider.packageName != null) {
            customTabsIntent.intent.setPackage(provider.packageName)
            customTabsIntent.launchUrl(context, uri)
        } else {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

    fun normalizeUrl(raw: String, emptyError: String = "Please set a valid URL first"): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { emptyError }
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
