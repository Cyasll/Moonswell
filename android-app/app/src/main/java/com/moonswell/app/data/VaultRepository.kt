package com.moonswell.app.data

import android.content.Context
import com.moonswell.app.security.KeystoreCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.moonswell.app.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class VaultSnapshot(
    val apiCards: List<ApiKeyCard> = emptyList(),
    val activeCardId: String? = null,
    val skills: List<SkillEntry> = emptyList(),
    val mcpServers: List<McpServerConfig> = emptyList(),
    val mcpArchives: List<ManagedMcpArchive> = emptyList(),
    val sessions: List<ChatSession> = emptyList(),
    val folders: List<ConversationFolder> = emptyList(),
    val editBehavior: EditBehavior = EditBehavior.ASK,
    val activeSessionId: String? = null,
    val usageRecords: List<UsageRecord> = emptyList(),
    val ledgerVersion: Int = 0,
    val webSearchProvider: String = "auto", // "auto", "tavily", "brave"
    val webSearchApiKeyEncrypted: String = "",
    val webSearchKeyHint: String = "",
) {
    val activeCard: ApiKeyCard?
        get() = apiCards.firstOrNull { it.id == activeCardId } ?: apiCards.firstOrNull()

    val activeSession: ChatSession?
        get() = sessions.firstOrNull { it.id == activeSessionId && it.visible }
            ?: sessions.firstOrNull { it.visible && !it.isSubSession }

    fun resolveSessionCard(session: ChatSession?): ApiKeyCard? {
        if (session?.remoteDeviceId != null) return null
        val boundId = session?.boundCardId
        if (!boundId.isNullOrBlank()) return apiCards.firstOrNull { it.id == boundId }
        return activeCard.takeIf { session == null || session.messages.isEmpty() }
    }
}

