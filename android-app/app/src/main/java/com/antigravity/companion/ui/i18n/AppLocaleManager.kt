package com.antigravity.companion.ui.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalResources
import com.antigravity.companion.R
import com.antigravity.companion.data.AppIconOption
import com.antigravity.companion.data.AppLanguage
import com.antigravity.companion.data.ChatAttachmentKind
import com.antigravity.companion.data.CornerStyle
import com.antigravity.companion.data.DarkModeOption
import com.antigravity.companion.data.DockTabId
import com.antigravity.companion.data.FontOption
import com.antigravity.companion.data.McpArchiveRuntime
import com.antigravity.companion.data.MemoryCategory
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.data.NewSessionWidgetOption
import com.antigravity.companion.data.PaletteStyle
import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.PhoneCursorStyle
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.SkillEntry
import com.antigravity.companion.data.StatsChartType
import com.antigravity.companion.data.StatsMetric
import com.antigravity.companion.data.StatsTimeRange
import com.antigravity.companion.data.SubSessionStatus
import com.antigravity.companion.data.ThemePreset
import com.antigravity.companion.data.ThinkingThumbStyle
import com.antigravity.companion.data.ThinkingTier
import com.antigravity.companion.data.ToolCategory
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.data.ToolRiskLevel
import com.antigravity.companion.data.WallpaperStyle
import com.antigravity.companion.harness.MentionKind
import com.antigravity.companion.harness.MentionOption
import com.antigravity.companion.ui.components.CalloutType
import java.util.Locale

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.SYSTEM }
val LocalLocalizedResources = staticCompositionLocalOf<android.content.res.Resources?> { null }

/**
 * Runtime locale coordinator for Moonswell's 4-language i18n (English / zh-CN / Japanese / Korean).
 * - Creates a configuration-scoped Resources instance for instant live Compose recomposition without
 *   overriding `LocalContext` (keeping Activity Context intact for Custom Tabs & system pickers);
 * - Syncs Android 13–15 native `LocaleManager.applicationLocales` so System Settings stays aligned.
 */
object AppLocaleManager {

    fun createLocalizedResources(base: Context, language: AppLanguage): android.content.res.Resources {
        return runCatching {
            val cfg = Configuration(base.resources.configuration)
            if (language == AppLanguage.SYSTEM) {
                val sysLocales = android.content.res.Resources.getSystem().configuration.locales
                if (!sysLocales.isEmpty) {
                    cfg.setLocales(sysLocales)
                    cfg.setLocale(sysLocales[0])
                    return@runCatching base.createConfigurationContext(cfg).resources
                }
                return@runCatching base.resources
            }
            val locale = Locale.forLanguageTag(language.bcp47Tag)
            cfg.setLocale(locale)
            cfg.setLocales(LocaleList(locale))
            base.createConfigurationContext(cfg).resources
        }.getOrElse { base.resources }
    }

    internal fun sameLocaleChoice(currentTags: String, language: AppLanguage): Boolean {
        val cur = currentTags.trim()
        if (language == AppLanguage.SYSTEM) return cur.isEmpty()
        if (cur.isEmpty()) return false
        val firstTag = cur.substringBefore(',').trim()
        val curLocale = Locale.forLanguageTag(firstTag)
        val targetLocale = Locale.forLanguageTag(language.bcp47Tag)
        if (!curLocale.language.equals(targetLocale.language, ignoreCase = true)) return false
        if (targetLocale.country.isNotEmpty() && curLocale.country.isNotEmpty()) {
            return curLocale.country.equals(targetLocale.country, ignoreCase = true)
        }
        return true
    }

    /**
     * Syncs Android 13–15 per-app LocaleManager ONLY when explicitly triggered by user selection.
     * Never call from a startup LaunchedEffect before DataStore finishes loading, otherwise an
     * initial default value could fight the saved locale and trigger an Activity recreation loop.
     */
    fun syncSystemAppLocales(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java) ?: return
                val currentTags = lm.applicationLocales.toLanguageTags()
                if (sameLocaleChoice(currentTags, language)) return
                val target = if (language == AppLanguage.SYSTEM) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(language.bcp47Tag)
                }
                lm.applicationLocales = target
            }
        }
    }
}

