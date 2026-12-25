package com.moonswell.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.tr

internal enum class MessageAction { EDIT, RECALL, FORK, COPY_CHAT }
internal data class EditContext(val original: ChatMessage, val draft: SessionDraft, val behavior: EditBehavior)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditBehaviorPicker(selected: EditBehavior, choose: (EditBehavior) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr(R.string.message_mode), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EditBehavior.entries.forEach { mode ->
                FilterChip(shape = MaterialTheme.shapes.small, selected = selected == mode, onClick = { choose(mode) }, label = { Text(editLabel(mode)) })
            }
        }
    }
}

@Composable
private fun editLabel(mode: EditBehavior) = tr(when (mode) {
    EditBehavior.ASK -> R.string.message_ask
    EditBehavior.BRANCH -> R.string.message_keep
    EditBehavior.OVERWRITE -> R.string.message_overwrite
})

@Composable
internal fun MessageActions(
    session: ChatSession, message: ChatMessage, preferred: EditBehavior, running: Boolean,
    hasDraft: Boolean, copy: (String) -> Unit, dismiss: () -> Unit,
    apply: (MessageAction, EditBehavior) -> Unit,
) {
    var selectText by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<MessageAction?>(null) }
    var mode by remember { mutableStateOf(preferred) }
    val affected = (session.messages.lastIndex - session.messages.indexOf(message)).coerceAtLeast(0)
    fun proceed(action: MessageAction, behavior: EditBehavior = mode) {
        if (running || action == MessageAction.RECALL ||
            (action == MessageAction.EDIT && behavior != EditBehavior.BRANCH)) {
            mode = behavior
            pending = action
        } else apply(action, behavior)
    }
    MoonswellBottomSheet(onDismissRequest = dismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 10.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selectText) {
                Text(tr(R.string.message_select), style = MaterialTheme.typography.titleMedium)
                SelectionContainer { Text(message.content, Modifier.padding(vertical = 12.dp)) }
                Option(R.string.action_copy) { copy(message.content); dismiss() }
            } else if (pending != null) {
                val action = requireNotNull(pending)
                val replaceDraft = action == MessageAction.RECALL && hasDraft
                val title = when (action) {
                    MessageAction.RECALL -> R.string.message_recall
                    MessageAction.EDIT -> R.string.msg_edit
                    MessageAction.FORK -> R.string.message_branch
                    MessageAction.COPY_CHAT -> R.string.message_independent
                }
                Text(tr(title), style = MaterialTheme.typography.titleLarge)
                if (running) Text(tr(R.string.message_stop_first), color = MaterialTheme.colorScheme.error)
                if (action == MessageAction.EDIT && mode == EditBehavior.ASK) {
                    Text(localizedQuantity(R.plurals.msg_ask_notice, affected, affected), style = MaterialTheme.typography.bodyMedium)
                } else if (action == MessageAction.RECALL || action == MessageAction.EDIT && mode != EditBehavior.BRANCH) {
                    Text(localizedQuantity(R.plurals.message_impact, affected, affected), style = MaterialTheme.typography.bodyMedium)
                }
                if (replaceDraft) Text(tr(R.string.msg_replace_draft), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
                if (action == MessageAction.EDIT && mode == EditBehavior.ASK) {
                    Option(R.string.message_keep) { apply(action, EditBehavior.BRANCH) }
                    Option(R.string.message_overwrite) { apply(action, EditBehavior.OVERWRITE) }
                } else {
                    Button(shape = MaterialTheme.shapes.medium, onClick = { apply(action, mode) }) {
                        Text(tr(if (replaceDraft) R.string.msg_apply_recall else R.string.action_confirm))
                    }
                }
                Option(R.string.action_cancel) { pending = null }
            } else {
                val c = MaterialTheme.colorScheme
                Text(message.content.ifBlank { message.attachments.joinToString { it.displayName } },
                    Modifier.padding(horizontal = 4.dp, vertical = 6.dp), maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium, overflow = TextOverflow.Ellipsis,
                    color = c.onSurfaceVariant)
                val actions = buildList {
                    if (message.content.isNotEmpty()) {
                        add(MessageButton(R.string.action_copy, Icons.Rounded.ContentCopy) { copy(message.content); dismiss() })
                        add(MessageButton(R.string.message_select, Icons.Rounded.SelectAll) { selectText = true })
                    }
                    if (!session.isReadOnly) {
                        add(MessageButton(R.string.msg_edit, Icons.Rounded.Edit) { proceed(MessageAction.EDIT, preferred) })
                        add(MessageButton(R.string.message_recall, Icons.AutoMirrored.Rounded.Undo) { proceed(MessageAction.RECALL) })
                    }
                }
                if (actions.isNotEmpty()) ActionGrid(actions)
                if (session.isReadOnly) Text(tr(R.string.message_readonly), style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(Modifier.padding(top = 8.dp))
                if (!session.isReadOnly) {
                    SecondaryAction(R.string.message_branch, Icons.AutoMirrored.Rounded.CallSplit) {
                        proceed(MessageAction.FORK, EditBehavior.BRANCH)
                    }
                }
                SecondaryAction(R.string.message_independent, Icons.Rounded.LibraryAdd) {
                    proceed(MessageAction.COPY_CHAT, EditBehavior.BRANCH)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private class MessageButton(val label: Int, val icon: ImageVector, val run: () -> Unit)

@Composable
private fun ActionGrid(buttons: List<MessageButton>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val columns = when {
            maxWidth.value >= buttons.size * 76 * scale -> buttons.size
            maxWidth.value >= 2 * 70 * scale -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            buttons.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { button ->
                        Surface(
                            onClick = button.run, modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column(Modifier.heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                                Icon(button.icon, null, Modifier.size(21.dp))
                                Text(tr(button.label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryAction(label: Int, icon: ImageVector, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.small, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr(label), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
internal fun VersionSwitcher(snapshot: VaultSnapshot, session: ChatSession, onSelect: (String) -> Unit) {
    val versions = remember(snapshot.sessions, session.rootId) { snapshot.branchesOf(session).filter { it.visible } }
    if (versions.size <= 1) return
    val index = versions.indexOfFirst { it.id == session.id }.coerceAtLeast(0)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text(session.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall)
        IconButton(enabled = index > 0, onClick = { onSelect(versions[index - 1].id) }) {
            Icon(Icons.Rounded.ChevronLeft, tr(R.string.message_previous))
        }
        Text("${index + 1} / ${versions.size}", style = MaterialTheme.typography.labelLarge)
        IconButton(enabled = index < versions.lastIndex, onClick = { onSelect(versions[index + 1].id) }) {
            Icon(Icons.Rounded.ChevronRight, tr(R.string.message_next))
        }
    }
}

@Composable
internal fun EditStatus(mode: EditBehavior, cancel: () -> Unit, change: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(R.string.message_editing), style = MaterialTheme.typography.titleSmall)
                Text(editLabel(mode), style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = change) { Icon(Icons.Rounded.SwapHoriz, tr(R.string.message_change)) }
            IconButton(onClick = cancel) { Icon(Icons.Rounded.Close, tr(R.string.action_cancel)) }
        }
    }
}
