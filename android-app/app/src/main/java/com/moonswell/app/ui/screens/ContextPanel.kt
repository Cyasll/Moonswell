package com.moonswell.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import com.moonswell.app.ui.components.bouncyClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.computer.ComputerProfile
import com.moonswell.app.computer.ModelDescriptor
import com.moonswell.app.data.*
import com.moonswell.app.harness.TokenEstimator.formatCompactCount
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContextPanel(
    breakdown: ContextBreakdown?, session: ChatSession, card: ApiKeyCard?, profile: ComputerProfile?,
    model: ModelDescriptor?, connected: Boolean, live: TurnUsageStats?, opacity: Float, expanded: Boolean,
    detailLimit: Dp, onExpand: () -> Unit, onClose: () -> Unit, onManage: () -> Unit,
    canCompact: Boolean, onCompact: () -> Unit, modifier: Modifier = Modifier,
    connectionNoticeVisible: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val remote = session.remoteDeviceId != null
    val historical = remember(session.messages) { session.messages.mapNotNull { it.usage } }
    val pending = live?.pendingPricing == true || historical.any { it.pendingPricing }
    val unknownCost = live?.unknownCost == true || historical.any { it.unknownCost }
    val unknown = live?.unknownTokens == true || historical.any { it.unknownTokens }
    val measured = historical.filterNot { it.unknownTokens } + listOfNotNull(live?.takeUnless { it.unknownTokens })
    val reported = if (measured.isEmpty()) tr(R.string.usage_unknown) else
        formatCompactCount(measured.sumOf { it.totalTokens.toLong() }) + " Tokens" +
            if (unknown) " · " + tr(R.string.usage_incomplete) else ""
    val cost = session.totalCostUsd + (live?.costUsd ?: 0.0)
    val money = "$${String.format(java.util.Locale.US, "%.4f", cost)}"
    val costLabel = when {
        cost <= 0 && pending -> tr(R.string.usage_pending)
        cost <= 0 && unknownCost -> tr(R.string.usage_price_unknown)
        cost <= 0 && unknown -> tr(R.string.usage_unknown)
        pending -> "$money · " + tr(R.string.usage_part_cost)
        unknown || unknownCost -> "$money · " + tr(R.string.usage_part_unknown)
        else -> money
    }
    val cache = if ((live?.totalInputTokens ?: session.totalInputTokens + session.totalCacheReadTokens) > 0)
        "${((live?.cacheHitRate ?: session.sessionCacheHitRate) * 100).roundToInt()}%" else "—"
    val quota = profile?.quotaRemaining?.takeIf { connected }?.let { tr(R.string.computer_quota_left, it) }
    val pct = breakdown?.estimatedPercent
    val estimate = when {
        breakdown == null -> "…"
        pct == null -> "≈" + formatCompactCount(breakdown.usedTokens)
        pct == 0 && breakdown.usedTokens > 0 -> "<1%"
        else -> "$pct%"
    }
    val remoteLabel = when {
        !remote -> ""
        connected && profile != null -> "Codex · ${profile.loginLabel()}"
        connectionNoticeVisible -> "Codex"
        else -> "Codex · ${tr(R.string.computer_offline)}"
    }
    val cacheText = tr(R.string.chat_cache) + " " + cache
    val costText = tr(R.string.chat_cost) + " " + costLabel
    val compact = LocalMoonswellMotion.current.style == MotionStyle.REDUCED
    val angle by animateFloatAsState(if (expanded) 180f else 0f,
        if (compact) snap() else tween(230), label = "context arrow")
    var confirming by remember(session.id) { mutableStateOf(false) }
    BackHandler(expanded && !confirming) { onClose() }
    val duration = if (compact) 0 else 240
    Surface(
        shape = MaterialTheme.shapes.medium, color = c.surfaceContainer.copy(alpha = opacity),
        modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
    ) {
        Column {
            val action = tr(if (expanded) R.string.ctx_close else R.string.ctx_open)
            val state = tr(if (expanded) R.string.ui_expanded else R.string.ui_collapsed)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics { stateDescription = state }
                    .bouncyClickable(pressedScale = .99f, onClickLabel = action, role = Role.Button,
                        onClick = if (expanded) onClose else onExpand)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val labels = if (remote) listOfNotNull(c.primary to remoteLabel,
                    quota?.let { c.tertiary to it }, c.secondary to reported)
                else listOf((if ((pct ?: 0) >= 80) c.error else c.primary) to tr(R.string.chat_ctx) + " " + estimate,
                    c.tertiary to cacheText, c.secondary to costText)
                SummaryValues(if (expanded) labels.take(1) else labels, Modifier.weight(1f))
                Icon(Icons.Rounded.ExpandMore, tr(R.string.hud_details),
                    Modifier.size(20.dp).graphicsLayer { rotationZ = angle }, tint = c.onSurfaceVariant)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(duration), expandFrom = Alignment.Top) + fadeIn(tween(duration)),
                exit = shrinkVertically(tween(duration), shrinkTowards = Alignment.Top) + fadeOut(tween(duration / 2)),
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = detailLimit).verticalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    if (remote) {
                        if (quota != null) Text(quota, color = c.primary)
                        Text(tr(R.string.hud_reported, reported), style = MaterialTheme.typography.bodyMedium)
                        model?.context?.takeIf { it > 0 }?.let {
                            Text(tr(R.string.chat_hud_window, formatCompactCount(it)))
                        }
                        Text(tr(R.string.hud_remote), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    } else {
                        breakdown?.let { Breakdown(it) }
                        Text("$cacheText   ·   $costText", style = MaterialTheme.typography.bodySmall)
                        if (card?.budgetLimitUsd != null) Text(card.budgetLabel(), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!connectionNoticeVisible) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!remote && canCompact) {
                            FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = { confirming = true }) {
                                Icon(Icons.Rounded.Compress, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr(R.string.hud_compact))
                            }
                        }
                        TextButton(onClick = onManage) { Text(tr(R.string.computer_manage)) }
                    }
                }
            }
        }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(tr(R.string.hud_compact)) },
        text = { Text(tr(R.string.ctx_compact_note)) },
        confirmButton = {
            TextButton(enabled = canCompact, onClick = { confirming = false; onCompact() }) { Text(tr(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(tr(R.string.action_cancel)) } },
    )
}

