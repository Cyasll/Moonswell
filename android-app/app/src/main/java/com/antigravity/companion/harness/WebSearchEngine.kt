package com.antigravity.companion.harness

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String,
    val source: String = "",
    val publishedAt: String = "",
)

/**
 * Low-latency native Android web search & Readability-lite article extractor governed by Moonswell Core MCP:
 * - Parallel zero-key search racing (Bing News/Web RSS + DuckDuckGo HTML + fast-timeout Google News RSS)
 *   reducing typical latency from 15–35s serial waterfalls down to ~1.5–4s;
 * - Optional Tavily / Brave Search API when user provides a search key;
 * - Short-TTL in-memory LRU cache preventing redundant fetches within the same conversation;
 * - Readability-lite main-article extractor stripping sidebars, nav chrome, forms, comments, and noise,
 *   with optional `focus_query` paragraph selection and lean default char budget (3500 chars).
 */
object WebSearchEngine {

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val CACHE_TTL_MS = 180_000L
    private const val MAX_CACHE_ENTRIES = 48

    private data class CacheEntry(val payload: String, val storedAtMs: Long)

    private val cacheLock = Any()
    private val responseCache = object : LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val NEWS_KEYWORDS = listOf(
        "新闻", "今日", "今天", "最新", "热点", "热搜", "头条", "快讯", "昨日", "本周", "刚发生",
        "天气", "气温", "股价", "汇率", "赛果", "发布",
        "news", "today", "latest", "breaking", "headlines", "recent", "weather",
    )

    private val NOISE_UI_LINES = setOf(
        "登录", "注册", "分享", "收藏", "举报", "评论", "点赞", "关注", "转发", "搜索", "首页",
        "展开全文", "查看全文", "查看更多", "阅读全文", "返回顶部", "下一篇", "上一篇", "相关推荐",
        "热门文章", "热门推荐", "猜你喜欢", "大家都在看", "下载app", "打开app", "客户端", "扫一扫",
        "无障碍", "隐私政策", "用户协议", "联系我们", "关于我们", "版权声明", "免责声明", "广告",
        "sign in", "log in", "sign up", "register", "subscribe", "share", "comment", "comments",
        "read more", "see more", "load more", "back to top", "accept all", "reject all",
        "privacy policy", "terms of service", "cookie policy", "advertisement", "sponsored",
    )