@Composable
fun tr(@StringRes resId: Int, vararg args: Any): String {
    val res = LocalLocalizedResources.current ?: LocalResources.current
    return if (args.isEmpty()) res.getString(resId) else res.getString(resId, *args)
}

@Composable
fun localizedQuantity(@PluralsRes resId: Int, count: Int, vararg args: Any): String {
    val resources = LocalLocalizedResources.current ?: LocalResources.current
    return resources.getQuantityString(resId, count, *args)
}

@Composable
fun AppLanguage.localizedLabel(): String = when (this) {
    AppLanguage.SYSTEM -> tr(R.string.lang_system)
    else -> nativeLabel
}

@Composable
fun DockTabId.localizedLabel(): String = when (this) {
    DockTabId.WORKSPACE -> tr(R.string.tab_workspace)
    DockTabId.STATS -> tr(R.string.tab_stats)
    DockTabId.PLUGINS -> tr(R.string.tab_plugins)
    DockTabId.KEYS -> tr(R.string.tab_keys)
    DockTabId.SETTINGS -> tr(R.string.tab_settings)
}

@Composable
fun ProviderType.localizedLabel(): String = when (this) {
    ProviderType.CUSTOM -> tr(R.string.provider_custom)
    else -> displayName
}

@Composable
fun ThemePreset.localizedLabel(): String = when (this) {
    ThemePreset.DYNAMIC -> tr(R.string.theme_preset_dynamic)
    ThemePreset.EMERALD -> tr(R.string.theme_preset_emerald)
    ThemePreset.AMBER -> tr(R.string.theme_preset_amber)
    ThemePreset.ROSE -> tr(R.string.theme_preset_rose)
    ThemePreset.CUSTOM -> tr(R.string.theme_preset_custom)
    else -> label
}

@Composable
fun ThemePreset.localizedSubtitle(): String = when (this) {
    ThemePreset.GEMINI_PRISM -> tr(R.string.theme_sub_gemini)
    ThemePreset.OPENAI_MONO -> tr(R.string.theme_sub_openai)
    ThemePreset.ANTHROPIC_CLAUDE -> tr(R.string.theme_sub_anthropic)
    ThemePreset.DEEPSEEK_OCEAN -> tr(R.string.theme_sub_deepseek)
    ThemePreset.DYNAMIC -> tr(R.string.theme_sub_dynamic)
    ThemePreset.EMERALD -> tr(R.string.theme_sub_emerald)
    ThemePreset.AMBER -> tr(R.string.theme_sub_amber)
    ThemePreset.ROSE -> tr(R.string.theme_sub_rose)
    ThemePreset.CUSTOM -> tr(R.string.theme_sub_custom)
}

@Composable
fun DarkModeOption.localizedLabel(): String = when (this) {
    DarkModeOption.SYSTEM -> tr(R.string.theme_dark_system)
    DarkModeOption.LIGHT -> tr(R.string.theme_dark_light)
    DarkModeOption.DARK -> tr(R.string.theme_dark_dark)
}

@Composable
fun PaletteStyle.localizedLabel(): String = when (this) {
    PaletteStyle.TONAL_SPOT -> tr(R.string.palette_tonal)
    PaletteStyle.VIBRANT -> tr(R.string.palette_vibrant)
    PaletteStyle.EXPRESSIVE -> tr(R.string.palette_expressive)
    PaletteStyle.NEUTRAL -> tr(R.string.palette_neutral)
}

@Composable
fun CornerStyle.localizedLabel(): String = when (this) {
    CornerStyle.EXPRESSIVE -> tr(R.string.corner_expressive)
    CornerStyle.BALANCED -> tr(R.string.corner_balanced)
    CornerStyle.MINIMAL -> tr(R.string.corner_minimal)
}

@Composable
fun MotionStyle.localizedLabel(): String = when (this) {
    MotionStyle.BOUNCY -> tr(R.string.motion_bouncy)
    MotionStyle.SMOOTH -> tr(R.string.motion_smooth)
    MotionStyle.REDUCED -> tr(R.string.motion_reduced)
}

