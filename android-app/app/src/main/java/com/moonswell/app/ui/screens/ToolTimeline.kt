package com.moonswell.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.ToolCallRecord
import com.moonswell.app.harness.PendingToolApproval
import com.moonswell.app.harness.ToolApprovalDecision
import com.moonswell.app.security.ToolHistory
import com.moonswell.app.system.DeviceControlManager
import com.moonswell.app.ui.i18n.localizedToolDescription
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.tr

internal data class ToolSummary(val count: Int, val denied: Int, val failed: Int, val unverified: Int)

internal fun summarizeTools(tools: List<ToolCallRecord>): ToolSummary {
    var denied = 0
    var failed = 0
    var unverified = 0
    for (record in tools) when {
        record.running || record.awaitingApproval -> continue
        record.needsVerification -> unverified++
        record.deniedByUser -> denied++
        record.isError -> failed++
    }
    return ToolSummary(tools.size, denied, failed, unverified)
}

internal fun roundedSeconds(ms: Long): Long =
    (ms / 1000 + if (ms % 1000 >= 500) 1 else 0).coerceAtLeast(0)

@Composable
private fun timeLabel(ms: Long): String {
    val s = roundedSeconds(ms)
    return when {
        ms < 1000 -> tr(R.string.tool_short)
        s < 60 -> tr(R.string.tools_time, s.toString())
        s < 3600 -> tr(R.string.tool_min_sec, s / 60, s % 60)
        else -> tr(R.string.tool_hour_min, s / 3600, s / 60 % 60)
    }
}