class VaultRepository internal constructor(
    file: File,
    private val resolveDefaultPermissionTemplate: () -> PermissionTemplate,
    private val encrypt: (String) -> String = KeystoreCrypto::encrypt,
    private val archiveRoot: File? = null,
) {

    companion object {
        private var instance: VaultRepository? = null

        @Synchronized
        fun get(context: Context): VaultRepository {
            instance?.let { return it }
            val app = context.applicationContext
            val file = File(File(app.filesDir, "vault").apply { mkdirs() }, "vault_state_v3.json")
            return VaultRepository(file, { AppSettingsRepository.readDefaultPermissionTemplate(app) },
                archiveRoot = File(app.filesDir, "mcp_registry")).also { instance = it }
        }

        const val BUILTIN_CORE_MCP_ID = "moonswell_core"
        // Logical catalog keys. DeviceGalleryManager maps them to this OS version at request time.
        const val PERM_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES"
        const val PERM_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO"
        const val PERM_ACCESSIBILITY_PHONE_USE = "moonswell.permission.ACCESSIBILITY_PHONE_USE"
        private const val LEGACY_CORE_MCP_ID = "moonflow_core"
        private const val LEGACY_PHONE_USE_PERMISSION = "moonflow.permission.ACCESSIBILITY_PHONE_USE"

        internal fun normalizeToolPermission(permission: String?): String? =
            if (permission == LEGACY_PHONE_USE_PERMISSION) PERM_ACCESSIBILITY_PHONE_USE else permission

        /**
         * Default built-in Moonswell Core MCP: every native phone, web, workspace memory,
         * sub-session, and Phone Use capability is registered here under one unified gate.
         */
        fun defaultCoreMcpServer(): McpServerConfig = McpServerConfig(
            id = BUILTIN_CORE_MCP_ID,
            name = "Moonswell Core",
            url = "local://moonswell-core-mcp",
            enabled = true,
            isBuiltIn = true,
            discoveredTools = listOf(
                // --- Web Search & Page Reading ---
                McpToolInfo(
                    name = "web_search",
                    description = "联网检索实时新闻、最新资料与网页摘要（开箱免 Key，支持可选 Tavily/Brave）",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "query": { "type": "string", "description": "搜索关键词" },
                            "topic": { "type": "string", "enum": ["auto", "general", "news"], "description": "主题类型，新闻热点传 news，默认 auto" },
                            "max_results": { "type": "integer", "description": "返回条数 1–10，默认 6" }
                          },
                          "required": ["query"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.WEB,
                ),
                McpToolInfo(
                    name = "web_fetch_page",
                    description = "智能提取指定 URL 的纯净正文（自动剥离导航/广告/侧栏，支持 focus_query 聚焦关键段落）",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "url": { "type": "string", "description": "目标网页 https:// URL" },
                            "focus_query": { "type": "string", "description": "可选聚焦关键词，仅优先提取相关段落与上下文" },
                            "max_chars": { "type": "integer", "description": "返回字数上限 500–6000，默认 3500" }
                          },
                          "required": ["url"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.WEB,
                ),
                // --- Generative UI Capability ---
                McpToolInfo(
                    name = "ui_generative_render",
                    description = "启用原生生成式 UI（图表/物理模拟器/离线交互画布）；调用可获取最新组件 Schema 速查",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "component": { "type": "string", "description": "可选组件名：line_chart/bar_chart/donut_chart/metric_grid/timeline/physics_sim/canvas" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.AGENT,
                ),
                // --- Multi-Session Collaboration & Cross-Session Access ---
                McpToolInfo(
                    name = "subsession_spawn",
                    description = "派发独立后台子会话（用户只读旁观）完成子任务并汇总结果返回主会话",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "task_title": { "type": "string", "description": "子会话任务标题（简短清晰）" },
                            "instruction": { "type": "string", "description": "下发给子 Agent 的详细执行指令" },
                            "model_id": { "type": "string", "description": "可选指定模型 ID，默认沿用主会话模型" }
                          },
                          "required": ["task_title", "instruction"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    category = ToolCategory.AGENT,
                ),
                McpToolInfo(
                    name = "session_list_all",
                    description = "检索历史会话清单（含标题、分组、标签与时间）以便跨对话定位",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "group": { "type": "string", "description": "可选按分组过滤" },
                            "tag": { "type": "string", "description": "可选按标签过滤" },
                            "query": { "type": "string", "description": "可选按标题关键词过滤" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.AGENT,
                ),
                McpToolInfo(
                    name = "session_read_messages",
                    description = "跨对话读取指定历史会话的关键消息记录",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "session_id": { "type": "string", "description": "来自 session_list_all 的会话 ID" },
                            "limit": { "type": "integer", "description": "最多读取最近几条消息，默认 12" }
                          },
                          "required": ["session_id"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.AGENT,
                ),
                // --- Phone Use (Accessibility Service + Fluid Luminous Aura + Spring Pointer + Kill Switch) ---
                McpToolInfo(
                    name = "phone_ui_tree",
                    description = "读取当前手机前台屏幕的精简 UI 控件树与中心坐标",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "max_nodes": { "type": "integer", "description": "最多返回控件数，默认 55" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_screenshot",
                    description = "在获准时截取当前屏幕供视觉模型分析，仅在控件树无法提供所需信息时使用",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_tap_text",
                    description = "按控件文字或无障碍描述查找并点击",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "query": { "type": "string", "description": "目标按钮的文本或描述关键词，如「搜索」「发送」" },
                            "occurrence": { "type": "integer", "description": "若有多个匹配项，点击第几个（默认 1）" },
                            "include_ui_after": { "type": "boolean", "description": "请求返回操作后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          },
                          "required": ["query"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_tap",
                    description = "点击屏幕指定坐标 (x, y)",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "x": { "type": "number", "description": "屏幕物理 X 坐标" },
                            "y": { "type": "number", "description": "屏幕物理 Y 坐标" },
                            "label": { "type": "string", "description": "可选目标按钮名称（用于悬浮浮标提示）" },
                            "include_ui_after": { "type": "boolean", "description": "请求返回操作后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          },
                          "required": ["x", "y"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_swipe",
                    description = "从起点滑动至终点，可用于翻页、滚动或下拉",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "start_x": { "type": "number", "description": "起点 X" },
                            "start_y": { "type": "number", "description": "起点 Y" },
                            "end_x": { "type": "number", "description": "终点 X" },
                            "end_y": { "type": "number", "description": "终点 Y" },
                            "duration_ms": { "type": "integer", "description": "滑动时长毫秒，默认 380" },
                            "include_ui_after": { "type": "boolean", "description": "请求返回操作后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          },
                          "required": ["start_x", "start_y", "end_x", "end_y"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_type_text",
                    description = "向当前聚焦的输入框填入文字",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "text": { "type": "string", "description": "要输入的文本内容" },
                            "include_ui_after": { "type": "boolean", "description": "请求返回操作后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          },
                          "required": ["text"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_global_action",
                    description = "执行返回、回到桌面、查看最近任务或打开通知与快捷设置面板等系统操作",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "action": {
                              "type": "string",
                              "enum": ["back", "home", "recents", "notifications", "quick_settings"],
                              "description": "系统全局动作"
                            },
                            "include_ui_after": { "type": "boolean", "description": "请求返回操作后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          },
                          "required": ["action"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_wait",
                    description = "等待指定时间以便页面加载",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "wait_ms": { "type": "integer", "description": "等待毫秒数 200–6000，默认 1200" },
                            "include_ui_after": { "type": "boolean", "description": "请求返回等待后的界面摘要，需另有读屏授权且页面允许读取。默认 true" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                McpToolInfo(
                    name = "phone_request_user_handoff",
                    description = "暂停 Phone Use，让用户在获准的应用内手动操作，完成后从胶囊交还控制。不要索取密码或验证码，也不要假定操作成功。",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "instruction": { "type": "string", "description": "用用户的语言简述需要手动完成的步骤，不要要求用户在聊天中发送敏感信息。" },
                            "reason": {
                              "type": "string",
                              "enum": ["password", "payment", "captcha", "otp", "login", "confirm", "other"],
                              "description": "需要人工接管的原因分类"
                            }
                          },
                          "required": ["instruction"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_ACCESSIBILITY_PHONE_USE,
                    category = ToolCategory.PHONE_USE,
                ),
                // --- Device Hardware & System ---
                McpToolInfo(
                    name = "device_flashlight",
                    description = "开启或关闭手机闪光灯手电筒",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "enabled": { "type": "boolean", "description": "true 开启手电筒，false 关闭" }
                          },
                          "required": ["enabled"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.DEVICE,
                ),
                McpToolInfo(
                    name = "device_connectivity_panel",
                    description = "调起系统 Wi-Fi / 网络 / 音量 / 蓝牙 / NFC 快捷开关面板",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "panel": {
                              "type": "string",
                              "enum": ["wifi", "internet", "bluetooth", "volume", "nfc", "display"],
                              "description": "要调起的系统快捷面板类型"
                            }
                          },
                          "required": ["panel"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.DEVICE,
                ),
                McpToolInfo(
                    name = "device_status",
                    description = "查询手机电量、充电、网络、音量、权限与 Termux 状态",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.DEVICE,
                ),
                // --- Installed Apps ---
                McpToolInfo(
                    name = "device_list_apps",
                    description = "检索手机已安装的桌面应用名称与包名",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "query": { "type": "string", "description": "可选过滤关键词，如 微信 / camera / music" },
                            "limit": { "type": "integer", "description": "最多返回条数，默认 30" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.APPS,
                ),
                McpToolInfo(
                    name = "device_launch_app",
                    description = "按中文名、英文名或包名打开手机指定应用",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "target": { "type": "string", "description": "应用名称或包名，例如 微信、高德地图、com.android.settings" }
                          },
                          "required": ["target"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    category = ToolCategory.APPS,
                ),
                // --- Gallery Photo & Video Semantic Search ---
                McpToolInfo(
                    name = "gallery_search_media",
                    description = "按日期范围、媒体类型、相册名与 GPS 地点检索手机照片与视频候选列表",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "start_date": { "type": "string", "description": "起始日期，支持 YYYY-MM-DD / YYYY-MM / YYYY" },
                            "end_date": { "type": "string", "description": "结束日期，支持 YYYY-MM-DD / YYYY-MM / YYYY" },
                            "media_type": { "type": "string", "enum": ["all", "image", "video"], "description": "媒体类型，默认 all" },
                            "album": { "type": "string", "description": "可选相册或文件名关键词" },
                            "location": { "type": "string", "description": "可选地点关键词（基于 EXIF GPS 逆地理）" },
                            "limit": { "type": "integer", "description": "最多返回候选数，默认 24" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_MEDIA_IMAGES,
                    category = ToolCategory.GALLERY,
                ),
                McpToolInfo(
                    name = "gallery_inspect_media",
                    description = "提取最多 6 个候选照片或视频关键帧缩略图进行多模态视觉看图筛选",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "media_refs": {
                              "type": "array",
                              "items": { "type": "string" },
                              "description": "来自本轮 gallery_search_media 的 1 至 6 个 media_ref，如 [\"image:1024\", \"video:2048\"]"
                            }
                          },
                          "required": ["media_refs"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    requiredAndroidPermission = PERM_MEDIA_IMAGES,
                    category = ToolCategory.GALLERY,
                ),
                // --- Notifications ---
                McpToolInfo(
                    name = "send_test_notification",
                    description = "向手机发送自定义内容系统通知",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "title": { "type": "string", "description": "通知标题" },
                            "body": { "type": "string", "description": "通知正文" },
                            "priority": { "type": "string", "enum": ["high", "normal"], "description": "优先级，默认 high" }
                          },
                          "required": ["title", "body"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.NOTIFY,
                    requiredAndroidPermission = "android.permission.POST_NOTIFICATIONS",
                    category = ToolCategory.NOTIFY,
                ),
                // --- Skills, Agents.md, Memory.md, GitHub MCP & Pricing ---
                McpToolInfo(
                    name = "skill_list",
                    description = "列出当前已安装的所有 Skill 及其启用状态与简介",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "skill_read",
                    description = "按名称读取已启用的 SKILL.md 指令正文",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "name": { "type": "string", "description": "Skill 名称" }
                          },
                          "required": ["name"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "skill_create_or_update",
                    description = "由 Agent 自主编写或更新可复用的 SKILL.md 技能插件",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "name": { "type": "string", "description": "Skill 名称（如 daily-news-digest）" },
                            "description": { "type": "string", "description": "一句话简介" },
                            "body_markdown": { "type": "string", "description": "完整 Markdown 技能指令正文" },
                            "enabled": { "type": "boolean", "description": "是否立即启用，默认 true" }
                          },
                          "required": ["name", "description", "body_markdown"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "agents_md_list",
                    description = "查看全部 Agents.md 规范文档及当前默认挂载的主文件",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "agents_md_read",
                    description = "读取指定名称的 Agents.md 规范文档内容",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "name": { "type": "string", "description": "文件名，默认 AGENTS.md" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "agents_md_write",
                    description = "创建或更新 Agents.md 规范文档，可选设为主挂载文档",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "name": { "type": "string", "description": "文档名，如 AGENTS.md 或 AGENTS_CODING.md" },
                            "content": { "type": "string", "description": "完整 Markdown 规范正文" },
                            "set_as_primary": { "type": "boolean", "description": "是否设为全局主 Agents.md，默认 false" }
                          },
                          "required": ["name", "content"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_list",
                    description = "列出所有长期记忆卡片的目录（ID、标题、分类、标签、置顶态与双向关联关系），支持关键词或分类筛选",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "query": { "type": "string", "description": "可选检索关键词（匹配 ID、标题或标签）" },
                            "category": { "type": "string", "description": "可选分类：preference / project / person / fact / workflow / custom" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_read",
                    description = "读取指定记忆卡片全文并自动附带正向关联与反向引用（Backlinks）邻居摘要；不传 id 时返回全部记忆总览",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "id": { "type": "string", "description": "可选：目标记忆卡片 ID 或标题；留空则返回全部记忆总览" },
                            "include_linked": { "type": "boolean", "description": "是否同时返回一跳关联记忆卡片摘要，默认 true" }
                          }
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_upsert",
                    description = "新建或更新一张结构化长期记忆卡片（支持分类、标签、置顶与关联其他卡片 ID）",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "id": { "type": "string", "description": "可选稳定 ID（如 mem_diet_prefs）；留空则按标题自动生成" },
                            "title": { "type": "string", "description": "卡片标题" },
                            "category": { "type": "string", "description": "分类：preference / project / person / fact / workflow / custom" },
                            "tags": { "type": "array", "items": { "type": "string" }, "description": "可选标签列表" },
                            "content": { "type": "string", "description": "Markdown 记忆正文，可在正文中使用 [[卡片ID]] 引用其他记忆" },
                            "links": { "type": "array", "items": { "type": "string" }, "description": "可选关联的目标记忆卡片 ID 列表" },
                            "pinned": { "type": "boolean", "description": "是否常驻置顶注入系统提示词" }
                          },
                          "required": ["title", "content"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_link",
                    description = "建立或解除两张记忆卡片之间的关联关系，维护知识图谱双链",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "source_id": { "type": "string", "description": "源记忆卡片 ID 或标题" },
                            "target_id": { "type": "string", "description": "目标记忆卡片 ID 或标题" },
                            "action": { "type": "string", "description": "link（默认建立关联）或 unlink（解除关联）" }
                          },
                          "required": ["source_id", "target_id"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_delete",
                    description = "删除过时的记忆卡片，并自动清理其他卡片中指向该卡片的悬空链接",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "id": { "type": "string", "description": "要删除的记忆卡片 ID 或标题" }
                          },
                          "required": ["id"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_append",
                    description = "向对应标题/分组的记忆卡片追加一条带日期的长期记忆（兼容快捷写入）",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "section": { "type": "string", "description": "卡片标题或分组名，如 用户偏好 / 长期项目与背景 / 重要事实与约定" },
                            "fact": { "type": "string", "description": "精炼的记忆内容" }
                          },
                          "required": ["section", "fact"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "memory_replace",
                    description = "按 ## 分组批量整理或更新记忆卡片集合（兼容整篇重写）",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "content": { "type": "string", "description": "整理后的 Markdown 记忆内容（按 ## 分组自动拆分同步到卡片）" }
                          },
                          "required": ["content"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "mcp_install_from_github",
                    description = "从 GitHub 仓库拉取 MCP 配置并妥善归档保存，自动接入远端/声明式 MCP 或生成本地 Termux/云端桥接",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "repo_url": { "type": "string", "description": "GitHub 仓库 URL 或 owner/repo" },
                            "name": { "type": "string", "description": "可选自定义显示名称" }
                          },
                          "required": ["repo_url"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.EXTERNAL,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "mcp_list_managed_archives",
                    description = "列出已归档的 GitHub MCP 仓库、运行方式和登记状态",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "pricing_sync_online",
                    description = "从 models.dev 同步最新模型定价与上下文窗口",
                    inputSchemaJson = """{"type":"object","properties":{}}""",
                    riskLevel = ToolRiskLevel.READ_ONLY,
                    category = ToolCategory.PLUGIN,
                ),
                McpToolInfo(
                    name = "pricing_set_override",
                    description = "更新或新增单个模型的输入/输出定价与上下文窗口",
                    inputSchemaJson = """
                        {
                          "type": "object",
                          "properties": {
                            "model_id": { "type": "string", "description": "模型 ID，如 gpt-5" },
                            "input_per_million": { "type": "number", "description": "输入单价 ($/1M)" },
                            "output_per_million": { "type": "number", "description": "输出单价 ($/1M)" },
                            "cache_read_per_million": { "type": "number", "description": "缓存读单价 ($/1M，可选)" },
                            "context_window": { "type": "integer", "description": "上下文窗口 Token 数（可选）" }
                          },
                          "required": ["model_id", "input_per_million", "output_per_million"]
                        }
                    """.trimIndent(),
                    riskLevel = ToolRiskLevel.CONFIG_WRITE,
                    category = ToolCategory.PLUGIN,
                ),
            ),
        )

        fun ensureBuiltInCoreMcp(existing: List<McpServerConfig>): List<McpServerConfig> {
            val defaultCore = defaultCoreMcpServer()
            val savedCore = existing.firstOrNull { it.id == BUILTIN_CORE_MCP_ID }
                ?: existing.firstOrNull { it.id == LEGACY_CORE_MCP_ID }
            val mergedCore = if (savedCore != null) {
                defaultCore.copy(
                    enabled = savedCore.enabled,
                    disabledTools = savedCore.disabledTools,
                )
            } else {
                defaultCore
            }
            val remotes = existing.filterNot { it.id == BUILTIN_CORE_MCP_ID || it.id == LEGACY_CORE_MCP_ID }
            return listOf(mergedCore) + remotes
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val storage = VaultFileStore(file)
    private val notices = Channel<Int>(Channel.CONFLATED)
    val storageNotices = notices.receiveAsFlow()
    private var migrationPending = false

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<VaultSnapshot> = _state.asStateFlow()

    @Synchronized
    fun addOrUpdateApiCard(
        existingId: String?,
        label: String,
        provider: ProviderType,
        baseUrl: String,
        plainApiKey: String?,
        budgetLimitUsd: Double?,
        blockWhenExceeded: Boolean,
        selectedModelId: String,
        availableModels: List<String>? = null,
    ): ApiKeyCard? {
        val currentCard = existingId?.let { id -> _state.value.apiCards.firstOrNull { it.id == id } }
        val endpoint = provider.normalizeModelEndpoint(baseUrl)
        val sameEndpoint = currentCard?.takeIf { it.matchesEndpoint(provider, endpoint) }
        val cleanPlain = plainApiKey?.trim().orEmpty()
        val encryptedKey = if (cleanPlain.isNotEmpty()) {
            encryptCredential(cleanPlain) ?: return null
        } else {
            sameEndpoint?.reusableEncryptedKey(provider, endpoint) ?: return null
        }
        val hint = if (cleanPlain.isNotEmpty()) {
            KeystoreCrypto.maskKey(cleanPlain)
        } else {
            sameEndpoint?.keyHint ?: "••••"
        }

        val savedModels = sameEndpoint?.availableModels.orEmpty()
        val modelsList = (availableModels ?: savedModels).orEmpty().ifEmpty { provider.defaultModels }
        val activeModel = selectedModelId.trim().ifBlank { modelsList.firstOrNull().orEmpty() }

        val card = ApiKeyCard(
            id = existingId ?: "key_${UUID.randomUUID().toString().take(8)}",
            label = label.trim().ifBlank { "${provider.displayName} Key" },
            provider = provider,
            baseUrl = endpoint,
            encryptedApiKey = encryptedKey,
            keyHint = hint,
            budgetLimitUsd = budgetLimitUsd?.takeIf { it > 0.0 },
            blockWhenBudgetExceeded = blockWhenExceeded,
            availableModels = if (activeModel.isNotBlank() && activeModel !in modelsList) {
                listOf(activeModel) + modelsList
            } else {
                modelsList
            },
            selectedModelId = activeModel,
            createdAtMs = currentCard?.createdAtMs ?: System.currentTimeMillis(),
        )

        val saved = mutate { cur ->
            val updatedList = if (cur.apiCards.any { it.id == card.id }) {
                // Ledger updates can arrive while the credential is being encrypted.
                cur.apiCards.map {
                    if (it.id == card.id) card.copy(
                        spentUsd = it.spentUsd, budgetResetAtMs = it.budgetResetAtMs,
                        carriedSpendUsd = it.carriedSpendUsd, unresolvedSpend = it.unresolvedSpend,
                    ) else it
                }
            } else {
                listOf(card) + cur.apiCards
            }
            val nextSessions = cur.sessions.map { s ->
                if (s.id == cur.activeSessionId && s.boundCardId == null && s.remoteDeviceId == null && s.messages.isEmpty()) {
                    s.copy(boundCardId = card.id, boundModelId = card.selectedModelId)
                } else s
            }
            cur.copy(
                apiCards = updatedList,
                activeCardId = cur.activeCardId ?: card.id,
                sessions = nextSessions,
            )
        }
        return if (saved) _state.value.apiCards.firstOrNull { it.id == card.id } else null
    }

    fun selectActiveCard(cardId: String, modelId: String? = null) {
        mutate { cur ->
            val cards = if (modelId != null) {
                cur.apiCards.map { c ->
                    if (c.id == cardId) {
                        val models = if (modelId in c.availableModels) c.availableModels else listOf(modelId) + c.availableModels
                        c.copy(selectedModelId = modelId, availableModels = models)
                    } else c
                }
            } else cur.apiCards
            cur.copy(apiCards = cards, activeCardId = cardId)
        }
    }

    /** A late response cannot replace a list belonging to an edited or deleted connection. */
    fun updateCardModels(cardId: String, fetchedModels: List<String>, requested: ApiKeyCard? = null): Boolean {
        val models = fetchedModels.filter(String::isNotBlank).distinct()
        if (models.isEmpty()) return false
        var applied = false
        val saved = mutate { cur ->
            val card = cur.apiCards.firstOrNull { it.id == cardId } ?: return@mutate cur
            if (requested != null && !card.sameConnection(requested)) return@mutate cur
            val selected = card.selectedModelId.takeIf { it in models } ?: models.first()
            applied = true
            cur.copy(apiCards = cur.apiCards.map {
                if (it.id == cardId) it.copy(availableModels = models, selectedModelId = selected) else it
            })
        }
        return applied && saved
    }

    /**
     * usageRecords is a projection of SQLite after migration, never serialized with subsequent edits.
     * Price updates publish a new view without synchronously rewriting conversation history.
     */
    internal fun publishUsage(records: List<UsageRecord>, migrating: Boolean) {
        // Group long histories on the ledger dispatcher without holding the edit lock.
        val costs = records.filter { it.turnId.isNotBlank() }.groupBy { it.turnId }
        val perCard = records.groupBy { it.cardId }
        synchronized(this) {
            val current = _state.value
            val next = current.copy(
                usageRecords = records,
                ledgerVersion = 1,
                apiCards = current.apiCards.map { it.reconcileSpend(perCard[it.id].orEmpty()) },
                sessions = current.sessions.map { it.reconcileCosts(costs, checkLegacy = migrating) },
            )
            if (migrating && current.ledgerVersion == 0) {
                check(!migrationPending && !current.hasLegacySecrets())
                if (current.usageRecords.isNotEmpty() || current.apiCards.isNotEmpty()) {
                    storage.protectMigrationSource(json.encodeToString(current))
                }
                storage.save(json.encodeToString(next.copy(usageRecords = emptyList())))
            }
            _state.value = next
        }
    }

    /** Exactly one transition RUNNING -> final, serialized by the ledger. Avoid re-grouping all
     * historical requests on every single in-flight step. Full repricing always rebuilds balances. */
    @Synchronized
    internal fun publishAttempt(records: List<UsageRecord>, item: UsageRecord) {
        val cur = _state.value
        val settled = item.state != RequestState.RUNNING
        val cards = if (settled && item.billing == Billing.API) {
            cur.apiCards.map { it.withSettledAttempt(item) }
        } else cur.apiCards
        // A stop may have committed a partial response before the transport's final usage arrived.
        val sessions = if (settled && item.turnId.isNotBlank() &&
            cur.sessions.any { it.id == item.sessionId && it.messages.lastOrNull()?.turnId == item.turnId }) {
            val costs = mapOf(item.turnId to records.filter { it.turnId == item.turnId })
            cur.sessions.map { it.reconcileCosts(costs) }
        } else cur.sessions
        _state.value = cur.copy(usageRecords = records, apiCards = cards, sessions = sessions)
    }

    internal fun reportLedgerError() {
        notices.trySend(R.string.vault_save_failed)
    }

    fun resetCardSpend(cardId: String): Boolean {
        return mutate { cur ->
            cur.copy(
                apiCards = cur.apiCards.map { c ->
                    if (c.id == cardId) c.copy(spentUsd = 0.0, carriedSpendUsd = 0.0, budgetResetAtMs = System.currentTimeMillis(), unresolvedSpend = null) else c
                },
            )
        }
    }

    fun deleteApiCard(cardId: String) {
        mutate { cur ->
            val remaining = cur.apiCards.filterNot { it.id == cardId }
            val nextActive = if (cur.activeCardId == cardId) remaining.firstOrNull()?.id else cur.activeCardId
            cur.copy(apiCards = remaining, activeCardId = nextActive)
        }
    }

    fun decryptApiKey(card: ApiKeyCard): String = KeystoreCrypto.decrypt(card.encryptedApiKey)

    // --- Skills ---
    fun addOrUpdateSkill(skill: SkillEntry) {
        mutate { cur ->
            val exists = cur.skills.any { it.id == skill.id }
            val next = if (exists) {
                cur.skills.map { if (it.id == skill.id) skill else it }
            } else {
                listOf(skill) + cur.skills
            }
            cur.copy(skills = next)
        }
    }

    fun toggleSkill(skillId: String, enabled: Boolean) {
        mutate { cur ->
            cur.copy(skills = cur.skills.map { if (it.id == skillId) it.copy(enabled = enabled) else it })
        }
    }

    fun deleteSkill(skillId: String) {
        mutate { cur -> cur.copy(skills = cur.skills.filterNot { it.id == skillId }) }
    }

    // --- Unified MCP Registry (Built-in Moonswell Core MCP + Remote & Managed GitHub MCPs) ---
    @Synchronized
    fun addOrUpdateMcpServer(
        existingId: String?,
        name: String,
        url: String,
        plainBearerToken: String?,
        archiveId: String? = null,
    ): McpServerConfig? {
        val current = existingId?.let { id -> _state.value.mcpServers.firstOrNull { it.id == id } }
        if (current?.isBuiltIn == true || existingId == BUILTIN_CORE_MCP_ID) return null
        val cleanToken = plainBearerToken?.trim().orEmpty()
        val encrypted = if (cleanToken.isNotEmpty()) {
            encryptCredential(cleanToken) ?: return null
        } else {
            current?.takeIf { it.url == url.trim() }?.encryptedBearerToken.orEmpty()
        }
        val unchanged = current?.takeIf { it.url == url.trim() && it.encryptedBearerToken == encrypted &&
            (archiveId == null || archiveId == it.archiveId) }
        val cfg = McpServerConfig(
            id = existingId ?: "mcp_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "Remote MCP" },
            url = url.trim(),
            encryptedBearerToken = encrypted,
            enabled = unchanged?.enabled ?: false,
            isBuiltIn = current?.isBuiltIn ?: false,
            archiveId = archiveId ?: current?.archiveId,
            discoveredTools = unchanged?.discoveredTools.orEmpty(),
            disabledTools = current?.disabledTools ?: emptySet(),
            lastSyncMs = unchanged?.lastSyncMs,
            lastError = unchanged?.lastError,
        )
        val saved = mutate { cur ->
            val next = if (cur.mcpServers.any { it.id == cfg.id }) {
                cur.mcpServers.map { if (it.id == cfg.id) cfg else it }
            } else {
                cur.mcpServers + cfg
            }
            cur.copy(mcpServers = ensureBuiltInCoreMcp(next))
        }
        return cfg.takeIf { saved }
    }

    fun registerDeclarativeMcpServer(archive: ManagedMcpArchive): McpServerConfig? {
        val serverId = archive.linkedServerId ?: "mcp_decl_${archive.id.takeLast(8)}"
        if (serverId == BUILTIN_CORE_MCP_ID) return null
        val tools = archive.declarativeTools.map { spec ->
            McpToolInfo(
                name = spec.name,
                description = spec.description,
                inputSchemaJson = spec.inputSchemaJson,
                riskLevel = ToolRiskLevel.EXTERNAL,
                category = ToolCategory.PLUGIN,
            )
        }
        val cfg = McpServerConfig(
            id = serverId,
            name = archive.displayName,
            url = "declarative://${archive.repoFullName}",
            enabled = false,
            isBuiltIn = false,
            archiveId = archive.id,
            discoveredTools = tools,
            lastSyncMs = System.currentTimeMillis(),
            lastError = null,
        )
        val saved = mutate { cur ->
            val next = if (cur.mcpServers.any { it.id == cfg.id }) {
                cur.mcpServers.map { if (it.id == cfg.id) cfg else it }
            } else {
                cur.mcpServers + cfg
            }
            cur.copy(mcpServers = ensureBuiltInCoreMcp(next))
        }
        return cfg.takeIf { saved }
    }

    fun addOrUpdateMcpArchive(archive: ManagedMcpArchive) {
        mutate { cur ->
            val exists = cur.mcpArchives.any { it.id == archive.id }
            val next = if (exists) {
                cur.mcpArchives.map { if (it.id == archive.id) archive else it }
            } else {
                listOf(archive) + cur.mcpArchives
            }
            cur.copy(mcpArchives = next)
        }
    }

    @Synchronized
    fun deleteMcpArchive(archiveId: String): Boolean {
        val target = _state.value.mcpArchives.firstOrNull { it.id == archiveId } ?: return false
        val saved = mutate { cur ->
            cur.copy(
                mcpArchives = cur.mcpArchives.filterNot { it.id == archiveId },
                mcpServers = cur.mcpServers.filterNot { it.archiveId == archiveId && !it.isBuiltIn },
            )
        }
        if (saved && archiveRoot != null) {
            com.moonswell.app.harness.GitHubMcpInstaller.deleteArchiveFiles(archiveRoot, target)
        }
        return saved
    }

    /** Keep the last good list on failure. Never attach a late response to a changed endpoint. */
    fun updateMcpDiscovery(target: McpServerConfig, tools: List<McpToolInfo>?): Boolean {
        var matched = false
        val saved = mutate { cur ->
            cur.copy(mcpServers = cur.mcpServers.map { server ->
                if (!server.sameDiscoveryTarget(target)) return@map server
                matched = true
                if (tools == null) {
                    server.copy(lastError = "sync")
                } else {
                    server.copy(discoveredTools = tools, lastSyncMs = System.currentTimeMillis(), lastError = null)
                }
            })
        }
        return saved && matched
    }

    fun toggleMcpServer(serverId: String, enabled: Boolean) {
        mutate { cur ->
            val updated = cur.copy(mcpServers = cur.mcpServers.map { if (it.id == serverId) it.copy(enabled = enabled) else it })
            if (enabled) updated else updated.restrictSessions()
        }
    }

    fun toggleMcpTool(serverId: String, toolName: String, enabled: Boolean) {
        mutate { cur ->
            cur.copy(
                mcpServers = cur.mcpServers.map { s ->
                    if (s.id == serverId) {
                        val nextDisabled = s.disabledTools.toMutableSet()
                        if (enabled) nextDisabled.remove(toolName) else nextDisabled.add(toolName)
                        s.copy(disabledTools = nextDisabled)
                    } else s
                },
            ).let { if (enabled) it else it.restrictSessions() }
        }
    }

    fun deleteMcpServer(serverId: String) {
        mutate { cur ->
            cur.copy(mcpServers = cur.mcpServers.filterNot { it.id == serverId && !it.isBuiltIn })
        }
    }

    fun decryptMcpToken(server: McpServerConfig): String = KeystoreCrypto.decrypt(server.encryptedBearerToken)

    // --- Optional Web Search Enhanced Provider Config (Tavily / Brave) ---
    fun updateWebSearchConfig(provider: String, plainApiKey: String?): Boolean {
        val cleanProv = provider.trim().lowercase().ifBlank { "auto" }
        val cleanKey = plainApiKey?.trim().orEmpty()
        return mutate { cur ->
            val enc = when {
                cleanProv == "auto" -> ""
                cleanKey.isNotEmpty() -> encrypt(cleanKey)
                cur.webSearchProvider == cleanProv -> cur.webSearchApiKeyEncrypted
                else -> ""
            }
            val hint = when {
                cleanProv == "auto" -> ""
                cleanKey.isNotEmpty() -> KeystoreCrypto.maskKey(cleanKey)
                cur.webSearchProvider == cleanProv -> cur.webSearchKeyHint
                else -> ""
            }
            cur.copy(
                webSearchProvider = cleanProv,
                webSearchApiKeyEncrypted = enc,
                webSearchKeyHint = hint,
            )
        }
    }

    fun decryptWebSearchApiKey(): String =
        KeystoreCrypto.decrypt(_state.value.webSearchApiKeyEncrypted)

    // --- Sessions (Bound to Single Unique API Key Card + Groups/Tags + Read-Only Sub-Sessions) ---
    @Synchronized
    fun createNewSession(
        title: String = "新会话",
        boundCardId: String? = _state.value.activeCard?.id,
        boundModelId: String? = null,
        permissionTemplate: PermissionTemplate? = null,
        groupName: String = "",
        tags: List<String> = emptyList(),
        remoteDeviceId: String? = null,
        remoteAccountId: String? = null,
    ): ChatSession? {
        val card = if (remoteDeviceId != null) null else boundCardId?.let { id ->
            _state.value.apiCards.firstOrNull { it.id == id } ?: return null
        }
        val resolvedModel = boundModelId?.takeIf { it.isNotBlank() } ?: card?.selectedModelId.orEmpty()
        val resolvedPerm = (permissionTemplate ?: resolveDefaultPermissionTemplate()).safeDefault()
        val session = ChatSession(
            id = newSessionId(),
            title = title,
            groupName = groupName.trim(),
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            boundCardId = card?.id,
            boundModelId = resolvedModel,
            permissionTemplate = resolvedPerm,
            coreTools = _state.value.coreEnabled(),
            remoteDeviceId = remoteDeviceId, remoteAccountId = remoteAccountId,
            folderId = _state.value.folders.firstOrNull { it.name == groupName.trim() }?.id,
        )
        val saved = mutate { cur ->
            cur.copy(
                sessions = listOf(session) + cur.sessions,
                activeSessionId = session.id,
                activeCardId = card?.id ?: cur.activeCardId,
            ).withFolders()
        }
        return _state.value.sessions.firstOrNull { saved && it.id == session.id }
    }

    fun syncEmptySessionsPermission(template: PermissionTemplate) {
        if (template == PermissionTemplate.FULL_ACCESS) return
        mutate { cur ->
            var changed = false
            val updated = cur.sessions.map { s ->
                if (!s.isSubSession && s.messages.isEmpty() && s.permissionTemplate != template) {
                    changed = true
                    s.copy(permissionTemplate = template, permissionRevision = s.permissionRevision + 1)
                } else {
                    s
                }
            }
            if (changed) cur.copy(sessions = updated) else cur
        }
    }

    fun createSubSession(
        parent: ChatSession,
        taskTitle: String,
        modelId: String,
        initialPrompt: String,
    ): ChatSession? {
        val initialUserMsg = ChatMessage(
            id = "msg_${UUID.randomUUID().toString().take(10)}",
            role = MessageRole.USER,
            content = initialPrompt,
        )
        val sub = ChatSession(
            id = "sub_${UUID.randomUUID()}",
            title = taskTitle.trim().ifBlank { "子任务" },
            groupName = parent.groupName,
            tags = (parent.tags + "子会话").distinct(),
            parentSessionId = parent.id,
            isSubSession = true,
            isReadOnly = true,
            subSessionStatus = SubSessionStatus.RUNNING,
            attachedAgentDocNames = parent.attachedAgentDocNames,
            boundCardId = parent.boundCardId,
            boundModelId = modelId,
            permissionTemplate = parent.permissionTemplate.safeDefault(),
            folderId = parent.folderId,
            coreTools = parent.coreTools.orEmpty().intersect(_state.value.coreEnabled()),
            toolPermissionOverrides = parent.toolPermissionOverrides,
            messages = listOf(initialUserMsg),
        )
        val saved = mutate { cur ->
            // Insert right behind parent session without stealing user's active focus!
            val list = cur.sessions.toMutableList()
            val parentIdx = list.indexOfFirst { it.id == parent.id }
            if (parentIdx >= 0) list.add(parentIdx + 1, sub) else list.add(0, sub)
            cur.copy(sessions = list)
        }
        return sub.takeIf { saved }
    }

    fun updateSubSessionStatus(subSessionId: String, status: SubSessionStatus) {
        updateSession(subSessionId) { it.copy(subSessionStatus = status) }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        modifyFamily(setOf(sessionId)) { it.copy(title = clean, automaticTitle = false) }
    }

    fun setSessionGroupAndTags(sessionId: String, groupName: String, tags: List<String>) {
        val cleanGroup = groupName.trim()
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
        modifyFamily(setOf(sessionId)) { it.copy(groupName = cleanGroup, folderId = null, tags = cleanTags) }
    }

    fun togglePinSession(sessionId: String) {
        modifyFamily(setOf(sessionId)) { it.copy(isPinned = !it.isPinned) }
    }

    fun setSessionAttachedAgentDocs(sessionId: String, docNames: List<String>) {
        updateSession(sessionId) { it.copy(attachedAgentDocNames = docNames.distinct()) }
    }

    fun selectSession(sessionId: String) {
        mutate { cur ->
            val target = cur.sessions.firstOrNull { it.id == sessionId && it.visible } ?: return@mutate cur
            cur.copy(
                sessions = cur.sessions.map { if (it.id == sessionId) it.copy(lastOpenedMs = System.currentTimeMillis()) else it },
                activeSessionId = sessionId,
                activeCardId = target.boundCardId ?: cur.activeCardId,
            )
        }
    }

    fun updateSession(sessionId: String, transform: (ChatSession) -> ChatSession): Boolean {
        return mutate { cur ->
            cur.copy(
                sessions = cur.sessions.map { s ->
                    if (s.id == sessionId) transform(s).copy(updatedAtMs = System.currentTimeMillis()) else s
                },
            )
        }
    }

    fun deleteSession(
        sessionId: String,
        defaultPermissionTemplate: PermissionTemplate? = null,
    ) {
        manageSessions(setOf(sessionId), SessionAction.TRASH, defaultPermissionTemplate ?: resolveDefaultPermissionTemplate())
    }

    private fun encryptCredential(value: String): String? = try {
        encrypt(value)
    } catch (_: KeystoreCrypto.EncryptionUnavailable) {
        notices.trySend(R.string.vault_crypto_failed)
        null
    }

    @Synchronized
    internal fun revokeSessionAccess() {
        val before = _state.value
        val next = before.copy(sessions = before.sessions.map {
            it.copy(permissionRevision = it.permissionRevision + 1, sessionApprovedTools = emptySet(),
                permissionTemplate = it.permissionTemplate.safeDefault())
        })
        // Restart already clears these transient grants. A failed write must not keep them alive now.
        if (!mutate { next }) _state.value = next
        com.moonswell.app.harness.SessionGrants.clear()
    }

    @Synchronized
    internal fun mutate(transform: (VaultSnapshot) -> VaultSnapshot): Boolean = try {
        val current = _state.value
        val updated = transform(current).restrictChangedRecipients(current)
        if (updated != current || migrationPending) {
            val secure = if (migrationPending) updated.secureCredentials() else updated
            val persisted = if (secure.ledgerVersion > 0) secure.copy(usageRecords = emptyList()) else secure
            storage.save(json.encodeToString(persisted), migratingCredentials = migrationPending)
            migrationPending = false
            _state.value = secure
            if (current.sessions !== secure.sessions) {
                val grants = com.moonswell.app.harness.SessionGrants
                for (scope in grants.entries.value) {
                    if (secure.sessions.none { it.id == scope.sessionId && it.permissionRevision == scope.revision && it.visible })
                        grants.expire(scope.sessionId, scope.revision)
                }
            }
        }
        true
    } catch (_: KeystoreCrypto.EncryptionUnavailable) {
        notices.trySend(R.string.vault_crypto_failed)
        false
    } catch (_: Exception) {
        notices.trySend(R.string.vault_save_failed)
        false
    }

    private fun VaultSnapshot.hasLegacySecrets(): Boolean =
        KeystoreCrypto.needsEncryption(webSearchApiKeyEncrypted) ||
            apiCards.any { KeystoreCrypto.needsEncryption(it.encryptedApiKey) } ||
            mcpServers.any { KeystoreCrypto.needsEncryption(it.encryptedBearerToken) }

    private fun VaultSnapshot.secureCredentials(): VaultSnapshot {
        fun secure(value: String) = if (KeystoreCrypto.needsEncryption(value)) encrypt(value) else value
        return copy(
            apiCards = apiCards.map { card ->
                if (KeystoreCrypto.needsEncryption(card.encryptedApiKey)) {
                    card.copy(encryptedApiKey = secure(card.encryptedApiKey), keyHint = KeystoreCrypto.maskKey(card.encryptedApiKey))
                } else card
            },
            mcpServers = mcpServers.map { it.copy(encryptedBearerToken = secure(it.encryptedBearerToken)) },
            webSearchApiKeyEncrypted = secure(webSearchApiKeyEncrypted),
            webSearchKeyHint = if (KeystoreCrypto.needsEncryption(webSearchApiKeyEncrypted)) KeystoreCrypto.maskKey(webSearchApiKeyEncrypted) else webSearchKeyHint,
        )
    }

    private fun loadInitial(): VaultSnapshot {
        val defaultPerm = resolveDefaultPermissionTemplate().safeDefault()
        val loaded = try {
            storage.load { json.decodeFromString<VaultSnapshot>(it) }
        } catch (_: Exception) {
            notices.trySend(R.string.vault_recovery_failed)
            null
        }
        if (loaded != null) {
            migrationPending = loaded.hasLegacySecrets()
            val restored = if (migrationPending) {
                try {
                    val secure = loaded.secureCredentials()
                    storage.save(json.encodeToString(secure), migratingCredentials = true)
                    migrationPending = false
                    secure
                } catch (_: KeystoreCrypto.EncryptionUnavailable) {
                    notices.trySend(R.string.vault_crypto_failed)
                    loaded
                } catch (_: Exception) {
                    notices.trySend(R.string.vault_save_failed)
                    loaded
                }
            } else loaded
            return normalize(restored, defaultPerm)
        }
        return initialSnapshot(defaultPerm)
    }

    private fun normalize(loaded: VaultSnapshot, defaultPerm: PermissionTemplate): VaultSnapshot {
        val ensuredSessions = loaded.sessions.ifEmpty {
            listOf(
                ChatSession(
                    id = "sess_default",
                    title = "新会话",
                    boundCardId = loaded.activeCard?.id,
                    boundModelId = loaded.activeCard?.selectedModelId.orEmpty(),
                    permissionTemplate = defaultPerm,
                ),
            )
        }
        val restored = loaded.copy(mcpServers = ensureBuiltInCoreMcp(loaded.mcpServers))
        val enabled = restored.coreEnabled()
        val ready = restored.copy(sessions = ensuredSessions.map { it.restorePermissions(enabled) }).withFolders()
        return ready.copy(activeSessionId = ready.activeSession?.id)
    }

    private fun initialSnapshot(defaultPerm: PermissionTemplate): VaultSnapshot {
        val initialSession = ChatSession(
            id = "sess_default",
            title = "新会话",
            permissionTemplate = defaultPerm,
        )
        return VaultSnapshot(
            skills = defaultStarterSkills(),
            mcpServers = listOf(defaultCoreMcpServer()),
            sessions = listOf(initialSession),
            activeSessionId = initialSession.id,
        ).let { it.copy(sessions = listOf(initialSession.copy(coreTools = it.coreEnabled()))) }
    }

    private fun defaultStarterSkills(): List<SkillEntry> = listOf(
        SkillEntry(
            id = "skill_mobile_notifier",
            name = "mobile-notifier",
            description = "调用 send_test_notification 向手机发送自定义通知",
            bodyMarkdown = """
                # Mobile Notifier
                用户要求测试通知或提醒时，调用 `send_test_notification(title, body, priority="high")`。
            """.trimIndent(),
            sourceLabel = "内置",
            enabled = true,
        ),
        SkillEntry(
            id = "skill_pricing_manager",
            name = "pricing-manager",
            description = "从 models.dev 同步或直接更新模型定价与上下文窗口",
            bodyMarkdown = """
                # Pricing Manager
                - 全量同步：`pricing_sync_online()`
                - 单模型改价：`pricing_set_override(model_id, input_per_million, output_per_million, cache_read_per_million, context_window)`
            """.trimIndent(),
            sourceLabel = "内置",
            enabled = true,
        ),
        SkillEntry(
            id = "skill_gallery_finder",
            name = "gallery-finder",
            description = "按时间、地点与画面内容语义检索手机相册照片与视频并返回直达相册卡片",
            bodyMarkdown = """
                # Gallery Finder
                当用户寻找特定时间、地点、场景的照片或视频（如“去年8月海边旅游的照片视频”）：
                1. 先根据当前系统日期推算准确时间范围，调用 `gallery_search_media(start_date, end_date, media_type, album, location)` 获取候选列表；
                2. 从候选中挑选最相关的最多 6 个 `media_ref`，调用 `gallery_inspect_media(media_refs=[...])` 获取缩略图并结合画面进行视觉精筛；
                3. 在最终回复中用 `[简短描述](moonswell-media://image/<id>)` 或 `[简短描述](moonswell-media://video/<id>)` 呈现命中项，用户点按卡片即可直接跳转手机系统相册。
            """.trimIndent(),
            sourceLabel = "内置",
            enabled = true,
        ),
    )
}