@Composable
fun FontOption.localizedLabel(): String = when (this) {
    FontOption.SYSTEM -> tr(R.string.font_system)
    FontOption.SANS -> tr(R.string.font_sans)
    FontOption.SERIF -> tr(R.string.font_serif)
    FontOption.MONO -> tr(R.string.font_mono)
    FontOption.CUSTOM_FILE -> tr(R.string.font_custom)
}

@Composable
fun WallpaperStyle.localizedLabel(): String = when (this) {
    WallpaperStyle.HEADER_FADE -> tr(R.string.wallpaper_header)
    WallpaperStyle.AMBIENT_MIST -> tr(R.string.wallpaper_mist)
    WallpaperStyle.FROSTED_GLASS -> tr(R.string.wallpaper_frosted)
    WallpaperStyle.CHAT_ONLY -> tr(R.string.wallpaper_chat)
}

@Composable
fun NewSessionWidgetOption.localizedLabel(): String = when (this) {
    NewSessionWidgetOption.GITHUB_HEATMAP -> tr(R.string.widget_heatmap)
    NewSessionWidgetOption.TODAY_SUMMARY -> tr(R.string.widget_today)
    NewSessionWidgetOption.MINI_TREND -> tr(R.string.widget_trend)
    NewSessionWidgetOption.NONE -> tr(R.string.widget_none)
}

@Composable
fun PermissionTemplate.localizedLabel(): String = when (this) {
    PermissionTemplate.STRICT -> tr(R.string.perm_strict)
    PermissionTemplate.BALANCED -> tr(R.string.perm_balanced)
    PermissionTemplate.TURBO -> tr(R.string.perm_turbo)
}

@Composable
fun PermissionTemplate.localizedSummary(): String = when (this) {
    PermissionTemplate.STRICT -> tr(R.string.perm_strict_summary)
    PermissionTemplate.BALANCED -> tr(R.string.perm_balanced_summary)
    PermissionTemplate.TURBO -> tr(R.string.perm_turbo_summary)
}

@Composable
fun PhoneCursorStyle.localizedLabel(): String = when (this) {
    PhoneCursorStyle.MOONFLOW_DROPLET -> tr(R.string.cursor_droplet)
    PhoneCursorStyle.LUMINOUS_ORB -> tr(R.string.cursor_orb)
    PhoneCursorStyle.MOONFLOW_CREST -> tr(R.string.cursor_crest)
    PhoneCursorStyle.CUSTOM_ICON -> tr(R.string.cursor_custom)
}

@Composable
fun PhoneCursorStyle.localizedDesc(): String = when (this) {
    PhoneCursorStyle.MOONFLOW_DROPLET -> tr(R.string.cursor_droplet_desc)
    PhoneCursorStyle.LUMINOUS_ORB -> tr(R.string.cursor_orb_desc)
    PhoneCursorStyle.MOONFLOW_CREST -> tr(R.string.cursor_crest_desc)
    PhoneCursorStyle.CUSTOM_ICON -> tr(R.string.cursor_custom_desc)
}

@Composable
fun ThinkingThumbStyle.localizedLabel(): String = when (this) {
    ThinkingThumbStyle.LUNAR_PHASE -> tr(R.string.thinking_thumb_lunar)
    ThinkingThumbStyle.SOLID_ORB -> tr(R.string.thinking_thumb_orb)
}

@Composable
fun ThinkingThumbStyle.localizedDesc(): String = when (this) {
    ThinkingThumbStyle.LUNAR_PHASE -> tr(R.string.thinking_thumb_lunar_desc)
    ThinkingThumbStyle.SOLID_ORB -> tr(R.string.thinking_thumb_orb_desc)
}

@Composable
fun ThinkingTier.localizedLabel(): String = when (id.lowercase()) {
    "off" -> tr(R.string.thinking_tier_off)
    "auto" -> tr(R.string.thinking_tier_auto)
    "minimal" -> tr(R.string.thinking_tier_minimal)
    "low" -> tr(R.string.thinking_tier_low)
    "medium" -> tr(R.string.thinking_tier_medium)
    "high" -> tr(R.string.thinking_tier_high)
    "xhigh" -> tr(R.string.thinking_tier_xhigh)
    "max" -> tr(R.string.thinking_tier_max)
    else -> label
}