@Composable
internal fun ToolTimeline(
    tools: List<ToolCallRecord>, elapsedMs: Long, limit: Int,
    onChangeLimit: (Int) -> Unit, streaming: Boolean = false,
) {
    if (tools.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val pending = tools.lastOrNull { it.awaitingApproval }
    val active = tools.lastOrNull { it.running }
    val counts = remember(tools) { summarizeTools(tools) }
    val summary = when {
        pending != null -> tr(R.string.tools_review, localizedToolDescription(pending.name, pending.name))
        streaming && active != null && tools.size == 1 -> localizedToolDescription(active.name, active.name)
        streaming && active != null -> localizedQuantity(R.plurals.tools_busy, tools.size, tools.size,
            localizedToolDescription(active.name, active.name))
        else -> listOfNotNull(
            localizedQuantity(R.plurals.tool_count, counts.count, counts.count),
            if (counts.unverified > 0) localizedQuantity(R.plurals.tool_check, counts.unverified, counts.unverified) else null,
            if (counts.denied > 0) localizedQuantity(R.plurals.tool_denied, counts.denied, counts.denied) else null,
            if (counts.failed > 0) localizedQuantity(R.plurals.tool_failed, counts.failed, counts.failed) else null,
            if (elapsedMs > 0) timeLabel(elapsedMs) else null,
        ).joinToString(" · ")
    }
    val expanded = limit > 0
    val status = tr(if (expanded) R.string.ui_expanded else R.string.ui_collapsed)
    val reduced = LocalMoonswellMotion.current.style == MotionStyle.REDUCED
    val rotation by animateFloatAsState(if (expanded) 180f else 0f,
        animationSpec = if (reduced) snap() else tween(200), label = "tool details")
    Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLow) {
        Column {
            Surface(color = if (pending != null) colors.tertiaryContainer else colors.surfaceContainer,
                modifier = Modifier.semantics { stateDescription = status },
                shape = MaterialTheme.shapes.medium, onClick = { onChangeLimit(if (expanded) 0 else 12) }) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (active != null) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(when {
                        pending != null -> Icons.Rounded.Lock
                        counts.unverified > 0 -> Icons.AutoMirrored.Rounded.FactCheck
                        counts.failed > 0 -> Icons.Rounded.ErrorOutline
                        else -> Icons.AutoMirrored.Rounded.List
                    }, tr(R.string.tools_ran), Modifier.size(20.dp),
                        tint = if (counts.failed > 0 && pending == null) colors.error else colors.onSurfaceVariant)
                    Text(summary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, tr(R.string.tools_details), Modifier.size(20.dp).graphicsLayer { rotationZ = rotation })
                }
            }
            if (expanded) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp)) {
                    tools.take(limit).forEachIndexed { i, record ->
                        key(record.id, i) {
                            if (i > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = .45f))
                            StepDetails(i + 1, record)
                        }
                    }
                    if (tools.size > limit) TextButton(onClick = { onChangeLimit(limit + 12) }) {
                        Text(tr(R.string.tools_more))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDetails(index: Int, record: ToolCallRecord) {
    val safe = remember(record) { ToolHistory.compact(record) }
    val colors = MaterialTheme.colorScheme
    val state = when {
        safe.awaitingApproval -> R.string.sessions_waiting
        safe.running -> R.string.sessions_running
        safe.needsVerification -> R.string.task_verify
        safe.deniedByUser -> R.string.access_block
        safe.isError -> R.string.tools_failed
        else -> R.string.task_complete
    }
    val problem = when (safe.problem) {
        "changed" -> R.string.task_target_changed
        "source" -> R.string.task_no_source
        "verify" -> R.string.task_uncertain
        "unconfirmed" -> R.string.computer_receipt
        "stopped" -> R.string.tools_interrupted
        "failed" -> R.string.task_failed_safe
        else -> null
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("$index   " + localizedToolDescription(safe.name, safe.name), style = MaterialTheme.typography.labelLarge)
        Text(listOf(safe.name, safe.source).filter { it.isNotBlank() }.joinToString("  ·  "),
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        if (safe.argumentsJson != "{}") Text(safe.argumentsJson, style = MaterialTheme.typography.bodySmall)
        if (problem != null) Text(tr(problem), style = MaterialTheme.typography.bodySmall)
        else if (safe.resultChars > 0) Text(localizedQuantity(R.plurals.tools_redacted, safe.resultChars, safe.resultChars),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Text(tr(state) + (if (safe.durationMs > 0) "  ·  " + timeLabel(safe.durationMs) else ""),
            color = if (safe.isError) colors.error else colors.primary, style = MaterialTheme.typography.labelMedium)
    }
}

/** Always a sibling of ToolTimeline, so an approval never disappears when details collapse. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolApprovalGateCard(pending: PendingToolApproval, onDecision: (ToolApprovalDecision) -> Unit) {
    val request = pending.request
    val name = pending.record.name
    var details by remember(pending.id) { mutableStateOf(false) }
    var resolved by remember(pending.id) { mutableStateOf(false) }
    val enabled = !resolved && pending.deferred.isActive
    fun decide(decision: ToolApprovalDecision) {
        if (resolved || !pending.deferred.isActive) return
        resolved = true
        onDecision(decision)
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr(R.string.tools_scope_approval), style = MaterialTheme.typography.titleMedium)
            Text(localizedToolDescription(name, name), style = MaterialTheme.typography.bodyMedium)
            Text(listOfNotNull(name, request?.scope?.risk?.let { tr(riskLabel(it)) }).joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium)
            request?.scope?.target?.takeIf { it.isNotEmpty() }?.let { target ->
                val context = androidx.compose.ui.platform.LocalContext.current
                val label = remember(context, request.phone, target) {
                    if (!request.phone) DeviceControlManager.reviewLine(target, 120)
                    else {
                        val appName = DeviceControlManager.appLabel(context, target)
                        if (appName == target) target else "$appName · $target"
                    }
                }
                Text(tr(R.string.access_target, label), style = MaterialTheme.typography.bodySmall)
            }
            pending.recipient?.takeIf { it.isNotEmpty() }?.let { Text("→  ${DeviceControlManager.reviewLine(it, 512)}", style = MaterialTheme.typography.bodyMedium) }
            if (request?.readAfter == true) Text(tr(R.string.tools_read_after), style = MaterialTheme.typography.bodySmall)
            if (pending.cliReview) Text(tr(R.string.access_cli), style = MaterialTheme.typography.labelLarge)
            if (pending.galleryReview.isNotEmpty()) key(pending.id) { GalleryReview(pending.galleryReview) }
            val input = pending.record.argumentsJson
            if (input.isNotBlank() && input != "{}") {
                TextButton(onClick = { details = !details }) {
                    Text(tr(if (details) R.string.tools_hide_input else R.string.tools_view_input))
                }
                AnimatedVisibility(details) {
                    Text(input.take(4096), modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (pending.canGrantSession) Text(tr(R.string.access_grant_scope), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(shape = MaterialTheme.shapes.medium, enabled = enabled, onClick = { decide(ToolApprovalDecision.ALLOW_ONCE) }) {
                    Text(tr(R.string.tool_approve_once))
                }
                if (pending.canGrantSession) FilledTonalButton(shape = MaterialTheme.shapes.medium, enabled = enabled, onClick = { decide(ToolApprovalDecision.ALLOW_SESSION) }) {
                    Text(tr(R.string.tool_approve_session))
                }
                OutlinedButton(shape = MaterialTheme.shapes.medium, enabled = enabled, onClick = { decide(ToolApprovalDecision.DENY) }) {
                    Text(tr(R.string.tool_deny))
                }
            }
        }
    }
}
