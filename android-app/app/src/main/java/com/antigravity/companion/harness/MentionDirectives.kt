package com.antigravity.companion.harness

import com.antigravity.companion.data.AgentDocFile
import com.antigravity.companion.data.SkillEntry

enum class MentionKind {
    CAPABILITY,
    SKILL,
    AGENT_DOC,
}

data class MentionOption(
    val id: String,
    val tag: String, // e.g., "@生成式UI"
    val title: String,
    val subtitle: String,
    val kind: MentionKind = MentionKind.CAPABILITY,
    val aliases: List<String> = emptyList(),
    val directiveText: String,
    val requiresAccessibility: Boolean = false,
)

/**
 * Pure `@` explicit capability/task router for Moonswell (unit-tested):
 * Allows users to explicitly invoke Generative UI, Web Search, Phone Use, Gallery Vision,
 * Sub-Sessions, Memory, Agents.md, Device Controls, Skills, or specific Agents.md docs via `@`.
 */
object MentionDirectiveParser {

    val BUILTIN_CAPABILITIES: List<MentionOption> = listOf(
        MentionOption(
            id = "gen_ui",
            tag = "@生成式UI",
            title = "生成式 UI（图表与动态演示）",
            subtitle = "生成原生 Compose 统计图表、物理动画或交互画布",
            aliases = listOf("生成式ui", "ui", "genui", "generative", "generativeui", "图表", "动画", "可视化"),
            directiveText = "用户显式指定【@生成式UI】：你必须在回复中包含至少一个合法的 ```moonswell-ui（原生统计图表 / 60fps 物理交互模拟器）或 ```moonswell-canvas（离线 HTML5 Canvas/SVG 交互演示）代码块，不可仅用纯文字替代。",
        ),
        MentionOption(
            id = "web_search",
            tag = "@联网搜索",
            title = "联网搜索",
            subtitle = "实时检索最新资讯/数据并附带来源链接",
            aliases = listOf("联网搜索", "联网", "搜索", "web", "search"),
            directiveText = "用户显式指定【@联网搜索】：回答前必须先调用 `web_search` 核实最新事实；若摘要足够直接作答并附带来源链接，仅在需要深读具体数值时传 `focus_query` 调用 `web_fetch_page`。",
        ),
        MentionOption(
            id = "phone_use",
            tag = "@PhoneUse",
            title = "Phone Use 手机操控",
            subtitle = "按 5 步 SOP 自动操作跨 App 界面（流光边框 + Kill Switch）",
            aliases = listOf("phoneuse", "phone", "操控", "手机操控", "手机"),
            directiveText = "用户显式指定【@PhoneUse】：严格遵循 5 步 Phone Use SOP——① 优先 `device_launch_app` 直开应用，禁止桌面翻页；② 首选 `phone_ui_tree` / `phone_tap_text`，仅控件树缺失时再截屏；③ 直接利用动作返回的 `ui_after` 规划下一步，减少往返；④ 加载中调 `phone_wait`；⑤ 遇密码输入、验证码、人机校验、登录或支付确认时，切勿直接放弃中断，必须调用 `phone_request_user_handoff` 暂停并提示用户手动完成，用户点击继续后再依新界面继续执行！",
            requiresAccessibility = true,
        ),
        MentionOption(
            id = "gallery",
            tag = "@相册找图",
            title = "相册语义找图/视频",
            subtitle = "按时间、地点、视觉内容检索手机相册并展示实图卡片",
            aliases = listOf("相册找图", "相册", "照片", "视频", "gallery", "photo"),
            directiveText = "用户显式指定【@相册找图】：先调用 `gallery_search_media` 筛选候选，必要时用 `gallery_inspect_media` 多模态核验，并在回复中以 `[描述](moonswell-media://image/<id>)` 或 `video/<id>` 输出可跳转系统相册的实图预览卡片。",
        ),
        MentionOption(
            id = "subsession",
            tag = "@子会话",
            title = "派发只读子会话",
            subtitle = "拉起后台子 Agent 独立调研后汇总返回主会话",
            aliases = listOf("子会话", "subagent", "subsession", "sub", "分治"),
            directiveText = "用户显式指定【@子会话】：将核心子任务通过 `subsession_spawn` 派发给独立只读子会话执行，再在主会话精炼汇总结果。",
        ),
        MentionOption(
            id = "memory",
            tag = "@记忆",
            title = "记忆卡片图谱（Memory）",
            subtitle = "检索、维护多张结构化记忆卡片与双向关联",
            aliases = listOf("记忆", "memory", "mem", "卡片"),
            directiveText = "用户显式指定【@记忆】：主动调用 `memory_list` / `memory_read(id, include_linked=true)` / `memory_upsert` / `memory_link` 查阅或维护结构化记忆卡片与双向关联图谱。",
        ),
        MentionOption(
            id = "agents_md",
            tag = "@规范",
            title = "Agent 规范（Agents.md）",
            subtitle = "查看、新建或按要求修订 Agents.md 规范",
            aliases = listOf("规范", "agents", "agents.md", "agentsmd"),
            directiveText = "用户显式指定【@规范】：主动调用 `agents_md_list` / `agents_md_read` / `agents_md_write` 查看或按用户指令修订对应的 `Agents.md` 规范文档。",
        ),
        MentionOption(
            id = "device",
            tag = "@设备控制",
            title = "手机硬件与快捷控制",
            subtitle = "手电筒、打开应用、设备状态、Wi-Fi/蓝牙面板",
            aliases = listOf("设备控制", "设备", "device", "手电筒", "应用"),
            directiveText = "用户显式指定【@设备控制】：直接调用 `device_flashlight` / `device_launch_app` / `device_list_apps` / `device_status` / `device_connectivity_panel` 执行对应硬件或系统控制。",
        ),
    )