@Composable
fun ThinkingTier.localizedDescription(): String {
    val w = wireValue.trim().lowercase()
    if (w.startsWith("budget:")) {
        val tok = w.removePrefix("budget:").trim()
        if (tok.isNotEmpty()) return tr(R.string.thinking_desc_budget, tok)
    }
    return when (id.lowercase()) {
        "off" -> tr(R.string.thinking_desc_off)
        "auto" -> tr(R.string.thinking_desc_auto)
        "minimal" -> tr(R.string.thinking_desc_minimal)
        "low" -> tr(R.string.thinking_desc_low)
        "medium" -> tr(R.string.thinking_desc_medium)
        "high" -> tr(R.string.thinking_desc_high)
        "xhigh" -> tr(R.string.thinking_desc_xhigh)
        "max" -> tr(R.string.thinking_desc_max)
        else -> description
    }
}

@Composable
fun MemoryCategory.localizedLabel(): String = when (this) {
    MemoryCategory.PREFERENCE -> tr(R.string.memory_cat_preference)
    MemoryCategory.PROJECT -> tr(R.string.memory_cat_project)
    MemoryCategory.PERSON -> tr(R.string.memory_cat_person)
    MemoryCategory.FACT -> tr(R.string.memory_cat_fact)
    MemoryCategory.WORKFLOW -> tr(R.string.memory_cat_workflow)
    MemoryCategory.CUSTOM -> tr(R.string.memory_cat_custom)
}

@Composable
fun StatsTimeRange.localizedLabel(): String = when (this) {
    StatsTimeRange.HOUR_24 -> tr(R.string.stats_range_hour)
    StatsTimeRange.DAY_14 -> tr(R.string.stats_range_day)
    StatsTimeRange.WEEK_12 -> tr(R.string.stats_range_week)
    StatsTimeRange.MONTH_12 -> tr(R.string.stats_range_month)
}

@Composable
fun StatsMetric.localizedLabel(): String = when (this) {
    StatsMetric.TOKENS -> tr(R.string.stats_metric_tokens)
    StatsMetric.COST -> tr(R.string.stats_metric_cost)
    StatsMetric.CACHE -> tr(R.string.stats_metric_cache)
}

@Composable
fun StatsChartType.localizedLabel(): String = when (this) {
    StatsChartType.BAR -> tr(R.string.stats_chart_bar)
    StatsChartType.AREA -> tr(R.string.stats_chart_area)
    StatsChartType.DONUT -> tr(R.string.stats_chart_donut)
}

@Composable
fun ToolCategory.localizedLabel(): String = when (this) {
    ToolCategory.ALL -> tr(R.string.tool_cat_all)
    ToolCategory.WEB -> tr(R.string.tool_cat_web)
    ToolCategory.DEVICE -> tr(R.string.tool_cat_device)
    ToolCategory.GALLERY -> tr(R.string.tool_cat_gallery)
    ToolCategory.APPS -> tr(R.string.tool_cat_apps)
    ToolCategory.PHONE_USE -> tr(R.string.tool_cat_phone_use)
    ToolCategory.AGENT -> tr(R.string.tool_cat_agent)
    ToolCategory.NOTIFY -> tr(R.string.tool_cat_notify)
    ToolCategory.PLUGIN -> tr(R.string.tool_cat_plugin)
}

@Composable
fun ToolRiskLevel.localizedLabel(): String = when (this) {
    ToolRiskLevel.READ_ONLY -> tr(R.string.risk_read_only)
    ToolRiskLevel.NOTIFY -> tr(R.string.risk_notify)
    ToolRiskLevel.CONFIG_WRITE -> tr(R.string.risk_config_write)
    ToolRiskLevel.EXTERNAL -> tr(R.string.risk_external)
}

@Composable
fun ToolPermissionOverride.localizedLabel(): String = when (this) {
    ToolPermissionOverride.INHERIT -> tr(R.string.perm_rule_inherit)
    ToolPermissionOverride.ASK -> tr(R.string.perm_rule_ask)
    ToolPermissionOverride.ALLOW -> tr(R.string.perm_rule_allow)
    ToolPermissionOverride.DENY -> tr(R.string.perm_rule_deny)
}

