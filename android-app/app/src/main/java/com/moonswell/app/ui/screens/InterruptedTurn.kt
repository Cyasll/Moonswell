package com.moonswell.app.ui.screens

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.R
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.TurnUsageStats
import com.moonswell.app.data.UsageRecord
import com.moonswell.app.data.interruptedUsage
import com.moonswell.app.data.visible
import com.moonswell.app.harness.TaskJournal
import com.moonswell.app.harness.TaskSummary
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.localizedToolDescription
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun interruptedTurn(session: ChatSession, busy: Boolean): TaskSummary? {
    val last = session.messages.lastOrNull()
    if (busy || !session.visible || session.isReadOnly || last?.role != MessageRole.USER) return null
    val context = LocalContext.current
    val journal = remember(context) { TaskJournal.get(context) }
    val revision by journal.changes.collectAsStateWithLifecycle()
    return key(session.id, last.id) {
        val result by produceState<TaskSummary?>(null, revision) {
            value = try {
                journal.interrupted(session)
            } catch (_: SQLiteException) {
                // Missing evidence is never an instruction to resume an action.
                null
            }
        }
        result
    }
}

@Composable
internal fun interruptedUsage(task: TaskSummary?, records: List<UsageRecord>): TurnUsageStats? {
    if (task == null) return null
    return key(task.sessionId, task.id) {
        val usage by produceState(TurnUsageStats(unknownTokens = true, unknownCost = true), records) {
            value = withContext(Dispatchers.Default) { records.interruptedUsage(task.sessionId, task.id) }
        }
        usage
    }
}

@Composable
internal fun taskProgress(task: TaskSummary, remote: Boolean): String =
    if (remote) localizedQuantity(R.plurals.task_computer_progress, task.completed, task.completed)
    else tr(R.string.task_progress, task.round, task.completed)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InterruptedTurnNotice(
    task: TaskSummary, remote: Boolean, onContinue: (TaskSummary) -> Unit,
) {
    var checking by remember(task.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        onClick = { checking = true },
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(tr(R.string.tools_interrupted) + " · " + taskProgress(task, remote),
                style = MaterialTheme.typography.bodyMedium)
            Text(tr(R.string.task_verify_action), color = colors.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (checking) TaskRecoveryDialog(task, remote, enabled = true, dismiss = { checking = false }) {
        checking = false
        onContinue(task)
    }
}

/** Both entry points are draft-only. The caller checks the current task and draft again at confirmation. */
@Composable
internal fun TaskRecoveryDialog(
    task: TaskSummary, remote: Boolean, enabled: Boolean, dismiss: () -> Unit, prepareDraft: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr(R.string.task_verify_action)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(taskProgress(task, remote))
                if (task.step.isNotBlank()) Text(localizedToolDescription(task.step, task.step))
                Text(tr(R.string.task_verify_first))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr(R.string.action_cancel)) } },
        confirmButton = {
            TextButton(enabled = enabled, onClick = prepareDraft) { Text(tr(R.string.task_verify_draft)) }
        },
    )
}