    fun buildCatalog(
        enabledSkills: List<SkillEntry>,
        agentDocs: List<AgentDocFile>,
    ): List<MentionOption> = buildList {
        addAll(BUILTIN_CAPABILITIES)
        enabledSkills.forEach { skill ->
            add(
                MentionOption(
                    id = "skill:${skill.name}",
                    tag = "@skill:${skill.name}",
                    title = "Skill · ${skill.name}",
                    subtitle = skill.description.ifBlank { "按该技能指令执行任务" },
                    kind = MentionKind.SKILL,
                    aliases = listOf("skill:${skill.name.lowercase()}", skill.name.lowercase()),
                    directiveText = "用户显式指定技能【@skill:${skill.name}】：请先调用 `skill_read(name=\"${skill.name}\")` 阅读完整技能说明并严格遵照执行。",
                ),
            )
        }
        agentDocs.forEach { doc ->
            add(
                MentionOption(
                    id = "doc:${doc.name}",
                    tag = "@doc:${doc.name}",
                    title = "规范 · ${doc.name}",
                    subtitle = if (doc.isPrimary) "主规范 · 默认挂载" else "额外规范文档",
                    kind = MentionKind.AGENT_DOC,
                    aliases = listOf("doc:${doc.name.lowercase()}", doc.name.lowercase()),
                    directiveText = "用户显式引用规范文档【@doc:${doc.name}】：请调用 `agents_md_read(name=\"${doc.name}\")` 读取并遵循其中约定。",
                ),
            )
        }
    }

    /**
     * Detects if the user is currently typing a trailing `@query` token at the end of the composer input.
     * Returns the query text right after `@` (may be empty right after typing `@`), or null if not in mention mode.
     */
    fun extractTrailingMentionQuery(input: String): String? {
        if (input.isEmpty()) return null
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return null
        // Must be at start of text or preceded by whitespace/punctuation (avoid matching email addresses!)
        if (lastAt > 0) {
            val prev = input[lastAt - 1]
            if (prev.isLetterOrDigit() || prev == '_' || prev == '.') return null
        }
        val after = input.substring(lastAt + 1)
        if (after.any { it.isWhitespace() }) return null
        return after
    }

    /** Strips the trailing `@query` token from composer input once the user selects a mention chip. */
    fun stripTrailingMentionToken(input: String): String {
        val lastAt = input.lastIndexOf('@')
        if (lastAt < 0) return input
        return input.substring(0, lastAt).trimEnd()
    }

    /** Filters catalog options matching the typed query after `@`. */
    fun filterOptions(catalog: List<MentionOption>, query: String): List<MentionOption> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return catalog
        return catalog.filter { opt ->
            opt.tag.lowercase().contains(q) ||
                opt.title.lowercase().contains(q) ||
                opt.subtitle.lowercase().contains(q) ||
                opt.aliases.any { it.contains(q) }
        }
    }

    /**
     * Resolves all explicit `@` directives from both selected UI chips AND inline `@...` tags typed in text,
     * returning a high-priority instruction block for `AgentBackend`.
     */
    fun resolveTurnDirectives(
        selectedOptions: List<MentionOption>,
        rawUserText: String,
        enabledSkills: List<SkillEntry>,
        agentDocs: List<AgentDocFile>,
    ): Pair<List<MentionOption>, String> {
        val catalog = buildCatalog(enabledSkills, agentDocs)
        val matched = linkedMapOf<String, MentionOption>()
        selectedOptions.forEach { matched[it.id] = it }

        // Also parse inline typed `@token` mentions directly inside rawUserText
        val tokenRegex = Regex("""(?:^|(?<=\s))@([A-Za-z0-9_:\-.\u4E00-\u9FFF]+)""")
        tokenRegex.findAll(rawUserText).forEach { m ->
            val token = m.groupValues[1].lowercase()
            val hit = catalog.firstOrNull { opt ->
                opt.tag.removePrefix("@").equals(token, ignoreCase = true) ||
                    opt.aliases.any { it.equals(token, ignoreCase = true) }
            }
            if (hit != null) {
                matched[hit.id] = hit
            }
        }

        val list = matched.values.toList()
        if (list.isEmpty()) return emptyList<MentionOption>() to ""

        val block = buildString {
            appendLine("\n## Explicit User @ Task Directives (HIGHEST PRIORITY FOR THIS TURN)")
            list.forEach { opt ->
                appendLine("- ${opt.directiveText}")
            }
        }
        return list to block
    }
}