@Composable
fun McpArchiveRuntime.localizedLabel(): String = when (this) {
    McpArchiveRuntime.REMOTE_HTTP -> tr(R.string.mcp_rt_remote_http)
    McpArchiveRuntime.DECLARATIVE_HTTP -> tr(R.string.mcp_rt_declarative)
    McpArchiveRuntime.NODE_STDIO -> tr(R.string.mcp_rt_node_stdio)
    McpArchiveRuntime.PYTHON_STDIO -> tr(R.string.mcp_rt_python_stdio)
    McpArchiveRuntime.UNKNOWN -> tr(R.string.mcp_rt_unknown)
}

@Composable
fun SubSessionStatus.localizedLabel(): String = when (this) {
    SubSessionStatus.NONE -> tr(R.string.sub_status_spectator)
    SubSessionStatus.RUNNING -> tr(R.string.sub_status_running)
    SubSessionStatus.COMPLETED -> tr(R.string.sub_status_completed)
    SubSessionStatus.FAILED -> tr(R.string.sub_status_failed)
}

@Composable
fun AppIconOption.localizedLabel(): String = when (this) {
    AppIconOption.AURORA -> tr(R.string.icon_aurora)
    AppIconOption.OBSIDIAN -> tr(R.string.icon_obsidian)
    AppIconOption.MINT -> tr(R.string.icon_mint)
    AppIconOption.AMBER -> tr(R.string.icon_amber)
    AppIconOption.ROSE -> tr(R.string.icon_rose)
    AppIconOption.MINIMAL -> tr(R.string.icon_minimal)
}

@Composable
fun ChatAttachmentKind.localizedLabel(): String = when (this) {
    ChatAttachmentKind.IMAGE -> tr(R.string.att_kind_image)
    ChatAttachmentKind.PDF -> tr(R.string.att_kind_pdf)
    ChatAttachmentKind.TEXT_FILE -> tr(R.string.att_kind_file)
}

@Composable
fun CalloutType.localizedBadge(): String = when (this) {
    CalloutType.NOTE -> tr(R.string.callout_note)
    CalloutType.TIP -> tr(R.string.callout_tip)
    CalloutType.IMPORTANT -> tr(R.string.callout_important)
    CalloutType.WARNING -> tr(R.string.callout_warning)
    CalloutType.CAUTION -> tr(R.string.callout_caution)
}

@Composable
fun MentionOption.localizedTitle(): String = when {
    id == "gen_ui" -> tr(R.string.mention_ui_title)
    id == "web_search" -> tr(R.string.mention_web_title)
    id == "phone_use" -> tr(R.string.mention_phone_title)
    id == "gallery" -> tr(R.string.mention_gallery_title)
    id == "subsession" -> tr(R.string.mention_sub_title)
    id == "memory" -> tr(R.string.mention_mem_title)
    id == "agents_md" -> tr(R.string.mention_agents_title)
    id == "device" -> tr(R.string.mention_device_title)
    kind == MentionKind.AGENT_DOC -> tr(R.string.mention_doc_title, tag.removePrefix("@doc:"))
    else -> title
}

@Composable
fun MentionOption.localizedSubtitle(): String = when {
    id == "gen_ui" -> tr(R.string.mention_ui_sub)
    id == "web_search" -> tr(R.string.mention_web_sub)
    id == "phone_use" -> tr(R.string.mention_phone_sub)
    id == "gallery" -> tr(R.string.mention_gallery_sub)
    id == "subsession" -> tr(R.string.mention_sub_sub)
    id == "memory" -> tr(R.string.mention_mem_sub)
    id == "agents_md" -> tr(R.string.mention_agents_sub)
    id == "device" -> tr(R.string.mention_device_sub)
    kind == MentionKind.AGENT_DOC -> if (subtitle.contains("主规范") || subtitle.contains("Primary")) {
        tr(R.string.agents_primary_badge)
    } else {
        tr(R.string.mention_doc_extra_sub)
    }
    kind == MentionKind.SKILL -> when (tag.removePrefix("@skill:").lowercase()) {
        "mobile-notifier" -> tr(R.string.skill_desc_mobile_notifier)
        "pricing-manager" -> tr(R.string.skill_desc_pricing_manager)
        "gallery-finder" -> tr(R.string.skill_desc_gallery_finder)
        else -> subtitle.ifBlank { tr(R.string.mention_skill_fallback_sub) }
    }
    else -> subtitle
}

