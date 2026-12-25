package com.moonswell.app.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.system.GalleryMediaItem
import com.moonswell.app.ui.i18n.LocalLocalizedResources
import com.moonswell.app.ui.i18n.localizedBadge
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.delay

enum class CalloutType(val badge: String, val accent: Color) {
    NOTE("Note", Color(0xFF3B82F6)),
    TIP("Tip", Color(0xFF10B981)),
    IMPORTANT("Important", Color(0xFF8B5CF6)),
    WARNING("Warning", Color(0xFFF59E0B)),
    CAUTION("Caution", Color(0xFFEF4444));

    fun icon(): ImageVector = when (this) {
        NOTE -> Icons.Rounded.Info
        TIP -> Icons.Rounded.Lightbulb
        IMPORTANT -> Icons.Rounded.Bookmark
        WARNING -> Icons.Rounded.WarningAmber
        CAUTION -> Icons.Rounded.Report
    }

    companion object {
        fun fromTag(tag: String): CalloutType? = when (tag.uppercase()) {
            "NOTE" -> NOTE
            "TIP" -> TIP
            "IMPORTANT" -> IMPORTANT
            "WARNING" -> WARNING
            "CAUTION" -> CAUTION
            else -> null
        }
    }
}

enum class TableColumnAlign { START, CENTER, END }

data class MarkdownListItem(
    val marker: String,
    val text: String,
    val checked: Boolean? = null, // non-null for GFM task checklist items
)

data class MediaLinkRef(
    val mediaType: String, // "image" or "video"
    val mediaId: Long,
    val label: String,
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class GenerativeUiBlock(val specJson: String, val isStreaming: Boolean = false) : MarkdownBlock
    data class GenerativeCanvasBlock(val html: String, val isStreaming: Boolean = false) : MarkdownBlock
    data class MathBlock(val latex: String) : MarkdownBlock
    data class MediaGalleryBlock(val items: List<MediaLinkRef>) : MarkdownBlock
    data class Callout(val type: CalloutType, val body: String) : MarkdownBlock
    data class Blockquote(val text: String) : MarkdownBlock
    data class ListBlock(val items: List<MarkdownListItem>) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
        val alignments: List<TableColumnAlign> = emptyList(),
    ) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
}

/**
 * Pure Kotlin GitHub-Flavored Markdown + LaTeX Math + Moonswell Gallery Media + Generative UI parser supporting:
 * Headings, Fenced Code Blocks (including streaming fences), Native Generative UI (`moonswell-ui`),
 * Offline Interactive Canvas (`moonswell-canvas`), Display Math (`$$...$$`, `\[...\]`),
 * Inline Math (`$...$`, `\(...\)`), Interactive Gallery Cards (`moonswell-media://image|video/<id>`),
 * GFM Callout Stickers (`> [!TIP]`, `> [!IMPORTANT]`, `> [!NOTE]`, `> [!WARNING]`, `> [!CAUTION]`),
 * Tables (aligned columns + `<br>` normalization), Bullet/Numbered/Checklist Lists, Blockquotes, and Horizontal Rules.
 */
object MarkdownParser {

    private val headingRegex = Regex("^(#{1,4})\\s+(.+)$")
    private val hrRegex = Regex("^([-*_])\\1{2,}\\s*$")
    private val calloutHeaderRegex = Regex("^\\[!([A-Za-z]+)]\\s*(.*)$")
    private val taskItemRegex = Regex("^[-*+]\\s+\\[([ xX])]\\s+(.*)$")
    private val bulletItemRegex = Regex("^[-*+]\\s+(.*)$")
    private val orderedItemRegex = Regex("^(\\d+\\.)\\s+(.*)$")
    private val tableSeparatorRegex = Regex("^\\|?(\\s*:?-{2,}:?\\s*\\|)+\\s*:?-{2,}:?\\s*\\|?$")
    private val htmlBrRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val mediaLinkRegex = Regex("""!?\[([^\]]*)]\((?:moonswell|moonflow)-media://(image|video)/(\d+)\)""")

