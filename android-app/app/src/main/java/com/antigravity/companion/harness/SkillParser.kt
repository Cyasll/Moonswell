package com.antigravity.companion.harness

import com.antigravity.companion.data.SkillEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Standard SKILL.md parser supporting YAML frontmatter (`name`, `description`) and markdown body.
 */
object SkillParser {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun parseMarkdown(
        rawContent: String,
        fallbackName: String = "custom-skill",
        sourceLabel: String = "导入",
    ): SkillEntry {
        val trimmed = rawContent.trim()
        var name = fallbackName.removeSuffix(".md").trim().ifBlank { "custom-skill" }
        var description = ""
        var body = trimmed

        if (trimmed.startsWith("---")) {
            val lines = trimmed.lines()
            val endIndex = lines.drop(1).indexOfFirst { it.trim() == "---" }
            if (endIndex >= 0) {
                val frontmatterLines = lines.subList(1, endIndex + 1)
                for (line in frontmatterLines) {
                    val colon = line.indexOf(':')
                    if (colon <= 0) continue
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim().trim('"', '\'')
                    when (key) {
                        "name" -> if (value.isNotBlank()) name = value
                        "description" -> if (value.isNotBlank()) description = value
                    }
                }
                body = lines.drop(endIndex + 2).joinToString("\n").trim()
            }
        }

        if (description.isBlank()) {
            description = body.lines()
                .firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                ?.take(120)
                ?: "自定义 Agent Skill 指令集"
        }

        return SkillEntry(
            id = "skill_${UUID.randomUUID().toString().take(8)}",
            name = name,
            description = description,
            bodyMarkdown = body.ifBlank { trimmed },
            sourceLabel = sourceLabel,
            enabled = true,
        )
    }

    suspend fun fetchFromUrl(url: String): Result<SkillEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "请输入以 https:// 开头的 SKILL.md 地址"
            }
            val req = Request.Builder().url(cleanUrl).build()
            val text = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("拉取失败：HTTP ${resp.code}")
                resp.body?.string() ?: error("响应为空")
            }
            val fileName = cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "remote-skill" }
            parseMarkdown(text, fallbackName = fileName, sourceLabel = "URL")
        }
    }
}