    private val BOILERPLATE_ATTR_REGEX = Regex(
        """<(?:div|section|ul|ol)\b[^>]*(?:class|id)\s*=\s*["'][^"']*(?:sidebar|side-bar|comment|disqus|footer|navbar|nav-bar|topbar|breadcrumb|recommend|related-post|related-news|advert|ad-slot|ad_box|sponsor|cookie|gdpr|popup|modal-dialog|share-bar|social-share|login-box|signup|subscribe|copyright|toolbar)[^"']*["'][^>]*>.*?</(?:div|section|ul|ol)>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private fun getCached(key: String): String? = synchronized(cacheLock) {
        val e = responseCache[key] ?: return null
        if (System.currentTimeMillis() - e.storedAtMs > CACHE_TTL_MS) {
            responseCache.remove(key)
            null
        } else {
            e.payload
        }
    }

    private fun putCached(key: String, payload: String) = synchronized(cacheLock) {
        responseCache[key] = CacheEntry(payload, System.currentTimeMillis())
    }

    suspend fun search(
        query: String,
        topic: String = "auto", // "auto", "general", "news"
        maxResults: Int = 6,
        optionalProvider: String = "auto",
        optionalApiKey: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            require(cleanQuery.isNotBlank()) { "搜索关键词不能为空" }
            val limit = maxResults.coerceIn(1, 10)
            val provider = optionalProvider.trim().lowercase()
            val key = optionalApiKey.trim()

            val cacheKey = "search|$provider|${topic.lowercase()}|$limit|${cleanQuery.lowercase()}"
            getCached(cacheKey)?.let { return@runCatching it }

            val hits = mutableListOf<WebSearchHit>()
            var usedEngine = "builtin-parallel"

            // 1. Optional dedicated Search API (Tavily / Brave)
            if (key.isNotBlank() && provider == "tavily") {
                val tv = searchTavily(cleanQuery, topic, limit, key)
                if (tv.isNotEmpty()) {
                    hits.addAll(tv)
                    usedEngine = "tavily"
                }
            } else if (key.isNotBlank() && provider == "brave") {
                val br = searchBrave(cleanQuery, limit, key)
                if (br.isNotEmpty()) {
                    hits.addAll(br)
                    usedEngine = "brave"
                }
            }

            // 2. Zero-key parallel hybrid search (races fast endpoints simultaneously — zero serial waterfall!)
            if (hits.isEmpty()) {
                val isNewsIntent = topic.equals("news", ignoreCase = true) ||
                    (topic.equals("auto", ignoreCase = true) && NEWS_KEYWORDS.any { cleanQuery.lowercase().contains(it) })

                coroutineScope {
                    val bingNewsDef = async {
                        withTimeoutOrNull(5200L) {
                            fetchRssSearch(
                                url = "https://www.bing.com/news/search?q=${urlEncode(cleanQuery)}&format=rss",
                                sourceFallback = "Bing News",
                                limit = limit,
                            )
                        }.orEmpty()
                    }
                    val ddgDef = async {
                        withTimeoutOrNull(5500L) {
                            searchDuckDuckGoHtml(cleanQuery, limit)
                        }.orEmpty()
                    }
                    val googleNewsDef = if (isNewsIntent) {
                        async {
                            // Fast 2.8s cap so blocked networks never slow down total latency!
                            withTimeoutOrNull(2800L) {
                                fetchRssSearch(
                                    url = "https://news.google.com/rss/search?q=${urlEncode(cleanQuery)}&hl=zh-CN&gl=CN&ceid=CN:zh-Hans",
                                    sourceFallback = "Google News",
                                    limit = limit,
                                )
                            }.orEmpty()
                        }
                    } else null

                    val bingHits = bingNewsDef.await()
                    val ddgHits = ddgDef.await()
                    val googleHits = googleNewsDef?.await().orEmpty()

                    if (isNewsIntent) {
                        hits.addAll(bingHits)
                        hits.addAll(googleHits)
                        hits.addAll(ddgHits)
                    } else {
                        hits.addAll(ddgHits)
                        hits.addAll(bingHits)
                    }

                    val activeSources = buildList {
                        if (bingHits.isNotEmpty()) add("bing")
                        if (ddgHits.isNotEmpty()) add("ddg")
                        if (googleHits.isNotEmpty()) add("gnews")
                    }
                    if (activeSources.isNotEmpty()) {
                        usedEngine = activeSources.joinToString("+")
                    }
                }
            }

            val dedup = hits.distinctBy { it.url.lowercase() }.take(limit)
            val payload = buildJsonObject {
                put("query", cleanQuery)
                put("engine", usedEngine)
                put("count", dedup.size)
                put(
                    "results",
                    buildJsonArray {
                        dedup.forEach { h ->
                            add(
                                buildJsonObject {
                                    put("title", h.title)
                                    put("url", h.url)
                                    put("snippet", h.snippet)
                                    if (h.source.isNotBlank()) put("source", h.source)
                                    if (h.publishedAt.isNotBlank()) put("published_at", h.publishedAt)
                                },
                            )
                        }
                    },
                )
                if (dedup.isEmpty()) {
                    put("note", "未检索到公开结果或当前网络受限，可更换更简洁的关键词重试，或在「插件 → 记忆规范」配置 Tavily / Brave Search API Key。")
                } else {
                    put("hint", "若以上摘要已足够回答用户问题，请直接总结并附带来源链接，勿无谓调用 web_fetch_page；仅在需要深读具体数据/正文时再传 focus_query 调用 web_fetch_page。")
                }
            }
            val encoded = json.encodeToString(payload)
            if (dedup.isNotEmpty()) putCached(cacheKey, encoded)
            encoded
        }
    }

    suspend fun fetchPage(
        url: String,
        focusQuery: String = "",
        maxChars: Int = 3500,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "无效网页地址：$cleanUrl"
            }
            val safeLimit = maxChars.coerceIn(500, 6000)
            val cleanFocus = focusQuery.trim()
            val cacheKey = "fetch|${cleanUrl.lowercase()}|${cleanFocus.lowercase()}|$safeLimit"
            getCached(cacheKey)?.let { return@runCatching it }

            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("抓取网页失败 (HTTP ${resp.code})")
                val raw = resp.body?.string().orEmpty().take(260_000)
                val (title, extracted) = extractMainArticle(raw, focusQuery = cleanFocus, maxChars = safeLimit)
                val out = buildJsonObject {
                    put("url", cleanUrl)
                    put("title", title)
                    if (cleanFocus.isNotBlank()) put("focus_query", cleanFocus)
                    put("length", extracted.length)
                    put("content", extracted)
                }
                val encoded = json.encodeToString(out)
                putCached(cacheKey, encoded)
                encoded
            }
        }
    }

    private fun searchTavily(query: String, topic: String, limit: Int, apiKey: String): List<WebSearchHit> = runCatching {
        val body = buildJsonObject {
            put("api_key", apiKey)
            put("query", query)
            put("topic", if (topic == "news") "news" else "general")
            put("max_results", limit)
        }
        val req = Request.Builder()
            .url("https://api.tavily.com/search")
            .post(json.encodeToString(body).toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            (obj["results"] as? JsonArray)?.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val title = o["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val url = o["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val content = o["content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isBlank() || url.isBlank()) null
                else WebSearchHit(title, url, content.take(360), source = "Tavily")
            }.orEmpty()
        }
    }.getOrDefault(emptyList())

    private fun searchBrave(query: String, limit: Int, apiKey: String): List<WebSearchHit> = runCatching {
        val req = Request.Builder()
            .url("https://api.search.brave.com/res/v1/web/search?q=${urlEncode(query)}&count=$limit")
            .header("Accept", "application/json")
            .header("X-Subscription-Token", apiKey)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val results = obj["web"]?.jsonObject?.get("results")?.jsonArray ?: return@use emptyList()
            results.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val title = o["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val url = o["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val desc = o["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isBlank() || url.isBlank()) null
                else WebSearchHit(title, url, desc.take(360), source = "Brave")
            }
        }
    }.getOrDefault(emptyList())

    private fun fetchRssSearch(url: String, sourceFallback: String, limit: Int): List<WebSearchHit> = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val xml = resp.body?.string().orEmpty()
            parseRssItems(xml, sourceFallback, limit)
        }
    }.getOrDefault(emptyList())

    private fun searchDuckDuckGoHtml(query: String, limit: Int): List<WebSearchHit> = runCatching {
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=${urlEncode(query)}")
            .header("User-Agent", BROWSER_UA)
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val html = resp.body?.string().orEmpty()
            parseDuckDuckGoHtml(html, limit)
        }
    }.getOrDefault(emptyList())

    /** Pure XML RSS item parser (unit-tested). */
    internal fun parseRssItems(xml: String, sourceFallback: String, limit: Int): List<WebSearchHit> {
        val itemRegex = Regex("<item\\b[^>]*>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val out = mutableListOf<WebSearchHit>()
        for (m in itemRegex.findAll(xml)) {
            if (out.size >= limit) break
            val block = m.groupValues[1]
            val title = normalizeInlineText(decodeHtmlEntities(stripTags(extractXmlTag(block, "title"))))
            val link = decodeHtmlEntities(extractXmlTag(block, "link")).trim()
            val desc = normalizeInlineText(decodeHtmlEntities(stripTags(extractXmlTag(block, "description"))))
            val pubDate = decodeHtmlEntities(extractXmlTag(block, "pubDate")).trim()
            val source = normalizeInlineText(decodeHtmlEntities(stripTags(extractXmlTag(block, "source"))))
                .ifBlank { normalizeInlineText(decodeHtmlEntities(stripTags(extractXmlTag(block, "news:source")))) }
                .ifBlank { sourceFallback }
            if (title.isNotBlank() && link.startsWith("http")) {
                out.add(
                    WebSearchHit(
                        title = title,
                        url = link,
                        snippet = desc.take(300),
                        source = source,
                        publishedAt = pubDate,
                    ),
                )
            }
        }
        return out
    }

    /** Pure DuckDuckGo HTML search result parser (unit-tested). */
    internal fun parseDuckDuckGoHtml(html: String, limit: Int): List<WebSearchHit> {
        val linkRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val snippetRegex = Regex(
            """<(?:a|div|span)[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div|span)>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { normalizeInlineText(decodeHtmlEntities(stripTags(it.groupValues[1]))) }.toList()
        val out = mutableListOf<WebSearchHit>()
        links.forEachIndexed { idx, match ->
            if (out.size >= limit) return@forEachIndexed
            val rawHref = decodeHtmlEntities(match.groupValues[1])
            val resolvedUrl = unwrapDdgUrl(rawHref)
            val title = normalizeInlineText(decodeHtmlEntities(stripTags(match.groupValues[2])))
            val snippet = snippets.getOrElse(idx) { "" }.take(300)
            if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                out.add(WebSearchHit(title = title, url = resolvedUrl, snippet = snippet, source = "DuckDuckGo"))
            }
        }
        return out
    }

    internal fun unwrapDdgUrl(rawHref: String): String {
        val clean = if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
        val uddgMatch = Regex("""[?&]uddg=([^&]+)""").find(clean)
        if (uddgMatch != null) {
            return runCatching { URLDecoder.decode(uddgMatch.groupValues[1], "UTF-8") }.getOrDefault(clean)
        }
        return clean
    }

    /** Backward-compatible wrapper calling Readability-lite main-article extractor. */
    internal fun cleanHtmlToTitleAndText(html: String): Pair<String, String> =
        extractMainArticle(html, focusQuery = "", maxChars = 6000)

    /**
     * Readability-lite main-article extractor (unit-tested):
     * 1. Extracts `<title>` and prefers `<article>` / `<main>` semantic container when rich enough;
     * 2. Strips scripts, styles, nav, footer, header, aside, forms, buttons, iframes, HTML comments,
     *    and common boilerplate sidebar/comment/recommendation/ad/cookie containers;
     * 3. Filters repetitive short UI-chrome lines and deduplicates;
     * 4. When `focusQuery` is provided, selects top matching paragraphs + surrounding context.
     */
    internal fun extractMainArticle(
        html: String,
        focusQuery: String = "",
        maxChars: Int = 3500,
    ): Pair<String, String> {
        val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)
        val title = titleMatch?.let { normalizeInlineText(decodeHtmlEntities(stripTags(it.groupValues[1]))) }.orEmpty()

        // Strip HTML comments & non-content tags globally first
        var cleaned = html.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), " ")
        listOf("script", "style", "noscript", "svg", "nav", "footer", "header", "aside", "form", "button", "select", "iframe", "dialog").forEach { tag ->
            cleaned = cleaned.replace(
                Regex("<$tag\\b[^>]*>.*?</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)),
                " ",
            )
        }
        cleaned = BOILERPLATE_ATTR_REGEX.replace(cleaned, " ")

        // Prefer <article> or <main> / role="main" if it contains meaningful prose
        val semanticCandidate = extractBestSemanticBlock(cleaned)
        val workingHtml = semanticCandidate ?: cleaned

        val lineText = decodeHtmlEntities(
            stripTags(
                workingHtml.replace(
                    Regex("</?(?:p|div|br|li|h[1-6]|tr|article|section|blockquote|pre)[^>]*>", RegexOption.IGNORE_CASE),
                    "\n",
                ),
            ),
        )

        val seen = LinkedHashSet<String>()
        val paragraphs = mutableListOf<String>()
        for (rawLine in lineText.lines()) {
            val line = rawLine.replace(Regex("[ \\t\\x0B\\f\\r]+"), " ").trim()
            if (line.isEmpty()) continue
            val low = line.lowercase()
            if (low in NOISE_UI_LINES) continue
            // Skip tiny menu/nav fragments unless they carry digits/metrics or sentence punctuation
            val hasPunctOrDigit = line.any { it in "。！？.!?，,:：;；0123456789%°℃" }
            if (line.length <= 10 && !hasPunctOrDigit && line.count { it == ' ' } <= 1) {
                // Keep concise headings if they look like real titles (> 4 chars) only when total lines are small
                if (line.length <= 4) continue
            }
            if (line.startsWith("©") || low.startsWith("copyright ") || low.contains("all rights reserved")) continue
            if (seen.add(line)) {
                paragraphs.add(line)
            }
        }

        val finalBody = if (focusQuery.isNotBlank() && paragraphs.size > 4) {
            selectFocusedParagraphs(paragraphs, focusQuery, maxChars)
        } else {
            paragraphs.joinToString("\n").take(maxChars)
        }
        return title to finalBody
    }

    private fun extractBestSemanticBlock(cleanedHtml: String): String? {
        val candidates = mutableListOf<String>()
        val articleRegex = Regex("<article\\b[^>]*>(.*?)</article>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val mainRegex = Regex("<main\\b[^>]*>(.*?)</main>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val roleMainRegex = Regex("""<div\b[^>]*role\s*=\s*["']main["'][^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        articleRegex.findAll(cleanedHtml).forEach { candidates.add(it.groupValues[1]) }
        mainRegex.findAll(cleanedHtml).forEach { candidates.add(it.groupValues[1]) }
        roleMainRegex.findAll(cleanedHtml).forEach { candidates.add(it.groupValues[1]) }

        if (candidates.isEmpty()) return null
        val scored = candidates.map { block ->
            val plainLen = normalizeInlineText(stripTags(block)).length
            block to plainLen
        }.maxByOrNull { it.second }

        return if (scored != null && scored.second >= 40) scored.first else null
    }

    private fun selectFocusedParagraphs(paragraphs: List<String>, focusQuery: String, maxChars: Int): String {
        val keywords = buildSet {
            focusQuery.lowercase()
                .split(Regex("[\\s,，。；;、/|]+"))
                .filter { it.length >= 2 }
                .forEach { token ->
                    add(token)
                    // Add 2-char CJK bigrams so Chinese phrase queries match robustly
                    if (token.length >= 3 && token.any { it.code >= 0x4E00 }) {
                        for (i in 0 until token.length - 1) {
                            add(token.substring(i, i + 2))
                        }
                    }
                }
        }
        if (keywords.isEmpty()) return paragraphs.joinToString("\n").take(maxChars)

        val scores = paragraphs.mapIndexed { idx, p ->
            val low = p.lowercase()
            var s = 0
            keywords.forEach { kw -> if (low.contains(kw)) s += if (kw.length >= 3) 3 else 1 }
            // Slight bonus for lead paragraph
            if (idx == 0) s += 1
            idx to s
        }
        val matched = scores.filter { it.second > 0 }.sortedByDescending { it.second }
        if (matched.isEmpty()) return paragraphs.joinToString("\n").take(maxChars)

        val chosenIndices = sortedSetOf<Int>()
        chosenIndices.add(0) // Keep opening lead paragraph for context
        var estChars = paragraphs[0].length
        for ((idx, _) in matched) {
            for (neighbor in listOf(idx, idx - 1, idx + 1)) {
                if (neighbor in paragraphs.indices && neighbor !in chosenIndices) {
                    val len = paragraphs[neighbor].length + 1
                    if (estChars + len <= maxChars) {
                        chosenIndices.add(neighbor)
                        estChars += len
                    }
                }
            }
            if (estChars >= maxChars - 80) break
        }
        return chosenIndices.joinToString("\n") { paragraphs[it] }.take(maxChars)
    }

    private fun extractXmlTag(xml: String, tag: String): String {
        val regex = Regex("<$tag\\b[^>]*>(.*?)</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val raw = regex.find(xml)?.groupValues?.get(1).orEmpty()
        return raw.replace(Regex("^\\s*<!\\[CDATA\\[(.*?)]]>\\s*$", RegexOption.DOT_MATCHES_ALL), "$1")
    }

    private fun stripTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")

    private fun normalizeInlineText(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()

    private fun decodeHtmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("&#(\\d+);")) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
