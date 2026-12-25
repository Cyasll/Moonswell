package com.moonswell.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.localizedSummary
import com.moonswell.app.ui.i18n.tr
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

internal fun riskLabel(risk: ToolRisk) = when (risk) {
    ToolRisk.LOCAL -> R.string.access_local
    ToolRisk.ROUTINE -> R.string.access_routine
    ToolRisk.PRIVATE -> R.string.access_private
    ToolRisk.NETWORK -> R.string.access_network
    ToolRisk.WRITE -> R.string.access_write
    ToolRisk.EXTERNAL -> R.string.access_external
    ToolRisk.UNKNOWN -> R.string.access_unknown
}

@Composable
internal fun ApprovalSettings(
    vault: VaultRepository, session: ChatSession, destination: String, coreCount: Int,
    default: PermissionTemplate, changeDefault: (PermissionTemplate) -> Unit,
) {
    val context = LocalContext.current
    var full by remember(session.id) { mutableStateOf(false) }
    var refresh by remember(session.id) { mutableStateOf(false) }
    var log by remember(session.id) { mutableStateOf(false) }
    val grants by SessionGrants.entries.collectAsStateWithLifecycle()
    val valid = grants.filter { it.sessionId == session.id && it.revision == session.permissionRevision }
    fun invalidate() {
        SessionGrants.clear(session.id)
        AgentExecutionManager.state.value.pendingApproval?.takeIf {
            it.request?.scope?.sessionId == session.id
        }?.let { AgentExecutionManager.resolveApproval(context, it.id, ToolApprovalDecision.DENY) }
    }
    fun change(mode: PermissionTemplate) {
        if (vault.setMode(session.id, mode, confirmed = full)) invalidate()
        full = false
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr(R.string.perm_current_session), style = MaterialTheme.typography.titleSmall)
            if (session.migratedPermissions) Text(tr(R.string.access_migrated), style = MaterialTheme.typography.bodySmall)
            for (mode in PermissionTemplate.entries.reversed()) {
                val selected = mode == session.permissionTemplate
                Surface(
                    selected = selected,
                    enabled = !session.isReadOnly, onClick = {
                        if (!selected && mode == PermissionTemplate.FULL_ACCESS) full = true else if (!selected) change(mode)
                    },
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected, null, Modifier.padding(14.dp))
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            Text(mode.localizedLabel(), style = MaterialTheme.typography.titleSmall)
                            Text(mode.localizedSummary(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Text(tr(R.string.access_summary, coreCount, valid.size),
                style = MaterialTheme.typography.labelLarge)
            if (valid.isNotEmpty()) Text(valid.map { it.tool }.distinct().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall)
            PermissionActions(
                canRefresh = !session.isReadOnly,
                canRevoke = !session.isReadOnly && (valid.isNotEmpty() || session.permissionTemplate == PermissionTemplate.FULL_ACCESS),
                refresh = { refresh = true },
                revoke = { change(session.permissionTemplate.safeDefault()) },
                history = { log = true },
            )
            HorizontalDivider()
            Text(tr(R.string.perm_default_new_chat), style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in listOf(PermissionTemplate.ON_DEMAND, PermissionTemplate.STRICT)) {
                    FilterChip(shape = MaterialTheme.shapes.small, selected = default == mode, onClick = { changeDefault(mode) }, label = { Text(mode.localizedLabel()) })
                }
            }
        }
    }
    if (full || refresh) {
        fun dismiss() { full = false; refresh = false }
        AlertDialog(onDismissRequest = { dismiss() },
            title = { Text(tr(if (full) R.string.access_confirm else R.string.access_refresh)) },
            text = { Text(if (full) tr(R.string.access_warning, destination) else tr(R.string.access_refresh_body)) },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.medium, onClick = {
                    if (full) change(PermissionTemplate.FULL_ACCESS)
                    else if (vault.refreshCore(session.id)) invalidate()
                    dismiss()
                }) { Text(tr(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { dismiss() }) { Text(tr(R.string.action_cancel)) } },
        )
    }
    if (log) PermissionHistory(session.id) { log = false }
}

// These are independent actions. Keep the last one visible even with larger text.
@Composable
internal fun PermissionActions(
    canRefresh: Boolean, canRevoke: Boolean,
    refresh: () -> Unit, revoke: () -> Unit, history: () -> Unit,
) {
    FlowRow(Modifier.fillMaxWidth()) {
        TextButton(enabled = canRefresh, onClick = refresh) { Text(tr(R.string.access_refresh)) }
        TextButton(enabled = canRevoke, onClick = revoke) { Text(tr(R.string.access_clear)) }
        TextButton(onClick = history) { Text(tr(R.string.access_history_action)) }
    }
}

@Composable
private fun PermissionHistory(session: String, dismiss: () -> Unit) {
    val journal = TaskJournal.get(LocalContext.current)
    val revision by journal.changes.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val entries by produceState(emptyList<StepSummary>(), session, revision) { value = journal.audit(session) }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(tr(R.string.access_log)) }, text = {
        LazyColumn(Modifier.heightIn(max = 428.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (entries.isEmpty()) item { Text(tr(R.string.access_empty)) }
            items(entries) { row ->
                Column {
                    val decision = when (row.decision) {
                        "SESSION", "ALLOW_SESSION" -> R.string.tool_approve_session
                        "ALLOW_ONCE" -> R.string.tool_approve_once
                        "DENY" -> R.string.tool_deny
                        "BLOCKED" -> R.string.access_block
                        else -> R.string.access_auto
                    }
                    val status = when (row.state) {
                        StepState.DONE -> R.string.task_complete
                        StepState.DENIED -> R.string.access_block
                        StepState.VERIFY -> R.string.task_verify
                        StepState.FAILED -> R.string.task_failed
                        StepState.DISPATCHING -> R.string.sessions_running
                    }
                    Text(row.name, style = MaterialTheme.typography.titleSmall)
                    Text(tr(decision) + " · " + tr(status), style = MaterialTheme.typography.bodyMedium)
                    Text(listOf(row.target, row.recipient).filter { it.isNotBlank() }.joinToString(" → "),
                        style = MaterialTheme.typography.bodySmall)
                    Text(format.format(Date(row.timestamp)), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(tr(R.string.action_close)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { journal.clear(session) } }) { Text(tr(R.string.access_log_clear)) }
        })
}