/** Show only complete secondary labels. The first label and chevron always remain reachable. */
@Composable
private fun SummaryValues(labels: List<Pair<Color, String>>, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val widths = labels.map { (_, text) ->
            with(density) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width.toDp() + 12.dp }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            var available = this@BoxWithConstraints.maxWidth
            labels.forEachIndexed { i, (color, text) ->
                if (i == 0 || widths[i] <= available) {
                    Dot(color, text)
                    available -= widths[i] + 14.dp
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Breakdown(b: ContextBreakdown) {
    val c = MaterialTheme.colorScheme
    val rows = listOf(
        Triple(b.systemTokens, c.primary, R.string.chat_hud_sys),
        Triple(b.memoryTokens, c.tertiary, R.string.hud_memory),
        Triple(b.skillsTokens, c.secondary, R.string.hud_skills),
        Triple(b.mcpSchemaTokens, Color(0xffd58e33), R.string.hud_schema),
        Triple(b.historyTokens, Color(0xff468fa5), R.string.chat_hud_chat),
        Triple(b.toolOutputTokens, Color(0xffce658a), R.string.hud_output),
        Triple(b.attachmentTokens, Color(0xff3eac80), R.string.hud_files),
    ).filter { it.first > 0 }.sortedByDescending { it.first }
    val used = formatCompactCount(b.usedTokens)
    val capacity = if (b.contextWindow > 0) " / " + formatCompactCount(b.contextWindow) else ""
    val over = b.contextWindow > 0 && b.usedTokens > b.contextWindow
    Text("≈$used$capacity Tokens", style = MaterialTheme.typography.titleMedium,
        color = if (over) c.error else c.onSurface)
    if (over) Text(tr(R.string.ctx_full), style = MaterialTheme.typography.labelMedium, color = c.error)
    if (b.contextWindow > 0) {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
            // The empty track represents the remaining window. Subdivide only the used portion.
            if (b.usageRatio > 0f) Row(Modifier.fillMaxWidth(b.usageRatio).fillMaxHeight()) {
                rows.forEach { (value, color, _) ->
                    Box(Modifier.weight(value.toFloat()).fillMaxHeight().background(color))
                }
            }
        }
    }
    if (rows.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { (value, color, label) -> Dot(color, tr(label, formatCompactCount(value))) }
        }
    }
    if (b.assumedWindow || b.imageParts > 0) Text(listOfNotNull(
        if (b.assumedWindow) tr(R.string.hud_fallback) else null,
        if (b.imageParts > 0) tr(R.string.hud_images, b.imageParts) else null,
    ).joinToString(" "), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
}

@Composable
private fun Dot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