    fun parse(raw: String): List<MarkdownBlock> {
        if (raw.isBlank()) return emptyList()
        val lines = raw.replace("\r\n", "\n").split("\n")
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Skip blank lines
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block ```lang (including Moonswell Generative UI & Offline Interactive Canvas)
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                i++
                val codeLines = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                val isClosed = i < lines.size && lines[i].trim().startsWith("```")
                if (isClosed) i++
                val body = codeLines.joinToString("\n").trimEnd()
                when (lang.lowercase()) {
                    "moonswell-ui", "moonswell_ui", "moonflow-ui", "moonflow_ui", "genui" -> {
                        blocks.add(MarkdownBlock.GenerativeUiBlock(specJson = body, isStreaming = !isClosed))
                    }
                    "moonswell-canvas", "moonswell_canvas", "moonflow-canvas", "moonflow_canvas", "interactive-canvas" -> {
                        blocks.add(MarkdownBlock.GenerativeCanvasBlock(html = body, isStreaming = !isClosed))
                    }
                    else -> {
                        blocks.add(MarkdownBlock.CodeBlock(lang, body))
                    }
                }
                continue
            }

            // 2. Display Math block: $$ ... $$ or \[ ... \]
            if (trimmed.startsWith("$$")) {
                val afterOpen = trimmed.removePrefix("$$")
                if (afterOpen.trimEnd().endsWith("$$") && afterOpen.trim().length > 2) {
                    val expr = afterOpen.trimEnd().removeSuffix("$$").trim()
                    blocks.add(MarkdownBlock.MathBlock(expr))
                    i++
                } else {
                    val mathLines = mutableListOf<String>()
                    if (afterOpen.isNotBlank()) mathLines.add(afterOpen.trim())
                    i++
                    while (i < lines.size) {
                        val cur = lines[i].trim()
                        if (cur.endsWith("$$")) {
                            val beforeClose = cur.removeSuffix("$$").trim()
                            if (beforeClose.isNotEmpty()) mathLines.add(beforeClose)
                            i++
                            break
                        }
                        mathLines.add(lines[i])
                        i++
                    }
                    blocks.add(MarkdownBlock.MathBlock(mathLines.joinToString("\n").trim()))
                }
                continue
            }
            if (trimmed.startsWith("\\[")) {
                val afterOpen = trimmed.removePrefix("\\[")
                if (afterOpen.trimEnd().endsWith("\\]")) {
                    val expr = afterOpen.trimEnd().removeSuffix("\\]").trim()
                    blocks.add(MarkdownBlock.MathBlock(expr))
                    i++
                } else {
                    val mathLines = mutableListOf<String>()
                    if (afterOpen.isNotBlank()) mathLines.add(afterOpen.trim())
                    i++
                    while (i < lines.size) {
                        val cur = lines[i].trim()
                        if (cur.endsWith("\\]")) {
                            val beforeClose = cur.removeSuffix("\\]").trim()
                            if (beforeClose.isNotEmpty()) mathLines.add(beforeClose)
                            i++
                            break
                        }
                        mathLines.add(lines[i])
                        i++
                    }
                    blocks.add(MarkdownBlock.MathBlock(mathLines.joinToString("\n").trim()))
                }
                continue
            }

            // 3. Horizontal rule
            if (hrRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            // 4. Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                blocks.add(MarkdownBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
                i++
                continue
            }

