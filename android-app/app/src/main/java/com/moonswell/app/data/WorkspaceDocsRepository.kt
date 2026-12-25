package com.moonswell.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate

@Serializable
data class AgentDocMeta(
    val name: String, // e.g., "AGENTS.md", "AGENTS_CODING.md"
    val isPrimary: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class AgentDocFile(
    val name: String,
    val content: String,
    val isPrimary: Boolean,
    val updatedAtMs: Long,
)

enum class MemoryCategory(
    val id: String,
    val label: String,
    val accentHex: Long,
) {
    PREFERENCE("preference", "偏好习惯", 0xFF8B5CF6),
    PROJECT("project", "长期项目", 0xFF3B82F6),
    PERSON("person", "人物关系", 0xFFEC4899),
    FACT("fact", "重要事实", 0xFF10B981),
    WORKFLOW("workflow", "工作流", 0xFFF59E0B),
    CUSTOM("custom", "自定义", 0xFF64748B);

    companion object {
        fun fromId(raw: String?): MemoryCategory {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean || it.label == raw?.trim() } ?: CUSTOM
        }

        fun inferFromTitle(title: String): MemoryCategory {
            val low = title.lowercase()
            return when {
                low.contains("偏好") || low.contains("习惯") || low.contains("prefer") || low.contains("habit") || low.contains("好み") || low.contains("취향") -> PREFERENCE
                low.contains("项目") || low.contains("工程") || low.contains("背景") || low.contains("project") || low.contains("プロジェクト") || low.contains("프로젝트") -> PROJECT
                low.contains("人物") || low.contains("关系") || low.contains("朋友") || low.contains("同事") || low.contains("person") || low.contains("people") -> PERSON
                low.contains("流程") || low.contains("规范") || low.contains("sop") || low.contains("workflow") -> WORKFLOW
                low.contains("事实") || low.contains("约定") || low.contains("配置") || low.contains("fact") || low.contains("note") -> FACT
                else -> CUSTOM
            }
        }
    }
}

