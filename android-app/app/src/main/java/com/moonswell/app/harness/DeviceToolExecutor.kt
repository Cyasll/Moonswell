package com.moonswell.app.harness

import com.moonswell.app.system.taskResources
import android.content.Context
import com.moonswell.app.data.McpArchiveRuntime
import com.moonswell.app.data.MemoryCategory
import com.moonswell.app.data.SkillEntry
import com.moonswell.app.data.WorkspaceDocsRepository
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.system.DeviceControlManager
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.system.MoonswellAccessibilityService
import com.moonswell.app.ui.components.GenerativeUiParser
import com.moonswell.app.data.ModelPricingRepository
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.data.VaultSnapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.moonswell.app.R
import java.util.UUID
import com.moonswell.app.data.ProviderType

/** All calls arrive through ToolDispatcher. Only the direct backend supplies a child model loop. */
internal class DeviceToolExecutor(
    private val appContext: Context,
    private val vault: VaultRepository,
    private val pricingRepo: ModelPricingRepository,
    private val docsRepo: WorkspaceDocsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun execute(
        call: WireToolCall,
        provider: ProviderType,
        roundSnapshot: VaultSnapshot,
        readAfter: Boolean,
        authorized: () -> Boolean,
        subTask: (suspend (JsonObject) -> Result<ToolExecOutput>)?,
        launchPackage: String?,
    ): Result<ToolExecOutput> {
        val liveSnapshot = vault.state.value
        if (!authorized()) return Result.failure(IllegalStateException(appContext.taskResources.getString(R.string.task_blocked)))
        val args = runCatching {
            json.parseToJsonElement(call.argumentsJson.ifBlank { "{}" }).jsonObject
        }.getOrDefault(JsonObject(emptyMap()))

        return when {
            // --- Web Search & Page Fetch ---
            call.name == "web_search" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val topic = args["topic"]?.jsonPrimitive?.contentOrNull ?: "auto"
                val maxResults = args["max_results"]?.jsonPrimitive?.intOrNull ?: 6
                val snap = vault.state.value
                val optKey = vault.decryptWebSearchApiKey()
                WebSearchEngine.search(
                    query = query,
                    topic = topic,
                    maxResults = maxResults,
                    optionalProvider = snap.webSearchProvider,
                    optionalApiKey = optKey,
                ).map { ToolExecOutput(it) }
            }

            call.name == "web_fetch_page" -> {
                val url = args["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val focusQuery = args["focus_query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val maxChars = args["max_chars"]?.jsonPrimitive?.intOrNull ?: 3500
                WebSearchEngine.fetchPage(url = url, focusQuery = focusQuery, maxChars = maxChars).map { ToolExecOutput(it) }
            }

            // --- Generative UI Schema Helper ---
            call.name == "ui_generative_render" -> {
                Result.success(ToolExecOutput(GenerativeUiParser.SYSTEM_PROMPT_GUIDE))
            }

            // --- Read-Only Sub-Session Delegation & Cross-Session Access ---
            call.name == "subsession_spawn" -> subTask?.invoke(args)
                ?: Result.failure(IllegalStateException(appContext.taskResources.getString(R.string.task_blocked)))

            call.name == "session_list_all" -> runCatching {
                ToolExecOutput(ToolCatalogViews.sessions(liveSnapshot.sessions, args).toString())
            }

            call.name == "session_read_messages" -> runCatching {
                val targetId = args["session_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: 12).coerceIn(1, 30)
                val target = vault.state.value.sessions.firstOrNull { it.id == targetId && it.trashedAtMs == null }
                    ?: error("未找到会话 ID: $targetId")
                val recent = target.messages.takeLast(limit)
                val out = buildJsonObject {
                    put("session_id", target.id)
                    put("title", target.title)
                    if (target.groupName.isNotBlank()) put("group", target.groupName)
                    put(
                        "messages",
                        buildJsonArray {
                            recent.forEach { m ->
                                add(
                                    buildJsonObject {
                                        put("role", m.role.name.lowercase())
                                        put("content", m.content.take(900))
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            // --- Phone Use Native Accessibility Controls ---
            call.name == "phone_ui_tree" -> {
                val maxNodes = (args["max_nodes"]?.jsonPrimitive?.intOrNull ?: 55).coerceIn(10, 100)
                MoonswellAccessibilityService.dumpUiTree(provider, maxNodes).map { ToolExecOutput(it) }
            }

            call.name == "phone_screenshot" -> {
                MoonswellAccessibilityService.captureScreenForVision(provider).map { (summary, img) ->
                    ToolExecOutput(text = summary, attachedImages = listOf(img))
                }
            }

            call.name == "phone_tap_text" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val occurrence = args["occurrence"]?.jsonPrimitive?.intOrNull ?: 1
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performTapByText(query, occurrence, provider, includeUiAfter)
                    .map { ToolExecOutput(it) }
            }

            call.name == "phone_tap" -> {
                val x = args["x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 x 坐标"))
                val y = args["y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 y 坐标"))
                val label = args["label"]?.jsonPrimitive?.contentOrNull
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performTap(x, y, label, provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_swipe" -> {
                val sx = args["start_x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 start_x"))
                val sy = args["start_y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 start_y"))
                val ex = args["end_x"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 end_x"))
                val ey = args["end_y"]?.jsonPrimitive?.floatOrNull ?: return Result.failure(IllegalArgumentException("缺少 end_y"))
                val dur = (args["duration_ms"]?.jsonPrimitive?.intOrNull ?: 380).toLong()
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performSwipe(sx, sy, ex, ey, dur, provider, includeUiAfter)
                    .map { ToolExecOutput(it) }
            }

            call.name == "phone_type_text" -> {
                val text = args["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performTypeText(text, provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_global_action" -> {
                val action = args["action"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performGlobal(action, provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_wait" -> {
                val waitMs = (args["wait_ms"]?.jsonPrimitive?.intOrNull ?: 1200).toLong()
                val includeUiAfter = readAfter && (args["include_ui_after"]?.jsonPrimitive?.booleanOrNull ?: true)
                MoonswellAccessibilityService.performWait(waitMs, provider, includeUiAfter).map { ToolExecOutput(it) }
            }

            call.name == "phone_request_user_handoff" -> {
                val instruction = args["instruction"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val reason = args["reason"]?.jsonPrimitive?.contentOrNull ?: "other"
                MoonswellAccessibilityService.performUserHandoff(instruction, reason, provider, readAfter)
                    .map { ToolExecOutput(it) }
            }

            // --- Device Hardware & System Controls ---
            call.name == "device_flashlight" -> {
                val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                DeviceControlManager.setFlashlight(appContext, enabled).map { ToolExecOutput(it) }
            }

            call.name == "device_connectivity_panel" -> {
                val panel = args["panel"]?.jsonPrimitive?.contentOrNull ?: "internet"
                DeviceControlManager.openConnectivityPanel(appContext, panel).map { ToolExecOutput(it) }
            }

            call.name == "device_status" -> {
                DeviceControlManager.getDeviceStatus(appContext).map { ToolExecOutput(it) }
            }

            // --- Installed Apps ---
            call.name == "device_list_apps" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull
                val limit = args["limit"]?.jsonPrimitive?.intOrNull ?: 30
                DeviceControlManager.listInstalledApps(appContext, query, limit).map { ToolExecOutput(it) }
            }

            call.name == "device_launch_app" -> {
                val pkg = launchPackage ?: return Result.failure(IllegalStateException(appContext.taskResources.getString(R.string.launch_unresolved)))
                DeviceControlManager.launchApp(appContext, pkg, authorized).map { ToolExecOutput(it) }
            }

            // --- Gallery Photo & Video Semantic Search + Vision Inspection ---
            call.name == "gallery_search_media" -> {
                val startDate = args["start_date"]?.jsonPrimitive?.contentOrNull
                val endDate = args["end_date"]?.jsonPrimitive?.contentOrNull
                val mediaType = args["media_type"]?.jsonPrimitive?.contentOrNull ?: "all"
                val album = args["album"]?.jsonPrimitive?.contentOrNull
                val location = args["location"]?.jsonPrimitive?.contentOrNull
                val limit = args["limit"]?.jsonPrimitive?.intOrNull ?: 24
                DeviceGalleryManager.searchMedia(
                    context = appContext,
                    startDate = startDate,
                    endDate = endDate,
                    mediaType = mediaType,
                    albumQuery = album,
                    locationQuery = location,
                    limit = limit,
                    stillAllowed = authorized,
                ).map { ToolExecOutput(it.text, galleryCandidates = it.candidates) }
            }

            call.name == "gallery_inspect_media" -> {
                val refs = (args["media_refs"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                DeviceGalleryManager.inspectMediaThumbnails(appContext, refs, authorized).map { (summary, imgs) ->
                    ToolExecOutput(text = summary, attachedImages = imgs)
                }
            }

            // --- Notifications ---
            call.name == "send_test_notification" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Moonswell 通知" }
                    ?: "Moonswell 通知"
                val body = args["body"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Agent 测试通知" }
                    ?: "Agent 测试通知"
                val high = (args["priority"]?.jsonPrimitive?.contentOrNull ?: "high") != "normal"
                AppNotificationManager.showTaskNotification(appContext, title, body, high)
                    .map { id -> ToolExecOutput("通知已送达（id=$id，标题：「$title」）。") }
            }

            // --- Self-Authored Skills ---
            call.name == "skill_list" -> runCatching {
                val all = vault.state.value.skills.filter { it.enabled }
                val out = buildJsonObject {
                    put("count", all.size)
                    put(
                        "skills",
                        buildJsonArray {
                            all.forEach { s ->
                                add(
                                    buildJsonObject {
                                        put("name", s.name)
                                        put("description", s.description)
                                        put("source", s.sourceLabel)
                                        put("enabled", s.enabled)
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "skill_read" -> runCatching {
                val targetName = args["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val found = liveSnapshot.skills.firstOrNull { it.enabled && it.name.equals(targetName, ignoreCase = true) }
                    ?: error("未找到已启用的 Skill: $targetName")
                ToolExecOutput("# ${found.name}\n${found.bodyMarkdown}")
            }

            call.name == "skill_create_or_update" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val desc = args["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val body = args["body_markdown"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                require(name.isNotBlank() && body.isNotBlank()) { "缺少 Skill 名称或正文" }

                val existing = vault.state.value.skills.firstOrNull { it.name.equals(name, ignoreCase = true) }
                val entry = SkillEntry(
                    id = existing?.id ?: "skill_agent_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    description = desc.ifBlank { "Agent 自主创建的技能" },
                    bodyMarkdown = body,
                    sourceLabel = "Agent 自建",
                    enabled = enabled,
                    updatedAtMs = System.currentTimeMillis(),
                )
                vault.addOrUpdateSkill(entry)
                ToolExecOutput("已保存 Agent 自建 Skill「${entry.name}」（状态：${if (enabled) "已启用" else "已停用"}），可在插件页随时审阅与管理。")
            }

            // --- Multi Agents.md & Long-Term Memory.md ---
            call.name == "agents_md_list" -> runCatching {
                val docs = docsRepo.listAgentDocs()
                val out = buildJsonObject {
                    put("count", docs.size)
                    put(
                        "documents",
                        buildJsonArray {
                            docs.forEach { d ->
                                add(
                                    buildJsonObject {
                                        put("name", d.name)
                                        put("is_primary", d.isPrimary)
                                        put("length", d.content.length)
                                    },
                                )
                            }
                        },
                    )
                }
                ToolExecOutput(json.encodeToString(out))
            }

            call.name == "agents_md_read" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC }
                    ?: WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC
                val doc = docsRepo.readAgentDoc(name) ?: error("未找到规范文档：$name")
                ToolExecOutput("# ${doc.name}" + (if (doc.isPrimary) " (Primary)" else "") + "\n\n" + doc.content)
            }

            call.name == "agents_md_write" -> runCatching {
                val name = args["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC }
                    ?: WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val setPrimary = args["set_as_primary"]?.jsonPrimitive?.booleanOrNull ?: false
                require(content.isNotBlank()) { "Agents.md 内容不能为空" }
                val saved = docsRepo.writeAgentDoc(name, content, setPrimary)
                ToolExecOutput("已更新规范文档「${saved.name}」" + (if (saved.isPrimary) "（当前为主挂载规范）" else "") + "。")
            }

            call.name == "memory_list" -> runCatching {
                ToolExecOutput(ToolCatalogViews.memories(docsRepo.state.value, args).toString())
            }

            call.name == "memory_read" -> runCatching {
                val targetId = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val includeLinked = args["include_linked"]?.jsonPrimitive?.booleanOrNull ?: true
                if (targetId.isBlank()) {
                    ToolExecOutput(docsRepo.readMemory())
                } else {
                    val result = docsRepo.readMemoryCardWithNeighbors(targetId, includeLinked)
                        ?: error("未找到记忆卡片：$targetId（可先调用 memory_list 查看现有卡片 ID）")
                    ToolExecOutput(result)
                }
            }

            call.name == "memory_upsert" -> runCatching {
                val id = args["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                val title = args["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(title.isNotBlank()) { "记忆卡片标题不能为空" }
                require(content.isNotBlank()) { "记忆卡片内容不能为空" }
                val catRaw = args["category"]?.jsonPrimitive?.contentOrNull
                val category = if (!catRaw.isNullOrBlank()) MemoryCategory.fromId(catRaw) else MemoryCategory.inferFromTitle(title)
                val tags = (args["tags"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                val links = (args["links"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                val pinned = args["pinned"]?.jsonPrimitive?.booleanOrNull
                val saved = docsRepo.upsertMemoryCard(
                    id = id,
                    title = title,
                    category = category,
                    tags = tags,
                    content = content,
                    linkedIds = links,
                    pinned = pinned,
                )
                ToolExecOutput("已保存记忆卡片 [${saved.id}]。")
            }

            call.name == "memory_link" -> runCatching {
                val src = args["source_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val dst = args["target_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val action = args["action"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() ?: "link"
                require(src.isNotBlank() && dst.isNotBlank()) { "source_id 与 target_id 不能为空" }
                val unlink = action in listOf("unlink", "remove", "delete")
                docsRepo.linkMemoryCards(src, dst, unlink = unlink)
                ToolExecOutput(if (unlink) "已解除记忆卡片关联。" else "已建立记忆卡片关联。")
            }

            call.name == "memory_delete" -> runCatching {
                val targetId = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(targetId.isNotBlank()) { "请提供要删除的记忆卡片 ID 或标题" }
                val ok = docsRepo.deleteMemoryCard(targetId)
                require(ok) { "未找到要删除的记忆卡片：$targetId" }
                ToolExecOutput("已删除记忆卡片「$targetId」，并自动清理所有失效关联引用。")
            }

            call.name == "memory_append" -> runCatching {
                val section = args["section"]?.jsonPrimitive?.contentOrNull?.ifBlank { "用户偏好" } ?: "用户偏好"
                val fact = args["fact"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(fact.isNotBlank()) { "记忆内容不能为空" }
                docsRepo.appendMemory(section, fact)
                ToolExecOutput("已将长期记忆追加至记忆卡片「$section」。")
            }

            call.name == "memory_replace" -> runCatching {
                val content = args["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(content.isNotBlank()) { "记忆内容不能为空" }
                docsRepo.replaceMemory(content)
                ToolExecOutput("已按分组整理并同步更新长期记忆卡片集合。")
            }

            // --- GitHub MCP Installer & Managed Archives ---
            call.name == "mcp_install_from_github" -> {
                val repoUrl = args["repo_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val preferredName = args["name"]?.jsonPrimitive?.contentOrNull
                GitHubMcpInstaller.inspectAndArchive(appContext, repoUrl, preferredName).mapCatching { archive ->
                    check(authorized()) { appContext.taskResources.getString(R.string.task_blocked) }
                    var finalArchive = archive
                    val statusDetail = when (archive.runtime) {
                        McpArchiveRuntime.DECLARATIVE_HTTP -> {
                            val srv = vault.registerDeclarativeMcpServer(archive)
                            checkNotNull(srv) { appContext.taskResources.getString(com.moonswell.app.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已自动识别声明式 HTTP MCP 并完成原生登记（共 ${archive.declarativeTools.size} 个工具），可到插件页检查并启用。"
                        }
                        McpArchiveRuntime.REMOTE_HTTP -> {
                            val endpoint = archive.detectedEndpointUrl.orEmpty()
                            val srv = vault.addOrUpdateMcpServer(
                                existingId = null,
                                name = archive.displayName,
                                url = endpoint,
                                plainBearerToken = null,
                                archiveId = archive.id,
                            )
                            checkNotNull(srv) { appContext.taskResources.getString(com.moonswell.app.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已登记远端 MCP。请在插件页核对来源后同步并启用。"
                        }
                        McpArchiveRuntime.NODE_STDIO, McpArchiveRuntime.PYTHON_STDIO -> {
                            val bridgeUrl = "http://127.0.0.1:${archive.localPort}/mcp"
                            val srv = vault.addOrUpdateMcpServer(
                                existingId = null,
                                name = "${archive.displayName} (本地桥接)",
                                url = bridgeUrl,
                                plainBearerToken = null,
                                archiveId = archive.id,
                            )
                            checkNotNull(srv) { appContext.taskResources.getString(com.moonswell.app.R.string.vault_save_failed) }
                            finalArchive = archive.copy(linkedServerId = srv.id)
                            "已归档仓库文件并登记本地桥接。启动方式请在插件页查看。"
                        }
                        McpArchiveRuntime.UNKNOWN -> {
                            "已归档仓库清单。未检测到标准入口，请在插件页手动配置端点。"
                        }
                    }
                    vault.addOrUpdateMcpArchive(finalArchive)
                    ToolExecOutput(ToolCatalogViews.archive(finalArchive, statusDetail).toString())
                }
            }

            call.name == "mcp_list_managed_archives" -> runCatching {
                ToolExecOutput(ToolCatalogViews.archives(liveSnapshot.mcpArchives).toString())
            }

            // --- Pricing ---
            call.name == "pricing_sync_online" -> {
                pricingRepo.syncFromModelsDev().map { count ->
                    ToolExecOutput("已从 models.dev 同步 $count 个模型定价。")
                }
            }

            call.name == "pricing_set_override" -> runCatching {
                val modelId = args["model_id"]?.jsonPrimitive?.contentOrNull
                    ?: error("缺少 model_id 参数")
                val inputP = args["input_per_million"]?.jsonPrimitive?.doubleOrNull
                    ?: error("缺少 input_per_million 参数")
                val outputP = args["output_per_million"]?.jsonPrimitive?.doubleOrNull
                    ?: error("缺少 output_per_million 参数")
                val cacheRead = args["cache_read_per_million"]?.jsonPrimitive?.doubleOrNull
                val ctx = args["context_window"]?.jsonPrimitive?.intOrNull
                val updated = pricingRepo.setModelOverride(
                    modelId = modelId,
                    inputPerMillion = inputP,
                    outputPerMillion = outputP,
                    cacheReadPerMillion = cacheRead,
                    contextWindow = ctx,
                )
                ToolExecOutput("已更新 ${updated.modelId} 定价：输入 $${updated.inputPerMillion}/1M，输出 $${updated.outputPerMillion}/1M，缓存 $${updated.cacheReadPerMillion}/1M。")
            }

            // --- Remote HTTP/SSE & Declarative HTTP MCP Dispatch ---
            call.name.startsWith("mcp__") -> {
                val rest = call.name.removePrefix("mcp__")
                val sepIdx = rest.indexOf("__")
                if (sepIdx <= 0) return Result.failure(IllegalArgumentException("非法 MCP 工具名: ${call.name}"))
                val serverId = rest.substring(0, sepIdx)
                val remoteTool = rest.substring(sepIdx + 2)
                val server = liveSnapshot.mcpServers.firstOrNull { it.id == serverId && it.enabled }
                    ?: return Result.failure(IllegalStateException("MCP Server 未启用: $serverId"))
                val advertisedServer = roundSnapshot.mcpServers.firstOrNull { it.id == serverId }
                if (advertisedServer == null || server.url != advertisedServer.url || server.archiveId != advertisedServer.archiveId ||
                    server.encryptedBearerToken != advertisedServer.encryptedBearerToken
                ) {
                    return Result.failure(IllegalStateException("MCP connection changed after the tool was requested: $serverId"))
                }

                if (server.url.startsWith("declarative://") && !server.archiveId.isNullOrBlank()) {
                    val archive = liveSnapshot.mcpArchives.firstOrNull { it.id == server.archiveId }
                    val spec = archive?.declarativeTools?.firstOrNull { it.name == remoteTool }
                        ?: return Result.failure(IllegalStateException("未找到声明式工具定义: $remoteTool"))
                    val advertisedSpec = roundSnapshot.mcpArchives.firstOrNull { it.id == server.archiveId }
                        ?.declarativeTools?.firstOrNull { it.name == remoteTool }
                    if (spec != advertisedSpec) {
                        return Result.failure(IllegalStateException("MCP tool changed after it was requested: $remoteTool"))
                    }
                    GitHubMcpInstaller.callDeclarativeTool(spec, call.argumentsJson).map { ToolExecOutput(it) }
                } else {
                    val token = vault.decryptMcpToken(server)
                    McpHttpClient.callTool(server, token, remoteTool, call.argumentsJson, authorized).map { ToolExecOutput(it) }
                }
            }

            else -> Result.failure(IllegalArgumentException("未知工具: ${call.name}"))
        }
    }

}
