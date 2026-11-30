package com.antigravity.companion

import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.data.WorkspaceDocsRepository
import com.antigravity.companion.harness.ToolPermissionOutcome
import com.antigravity.companion.harness.ToolPermissionPolicy
import com.antigravity.companion.harness.WebSearchEngine
import com.antigravity.companion.system.PhoneUseGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchAndWorkspaceTest {

    @Test
    fun rssParserExtractsTitlesLinksSnippetsAndSources() {
        val sampleRss = """
            <?xml version="1.0" encoding="utf-8"?>
            <rss version="2.0" xmlns:news="http://www.bing.com/news">
              <channel>
                <item>
                  <title><![CDATA[Android 15 &amp; Moonswell 发布新特性]]></title>
                  <link>https://example.com/news/android-15</link>
                  <description>&lt;p&gt;支持原生无障碍流光边框与紧急暂停。&lt;/p&gt;</description>
                  <pubDate>Thu, 26 Nov 2026 12:00:00 GMT</pubDate>
                  <news:source>TechDaily</news:source>
                </item>
                <item>
                  <title>Second Headline</title>
                  <link>https://example.com/news/2</link>
                  <description>Summary two</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val hits = WebSearchEngine.parseRssItems(sampleRss, "Bing News", limit = 5)
        assertEquals(2, hits.size)
        assertEquals("Android 15 & Moonswell 发布新特性", hits[0].title)
        assertEquals("https://example.com/news/android-15", hits[0].url)
        assertEquals("TechDaily", hits[0].source)
        assertTrue(hits[0].snippet.contains("支持原生无障碍流光边框"))
        assertEquals("Bing News", hits[1].source)
    }

    @Test
    fun duckDuckGoParserUnwrapsRedirectUrlsAndCleansSnippets() {
        val sampleHtml = """
            <div class="result">
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Fhome.html&amp;rut=abc">Kotlin <b>Docs</b></a>
              <a class="result__snippet">Official &amp; modern Kotlin documentation.</a>
            </div>
        """.trimIndent()

        val hits = WebSearchEngine.parseDuckDuckGoHtml(sampleHtml, limit = 3)
        assertEquals(1, hits.size)
        assertEquals("Kotlin Docs", hits[0].title)
        assertEquals("https://kotlinlang.org/docs/home.html", hits[0].url)
        assertEquals("Official & modern Kotlin documentation.", hits[0].snippet)
        assertEquals("https://example.org/a?x=1", WebSearchEngine.unwrapDdgUrl("//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fa%3Fx%3D1"))
    }

    @Test
    fun htmlCleanerStripsScriptsStylesNavAndPreservesArticleText() {
        val html = """
            <html>
              <head>
                <title>Moonswell &amp; Guide</title>
                <style>body { color: red; }</style>
                <script>console.log("secret");</script>
              </head>
              <body>
                <nav>Home | Login</nav>
                <article>
                  <h1>Hello Moonswell</h1>
                  <p>First paragraph with &#65;BC.</p>
                </article>
                <footer>Copyright 2026</footer>
              </body>
            </html>
        """.trimIndent()

        val (title, body) = WebSearchEngine.cleanHtmlToTitleAndText(html)
        assertEquals("Moonswell & Guide", title)
        assertTrue(body.contains("Hello Moonswell"))
        assertTrue(body.contains("First paragraph with ABC."))
        assertFalse(body.contains("console.log"))
        assertFalse(body.contains("Copyright 2026"))
        assertFalse(body.contains("Home | Login"))
    }

    @Test
    fun workspaceDocsNormalizesNamesAndAppendsDatedMemoryFacts() {
        assertEquals("AGENTS.md", WorkspaceDocsRepository.normalizeAgentDocName("AGENTS"))
        assertEquals("AGENTS_CODING.md", WorkspaceDocsRepository.normalizeAgentDocName("AGENTS_CODING.md"))
        assertEquals("研究规范.md", WorkspaceDocsRepository.normalizeAgentDocName("研究规范"))
        assertEquals("a_b.md", WorkspaceDocsRepository.normalizeAgentDocName("../a/b"))
        assertEquals("AGENTS.md", WorkspaceDocsRepository.normalizeAgentDocName("   "))

        val initial = """
            # Memory.md

            ## 用户偏好
            - （尚未记录，可通过对话让 Agent 自动维护或手动编辑）

            ## 长期项目与背景
            -
        """.trimIndent()

        val afterPref = WorkspaceDocsRepository.appendFactToMemory(
            existingMarkdown = initial,
            section = "用户偏好",
            fact = "喜欢简洁中文并附带公式说明",
            dateStamp = "2026-11-26",
        )
        assertTrue(afterPref.contains("- [2026-11-26] 喜欢简洁中文并附带公式说明"))
        assertFalse("Placeholder bullet should be replaced cleanly", afterPref.contains("尚未记录"))

        val afterNewSec = WorkspaceDocsRepository.appendFactToMemory(
            existingMarkdown = afterPref,
            section = "常用联系人",
            fact = "技术评审找 Alex",
            dateStamp = "2026-11-26",
        )
        assertTrue(afterNewSec.contains("## 常用联系人"))
        assertTrue(afterNewSec.contains("- [2026-11-26] 技术评审找 Alex"))
    }

    @Test
    fun phoneUseGuardDetectsSensitiveScreensAndOverridesTurboPermission() {
        val paymentRes = PhoneUseGuard.inspect(
            packageName = "com.eg.android.AlipayGphone",
            visibleTexts = listOf("向商户付款", "￥199.00", "确认支付"),
        )
        assertTrue(paymentRes.isSensitive)
        assertTrue(paymentRes.matchedReason!!.contains("确认支付"))

        val installerRes = PhoneUseGuard.inspect(
            packageName = "com.google.android.packageinstaller",
            visibleTexts = listOf("确定要卸载 Moonswell？"),
        )
        assertTrue(installerRes.isSensitive)

        val safeRes = PhoneUseGuard.inspect(
            packageName = "com.android.settings",
            visibleTexts = listOf("WLAN", "蓝牙", "电池"),
        )
        assertFalse(safeRes.isSensitive)

        // Even in TURBO mode with ALLOW override & session pre-approval, sensitive screen MUST force ASK!
        val forcedAsk = ToolPermissionPolicy.evaluate(
            template = PermissionTemplate.TURBO,
            toolName = "phone_tap",
            sessionApprovedTools = setOf("phone_tap"),
            overrides = mapOf("phone_tap" to ToolPermissionOverride.ALLOW),
            forceAskForSensitiveScreen = true,
        )
        assertEquals(ToolPermissionOutcome.ASK, forcedAsk)

        // Explicit DENY still stays DENY even on sensitive screen
        val staysDeny = ToolPermissionPolicy.evaluate(
            template = PermissionTemplate.TURBO,
            toolName = "phone_tap",
            sessionApprovedTools = setOf("phone_tap"),
            overrides = mapOf("phone_tap" to ToolPermissionOverride.DENY),
            forceAskForSensitiveScreen = true,
        )
        assertEquals(ToolPermissionOutcome.DENY, staysDeny)

        // Non-actuator read tools like web_search stay ALLOW in BALANCED mode
        assertEquals(
            ToolPermissionOutcome.ALLOW,
            ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "web_search", emptySet()),
        )
        assertEquals(
            ToolPermissionOutcome.ALLOW,
            ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "memory_read", emptySet()),
        )
        assertEquals(
            ToolPermissionOutcome.ASK,
            ToolPermissionPolicy.evaluate(PermissionTemplate.BALANCED, "phone_tap", emptySet()),
        )
    }
}
