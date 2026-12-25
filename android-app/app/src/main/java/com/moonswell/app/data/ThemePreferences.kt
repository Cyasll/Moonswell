package com.moonswell.app.data

enum class ThemePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val seedHue: Float,
    val seedChroma: Float,
    val defaultStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val isProviderBrand: Boolean = false,
) {
    GEMINI_PRISM("gemini_prism", "Google AI Studio", "流光星芒", 252f, 0.19f, PaletteStyle.EXPRESSIVE, true),
    OPENAI_MONO("openai_mono", "OpenAI", "黑白极简", 240f, 0.005f, PaletteStyle.NEUTRAL, true),
    ANTHROPIC_CLAUDE("anthropic_claude", "Anthropic", "暖橙羊皮纸", 36f, 0.145f, PaletteStyle.TONAL_SPOT, true),
    DEEPSEEK_OCEAN("deepseek_ocean", "DeepSeek", "深海鲸蓝", 232f, 0.195f, PaletteStyle.EXPRESSIVE, true),
    DYNAMIC("dynamic", "系统动态", "Material You", 258f, 0.16f, PaletteStyle.TONAL_SPOT, false),
    EMERALD("emerald", "冷杉青", "通透松林", 162f, 0.15f, PaletteStyle.TONAL_SPOT, false),
    AMBER("amber", "琥珀金", "温润落日", 58f, 0.16f, PaletteStyle.VIBRANT, false),
    ROSE("rose", "樱雾粉", "柔雾玫瑰", 352f, 0.17f, PaletteStyle.EXPRESSIVE, false),
    CUSTOM("custom", "自由调色", "OKLCH", 258f, 0.17f, PaletteStyle.TONAL_SPOT, false);

    companion object {
        fun fromId(id: String?): ThemePreset = when (id) {
            "aurora" -> GEMINI_PRISM
            "monochrome" -> OPENAI_MONO
            else -> entries.firstOrNull { it.id == id } ?: OPENAI_MONO
        }
    }
}

enum class PaletteStyle(val id: String, val label: String) {
    TONAL_SPOT("tonal_spot", "柔和"),
    VIBRANT("vibrant", "活力"),
    EXPRESSIVE("expressive", "撞色"),
    NEUTRAL("neutral", "极简");

    companion object {
        fun fromId(id: String?): PaletteStyle = entries.firstOrNull { it.id == id } ?: EXPRESSIVE
    }
}