@Composable
fun SkillEntry.localizedDescription(): String = when {
    id == "skill_mobile_notifier" || name.equals("mobile-notifier", ignoreCase = true) -> tr(R.string.skill_desc_mobile_notifier)
    id == "skill_pricing_manager" || name.equals("pricing-manager", ignoreCase = true) -> tr(R.string.skill_desc_pricing_manager)
    id == "skill_gallery_finder" || name.equals("gallery-finder", ignoreCase = true) -> tr(R.string.skill_desc_gallery_finder)
    else -> description
}

@Composable
fun localizedToolDescription(toolName: String, fallback: String): String = when (toolName) {
    "web_search" -> tr(R.string.tool_desc_web_search)
    "web_fetch_page" -> tr(R.string.tool_desc_web_fetch_page)
    "ui_generative_render" -> tr(R.string.tool_desc_ui_generative_render)
    "subsession_spawn" -> tr(R.string.tool_desc_subsession_spawn)
    "session_list_all" -> tr(R.string.tool_desc_session_list_all)
    "session_read_messages" -> tr(R.string.tool_desc_session_read_messages)
    "phone_ui_tree" -> tr(R.string.tool_desc_phone_ui_tree)
    "phone_screenshot" -> tr(R.string.tool_desc_phone_screenshot)
    "phone_tap_text" -> tr(R.string.tool_desc_phone_tap_text)
    "phone_tap" -> tr(R.string.tool_desc_phone_tap)
    "phone_swipe" -> tr(R.string.tool_desc_phone_swipe)
    "phone_type_text" -> tr(R.string.tool_desc_phone_type_text)
    "phone_global_action" -> tr(R.string.tool_desc_phone_global_action)
    "phone_wait" -> tr(R.string.tool_desc_phone_wait)
    "phone_request_user_handoff" -> tr(R.string.tool_desc_phone_request_user_handoff)
    "device_flashlight" -> tr(R.string.tool_desc_device_flashlight)
    "device_connectivity_panel" -> tr(R.string.tool_desc_device_connectivity_panel)
    "device_status" -> tr(R.string.tool_desc_device_status)
    "device_list_apps" -> tr(R.string.tool_desc_device_list_apps)
    "device_launch_app" -> tr(R.string.tool_desc_device_launch_app)
    "gallery_search_media" -> tr(R.string.tool_desc_gallery_search_media)
    "gallery_inspect_media" -> tr(R.string.tool_desc_gallery_inspect_media)
    "send_test_notification" -> tr(R.string.tool_desc_send_test_notification)
    "skill_list" -> tr(R.string.tool_desc_skill_list)
    "skill_read" -> tr(R.string.tool_desc_skill_read)
    "skill_create_or_update" -> tr(R.string.tool_desc_skill_create_or_update)
    "agents_md_list" -> tr(R.string.tool_desc_agents_md_list)
    "agents_md_read" -> tr(R.string.tool_desc_agents_md_read)
    "agents_md_write" -> tr(R.string.tool_desc_agents_md_write)
    "memory_list" -> tr(R.string.tool_desc_memory_list)
    "memory_read" -> tr(R.string.tool_desc_memory_read)
    "memory_upsert" -> tr(R.string.tool_desc_memory_upsert)
    "memory_link" -> tr(R.string.tool_desc_memory_link)
    "memory_delete" -> tr(R.string.tool_desc_memory_delete)
    "memory_append" -> tr(R.string.tool_desc_memory_append)
    "memory_replace" -> tr(R.string.tool_desc_memory_replace)
    "mcp_install_from_github" -> tr(R.string.tool_desc_mcp_install_from_github)
    "mcp_list_managed_archives" -> tr(R.string.tool_desc_mcp_list_managed_archives)
    "pricing_sync_online" -> tr(R.string.tool_desc_pricing_sync_online)
    "pricing_set_override" -> tr(R.string.tool_desc_pricing_set_override)
    else -> fallback
}