data class MemoryCard(
    val id: String,
    val title: String,
    val category: MemoryCategory = MemoryCategory.CUSTOM,
    val tags: List<String> = emptyList(),
    val content: String = "",
    val linkedIds: List<String> = emptyList(),
    val pinned: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class WorkspaceDocsState(
    val agentDocs: List<AgentDocFile> = emptyList(),
    val primaryAgentDocName: String = WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC,
    val memoryCards: List<MemoryCard> = emptyList(),
    val outgoingLinks: Map<String, List<String>> = emptyMap(),
    val backlinks: Map<String, List<String>> = emptyMap(),
    val memoryContent: String = "",
    val memoryUpdatedAtMs: Long = 0L,
) {
    val primaryDoc: AgentDocFile?
        get() = agentDocs.firstOrNull { it.isPrimary } ?: agentDocs.firstOrNull()
}

@Serializable
private data class DocsIndexFile(
    val primaryAgentDocName: String = WorkspaceDocsRepository.DEFAULT_PRIMARY_AGENTS_DOC,
)

/**
 * Pure Kotlin YAML-frontmatter Markdown codec & bidirectional link graph resolver for Moonswell Memory Cards.
 * Supports both YAML `links: [id1, id2]` and Obsidian-style `[[id_or_title]]` inline wiki-links.
 */
object MemoryCardCodec {

    private val wikiLinkRegex = Regex("""\[\[([^\]|]+)(?:\|[^\]]+)?]]""")

    fun normalizeId(raw: String): String {
        val base = raw.trim()
            .removeSuffix(".md")
            .lowercase()
            .replace(Regex("[^a-z0-9_\\-\\u4e00-\\u9fff\\u3040-\\u30ff\\uac00-\\ud7af]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '-')
        return if (base.isEmpty()) "mem_${System.currentTimeMillis() % 100000}" else base.take(48)
    }

    fun extractWikiLinks(body: String): List<String> =
        wikiLinkRegex.findAll(body)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    fun serialize(card: MemoryCard): String = buildString {
        appendLine("---")
        appendLine("id: ${normalizeId(card.id)}")
        appendLine("title: ${escapeYamlScalar(card.title.ifBlank { card.id })}")
        appendLine("category: ${card.category.id}")
        appendLine("tags: [${card.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ") { escapeYamlScalar(it) }}]")
        appendLine("links: [${card.linkedIds.map { normalizeId(it) }.distinct().filter { it != normalizeId(card.id) }.joinToString(", ")}]")
        appendLine("pinned: ${card.pinned}")
        appendLine("updated_at: ${card.updatedAtMs}")
        appendLine("---")
        val body = card.content.trim()
        if (body.isNotEmpty()) {
            appendLine(body)
        }
    }

    fun parse(
        markdown: String,
        fallbackId: String,
        fallbackUpdatedMs: Long = System.currentTimeMillis(),
    ): MemoryCard {
        val text = markdown.replace("\r\n", "\n").trim()
        val safeFallbackId = normalizeId(fallbackId)
        if (!text.startsWith("---\n") && text != "---") {
            val firstHeading = text.lines().firstOrNull { it.trim().startsWith("#") }
                ?.trim()?.trimStart('#')?.trim().orEmpty()
            val title = firstHeading.ifBlank { safeFallbackId }
            return MemoryCard(
                id = safeFallbackId,
                title = title,
                category = MemoryCategory.inferFromTitle(title),
                content = text,
                updatedAtMs = fallbackUpdatedMs,
            )
        }
        val endIdx = text.indexOf("\n---", startIndex = 3)
        if (endIdx < 0) {
            return MemoryCard(
                id = safeFallbackId,
                title = safeFallbackId,
                category = MemoryCategory.CUSTOM,
                content = text,
                updatedAtMs = fallbackUpdatedMs,
            )
        }
        val frontmatter = text.substring(4, endIdx)
        val body = text.substring(endIdx + 4).trimStart('\n').trim()

        var id = safeFallbackId
        var title = safeFallbackId
        var category = MemoryCategory.CUSTOM
        var tags = emptyList<String>()
        var links = emptyList<String>()
        var pinned = false
        var updatedMs = fallbackUpdatedMs

        frontmatter.lines().forEach { rawLine ->
            val colon = rawLine.indexOf(':')
            if (colon <= 0) return@forEach
            val key = rawLine.substring(0, colon).trim().lowercase()
            val value = rawLine.substring(colon + 1).trim()
            when (key) {
                "id" -> if (value.isNotBlank()) id = normalizeId(unquoteYaml(value))
                "title" -> if (value.isNotBlank()) title = unquoteYaml(value)
                "category" -> category = MemoryCategory.fromId(unquoteYaml(value))
                "tags" -> tags = parseYamlList(value)
                "links" -> links = parseYamlList(value).map { normalizeId(it) }.distinct()
                "pinned" -> pinned = value.equals("true", ignoreCase = true)
                "updated_at" -> {
                    updatedMs = value.toLongOrNull()
                        ?: runCatching { Instant.parse(unquoteYaml(value)).toEpochMilli() }.getOrNull()
                        ?: fallbackUpdatedMs
                }
            }
        }
        if (title == safeFallbackId && body.isNotBlank()) {
            val h = body.lines().firstOrNull { it.trim().startsWith("#") }?.trim()?.trimStart('#')?.trim()
            if (!h.isNullOrBlank()) title = h
        }
        return MemoryCard(
            id = id,
            title = title,
            category = category,
            tags = tags,
            content = body,
            linkedIds = links.filter { it != id },
            pinned = pinned,
            updatedAtMs = updatedMs,
        )
    }

    /**
     * Resolves bidirectional links across all memory cards by merging YAML `linkedIds`
     * and inline `[[id_or_title]]` wiki-links, returning (outgoingMap, backlinksMap).
     */
    fun resolveBidirectionalGraph(
        cards: List<MemoryCard>,
    ): Pair<Map<String, List<String>>, Map<String, List<String>>> {
        val byId = cards.associateBy { it.id.lowercase() }
        val byTitle = cards.associateBy { it.title.trim().lowercase() }

        fun resolveRef(ref: String): String? {
            val clean = ref.trim().lowercase()
            if (clean.isEmpty()) return null
            byId[clean]?.let { return it.id }
            byId[normalizeId(clean)]?.let { return it.id }
            byTitle[clean]?.let { return it.id }
            return null
        }

        val outgoing = linkedMapOf<String, List<String>>()
        val backlinksMutable = linkedMapOf<String, MutableList<String>>()
        cards.forEach { backlinksMutable[it.id] = mutableListOf() }

        cards.forEach { card ->
            val rawRefs = card.linkedIds + extractWikiLinks(card.content)
            val resolved = rawRefs
                .mapNotNull { resolveRef(it) }
                .filter { it != card.id }
                .distinct()
            outgoing[card.id] = resolved
            resolved.forEach { targetId ->
                val list = backlinksMutable.getOrPut(targetId) { mutableListOf() }
                if (card.id !in list) list.add(card.id)
            }
        }
        return outgoing to backlinksMutable.mapValues { it.value.toList() }
    }

    /** Migrates legacy single-file `MEMORY.md` into structured multi-card `MemoryCard` list. */
    fun splitLegacyMemoryMd(legacyMarkdown: String, nowMs: Long = System.currentTimeMillis()): List<MemoryCard> {
        val clean = legacyMarkdown.replace("\r\n", "\n").trim()
        if (clean.isBlank()) return emptyList()

        val sections = mutableListOf<Pair<String, MutableList<String>>>()
        var currentTitle: String? = null
        var currentLines = mutableListOf<String>()

        clean.lines().forEach { line ->
            val t = line.trim()
            if (t.startsWith("## ")) {
                if (currentTitle != null) {
                    sections.add(currentTitle!! to currentLines)
                }
                currentTitle = t.removePrefix("## ").trim()
                currentLines = mutableListOf()
            } else if (!t.startsWith("# Memory.md", ignoreCase = true) && !t.startsWith("# MEMORY.md", ignoreCase = true)) {
                currentLines.add(line)
            }
        }
        if (currentTitle != null) {
            sections.add(currentTitle!! to currentLines)
        } else if (currentLines.any { it.isNotBlank() }) {
            sections.add("核心记忆" to currentLines)
        }

        val cards = mutableListOf<MemoryCard>()
        sections.forEachIndexed { idx, (title, lines) ->
            val cleanedBody = lines
                .filterNot { l ->
                    val tr = l.trim()
                    tr == "-" || tr.startsWith("- （尚未记录")
                }
                .joinToString("\n")
                .trim()
            if (cleanedBody.isNotBlank()) {
                val cat = MemoryCategory.inferFromTitle(title)
                val id = normalizeId(
                    when (cat) {
                        MemoryCategory.PREFERENCE -> if (idx == 0) "mem_user_preferences" else title
                        MemoryCategory.PROJECT -> if (title.contains("长期项目")) "mem_long_term_projects" else title
                        MemoryCategory.FACT -> if (title.contains("重要事实")) "mem_key_facts" else title
                        else -> title
                    },
                )
                cards.add(
                    MemoryCard(
                        id = id,
                        title = title,
                        category = cat,
                        tags = listOf(cat.label),
                        content = cleanedBody,
                        pinned = cat == MemoryCategory.PREFERENCE || idx == 0,
                        updatedAtMs = nowMs - idx * 1000L,
                    ),
                )
            }
        }
        return cards
    }

    /** Synthesizes a clean Markdown summary across all memory cards for legacy `memoryContent` views. */
    fun renderLegacySummary(cards: List<MemoryCard>): String {
        if (cards.isEmpty()) return "# Memory.md\n\n（暂无记忆卡片）\n"
        return buildString {
            appendLine("# Memory.md (${cards.size} cards)")
            cards.forEach { card ->
                appendLine()
                append("## ${card.title}")
                if (card.pinned) append(" [Pinned]")
                appendLine()
                if (card.tags.isNotEmpty()) {
                    appendLine("Tags: ${card.tags.joinToString(", ")}")
                }
                if (card.linkedIds.isNotEmpty()) {
                    appendLine("Links: ${card.linkedIds.joinToString(", ") { "[[$it]]" }}")
                }
                appendLine(card.content.trim().ifBlank { "-" })
            }
        }.trimEnd() + "\n"
    }

    private fun escapeYamlScalar(s: String): String {
        val clean = s.replace("\n", " ").trim()
        return if (clean.any { it in listOf(':', '#', '[', ']', ',', '"', '\'') }) {
            "\"${clean.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        } else {
            clean
        }
    }

    private fun unquoteYaml(s: String): String {
        val t = s.trim()
        if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            return t.substring(1, t.length - 1).replace("\\\"", "\"")
        }
        return t
    }

    private fun parseYamlList(raw: String): List<String> {
        val trimmed = raw.trim().removePrefix("[").removeSuffix("]").trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(",")
            .map { unquoteYaml(it).trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
}

/**
 * Manages multiple `Agents.md` instruction documents (with one primary default mounted globally)
 * and a card-based, bidirectionally linked long-term memory graph (`filesDir/workspace_docs/memories/<id>.md`).
 */
class WorkspaceDocsRepository(context: Context) {

    companion object {
        const val DEFAULT_PRIMARY_AGENTS_DOC = "AGENTS.md"
        const val MEMORY_FILE_NAME = "MEMORY.md"
        const val MAX_MEMORY_PROMPT_CHARS = 2800
        const val MAX_AGENTS_PROMPT_CHARS = 3200

        internal val LEGACY_DEFAULT_AGENTS_MD = """
            # Moonswell Primary AGENTS.md

            - 默认使用清晰简洁的语言回复（跟随用户提问语言），优先给出结论与可执行结果。
            - 遇到需要最新资讯的问题，优先调用 `web_search`；若摘要已足够回答请直接总结附来源，仅在需要深读具体数据时传 `focus_query` 调用 `web_fetch_page`。
            - 展示统计趋势、对比数据或物理/算法动态示例时，主动使用 ` ```moonswell-ui `（原生图表/物理模拟）或 ` ```moonswell-canvas `（离线交互画布）。
            - 复杂多步骤任务可调用 `subsession_spawn` 拉起只读子会话分治处理，再汇总返回。
            - 发现用户的长期偏好、长期项目、人物或重要约定时，主动用 `memory_upsert` 维护结构化记忆卡片，并用 `memory_link` 或 `[[卡片ID]]` 建立相互关联；需要深入回忆时调用 `memory_read(id, include_linked=true)` 沿关联图谱读取。
            - **Phone Use 5 步 SOP**：① 直达入口：优先 `device_launch_app` 直开目标应用，严禁在桌面翻页找图标；② 语义优先：首选 `phone_ui_tree` 或 `phone_tap_text`，仅控件树缺失/纯图图标时再用 `phone_screenshot`；③ 善用动作自带的 `ui_after` 直接决策下一步，避免重复查树；④ 遇加载中调 `phone_wait`，同界面两次无变化则截屏或返回；⑤ 遇密码、短信验证码、人机校验、登录或支付确认时，切勿直接放弃结束，请调用 `phone_request_user_handoff` 暂停等待用户手动完成后再继续执行。
        """.trimIndent()

        private val DEFAULT_AGENTS_MD = """
            # Moonswell Primary AGENTS.md

            - 跟随用户的语言，先给出结论或可执行的结果。
            - 只使用本次请求提供的工具，尊重拒绝、暂停和人工接管。
            - 查阅资料时给出来源。对话中不要求用户提供密码或验证码。
        """.trimIndent()

        /** Replace only the exact shipped template during prompt assembly. Never rewrite user files.
         * Device- and session-specific instructions are generated from the live tool catalogue. */
        internal fun instructionText(doc: AgentDocFile): String {
            val content = doc.content.trim()
            return if (doc.name == DEFAULT_PRIMARY_AGENTS_DOC && content == LEGACY_DEFAULT_AGENTS_MD) {
                DEFAULT_AGENTS_MD
            } else content
        }

        private val DEFAULT_MEMORY_MD = """
            # Memory.md

            ## 用户偏好
            - （尚未记录，可通过对话让 Agent 自动维护或手动编辑）

            ## 长期项目与背景
            -

            ## 重要事实与约定
            -
        """.trimIndent()

        /** Sanitizes user/Agent provided doc name into a safe `.md` filename. */
        fun normalizeAgentDocName(raw: String): String {
            val cleaned = raw.trim()
                .replace("..", "")
                .replace(Regex("[^A-Za-z0-9._\\-\\u4E00-\\u9FFF]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_', '.')
                .ifBlank { DEFAULT_PRIMARY_AGENTS_DOC }
            return if (cleaned.lowercase().endsWith(".md")) cleaned else "$cleaned.md"
        }

        /** Pure helper that appends a dated fact under a target Markdown `## Section` (preserved for compatibility & tests). */
        fun appendFactToMemory(
            existingMarkdown: String,
            section: String,
            fact: String,
            dateStamp: String = runCatching { LocalDate.now().toString() }.getOrDefault("2026-11-27"),
        ): String {
            val cleanSection = section.trim().ifBlank { "用户偏好" }
            val cleanFact = fact.trim().removePrefix("-").trim()
            if (cleanFact.isEmpty()) return existingMarkdown
            val bulletLine = "- [$dateStamp] $cleanFact"

            val base = existingMarkdown.ifBlank { "# Memory.md\n" }.replace("\r\n", "\n")
            val lines = base.split("\n").toMutableList()
            val headerIdx = lines.indexOfFirst { line ->
                line.trim().startsWith("## ") &&
                    line.trim().removePrefix("## ").trim().equals(cleanSection, ignoreCase = true)
            }
            if (headerIdx >= 0) {
                var insertIdx = headerIdx + 1
                while (insertIdx < lines.size && !lines[insertIdx].trim().startsWith("## ")) {
                    val curTrim = lines[insertIdx].trim()
                    if (curTrim == "-" || curTrim.startsWith("- （尚未记录")) {
                        lines.removeAt(insertIdx)
                        continue
                    }
                    insertIdx++
                }
                while (insertIdx > headerIdx + 1 && lines[insertIdx - 1].isBlank()) {
                    insertIdx--
                }
                lines.add(insertIdx, bulletLine)
                return lines.joinToString("\n").trimEnd() + "\n"
            }
            return buildString {
                append(base.trimEnd())
                append("\n\n## ")
                append(cleanSection)
                append("\n")
                append(bulletLine)
                append("\n")
            }
        }

        /** Builds a token-efficient progressive-disclosure memory block for system prompt injection. */
        fun buildMemoryPromptBlock(
            cards: List<MemoryCard>,
            outgoing: Map<String, List<String>>,
            maxChars: Int = MAX_MEMORY_PROMPT_CHARS,
        ): String {
            if (cards.isEmpty()) return ""
            val nonPlaceholder = cards.filter { c ->
                val body = c.content.trim()
                body.isNotEmpty() && !body.lines().all { it.isBlank() || it.trim() == "-" || it.contains("尚未记录") }
            }
            if (nonPlaceholder.isEmpty()) return ""

            val pinned = nonPlaceholder.filter { it.pinned }
            val others = nonPlaceholder.filterNot { it.pinned }

            return buildString {
                appendLine("\n## Long-Term Memory Graph (${nonPlaceholder.size} cards)")
                if (pinned.isNotEmpty()) {
                    appendLine("### Pinned Core Memories")
                    var budget = (maxChars * 0.62f).toInt()
                    pinned.forEach { c ->
                        if (budget <= 80) return@forEach
                        val linksStr = outgoing[c.id].orEmpty().takeIf { it.isNotEmpty() }
                            ?.joinToString(", ") { "[[$it]]" }
                            ?.let { " | links: $it" }
                            .orEmpty()
                        val block = "- **[${c.id}] ${c.title}** (${c.category.id}$linksStr)\n  ${c.content.trim().take(budget.coerceAtMost(600)).replace("\n", "\n  ")}"
                        appendLine(block)
                        budget -= block.length
                    }
                }
                if (others.isNotEmpty()) {
                    appendLine("### Linked Memory Index (call `memory_read(id, include_linked=true)` to inspect details)")
                    others.forEach { c ->
                        val tagsStr = c.tags.take(4).joinToString(",") { "#$it" }
                        val linksStr = outgoing[c.id].orEmpty().takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?.let { " -> [$it]" }
                            .orEmpty()
                        val preview = c.content.lines().firstOrNull { it.isNotBlank() }?.trim()?.take(64).orEmpty()
                        appendLine("- [${c.id}] ${c.title} ($tagsStr)$linksStr: $preview")
                    }
                }
            }.take(maxChars)
        }
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val rootDir = File(context.filesDir, "workspace_docs").apply { mkdirs() }
    private val agentsDir = File(rootDir, "agents").apply { mkdirs() }
    private val memoriesDir = File(rootDir, "memories").apply { mkdirs() }
    private val memoryFile = File(rootDir, MEMORY_FILE_NAME)
    private val indexFile = File(rootDir, "index.json")

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<WorkspaceDocsState> = _state.asStateFlow()

    // --- Agents.md operations ---

    fun listAgentDocs(): List<AgentDocFile> = _state.value.agentDocs

    fun readAgentDoc(name: String): AgentDocFile? {
        val norm = normalizeAgentDocName(name)
        return _state.value.agentDocs.firstOrNull { it.name.equals(norm, ignoreCase = true) }
    }

    fun writeAgentDoc(
        rawName: String,
        content: String,
        setAsPrimary: Boolean = false,
    ): AgentDocFile {
        val name = normalizeAgentDocName(rawName)
        val file = File(agentsDir, name)
        file.writeText(content.trimEnd() + "\n")
        if (setAsPrimary) {
            saveIndex(DocsIndexFile(primaryAgentDocName = name))
        }
        reload()
        return readAgentDoc(name) ?: AgentDocFile(name, content, setAsPrimary, System.currentTimeMillis())
    }

    fun setPrimaryAgentDoc(rawName: String): Boolean {
        val existing = readAgentDoc(rawName) ?: return false
        saveIndex(DocsIndexFile(primaryAgentDocName = existing.name))
        reload()
        return true
    }

    fun deleteAgentDoc(rawName: String): Boolean {
        val docs = _state.value.agentDocs
        if (docs.size <= 1) return false // Always retain at least one primary AGENTS.md
        val existing = readAgentDoc(rawName) ?: return false
        val file = File(agentsDir, existing.name)
        if (file.exists() && !file.delete()) return false
        if (existing.isPrimary) {
            val nextPrimary = docs.firstOrNull { !it.name.equals(existing.name, ignoreCase = true) }?.name
                ?: DEFAULT_PRIMARY_AGENTS_DOC
            saveIndex(DocsIndexFile(primaryAgentDocName = nextPrimary))
        }
        reload()
        return true
    }

    // --- Multi-Card Linked Memory Graph operations ---

    fun listMemoryCards(
        query: String = "",
        category: MemoryCategory? = null,
        tag: String = "",
    ): List<MemoryCard> {
        val q = query.trim().lowercase()
        val t = tag.trim().lowercase()
        return _state.value.memoryCards.filter { card ->
            val catOk = category == null || card.category == category
            val tagOk = t.isEmpty() || card.tags.any { it.lowercase() == t }
            val queryOk = q.isEmpty() ||
                card.id.lowercase().contains(q) ||
                card.title.lowercase().contains(q) ||
                card.content.lowercase().contains(q) ||
                card.tags.any { it.lowercase().contains(q) }
            catOk && tagOk && queryOk
        }
    }

    fun readMemoryCard(idOrTitle: String): MemoryCard? {
        val clean = idOrTitle.trim()
        if (clean.isEmpty()) return null
        val norm = MemoryCardCodec.normalizeId(clean)
        return _state.value.memoryCards.firstOrNull {
            it.id.equals(clean, ignoreCase = true) ||
                it.id.equals(norm, ignoreCase = true) ||
                it.title.equals(clean, ignoreCase = true)
        }
    }

    fun readMemoryCardWithNeighbors(idOrTitle: String, includeLinked: Boolean = true): String? {
        val target = readMemoryCard(idOrTitle) ?: return null
        val cur = _state.value
        val byId = cur.memoryCards.associateBy { it.id }
        val outIds = cur.outgoingLinks[target.id].orEmpty()
        val backIds = cur.backlinks[target.id].orEmpty()

        return buildString {
            appendLine("# [${target.id}] ${target.title}")
            appendLine("Category: ${target.category.id} | Pinned: ${target.pinned} | Tags: ${target.tags.joinToString(", ")}")
            if (outIds.isNotEmpty()) appendLine("Links: ${outIds.joinToString(", ") { "[[$it]]" }}")
            if (backIds.isNotEmpty()) appendLine("Backlinks: ${backIds.joinToString(", ") { "[[$it]]" }}")
            appendLine()
            appendLine(target.content.trim())
            if (includeLinked && (outIds.isNotEmpty() || backIds.isNotEmpty())) {
                val neighborIds = (outIds + backIds).distinct()
                appendLine("\n--- Linked Neighbor Memories (${neighborIds.size}) ---")
                neighborIds.forEach { nid ->
                    val n = byId[nid] ?: return@forEach
                    val dir = when {
                        nid in outIds && nid in backIds -> "↔"
                        nid in outIds -> "→"
                        else -> "←"
                    }
                    appendLine("\n### $dir [${n.id}] ${n.title} (${n.category.id})")
                    appendLine(n.content.trim().take(500))
                }
            }
        }.trimEnd()
    }

    fun upsertMemoryCard(
        id: String? = null,
        title: String,
        category: MemoryCategory = MemoryCategory.inferFromTitle(title),
        tags: List<String> = emptyList(),
        content: String,
        linkedIds: List<String>? = null,
        pinned: Boolean? = null,
    ): MemoryCard {
        val existing = id?.takeIf { it.isNotBlank() }?.let { readMemoryCard(it) }
            ?: readMemoryCard(title)
        val finalId = existing?.id ?: MemoryCardCodec.normalizeId(id?.takeIf { it.isNotBlank() } ?: title)
        val finalLinks = (linkedIds ?: existing?.linkedIds ?: emptyList())
            .map { MemoryCardCodec.normalizeId(it) }
            .filter { it.isNotBlank() && it != finalId }
            .distinct()
        val card = MemoryCard(
            id = finalId,
            title = title.trim().ifBlank { existing?.title ?: finalId },
            category = category,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            content = content.trim(),
            linkedIds = finalLinks,
            pinned = pinned ?: existing?.pinned ?: false,
            updatedAtMs = System.currentTimeMillis(),
        )
        writeCardFile(card)
        reload()
        return readMemoryCard(finalId) ?: card
    }

    fun toggleMemoryCardPin(id: String): Boolean {
        val card = readMemoryCard(id) ?: return false
        writeCardFile(card.copy(pinned = !card.pinned, updatedAtMs = System.currentTimeMillis()))
        reload()
        return true
    }

    fun linkMemoryCards(
        sourceIdOrTitle: String,
        targetIdOrTitle: String,
        unlink: Boolean = false,
    ): Pair<MemoryCard, MemoryCard> {
        val src = readMemoryCard(sourceIdOrTitle) ?: error("未找到源记忆卡片：$sourceIdOrTitle")
        val dst = readMemoryCard(targetIdOrTitle) ?: error("未找到目标记忆卡片：$targetIdOrTitle")
        require(src.id != dst.id) { "不能将记忆卡片关联到自身" }
        val nextLinks = if (unlink) {
            src.linkedIds.filterNot { it.equals(dst.id, ignoreCase = true) }
        } else {
            (src.linkedIds + dst.id).distinct()
        }
        val updatedSrc = src.copy(linkedIds = nextLinks, updatedAtMs = System.currentTimeMillis())
        writeCardFile(updatedSrc)
        reload()
        return (readMemoryCard(src.id) ?: updatedSrc) to (readMemoryCard(dst.id) ?: dst)
    }

    fun deleteMemoryCard(idOrTitle: String): Boolean {
        val target = readMemoryCard(idOrTitle) ?: return false
        val file = File(memoriesDir, "${target.id}.md")
        if (file.exists() && !file.delete()) return false
        // Remove dangling YAML references in remaining cards
        _state.value.memoryCards
            .filter { it.id != target.id && target.id in it.linkedIds }
            .forEach { other ->
                val cleaned = other.copy(
                    linkedIds = other.linkedIds.filterNot { it == target.id },
                    updatedAtMs = System.currentTimeMillis(),
                )
                writeCardFile(cleaned)
            }
        reload()
        return true
    }

    // --- Legacy-compatible Memory.md helpers ---

    fun readMemory(): String = _state.value.memoryContent

    fun appendMemory(section: String, fact: String): String {
        val cleanSection = section.trim().ifBlank { "用户偏好" }
        val cleanFact = fact.trim().removePrefix("-").trim()
        if (cleanFact.isEmpty()) return readMemory()
        val dateStamp = runCatching { LocalDate.now().toString() }.getOrDefault("2026-11-27")
        val bulletLine = "- [$dateStamp] $cleanFact"

        val existing = readMemoryCard(cleanSection)
        if (existing != null) {
            val cleanedBase = existing.content.lines()
                .filterNot { l -> l.trim() == "-" || l.trim().startsWith("- （尚未记录") }
                .joinToString("\n")
                .trim()
            val nextBody = if (cleanedBase.isBlank()) bulletLine else "$cleanedBase\n$bulletLine"
            upsertMemoryCard(
                id = existing.id,
                title = existing.title,
                category = existing.category,
                tags = existing.tags,
                content = nextBody,
                linkedIds = existing.linkedIds,
                pinned = existing.pinned,
            )
        } else {
            val cat = MemoryCategory.inferFromTitle(cleanSection)
            upsertMemoryCard(
                id = MemoryCardCodec.normalizeId(cleanSection),
                title = cleanSection,
                category = cat,
                tags = listOf(cat.label),
                content = bulletLine,
                pinned = cat == MemoryCategory.PREFERENCE,
            )
        }
        return readMemory()
    }

    fun replaceMemory(newContent: String): String {
        val split = MemoryCardCodec.splitLegacyMemoryMd(newContent)
        if (split.isNotEmpty()) {
            split.forEach { c ->
                val prev = readMemoryCard(c.id) ?: readMemoryCard(c.title)
                upsertMemoryCard(
                    id = prev?.id ?: c.id,
                    title = c.title,
                    category = prev?.category ?: c.category,
                    tags = (prev?.tags.orEmpty() + c.tags).distinct(),
                    content = c.content,
                    linkedIds = prev?.linkedIds ?: c.linkedIds,
                    pinned = prev?.pinned ?: c.pinned,
                )
            }
        }
        return readMemory()
    }

    fun resetMemory() {
        memoriesDir.listFiles { f -> f.isFile && f.name.endsWith(".md", ignoreCase = true) }
            ?.forEach { it.delete() }
        seedDefaultMemoryCards()
        reload()
    }

    /**
     * Builds the System Prompt injection block mounting:
     * 1. Primary `AGENTS.md` + any extra session-attached `Agents.md` docs;
     * 2. Progressive-disclosure Long-Term Memory Graph (Pinned full cards + 1-line-per-card link index).
     */
    fun buildPromptInjection(
        extraSessionDocNames: List<String> = emptyList(),
        includeAgents: Boolean = true,
        includeMemory: Boolean = true,
    ): String = buildString {
        val cur = _state.value
        val mountedDocs = linkedMapOf<String, AgentDocFile>()
        cur.primaryDoc?.let { mountedDocs[it.name] = it }
        extraSessionDocNames.forEach { n ->
            cur.agentDocs.firstOrNull { it.name.equals(n, ignoreCase = true) }?.let { d ->
                mountedDocs[d.name] = d
            }
        }

        if (includeAgents && mountedDocs.isNotEmpty()) {
            var remaining = MAX_AGENTS_PROMPT_CHARS
            mountedDocs.values.forEach { doc ->
                val text = instructionText(doc)
                if (text.isNotEmpty() && remaining > 120) {
                    val clipped = text.take(remaining)
                    appendLine("\n## Mounted Instruction Document: ${doc.name}" + if (doc.isPrimary) " (Primary)" else "")
                    appendLine(clipped)
                    remaining -= clipped.length
                }
            }
        }

        if (!includeMemory) return@buildString
        val memBlock = buildMemoryPromptBlock(cur.memoryCards, cur.outgoingLinks, MAX_MEMORY_PROMPT_CHARS)
        if (memBlock.isNotBlank()) {
            append(memBlock)
        }
    }

    private fun writeCardFile(card: MemoryCard) {
        val safeId = MemoryCardCodec.normalizeId(card.id)
        File(memoriesDir, "$safeId.md").writeText(MemoryCardCodec.serialize(card.copy(id = safeId)))
    }

    private fun seedDefaultMemoryCards() {
        val now = System.currentTimeMillis()
        val prefsCard = MemoryCard(
            id = "mem_user_preferences",
            title = "用户偏好与习惯",
            category = MemoryCategory.PREFERENCE,
            tags = listOf("偏好", "习惯"),
            content = "- （尚未记录，对话中可让 Agent 使用 `memory_upsert` 自动整理）",
            linkedIds = listOf("mem_long_term_projects"),
            pinned = true,
            updatedAtMs = now,
        )
        val projectCard = MemoryCard(
            id = "mem_long_term_projects",
            title = "长期项目与背景",
            category = MemoryCategory.PROJECT,
            tags = listOf("项目", "背景"),
            content = "- （尚未记录，可通过 [[mem_user_preferences]] 关联个人偏好与常用工具链）",
            linkedIds = listOf("mem_user_preferences"),
            pinned = false,
            updatedAtMs = now - 1000L,
        )
        writeCardFile(prefsCard)
        writeCardFile(projectCard)
    }

    private fun reload() {
        _state.update { loadFromDisk() }
    }

    private fun loadInitial(): WorkspaceDocsState {
        val existingMd = agentsDir.listFiles { f -> f.isFile && f.name.endsWith(".md", ignoreCase = true) }
        if (existingMd.isNullOrEmpty()) {
            File(agentsDir, DEFAULT_PRIMARY_AGENTS_DOC).writeText(DEFAULT_AGENTS_MD + "\n")
            saveIndex(DocsIndexFile(primaryAgentDocName = DEFAULT_PRIMARY_AGENTS_DOC))
        }
        val existingMemoryCards = memoriesDir.listFiles { f -> f.isFile && f.name.endsWith(".md", ignoreCase = true) }
        if (existingMemoryCards.isNullOrEmpty()) {
            val migrated = if (memoryFile.exists()) {
                MemoryCardCodec.splitLegacyMemoryMd(runCatching { memoryFile.readText() }.getOrDefault(""))
            } else {
                emptyList()
            }
            if (migrated.isNotEmpty()) {
                migrated.forEach { writeCardFile(it) }
            } else {
                seedDefaultMemoryCards()
            }
        }
        return loadFromDisk()
    }

    private fun loadFromDisk(): WorkspaceDocsState {
        val idx = if (indexFile.exists()) {
            runCatching { json.decodeFromString<DocsIndexFile>(indexFile.readText()) }.getOrNull()
        } else null
        val files = agentsDir.listFiles { f -> f.isFile && f.name.endsWith(".md", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        val desiredPrimary = idx?.primaryAgentDocName ?: DEFAULT_PRIMARY_AGENTS_DOC
        val resolvedPrimary = files.firstOrNull { it.name.equals(desiredPrimary, ignoreCase = true) }?.name
            ?: files.firstOrNull()?.name
            ?: DEFAULT_PRIMARY_AGENTS_DOC

        val docs = files.map { f ->
            AgentDocFile(
                name = f.name,
                content = runCatching { f.readText() }.getOrDefault(""),
                isPrimary = f.name.equals(resolvedPrimary, ignoreCase = true),
                updatedAtMs = f.lastModified(),
            )
        }.sortedWith(compareByDescending<AgentDocFile> { it.isPrimary }.thenBy { it.name.lowercase() })

        val cardFiles = memoriesDir.listFiles { f -> f.isFile && f.name.endsWith(".md", ignoreCase = true) }.orEmpty()
        val cards = cardFiles.map { f ->
            MemoryCardCodec.parse(
                markdown = runCatching { f.readText() }.getOrDefault(""),
                fallbackId = f.nameWithoutExtension,
                fallbackUpdatedMs = f.lastModified(),
            )
        }.sortedWith(compareByDescending<MemoryCard> { it.pinned }.thenByDescending { it.updatedAtMs })

        val (outgoing, backlinks) = MemoryCardCodec.resolveBidirectionalGraph(cards)
        val summary = MemoryCardCodec.renderLegacySummary(cards)
        val memTs = cards.maxOfOrNull { it.updatedAtMs } ?: System.currentTimeMillis()
        // Keep legacy MEMORY.md mirror synced for external inspection / compatibility
        runCatching { memoryFile.writeText(summary) }

        return WorkspaceDocsState(
            agentDocs = docs,
            primaryAgentDocName = resolvedPrimary,
            memoryCards = cards,
            outgoingLinks = outgoing,
            backlinks = backlinks,
            memoryContent = summary,
            memoryUpdatedAtMs = memTs,
        )
    }

    private fun saveIndex(index: DocsIndexFile) {
        runCatching { indexFile.writeText(json.encodeToString(index)) }
    }
}