enum class DarkModeOption(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromId(id: String?): DarkModeOption = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class CornerStyle(val id: String, val label: String) {
    EXPRESSIVE("expressive", "圆润"),
    BALANCED("balanced", "均衡"),
    MINIMAL("minimal", "利落");

    companion object {
        fun fromId(id: String?): CornerStyle = entries.firstOrNull { it.id == id } ?: EXPRESSIVE
    }
}

enum class MotionStyle(val id: String, val label: String) {
    BOUNCY("bouncy", "灵动回弹"),
    SMOOTH("smooth", "克制丝滑"),
    REDUCED("reduced", "极速精简");

    companion object {
        fun fromId(id: String?): MotionStyle = entries.firstOrNull { it.id == id } ?: BOUNCY
    }
}

enum class FontOption(val id: String, val label: String) {
    SYSTEM("system", "系统默认"),
    SANS("sans", "无衬线"),
    SERIF("serif", "衬线"),
    MONO("mono", "等宽"),
    CUSTOM_FILE("custom_file", "本地字体");

    companion object {
        fun fromId(id: String?): FontOption = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class WallpaperStyle(val id: String, val label: String) {
    HEADER_FADE("header_fade", "顶部渐变"),
    AMBIENT_MIST("ambient_mist", "弥散光感"),
    FROSTED_GLASS("frosted_glass", "磨砂玻璃"),
    CHAT_ONLY("chat_only", "仅对话页");

    companion object {
        fun fromId(id: String?): WallpaperStyle = entries.firstOrNull { it.id == id } ?: HEADER_FADE
    }
}

enum class NewSessionWidgetOption(val id: String, val label: String) {
    GITHUB_HEATMAP("heatmap", "热力图"),
    TODAY_SUMMARY("today", "今日摘要"),
    MINI_TREND("trend", "7 日趋势"),
    NONE("none", "隐藏");

    companion object {
        fun fromId(id: String?): NewSessionWidgetOption = entries.firstOrNull { it.id == id } ?: GITHUB_HEATMAP
    }
}

enum class AppIconOption(
    val id: String,
    val label: String,
    val aliasClassName: String,
    val previewBgStart: Long,
    val previewBgEnd: Long,
    val previewAccent: Long,
) {
    AURORA("aurora", "月涌", "com.moonswell.app.LauncherAurora", 0xFF0B2530, 0xFF0B2530, 0xFF83C8B6),
    OBSIDIAN("obsidian", "暗夜黑曜", "com.moonswell.app.LauncherObsidian", 0xFF09090B, 0xFF1C1C21, 0xFFFAFAFA),
    MINT("mint", "冷杉青月", "com.moonswell.app.LauncherMint", 0xFF052623, 0xFF0D4A43, 0xFF5EEAD4),
    AMBER("amber", "暖橙赤月", "com.moonswell.app.LauncherAmber", 0xFF1C1917, 0xFF472216, 0xFFD97757),
    ROSE("rose", "樱雾粉月", "com.moonswell.app.LauncherRose", 0xFF2E1025, 0xFF5E1B44, 0xFFF9A8D4),
    MINIMAL("minimal", "极简白月", "com.moonswell.app.LauncherMinimal", 0xFFF8FAFC, 0xFFE2E8F0, 0xFF0F172A);

    companion object {
        fun fromId(id: String?): AppIconOption = entries.firstOrNull { it.id == id } ?: AURORA
    }
}

enum class DockTabId(val id: String, val label: String, val required: Boolean) {
    WORKSPACE("workspace", "对话", required = true),
    STATS("stats", "统计", required = false),
    PLUGINS("plugins", "插件", required = false),
    KEYS("keys", "密钥", required = false),
    SETTINGS("settings", "设置", required = true);

    companion object {
        fun fromId(id: String): DockTabId? = entries.firstOrNull { it.id == id }
    }
}

data class ThemeConfig(
    val preset: ThemePreset = ThemePreset.OPENAI_MONO,
    val autoMatchProviderTheme: Boolean = true,
    val customHue: Float = 252f,
    val customChroma: Float = 0.18f,
    val paletteStyle: PaletteStyle = PaletteStyle.EXPRESSIVE,
    val darkMode: DarkModeOption = DarkModeOption.SYSTEM,
    val amoledBlack: Boolean = false,
    val cornerStyle: CornerStyle = CornerStyle.EXPRESSIVE,
    val motionStyle: MotionStyle = MotionStyle.BOUNCY,
    val auroraBackdrop: Boolean = true,
    val hapticsEnabled: Boolean = true,
) {
    val activeHue: Float
        get() = if (preset == ThemePreset.CUSTOM) customHue else preset.seedHue

    val activeChroma: Float
        get() = if (preset == ThemePreset.CUSTOM) customChroma else preset.seedChroma
}

enum class PhoneCursorStyle(
    val id: String,
    val label: String,
    val description: String,
) {
    MOONSWELL_DROPLET("moonswell_droplet", "弦月水滴", "轻指向弦月徽标（默认）"),
    LUMINOUS_ORB("luminous_orb", "流光圆点", "玻璃光核 + 光晕环"),
    MOONSWELL_CREST("moonswell_crest", "弦月圆标", "居中的月涌徽标"),
    CUSTOM_ICON("custom_icon", "自定义图标", "优先 .ico/.cur，兼容 .png");

    companion object {
        fun fromId(id: String?): PhoneCursorStyle = when (id) {
            "moonflow_droplet", "rounded_pointer", "crosshair_ring", null -> MOONSWELL_DROPLET
            "moonflow_crest" -> MOONSWELL_CREST
            else -> entries.firstOrNull { it.id == id } ?: MOONSWELL_DROPLET
        }
    }
}

enum class ArtworkStyle(val id: String) {
    MOONSWELL("moonswell"), EXPRESSIVE("expressive"), ORBIT("orbit"), ECLIPSE("eclipse");

    companion object {
        fun fromId(id: String?) = entries.find { it.id == id } ?: MOONSWELL
    }
}

enum class ThinkingThumbStyle(
    val id: String,
    val label: String,
    val description: String,
) {
    LUNAR_PHASE("lunar_phase", "月相插值", "本体随等级平滑演进月相"),
    SOLID_ORB("solid_orb", "实心圆点", "纯净流光实心圆球");

    companion object {
        fun fromId(id: String?): ThinkingThumbStyle = entries.firstOrNull { it.id == id } ?: LUNAR_PHASE
    }
}

enum class AppLanguage(
    val id: String,
    val bcp47Tag: String,
    val nativeLabel: String,
) {
    SYSTEM("system", "", "跟随系统"),
    ZH_CN("zh-CN", "zh-CN", "简体中文"),
    EN("en", "en", "English"),
    JA("ja", "ja", "日本語"),
    KO("ko", "ko", "한국어");

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class VisualBrandingConfig(
    val fontOption: FontOption = FontOption.SYSTEM,
    val customFontPath: String = "",
    val customFontName: String = "",
    val fontScale: Float = 1.0f,
    val wallpaperPath: String = "",
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.HEADER_FADE,
    val wallpaperBlurDp: Float = 10f,
    val wallpaperScrimAlpha: Float = 0.56f,
    val wallpaperRevision: Long = 0L,
    val appIcon: AppIconOption = AppIconOption.AURORA,
    val phoneCursorStyle: PhoneCursorStyle = PhoneCursorStyle.MOONSWELL_DROPLET,
    val customCursorPath: String = "",
    val customCursorName: String = "",
    val customCursorHotspotX: Float = 0.5f,
    val customCursorHotspotY: Float = 0.5f,
    val customCursorRevision: Long = 0L,
    val thinkingThumbStyle: ThinkingThumbStyle = ThinkingThumbStyle.LUNAR_PHASE,
    val thinkingStyle: ArtworkStyle = ArtworkStyle.MOONSWELL,
    val cursorArt: ArtworkStyle = ArtworkStyle.MOONSWELL,
    val capsuleArt: ArtworkStyle = ArtworkStyle.MOONSWELL,
) {
    /** Switching back to the new vector pointer never deletes a custom image or its hotspot. */
    fun withPhoneStyle(style: ArtworkStyle) = copy(
        phoneCursorStyle = PhoneCursorStyle.MOONSWELL_DROPLET,
        cursorArt = style, capsuleArt = style,
    )
    fun withPointer(style: ArtworkStyle) = copy(phoneCursorStyle = PhoneCursorStyle.MOONSWELL_DROPLET, cursorArt = style)
}

data class LayoutConfig(
    val dockOrder: List<DockTabId> = DockTabId.entries,
    val hiddenDockTabs: Set<DockTabId> = emptySet(),
    val compactDockIconsOnly: Boolean = false,
    val showTelemetryHudBar: Boolean = true,
    val showQuickPrompts: Boolean = true,
    val newSessionWidget: NewSessionWidgetOption = NewSessionWidgetOption.GITHUB_HEATMAP,
    val defaultPermissionTemplate: PermissionTemplate = PermissionTemplate.ON_DEMAND,
) {
    val visibleDockTabs: List<DockTabId>
        get() = LayoutSanitizer.sanitizeDockOrder(dockOrder).filter {
            it.required || it !in hiddenDockTabs
        }
}

data class WorkspaceConfig(
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val customThinkingTiersJson: String = "",
)

data class AppPreferencesState(
    val theme: ThemeConfig = ThemeConfig(),
    val visual: VisualBrandingConfig = VisualBrandingConfig(),
    val layout: LayoutConfig = LayoutConfig(),
    val workspace: WorkspaceConfig = WorkspaceConfig(),
)

object LayoutSanitizer {
    fun sanitizeDockOrder(order: List<DockTabId>): List<DockTabId> {
        val unique = order.distinct().toMutableList()
        DockTabId.entries.forEach { tab ->
            if (tab !in unique) unique.add(tab)
        }
        return unique
    }

    fun sanitizeHiddenDockTabs(hidden: Set<DockTabId>): Set<DockTabId> =
        hidden.filterNot { it.required }.toSet()

    fun decodeDockOrder(csv: String?): List<DockTabId> {
        if (csv.isNullOrBlank()) return DockTabId.entries
        return sanitizeDockOrder(csv.split(",").mapNotNull { DockTabId.fromId(it.trim()) })
    }

    fun encodeDockOrder(order: List<DockTabId>): String =
        sanitizeDockOrder(order).joinToString(",") { it.id }

    fun decodeHiddenDock(csv: String?): Set<DockTabId> {
        if (csv.isNullOrBlank()) return emptySet()
        return sanitizeHiddenDockTabs(csv.split(",").mapNotNull { DockTabId.fromId(it.trim()) }.toSet())
    }

    fun encodeHiddenDock(hidden: Set<DockTabId>): String =
        sanitizeHiddenDockTabs(hidden).joinToString(",") { it.id }

    fun <T> moveItem(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }
}