            // 5. Callout sticker or regular Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    val stripped = lines[i].trim().removePrefix(">").let {
                        if (it.startsWith(" ")) it.substring(1) else it
                    }
                    quoteLines.add(stripped)
                    i++
                }
                val firstLine = quoteLines.firstOrNull()?.trim().orEmpty()
                val calloutMatch = calloutHeaderRegex.matchEntire(firstLine)
                val calloutType = calloutMatch?.let { CalloutType.fromTag(it.groupValues[1]) }
                if (calloutType != null) {
                    val restOfFirst = calloutMatch.groupValues[2].trim()
                    val tail = quoteLines.drop(1).joinToString("\n").trim()
                    val combined = listOf(restOfFirst, tail).filter { it.isNotEmpty() }.joinToString("\n")
                    blocks.add(MarkdownBlock.Callout(calloutType, combined))
                } else {
                    blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n").trim()))
                }
                continue
            }

            // 6. GFM Table (header row + separator row)
            if (trimmed.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim())) {
                val headers = splitTableRow(trimmed)
                val alignments = parseTableAlignments(lines[i + 1].trim())
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                    rows.add(splitTableRow(lines[i].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows, alignments))
                continue
            }

            // 7. Lists (bullet, ordered, task checklist) — also attach media preview cards if list items link to gallery media
            if (isListLine(trimmed)) {
                val listItems = mutableListOf<MarkdownListItem>()
                val listMediaRefs = mutableListOf<MediaLinkRef>()
                while (i < lines.size) {
                    val cur = lines[i].trim()
                    val parsedItem = parseListItem(cur) ?: break
                    listItems.add(parsedItem)
                    listMediaRefs.addAll(extractMediaRefs(parsedItem.text))
                    i++
                }
                blocks.add(MarkdownBlock.ListBlock(listItems))
                if (listMediaRefs.isNotEmpty()) {
                    blocks.add(MarkdownBlock.MediaGalleryBlock(listMediaRefs.distinctBy { "${it.mediaType}:${it.mediaId}" }))
                }
                continue
            }

            // 8. Standard paragraph (merge consecutive plain lines, plus extract gallery media cards)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur.isEmpty() ||
                    cur.startsWith("```") ||
                    cur.startsWith("$$") ||
                    cur.startsWith("\\[") ||
                    cur.startsWith(">") ||
                    hrRegex.matches(cur) ||
                    headingRegex.matches(cur) ||
                    isListLine(cur) ||
                    (cur.contains("|") && i + 1 < lines.size && tableSeparatorRegex.matches(lines[i + 1].trim()))
                ) {
                    break
                }
                paraLines.add(lines[i])
                i++
            }
            if (paraLines.isNotEmpty()) {
                val combined = paraLines.joinToString("\n").trim()
                val mediaRefs = extractMediaRefs(combined).distinctBy { "${it.mediaType}:${it.mediaId}" }
                val strippedOfPureMedia = mediaLinkRegex.replace(combined, "").trim()
                if (strippedOfPureMedia.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(combined))
                }
                if (mediaRefs.isNotEmpty()) {
                    blocks.add(MarkdownBlock.MediaGalleryBlock(mediaRefs))
                }
            }
        }
        return blocks
    }

    /** Keep captions visible in old/streaming replies, without reading unverified local media. */
    internal fun verifiedLinks(text: String, approved: Set<String>, fallback: String): String {
        if ("-media://" !in text) return text
        return mediaLinkRegex.replace(text) { match ->
            val id = match.groupValues[3].toLongOrNull()
            val kind = match.groupValues[2]
            if (id != null && "$kind:$id" in approved) match.value else match.groupValues[1].ifBlank { fallback }
        }
    }

    internal fun extractMediaRefs(text: String): List<MediaLinkRef> =
        mediaLinkRegex.findAll(text).mapNotNull { m ->
            val id = m.groupValues[3].toLongOrNull() ?: return@mapNotNull null
            val type = m.groupValues[2].lowercase()
            val label = m.groupValues[1].trim()
            MediaLinkRef(mediaType = type, mediaId = id, label = label)
        }.toList()

    private fun isListLine(trimmed: String): Boolean =
        taskItemRegex.matches(trimmed) || bulletItemRegex.matches(trimmed) || orderedItemRegex.matches(trimmed)

    private fun parseListItem(trimmed: String): MarkdownListItem? {
        taskItemRegex.matchEntire(trimmed)?.let { m ->
            return MarkdownListItem(
                marker = "",
                text = m.groupValues[2],
                checked = m.groupValues[1].equals("x", ignoreCase = true),
            )
        }
        bulletItemRegex.matchEntire(trimmed)?.let { m ->
            return MarkdownListItem(marker = "•", text = m.groupValues[1])
        }
        orderedItemRegex.matchEntire(trimmed)?.let { m ->
            return MarkdownListItem(marker = m.groupValues[1], text = m.groupValues[2])
        }
        return null
    }

    internal fun parseTableAlignments(separatorRow: String): List<TableColumnAlign> =
        splitRawPipeCells(separatorRow).map { raw ->
            val s = raw.trim()
            val left = s.startsWith(":")
            val right = s.endsWith(":")
            when {
                left && right -> TableColumnAlign.CENTER
                right -> TableColumnAlign.END
                else -> TableColumnAlign.START
            }
        }

    internal fun splitTableRow(row: String): List<String> =
        splitRawPipeCells(row).map { cell ->
            htmlBrRegex.replace(cell.trim(), "\n")
                .replace("\\|", "|")
        }

    private fun splitRawPipeCells(row: String): List<String> {
        val trimmed = row.trim()
        val start = if (trimmed.startsWith("|")) 1 else 0
        val end = if (trimmed.endsWith("|") && !trimmed.endsWith("\\|")) trimmed.length - 1 else trimmed.length
        if (start >= end) return emptyList()
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var idx = start
        while (idx < end) {
            val ch = trimmed[idx]
            if (ch == '\\' && idx + 1 < end && trimmed[idx + 1] == '|') {
                cur.append("\\|")
                idx += 2
                continue
            }
            if (ch == '|') {
                result.add(cur.toString())
                cur.setLength(0)
            } else {
                cur.append(ch)
            }
            idx++
        }
        result.add(cur.toString())
        return result
    }
}

