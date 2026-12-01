package com.moonswell.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val LEGACY_PREFERENCES_NAME = "antigravity_prefs"
private val brandMigrationComplete = booleanPreferencesKey("brand_migration_complete")
private val phoneCursorStyleKey = stringPreferencesKey("phone_cursor_style")
private val Context.legacyDataStore by preferencesDataStore(name = LEGACY_PREFERENCES_NAME)
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "moonswell_prefs",
    produceMigrations = { context ->
        listOf(object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences): Boolean =
                currentData[brandMigrationComplete] != true

            override suspend fun migrate(currentData: Preferences): Preferences {
                val source = if (currentData.asMap().isEmpty() &&
                    context.preferencesDataStoreFile(LEGACY_PREFERENCES_NAME).isFile
                ) {
                    context.legacyDataStore.data.first()
                } else currentData
                return source.toMutablePreferences().apply {
                    this[phoneCursorStyleKey]?.let { this[phoneCursorStyleKey] = PhoneCursorStyle.fromId(it).id }
                    this[brandMigrationComplete] = true
                }
            }

            override suspend fun cleanUp() = Unit
        })
    },
)

class AppSettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val AUTO_MATCH_PROVIDER = booleanPreferencesKey("auto_match_provider_theme")
        val CUSTOM_HUE = floatPreferencesKey("custom_hue")
        val CUSTOM_CHROMA = floatPreferencesKey("custom_chroma")
        val PALETTE_STYLE = stringPreferencesKey("palette_style")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val MOTION_STYLE = stringPreferencesKey("motion_style")
        val AURORA_BACKDROP = booleanPreferencesKey("aurora_backdrop")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")

        val FONT_OPTION = stringPreferencesKey("font_option")
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val CUSTOM_FONT_NAME = stringPreferencesKey("custom_font_name")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val WALLPAPER_PATH = stringPreferencesKey("wallpaper_path")
        val WALLPAPER_STYLE = stringPreferencesKey("wallpaper_style")
        val WALLPAPER_BLUR = floatPreferencesKey("wallpaper_blur")
        val WALLPAPER_SCRIM = floatPreferencesKey("wallpaper_scrim")
        val WALLPAPER_REV = longPreferencesKey("wallpaper_rev")
        val APP_ICON = stringPreferencesKey("app_icon")
        val CUSTOM_CURSOR_PATH = stringPreferencesKey("custom_cursor_path")
        val CUSTOM_CURSOR_NAME = stringPreferencesKey("custom_cursor_name")
        val CUSTOM_CURSOR_HOTSPOT_X = floatPreferencesKey("custom_cursor_hotspot_x")
        val CUSTOM_CURSOR_HOTSPOT_Y = floatPreferencesKey("custom_cursor_hotspot_y")
        val CUSTOM_CURSOR_REV = longPreferencesKey("custom_cursor_rev")
        val THINKING_THUMB_STYLE = stringPreferencesKey("thinking_thumb_style")

        val DOCK_ORDER = stringPreferencesKey("dock_order_v31")
        val DOCK_HIDDEN = stringPreferencesKey("dock_hidden_v31")
        val DOCK_COMPACT = booleanPreferencesKey("dock_compact")
        val SHOW_TELEMETRY_HUD = booleanPreferencesKey("show_telemetry_hud")
        val SHOW_QUICK_PROMPTS = booleanPreferencesKey("show_quick_prompts")
        val NEW_SESSION_WIDGET = stringPreferencesKey("new_session_widget")
        val DEFAULT_PERM_TEMPLATE = stringPreferencesKey("default_perm_template")

        val WEB_URL = stringPreferencesKey("web_url")
        val ACP_PREVIEW_ENDPOINT = stringPreferencesKey("acp_preview_endpoint")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val CUSTOM_THINKING_TIERS_JSON = stringPreferencesKey("custom_thinking_tiers_json")
    }

    companion object {
        private const val CURSOR_PREFS_NAME = "moonswell_phone_cursor"
        private const val LEGACY_CURSOR_PREFS_NAME = "moonflow_phone_cursor"
        const val CURSOR_KEY_STYLE = "style"
        const val CURSOR_KEY_PATH = "custom_path"
        const val CURSOR_KEY_HOTSPOT_X = "hotspot_x"
        const val CURSOR_KEY_HOTSPOT_Y = "hotspot_y"

        private const val LAYOUT_PREFS_NAME = "moonswell_layout_prefs"
        private const val LEGACY_LAYOUT_PREFS_NAME = "moonflow_layout_prefs"
        private const val LAYOUT_KEY_DEFAULT_PERM = "default_perm_template"

        @Synchronized
        fun readDefaultPermissionTemplate(context: Context): PermissionTemplate {
            val prefs = context.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getString(LAYOUT_KEY_DEFAULT_PERM, null)
                ?: context.getSharedPreferences(LEGACY_LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(LAYOUT_KEY_DEFAULT_PERM, null)
                    ?.also { prefs.edit().putString(LAYOUT_KEY_DEFAULT_PERM, it).apply() }
            return PermissionTemplate.fromId(saved)
        }

        @Synchronized
        fun writeDefaultPermissionTemplateMirror(context: Context, template: PermissionTemplate) {
            context.getSharedPreferences(LAYOUT_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(LAYOUT_KEY_DEFAULT_PERM, template.id)
                .apply()
        }

        @Synchronized
        internal fun phoneCursorPreferences(context: Context): SharedPreferences {
            val prefs = context.getSharedPreferences(CURSOR_PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.contains(CURSOR_KEY_STYLE)) {
                val legacy = context.getSharedPreferences(LEGACY_CURSOR_PREFS_NAME, Context.MODE_PRIVATE)
                if (legacy.contains(CURSOR_KEY_STYLE)) {
                    prefs.edit()
                        .putString(CURSOR_KEY_STYLE, PhoneCursorStyle.fromId(legacy.getString(CURSOR_KEY_STYLE, null)).id)
                        .putString(CURSOR_KEY_PATH, legacy.getString(CURSOR_KEY_PATH, ""))
                        .putFloat(CURSOR_KEY_HOTSPOT_X, legacy.getFloat(CURSOR_KEY_HOTSPOT_X, 0.5f))
                        .putFloat(CURSOR_KEY_HOTSPOT_Y, legacy.getFloat(CURSOR_KEY_HOTSPOT_Y, 0.5f))
                        .apply()
                }
            }
            return prefs
        }

        @Synchronized
        private fun writeCursorMirror(context: Context, visual: VisualBrandingConfig) {
            context.getSharedPreferences(CURSOR_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(CURSOR_KEY_STYLE, visual.phoneCursorStyle.id)
                .putString(CURSOR_KEY_PATH, visual.customCursorPath)
                .putFloat(CURSOR_KEY_HOTSPOT_X, visual.customCursorHotspotX)
                .putFloat(CURSOR_KEY_HOTSPOT_Y, visual.customCursorHotspotY)
                .apply()
        }
    }

    val state: Flow<AppPreferencesState> = context.dataStore.data.map { prefs ->
        val layout = readLayout(prefs)
        // Keep SharedPreferences mirror aligned on cold start even for users upgrading from older versions
        if (prefs[Keys.DEFAULT_PERM_TEMPLATE] != null) {
            writeDefaultPermissionTemplateMirror(context, layout.defaultPermissionTemplate)
        }
        AppPreferencesState(
            theme = readTheme(prefs),
            visual = readVisual(prefs),
            layout = layout,
            workspace = readWorkspace(prefs),
        )
    }

    suspend fun updateTheme(transform: (ThemeConfig) -> ThemeConfig) {
        context.dataStore.edit { prefs ->
            val next = transform(readTheme(prefs))
            prefs[Keys.THEME_PRESET] = next.preset.id
            prefs[Keys.AUTO_MATCH_PROVIDER] = next.autoMatchProviderTheme
            prefs[Keys.CUSTOM_HUE] = next.customHue
            prefs[Keys.CUSTOM_CHROMA] = next.customChroma
            prefs[Keys.PALETTE_STYLE] = next.paletteStyle.id
            prefs[Keys.DARK_MODE] = next.darkMode.id
            prefs[Keys.AMOLED_BLACK] = next.amoledBlack
            prefs[Keys.CORNER_STYLE] = next.cornerStyle.id
            prefs[Keys.MOTION_STYLE] = next.motionStyle.id
            prefs[Keys.AURORA_BACKDROP] = next.auroraBackdrop
            prefs[Keys.HAPTICS_ENABLED] = next.hapticsEnabled
        }
    }

    suspend fun updateVisual(transform: (VisualBrandingConfig) -> VisualBrandingConfig) {
        var appliedNext: VisualBrandingConfig? = null
        context.dataStore.edit { prefs ->
            val next = transform(readVisual(prefs))
            appliedNext = next
            prefs[Keys.FONT_OPTION] = next.fontOption.id
            prefs[Keys.CUSTOM_FONT_PATH] = next.customFontPath
            prefs[Keys.CUSTOM_FONT_NAME] = next.customFontName
            prefs[Keys.FONT_SCALE] = next.fontScale.coerceIn(0.85f, 1.20f)
            prefs[Keys.WALLPAPER_PATH] = next.wallpaperPath
            prefs[Keys.WALLPAPER_STYLE] = next.wallpaperStyle.id
            prefs[Keys.WALLPAPER_BLUR] = next.wallpaperBlurDp.coerceIn(0f, 36f)
            prefs[Keys.WALLPAPER_SCRIM] = next.wallpaperScrimAlpha.coerceIn(0.15f, 0.90f)
            prefs[Keys.WALLPAPER_REV] = next.wallpaperRevision
            prefs[Keys.APP_ICON] = next.appIcon.id
            prefs[phoneCursorStyleKey] = next.phoneCursorStyle.id
            prefs[Keys.CUSTOM_CURSOR_PATH] = next.customCursorPath
            prefs[Keys.CUSTOM_CURSOR_NAME] = next.customCursorName
            prefs[Keys.CUSTOM_CURSOR_HOTSPOT_X] = next.customCursorHotspotX.coerceIn(0f, 1f)
            prefs[Keys.CUSTOM_CURSOR_HOTSPOT_Y] = next.customCursorHotspotY.coerceIn(0f, 1f)
            prefs[Keys.CUSTOM_CURSOR_REV] = next.customCursorRevision
            prefs[Keys.THINKING_THUMB_STYLE] = next.thinkingThumbStyle.id
        }
        appliedNext?.let { next ->
            writeCursorMirror(context, next)
            com.moonswell.app.system.MoonswellAccessibilityService.updateCursorAppearance(
                style = next.phoneCursorStyle,
                customPath = next.customCursorPath,
                hotspotXFrac = next.customCursorHotspotX,
                hotspotYFrac = next.customCursorHotspotY,
            )
        }
    }

    suspend fun updateLayout(transform: (LayoutConfig) -> LayoutConfig): LayoutConfig {
        lateinit var appliedNext: LayoutConfig
        context.dataStore.edit { prefs ->
            val next = transform(readLayout(prefs))
            appliedNext = next
            prefs[Keys.DOCK_ORDER] = LayoutSanitizer.encodeDockOrder(next.dockOrder)
            prefs[Keys.DOCK_HIDDEN] = LayoutSanitizer.encodeHiddenDock(next.hiddenDockTabs)
            prefs[Keys.DOCK_COMPACT] = next.compactDockIconsOnly
            prefs[Keys.SHOW_TELEMETRY_HUD] = next.showTelemetryHudBar
            prefs[Keys.SHOW_QUICK_PROMPTS] = next.showQuickPrompts
            prefs[Keys.NEW_SESSION_WIDGET] = next.newSessionWidget.id
            prefs[Keys.DEFAULT_PERM_TEMPLATE] = next.defaultPermissionTemplate.id
        }
        writeDefaultPermissionTemplateMirror(context, appliedNext.defaultPermissionTemplate)
        return appliedNext
    }

    suspend fun updateWorkspace(transform: (WorkspaceConfig) -> WorkspaceConfig) {
        context.dataStore.edit { prefs ->
            val next = transform(readWorkspace(prefs))
            prefs[Keys.WEB_URL] = next.remoteWebUrl.trim()
            prefs[Keys.ACP_PREVIEW_ENDPOINT] = next.acpPreviewEndpoint.trim()
            prefs[Keys.APP_LANGUAGE] = next.appLanguage.id
            prefs[Keys.CUSTOM_THINKING_TIERS_JSON] = next.customThinkingTiersJson
        }
    }

    private fun readTheme(prefs: Preferences): ThemeConfig {
        val preset = ThemePreset.fromId(prefs[Keys.THEME_PRESET])
        return ThemeConfig(
            preset = preset,
            autoMatchProviderTheme = prefs[Keys.AUTO_MATCH_PROVIDER] ?: true,
            customHue = prefs[Keys.CUSTOM_HUE] ?: preset.seedHue,
            customChroma = prefs[Keys.CUSTOM_CHROMA] ?: preset.seedChroma,
            paletteStyle = PaletteStyle.fromId(prefs[Keys.PALETTE_STYLE]),
            darkMode = DarkModeOption.fromId(prefs[Keys.DARK_MODE]),
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            cornerStyle = CornerStyle.fromId(prefs[Keys.CORNER_STYLE]),
            motionStyle = MotionStyle.fromId(prefs[Keys.MOTION_STYLE]),
            auroraBackdrop = prefs[Keys.AURORA_BACKDROP] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        )
    }

    private fun readVisual(prefs: Preferences): VisualBrandingConfig = VisualBrandingConfig(
        fontOption = FontOption.fromId(prefs[Keys.FONT_OPTION]),
        customFontPath = prefs[Keys.CUSTOM_FONT_PATH] ?: "",
        customFontName = prefs[Keys.CUSTOM_FONT_NAME] ?: "",
        fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.20f),
        wallpaperPath = prefs[Keys.WALLPAPER_PATH] ?: "",
        wallpaperStyle = WallpaperStyle.fromId(prefs[Keys.WALLPAPER_STYLE]),
        wallpaperBlurDp = (prefs[Keys.WALLPAPER_BLUR] ?: 10f).coerceIn(0f, 36f),
        wallpaperScrimAlpha = (prefs[Keys.WALLPAPER_SCRIM] ?: 0.56f).coerceIn(0.15f, 0.90f),
        wallpaperRevision = prefs[Keys.WALLPAPER_REV] ?: 0L,
        appIcon = AppIconOption.fromId(prefs[Keys.APP_ICON]),
        phoneCursorStyle = PhoneCursorStyle.fromId(prefs[phoneCursorStyleKey]),
        customCursorPath = prefs[Keys.CUSTOM_CURSOR_PATH] ?: "",
        customCursorName = prefs[Keys.CUSTOM_CURSOR_NAME] ?: "",
        customCursorHotspotX = (prefs[Keys.CUSTOM_CURSOR_HOTSPOT_X] ?: 0.5f).coerceIn(0f, 1f),
        customCursorHotspotY = (prefs[Keys.CUSTOM_CURSOR_HOTSPOT_Y] ?: 0.5f).coerceIn(0f, 1f),
        customCursorRevision = prefs[Keys.CUSTOM_CURSOR_REV] ?: 0L,
        thinkingThumbStyle = ThinkingThumbStyle.fromId(prefs[Keys.THINKING_THUMB_STYLE]),
    )

    private fun readLayout(prefs: Preferences): LayoutConfig = LayoutConfig(
        dockOrder = LayoutSanitizer.decodeDockOrder(prefs[Keys.DOCK_ORDER]),
        hiddenDockTabs = LayoutSanitizer.decodeHiddenDock(prefs[Keys.DOCK_HIDDEN]),
        compactDockIconsOnly = prefs[Keys.DOCK_COMPACT] ?: false,
        showTelemetryHudBar = prefs[Keys.SHOW_TELEMETRY_HUD] ?: true,
        showQuickPrompts = prefs[Keys.SHOW_QUICK_PROMPTS] ?: true,
        newSessionWidget = NewSessionWidgetOption.fromId(prefs[Keys.NEW_SESSION_WIDGET]),
        defaultPermissionTemplate = PermissionTemplate.fromId(prefs[Keys.DEFAULT_PERM_TEMPLATE]),
    )

    private fun readWorkspace(prefs: Preferences): WorkspaceConfig {
        val savedUrl = prefs[Keys.WEB_URL]
        return WorkspaceConfig(
            remoteWebUrl = if (savedUrl.isNullOrBlank()) WorkspaceConfig.DEFAULT_REMOTE_WEB_URL else savedUrl,
            acpPreviewEndpoint = prefs[Keys.ACP_PREVIEW_ENDPOINT] ?: "",
            appLanguage = AppLanguage.fromId(prefs[Keys.APP_LANGUAGE]),
            customThinkingTiersJson = prefs[Keys.CUSTOM_THINKING_TIERS_JSON] ?: "",
        )
    }
}