@Composable
fun RichMarkdownView(
    text: String,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier,
    approvedMedia: Set<String> = emptySet(),
) {
    val context = LocalContext.current
    val localizedRes = LocalLocalizedResources.current ?: androidx.compose.ui.platform.LocalResources.current
    val scheme = MaterialTheme.colorScheme
    val mediaFallback = tr(R.string.md_view_gallery_media)
    val blocks = remember(text, approvedMedia, mediaFallback) {
        MarkdownParser.parse(MarkdownParser.verifiedLinks(text, approvedMedia, mediaFallback))
    }
    val currentMedia = androidx.compose.runtime.rememberUpdatedState(approvedMedia)
    val onOpenMedia: (String, Long) -> Unit = remember(context, localizedRes) {
        { mediaType, mediaId ->
            val ok = "$mediaType:$mediaId" in currentMedia.value &&
                DeviceGalleryManager.hasGalleryPermission(context) &&
                DeviceGalleryManager.openMediaInGallery(context, mediaType, mediaId)
            if (!ok) {
                Toast.makeText(context, localizedRes.getString(R.string.md_media_open_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = remember(block.text, scheme, mediaFallback) { buildInlineMarkdown(block.text, scheme, onOpenMedia, mediaFallback) },
                        style = style,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp),
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = remember(block.text, scheme, mediaFallback) { buildInlineMarkdown(block.text, scheme, onOpenMedia, mediaFallback) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurface,
                    )
                }

                is MarkdownBlock.MathBlock -> DisplayMathFormulaCard(latex = block.latex)

                is MarkdownBlock.MediaGalleryBlock -> {
                    val valid = block.items.filter { "${it.mediaType}:${it.mediaId}" in approvedMedia }
                    if (valid.isNotEmpty()) MediaPreviewStrip(items = valid, onOpenMedia = onOpenMedia)
                }

                is MarkdownBlock.Callout -> CalloutStickerCard(block = block, onOpenMedia = onOpenMedia)

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(scheme.surfaceContainerHigh.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(scheme.primary.copy(alpha = 0.7f)),
                        )
                        Text(
                            text = remember(block.text, scheme, mediaFallback) { buildInlineMarkdown(block.text, scheme, onOpenMedia, mediaFallback) },
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }

                is MarkdownBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (item.checked != null) {
                                    Icon(
                                        imageVector = if (item.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (item.checked) scheme.primary else scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp).size(17.dp),
                                    )
                                } else {
                                    Text(
                                        text = item.marker,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = scheme.primary,
                                        modifier = Modifier.widthIn(min = 14.dp),
                                    )
                                }
                                Text(
                                    text = remember(item.text, scheme, mediaFallback) { buildInlineMarkdown(item.text, scheme, onOpenMedia, mediaFallback) },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Table -> MarkdownTableCard(table = block, onOpenMedia = onOpenMedia)

                is MarkdownBlock.CodeBlock -> EnhancedCodeBlockCard(
                    language = block.language,
                    code = block.code,
                    onCopy = onCopyCode,
                )

                is MarkdownBlock.GenerativeUiBlock -> {
                    if (block.isStreaming) {
                        GenerativeUiStreamingSkeleton(isCanvas = false)
                    } else {
                        val parsed = remember(block.specJson) { GenerativeUiParser.parse(block.specJson) }
                        if (parsed != null) {
                            GenerativeUiCard(widget = parsed)
                        } else {
                            EnhancedCodeBlockCard(language = "moonswell-ui", code = block.specJson, onCopy = onCopyCode)
                        }
                    }
                }

                is MarkdownBlock.GenerativeCanvasBlock -> {
                    if (block.isStreaming) {
                        GenerativeUiStreamingSkeleton(isCanvas = true)
                    } else if (block.html.isNotBlank()) {
                        GenerativeCanvasCard(rawHtml = block.html)
                    }
                }

                MarkdownBlock.HorizontalRule -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPreviewStrip(
    items: List<MediaLinkRef>,
    onOpenMedia: (String, Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { ref ->
            GalleryMediaPreviewCard(ref = ref, onClick = { onOpenMedia(ref.mediaType, ref.mediaId) })
        }
    }
}

@Composable
private fun GalleryMediaPreviewCard(
    ref: MediaLinkRef,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var bitmap by remember(ref.mediaType, ref.mediaId) { mutableStateOf<Bitmap?>(null) }
    var meta by remember(ref.mediaType, ref.mediaId) { mutableStateOf<GalleryMediaItem?>(null) }
    val displayLabel = ref.label.ifBlank {
        if (ref.mediaType == "video") tr(R.string.md_media_video_id, ref.mediaId)
        else tr(R.string.md_media_photo_id, ref.mediaId)
    }

    LaunchedEffect(ref.mediaType, ref.mediaId) {
        meta = DeviceGalleryManager.loadMediaSummary(context, ref.mediaType, ref.mediaId)
        bitmap = DeviceGalleryManager.loadPreviewBitmap(context, ref.mediaType, ref.mediaId, maxEdge = 400)
    }

    Surface(
        modifier = Modifier
            .width(156.dp)
            .bouncyClickable(pressedScale = 0.96f, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.42f)),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp)
                    .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = displayLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = if (ref.mediaType == "video") Icons.Rounded.PlayCircleFilled else Icons.Rounded.Image,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(32.dp),
                    )
                }
                if (ref.mediaType == "video") {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.68f),
                        contentColor = Color.White,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.PlayCircleFilled, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            val dur = meta?.durationSec ?: 0
                            Text(
                                text = if (dur > 0) "${dur / 60}:${String.format(java.util.Locale.US, "%02d", dur % 60)}" else tr(R.string.md_video),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = meta?.formattedDate?.take(10) ?: if (ref.mediaType == "video") tr(R.string.md_system_video) else tr(R.string.md_system_photo),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = tr(R.string.md_open_in_gallery),
                        tint = scheme.primary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalloutStickerCard(
    block: MarkdownBlock.Callout,
    onOpenMedia: (String, Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = block.type.accent
    val mediaFallback = tr(R.string.md_view_gallery_media)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.10f),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = block.type.icon(),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.16f),
                        contentColor = accent,
                    ) {
                        Text(
                            text = block.type.localizedBadge(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                if (block.body.isNotBlank()) {
                    Text(
                        text = remember(block.body, scheme, mediaFallback) { buildInlineMarkdown(block.body, scheme, onOpenMedia, mediaFallback) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    table: MarkdownBlock.Table,
    onOpenMedia: (String, Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val headerStyle = MaterialTheme.typography.labelLarge
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val mediaFallback = tr(R.string.md_view_gallery_media)
    val colCount = (listOf(table.headers.size) + table.rows.map { it.size }).maxOrNull()?.coerceAtLeast(1) ?: 1

    // Pre-build AnnotatedString grid once per table/scheme so measurement and rendering match 100%
    val headerCells = remember(table.headers, colCount, scheme, mediaFallback) {
        List(colCount) { c -> buildInlineMarkdown(table.headers.getOrElse(c) { "" }, scheme, onOpenMedia, mediaFallback) }
    }
    val bodyCells = remember(table.rows, colCount, scheme, mediaFallback) {
        table.rows.map { row ->
            List(colCount) { c -> buildInlineMarkdown(row.getOrElse(c) { "" }, scheme, onOpenMedia, mediaFallback) }
        }
    }

    val naturalColWidthsDp = remember(headerCells, bodyCells, headerStyle, bodyStyle, density) {
        val minColDp = 76f
        val maxColDp = 224f
        val cellPadH = 22f
        List(colCount) { c ->
            var widestPx = 0
            val hRes = textMeasurer.measure(text = headerCells[c], style = headerStyle, softWrap = false)
            if (hRes.size.width > widestPx) widestPx = hRes.size.width
            bodyCells.forEach { r ->
                val bRes = textMeasurer.measure(text = r[c], style = bodyStyle, softWrap = false)
                if (bRes.size.width > widestPx) widestPx = bRes.size.width
            }
            val measuredDp = with(density) { widestPx.toDp().value } + cellPadH
            measuredDp.coerceIn(minColDp, maxColDp)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val dividerTotalDp = ((colCount - 1).coerceAtLeast(0)) * 1f
            val availableForCols = (maxWidth.value - dividerTotalDp).coerceAtLeast(1f)
            val naturalSum = naturalColWidthsDp.sum().coerceAtLeast(1f)
            val finalColWidths = remember(naturalColWidthsDp, availableForCols, naturalSum) {
                if (naturalSum < availableForCols) {
                    val scale = availableForCols / naturalSum
                    naturalColWidthsDp.map { (it * scale).dp }
                } else {
                    naturalColWidthsDp.map { it.dp }
                }
            }
            val totalTableWidth = remember(finalColWidths, dividerTotalDp) {
                (finalColWidths.sumOf { it.value.toDouble() }.toFloat() + dividerTotalDp).dp
            }
            val dividerColor = scheme.outlineVariant.copy(alpha = 0.28f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                // Header Row — strictly locked to exact totalTableWidth & per-column widths
                Row(
                    modifier = Modifier
                        .width(totalTableWidth)
                        .height(IntrinsicSize.Min)
                        .background(scheme.surfaceContainerHigh),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (c in 0 until colCount) {
                        if (c > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(dividerColor),
                            )
                        }
                        val colAlign = table.alignments.getOrElse(c) { TableColumnAlign.START }
                        val textAlign = when (colAlign) {
                            TableColumnAlign.CENTER -> TextAlign.Center
                            TableColumnAlign.END -> TextAlign.End
                            TableColumnAlign.START -> TextAlign.Start
                        }
                        val boxAlign = when (colAlign) {
                            TableColumnAlign.CENTER -> Alignment.Center
                            TableColumnAlign.END -> Alignment.CenterEnd
                            TableColumnAlign.START -> Alignment.CenterStart
                        }
                        Box(
                            modifier = Modifier
                                .width(finalColWidths[c])
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = boxAlign,
                        ) {
                            Text(
                                text = headerCells[c],
                                style = headerStyle,
                                color = scheme.onSurface,
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Body Rows — strictly locked to identical totalTableWidth & per-column widths
                bodyCells.forEachIndexed { rIdx, rowCells ->
                    HorizontalDivider(
                        modifier = Modifier.width(totalTableWidth),
                        color = scheme.outlineVariant.copy(alpha = 0.35f),
                    )
                    Row(
                        modifier = Modifier
                            .width(totalTableWidth)
                            .height(IntrinsicSize.Min)
                            .background(if (rIdx % 2 == 1) scheme.surfaceContainer.copy(alpha = 0.45f) else Color.Transparent),
                        verticalAlignment = Alignment.Top,
                    ) {
                        for (c in 0 until colCount) {
                            if (c > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(dividerColor),
                                )
                            }
                            val colAlign = table.alignments.getOrElse(c) { TableColumnAlign.START }
                            val textAlign = when (colAlign) {
                                TableColumnAlign.CENTER -> TextAlign.Center
                                TableColumnAlign.END -> TextAlign.End
                                TableColumnAlign.START -> TextAlign.Start
                            }
                            Box(
                                modifier = Modifier
                                    .width(finalColWidths[c])
                                    .fillMaxHeight()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = rowCells[c],
                                    style = bodyStyle,
                                    color = scheme.onSurface,
                                    textAlign = textAlign,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnhancedCodeBlockCard(
    language: String,
    code: String,
    onCopy: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val highlighted = remember(code, scheme) { highlightCodeSimple(code, scheme) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = scheme.primary,
                )
                TextButton(
                    onClick = {
                        onCopy(code)
                        copied = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(tr(if (copied) R.string.action_copied else R.string.action_copy), style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

// Supports inline code, gallery media links, HTTP links, inline LaTeX ($...$ and \(...\)), bold, strike, italic.
private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`]+`)|(!?\[[^\]]*]\((?:moonswell|moonflow)-media://(?:image|video)/\d+\))|(\[[^\]]+]\(https?://[^)\s]+\))|(\\\((?:[^\\]|\\(?!\)))+\\\))|((?<!\$)\$(?!\$)(?!\s)(?:[^$\n\\]|\\.)+?(?<!\s)\$(?!\$)(?!\d))|(\*\*[^*]+\*\*)|(__[^_]+__)|(~~[^~]+~~)|(\*[^*\n]+\*)""",
)

internal fun buildInlineMarkdown(
    raw: String,
    scheme: ColorScheme,
    onOpenMedia: ((String, Long) -> Unit)? = null,
    mediaFallbackLabel: String = "Gallery Media",
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            append(raw.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = scheme.surfaceContainerHighest,
                        color = scheme.primary,
                    ),
                ) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            }
            (token.startsWith("[") || token.startsWith("![")) && (token.contains("](moonswell-media://") || token.contains("](moonflow-media://")) -> {
                val closeBracket = token.indexOf("](")
                val label = token.removePrefix("!").substring(1, closeBracket - if (token.startsWith("!")) 1 else 0)
                    .ifBlank { mediaFallbackLabel }
                val uri = token.substring(closeBracket + 2, token.length - 1).substringAfter("://")
                val parts = uri.split("/")
                val mediaType = parts.getOrNull(0) ?: "image"
                val mediaId = parts.getOrNull(1)?.toLongOrNull()
                if (mediaId != null && onOpenMedia != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "media_$mediaId",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = scheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ),
                            linkInteractionListener = { onOpenMedia(mediaType, mediaId) },
                        ),
                    ) {
                        append(label)
                    }
                } else {
                    withStyle(SpanStyle(color = scheme.primary, fontWeight = FontWeight.Medium)) {
                        append(label)
                    }
                }
            }
            token.startsWith("[") -> {
                val closeBracket = token.indexOf("](")
                if (closeBracket > 0) {
                    val label = token.substring(1, closeBracket)
                    val url = token.substring(closeBracket + 2, token.length - 1)
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = scheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ),
                        ),
                    ) {
                        append(label)
                    }
                } else {
                    append(token)
                }
            }
            token.startsWith("\\(") && token.endsWith("\\)") -> {
                val expr = token.substring(2, token.length - 2)
                appendInlineLatex(expr, scheme)
            }
            token.startsWith("$") && token.endsWith("$") && token.length >= 3 -> {
                val expr = token.substring(1, token.length - 1)
                appendInlineLatex(expr, scheme)
            }
            (token.startsWith("**") && token.endsWith("**")) || (token.startsWith("__") && token.endsWith("__")) -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("~~") && token.endsWith("~~") -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = scheme.onSurfaceVariant)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("*") && token.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.substring(1, token.length - 1))
                }
            }
            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }
}

private val CODE_TOKEN_REGEX = Regex(
    """(//[^\n]*|#[^\n]*)|("([^"\\]|\\.)*"|'([^'\\]|\\.)*')|\b(fun|val|var|class|object|interface|return|if|else|when|for|while|import|package|suspend|def|async|await|const|let|function|export|from|true|false|null|None|True|False)\b|\b(\d+(?:\.\d+)?)\b""",
)

private fun highlightCodeSimple(code: String, scheme: ColorScheme): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    val commentCol = scheme.onSurfaceVariant.copy(alpha = 0.72f)
    val stringCol = scheme.tertiary
    val keywordCol = scheme.primary
    val numberCol = scheme.secondary

    for (m in CODE_TOKEN_REGEX.findAll(code)) {
        if (m.range.first > cursor) append(code.substring(cursor, m.range.first))
        val span = when {
            m.groups[1] != null -> SpanStyle(color = commentCol, fontStyle = FontStyle.Italic)
            m.groups[2] != null -> SpanStyle(color = stringCol)
            m.groups[5] != null -> SpanStyle(color = keywordCol, fontWeight = FontWeight.SemiBold)
            m.groups[6] != null -> SpanStyle(color = numberCol)
            else -> SpanStyle()
        }
        withStyle(span) { append(m.value) }
        cursor = m.range.last + 1
    }
    if (cursor < code.length) append(code.substring(cursor))
}
