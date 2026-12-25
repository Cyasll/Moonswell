package com.moonswell.app.ui.screens

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.harness.*
import com.moonswell.app.ui.components.rememberHapticTrigger
import com.moonswell.app.ui.components.LocalAppWindow
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.i18n.localizedToolDescription
import kotlinx.coroutines.launch

@Composable
internal fun ConversationLayout(
    snapshot: VaultSnapshot, vault: VaultRepository, runtime: AgentRuntimeState,
    open: Boolean, setOpen: (Boolean) -> Unit, onVisibility: (Boolean) -> Unit,
    onEdit: (ChatSession) -> Unit, onNew: (String) -> Unit, onContinue: (TaskSummary) -> Unit,
    content: @Composable () -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val window = LocalAppWindow.current
        val wide = window.permanent && maxWidth >= (window.sidebar + window.gutter + 312).dp
        val visible = drawer.isOpen || drawer.targetValue == DrawerValue.Open
        LaunchedEffect(open, wide) {
            if (!wide && open) drawer.open() else {
                drawer.close()
                if (wide && open) setOpen(false)
            }
        }
        LaunchedEffect(drawer.currentValue, drawer.targetValue, wide) {
            onVisibility(!wide && visible)
            if (!drawer.isAnimationRunning && !wide && drawer.isOpen != open) setOpen(drawer.isOpen)
        }
        DisposableEffect(Unit) { onDispose { onVisibility(false) } }
        val close = {
            setOpen(false)
            if (!wide) scope.launch { drawer.close() }
            Unit
        }
        val pane: @Composable () -> Unit = {
            ConversationPanel(snapshot, vault, runtime, onEdit, onNew, onContinue, close, wide)
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(window.sidebar.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    PermanentDrawerSheet(modifier = Modifier.fillMaxWidth()) { pane() }
                }
                if (window.gutter > 0) Spacer(Modifier.width(window.gutter.dp)) else VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 980.dp)) { content() }
                }
            }
        } else {
            BackHandler(enabled = visible, onBack = close)
            ModalNavigationDrawer(
                drawerState = drawer,
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.widthIn(max = 366.dp).fillMaxWidth(0.91f)) { pane() }
                },
                content = content,
            )
        }
    }
}

@Composable
private fun viewLabel(view: ConversationView) = when (view) {
    ConversationView.ALL -> tr(R.string.session_filter_all)
    ConversationView.RECENT -> tr(R.string.sessions_recent)
    ConversationView.PINNED -> tr(R.string.session_filter_pinned)
    ConversationView.ACTIVE -> tr(R.string.sessions_running)
    ConversationView.APPROVAL -> tr(R.string.sessions_waiting)
    ConversationView.ATTACHMENTS -> tr(R.string.sessions_files)
    ConversationView.PHONE -> "Phone Use"
    ConversationView.REMOTE -> tr(R.string.sessions_remote)
    ConversationView.ARCHIVE -> tr(R.string.sessions_archived)
    ConversationView.TRASH -> tr(R.string.sessions_trash)
    ConversationView.TASKS -> tr(R.string.sessions_tasks)
}

private val primaryViews = listOf(ConversationView.RECENT, ConversationView.PINNED, ConversationView.ALL)
private val secondaryViews = listOf(
    ConversationView.TASKS, ConversationView.ACTIVE, ConversationView.APPROVAL,
    ConversationView.ATTACHMENTS, ConversationView.PHONE, ConversationView.REMOTE,
    ConversationView.ARCHIVE, ConversationView.TRASH,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConversationFilters(view: ConversationView, select: (ConversationView) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val extra = view in secondaryViews
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (item in primaryViews) {
            FilterChip(shape = MaterialTheme.shapes.small, selected = view == item, onClick = { select(item) }, label = { Text(viewLabel(item)) })
        }
        Box {
            if (extra) {
                FilterChip(
    shape = MaterialTheme.shapes.small,
                    selected = true,
                    onClick = { open = true },
                    label = { Text(viewLabel(view)) },
                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, tr(R.string.sessions_filter)) },
                )
            } else {
                IconButton(onClick = { open = true }) {
                    Icon(Icons.Rounded.FilterList, tr(R.string.sessions_filter))
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (item in secondaryViews) {
                    if (item == ConversationView.ARCHIVE) HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(viewLabel(item)) },
                        leadingIcon = {
                            val icon = when (item) {
                                ConversationView.TASKS -> Icons.Rounded.PendingActions
                                ConversationView.ACTIVE -> Icons.Rounded.PlayCircle
                                ConversationView.APPROVAL -> Icons.Rounded.Shield
                                ConversationView.ATTACHMENTS -> Icons.Rounded.AttachFile
                                ConversationView.PHONE -> Icons.Rounded.Smartphone
                                ConversationView.REMOTE -> Icons.Rounded.Computer
                                ConversationView.ARCHIVE -> Icons.Rounded.Archive
                                ConversationView.TRASH -> Icons.Rounded.DeleteOutline
                                else -> Icons.Rounded.Folder
                            }
                            Icon(icon, null)
                        },
                        trailingIcon = if (item == view) ({ Icon(Icons.Rounded.Check, null) }) else null,
                        onClick = {
                            open = false
                            select(item)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun phaseLabel(phase: TaskPhase) = tr(when (phase) {
    TaskPhase.COMPLETE -> R.string.task_complete
    TaskPhase.FAILED -> R.string.task_failed
    TaskPhase.LIMIT -> R.string.task_limit
    TaskPhase.STOPPED -> R.string.task_stopped
    TaskPhase.VERIFY -> R.string.task_verify
    TaskPhase.APPROVAL -> R.string.sessions_waiting
    TaskPhase.RUNNING -> R.string.sessions_running
    TaskPhase.PAUSED -> R.string.task_paused
    TaskPhase.HANDOFF -> R.string.task_takeover
})

@Composable
internal fun TaskButtons(runtime: AgentRuntimeState, compact: Boolean = false) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!runtime.awaitingHandoff) {
            val paused = runtime.paused != null
            val connected by com.moonswell.app.system.MoonswellAccessibilityService.serviceConnected.collectAsStateWithLifecycle()
            IconButton(
                enabled = runtime.paused != HoldReason.DISCONNECTED || connected,
                onClick = {
                    if (!paused) AgentExecutionManager.pause(context)
                    else if (!AgentExecutionManager.resume()) {
                        android.widget.Toast.makeText(context, R.string.phone_recheck, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
            ) {
                Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    tr(if (paused) R.string.task_resume else R.string.task_pause))
            }
            if (!paused) {
                val takeover = { AgentExecutionManager.pause(context, HoldReason.HANDOFF); Unit }
                if (compact || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
                    IconButton(onClick = takeover) { Icon(Icons.Rounded.PanTool, tr(R.string.task_takeover)) }
                } else TextButton(onClick = takeover) { Text(tr(R.string.task_takeover), maxLines = 1) }
            }
        }
        IconButton(onClick = { AgentExecutionManager.stopActiveTurn(context, expectedTurn = runtime.pendingMessageId) }) {
            Icon(Icons.Rounded.StopCircle, tr(R.string.task_stop), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ConversationPanel(
    snapshot: VaultSnapshot, vault: VaultRepository, runtime: AgentRuntimeState,
    onEdit: (ChatSession) -> Unit, onNew: (String) -> Unit, onContinue: (TaskSummary) -> Unit, close: () -> Unit, wide: Boolean,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val haptic = rememberHapticTrigger()
    var query by rememberSaveable { mutableStateOf("") }
    var view by rememberSaveable { mutableStateOf(ConversationView.RECENT) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf<Set<String>?>(null) }
    var moving by remember { mutableStateOf<Set<String>?>(null) }
    var confirm by remember { mutableStateOf<Pair<Set<String>, SessionAction>?>(null) }
    var folderEdit by remember { mutableStateOf<ConversationFolder?>(null) }
    var folderDelete by remember { mutableStateOf<ConversationFolder?>(null) }
    var recovering by remember { mutableStateOf<TaskSummary?>(null) }
    var createFolder by remember { mutableStateOf(false) }
    val journal = remember { TaskJournal.get(context) }
    val revision by journal.changes.collectAsStateWithLifecycle()
    val tasks by produceState(emptyList<TaskSummary>(), revision, view) {
        if (view == ConversationView.TASKS) value = runCatching { journal.recent() }.getOrDefault(emptyList())
    }
    val stamp = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT) }
    val pending = if (runtime.pendingApproval != null) runtime.sessionId else null
    val matches = remember(snapshot.sessions, snapshot.activeSessionId, query, view, runtime.sessionId, pending, tasks) {
        snapshot.conversations(view, query, runtime.sessionId, pending, tasks.map { it.sessionId }.toSet())
    }
    val families = remember(snapshot.sessions) { snapshot.sessions.filterNot { it.isSubSession }.groupBy { it.rootId } }
    val childSessions = remember(snapshot.sessions) { snapshot.sessions.filter { it.isSubSession }.groupBy { it.parentSessionId } }
    fun select(s: ChatSession) {
        if (!s.visible) menu = setOf(s.id) else {
            vault.selectSession(s.id)
            close()
        }
    }
    fun toggle(id: String) { selected = if (id in selected) selected - id else selected + id }
    fun affected(ids: Set<String>): List<ChatSession> {
        val roots = snapshot.sessions.filter { it.id in ids }.map { it.rootId }.toSet()
        val versions = snapshot.sessions.filter { it.rootId in roots }.map { it.id }.toSet()
        return snapshot.sessions.filter { it.id in versions || it.parentSessionId in versions }
    }
    fun runAction(ids: Set<String>, action: SessionAction) {
        if (action in listOf(SessionAction.TRASH, SessionAction.PURGE)) confirm = ids to action
        else vault.manageSessions(ids, action)
        selected = emptySet()
        menu = null
    }
    fun stopIfRunning(ids: Set<String>) {
        if (runtime.pendingMessageId != null && affected(ids).any { it.id == runtime.sessionId }) {
            AgentExecutionManager.stopActiveTurn(context, expectedTurn = runtime.pendingMessageId)
        }
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 14.dp)) {
        // A partially scrolled card can extend its semantics above the list's
        // viewport. Keep all three fixed actions ahead of it for accessibility.
        Row(Modifier.fillMaxWidth().zIndex(1f), verticalAlignment = Alignment.CenterVertically) {
            if (selected.isEmpty()) {
                Text(if (view == ConversationView.TASKS) viewLabel(view) else tr(R.string.session_mgr_title, matches.size), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { createFolder = true }) {
                    Icon(Icons.Rounded.CreateNewFolder, tr(R.string.folders_new))
                }
                IconButton(onClick = { view = ConversationView.TASKS; query = "" }) {
                    Icon(Icons.Rounded.PendingActions, tr(R.string.sessions_tasks), tint = colors.primary)
                }
                if (!wide) IconButton(onClick = close) { Icon(Icons.Rounded.Close, tr(R.string.action_close)) }
            } else {
                IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, tr(R.string.action_cancel)) }
                Text(tr(R.string.sessions_selected, selected.size), Modifier.weight(1f))
                IconButton(onClick = { menu = selected }) { Icon(Icons.Rounded.MoreHoriz, tr(R.string.sessions_options)) }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).clipToBounds(), contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "controls") {
                Column {
                    FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = {
                        onNew(snapshot.activeSession?.groupName.orEmpty())
                        close()
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr(R.string.chat_new_session))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                        placeholder = { Text(tr(R.string.sessions_search), style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = if (query.isEmpty()) null else ({
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, tr(R.string.action_close)) }
                        }),
                    )
                    ConversationFilters(view) { selectedView ->
                        view = selectedView
                        selected = emptySet()
                    }
                }
            }
            if (view == ConversationView.TASKS) {
                val taskRows = tasks.mapNotNull { task -> snapshot.sessions.firstOrNull {
                    it.id == task.sessionId && it.visible && (query.isBlank() || it.title.contains(query, true) ||
                        task.step.contains(query, true) || it.messages.any { m -> m.content.contains(query, true) })
                }?.let { task to it } }
                items(taskRows, key = { it.first.id }) { (task, session) ->
                    Surface(modifier = Modifier.fillMaxWidth(), onClick = { select(session) }, shape = MaterialTheme.shapes.large,
                        color = if (task.id == runtime.pendingMessageId) colors.primaryContainer else colors.surfaceContainerHigh) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(session.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val progress = taskProgress(task, session.remoteDeviceId != null)
                            Text(phaseLabel(task.phase) + " · " + progress,
                                style = MaterialTheme.typography.labelLarge)
                            Text(task.model + " · " + stamp.format(java.util.Date(task.updated)),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            if (task.step.isNotEmpty()) {
                                Text(localizedToolDescription(task.step, task.step),
                                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (task.id == runtime.pendingMessageId) TaskButtons(runtime)
                            val reason = when (task.reason) {
                                "time" -> R.string.task_deadline
                                "budget" -> R.string.task_budget
                                "missing_price" -> R.string.task_no_price
                                HoldReason.DISCONNECTED.name -> R.string.task_service_lost
                                HoldReason.REPEAT.name -> R.string.phone_repeat
                                HoldReason.NO_REVIEW.name -> R.string.approval_background_unavailable
                                else -> if (task.phase == TaskPhase.VERIFY) R.string.task_uncertain else null
                            }
                            reason?.let { Text(tr(it), style = MaterialTheme.typography.bodySmall) }
                            if (!runtime.isRunning && task.canContinue(session)) {
                                TextButton(onClick = { recovering = task }) { Text(tr(R.string.task_verify_action)) }
                            }
                        }
                    }
                }
                if (taskRows.isEmpty()) item { Text(tr(R.string.session_empty_filtered), Modifier.padding(12.dp)) }
            } else {
                val grouped = view in setOf(ConversationView.RECENT, ConversationView.ALL) && query.isBlank()
                val folders = if (grouped) snapshot.folders + listOf(null) else listOf(null)
                for (folder in folders) {
                    val sessions = if (grouped) matches.filter { it.folderId == folder?.id } else matches
                    if (grouped && (folder != null || snapshot.folders.isNotEmpty())) {
                        item(key = "folder/" + folder?.id) {
                            FolderHeading(folder, sessions.size,
                                toggle = { folder?.let { vault.manageFolder(it.id, FolderAction.COLLAPSE) } },
                                edit = { folderEdit = folder }, delete = { folderDelete = folder },
                                move = { if (folder != null) vault.manageFolder(folder.id, it) },
                                create = { onNew(folder?.name.orEmpty()); close() })
                        }
                    }
                    if (folder?.collapsed == true) continue
                    items(sessions, key = { it.rootId }) { s ->
                        val family = families[s.rootId].orEmpty()
                        val children = family.flatMap { childSessions[it.id].orEmpty() }.filter { it.visible == s.visible }
                        val hits = if (query.isBlank()) emptyList() else children.filter { it.matchesQuery(query.trim()) }
                        ConversationRow(
                            s, hits.ifEmpty { children }, snapshot.activeSessionId, runtime, selected, family.map { it.id }.toSet(),
                            showChildren = hits.isNotEmpty() || children.any { it.id == snapshot.activeSessionId },
                            onTap = { if (selected.isNotEmpty()) toggle(s.id) else select(s) },
                            onHold = { haptic(); toggle(s.id) }, onMenu = { menu = setOf(s.id) },
                            onChild = { select(it) }, modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (matches.isEmpty()) item { Text(tr(R.string.session_empty_filtered), Modifier.padding(12.dp)) }
            }
        }
    }

    recovering?.let { task ->
        val session = snapshot.sessions.firstOrNull { it.id == task.sessionId }
        TaskRecoveryDialog(
            task, remote = session?.remoteDeviceId != null,
            enabled = !runtime.isRunning && session != null && task.canContinue(session),
            dismiss = { recovering = null },
        ) {
            recovering = null
            onContinue(task)
            close()
        }
    }

    menu?.let { ids ->
        val first = snapshot.sessions.firstOrNull { it.id in ids }
        OptionsDialog(tr(R.string.sessions_options), { menu = null }) {
            if (view != ConversationView.TRASH) {
                if (ids.size == 1 && first != null) {
                    Option(R.string.action_edit) { onEdit(first); menu = null }
                }
                Option(R.string.folders_move) { moving = ids; menu = null }
                val pinned = snapshot.sessions.filter { it.id in ids }.all { it.isPinned }
                Option(if (pinned) R.string.action_unpin else R.string.action_pin) {
                    runAction(ids, if (pinned) SessionAction.UNPIN else SessionAction.PIN)
                }
                val archived = first?.archived == true
                Option(if (archived) R.string.sessions_restore else R.string.sessions_archive) {
                    runAction(ids, if (archived) SessionAction.RESTORE else SessionAction.ARCHIVE)
                }
                Option(R.string.sessions_trash_action) { runAction(ids, SessionAction.TRASH) }
            } else {
                Option(R.string.sessions_restore) { runAction(ids, SessionAction.RESTORE) }
                Option(R.string.sessions_purge) { runAction(ids, SessionAction.PURGE) }
            }
        }
    }
    moving?.let { ids ->
        OptionsDialog(tr(R.string.folders_move), { moving = null }) {
            (snapshot.folders + listOf(null)).forEach { folder ->
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    vault.moveToFolder(ids, folder?.id)
                    selected = emptySet()
                    moving = null
                }) { Text(folder?.name ?: tr(R.string.folders_none)) }
            }
        }
    }
    confirm?.let { (ids, action) ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(tr(if (action == SessionAction.TRASH) R.string.sessions_trash_action else R.string.sessions_purge)) },
            text = { Text(affected(ids).size.let { count -> localizedQuantity(R.plurals.sessions_warning, count, count) }) },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr(R.string.action_cancel)) } },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.medium, onClick = {
                    stopIfRunning(ids)
                    vault.manageSessions(ids, action)
                    confirm = null
                }) { Text(tr(R.string.action_confirm)) }
            })
    }
    if (folderEdit != null || createFolder) {
        var title by remember(folderEdit) { mutableStateOf(folderEdit?.name.orEmpty()) }
        var error by remember { mutableStateOf(false) }
        fun dismiss() { createFolder = false; folderEdit = null }
        AlertDialog(onDismissRequest = { dismiss() }, title = {
            Text(tr(if (createFolder) R.string.folders_new else R.string.folders_name))
        }, text = {
            OutlinedTextField(title, { title = it; error = false }, singleLine = true, isError = error,
                supportingText = if (error) ({ Text(tr(R.string.folders_duplicate)) }) else null)
        }, confirmButton = {
            Button(shape = MaterialTheme.shapes.medium, enabled = title.isNotBlank(), onClick = {
                if (vault.saveFolder(folderEdit?.id, title)) dismiss() else error = true
            }) { Text(tr(R.string.action_save)) }
        }, dismissButton = { TextButton(onClick = { dismiss() }) { Text(tr(R.string.action_cancel)) } })
    }
    folderDelete?.let { folder ->
        OptionsDialog(tr(R.string.folders_remove), { folderDelete = null }) {
            Text(tr(R.string.folders_explain))
            Option(R.string.folders_keep) { vault.manageFolder(folder.id, FolderAction.UNGROUP); folderDelete = null }
            Option(R.string.sessions_trash_action) {
                stopIfRunning(snapshot.sessions.filter { it.folderId == folder.id }.map { it.id }.toSet())
                vault.manageFolder(folder.id, FolderAction.TRASH)
                folderDelete = null
            }
        }
    }
}

@Composable
internal fun OptionsDialog(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content) },
        confirmButton = { TextButton(onClick = dismiss) { Text(tr(R.string.action_cancel)) } },
    )
}

@Composable
internal fun Option(label: Int, onClick: () -> Unit) {
    TextButton(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Text(tr(label), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FolderHeading(
    folder: ConversationFolder?, count: Int, toggle: () -> Unit,
    edit: () -> Unit, delete: () -> Unit, move: (FolderAction) -> Unit, create: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val options = listOf(
        R.string.action_edit to edit,
        R.string.folders_up to { move(FolderAction.UP) },
        R.string.folders_down to { move(FolderAction.DOWN) },
        R.string.folders_remove to delete,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = toggle, enabled = folder != null, modifier = Modifier.weight(1f)) {
            Icon(if (folder?.collapsed == true) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore, null)
            Text((folder?.name ?: tr(R.string.folders_none)) + "  ·  $count", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = create) { Icon(Icons.Rounded.Add, tr(R.string.chat_new_session)) }
        if (folder != null) Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, tr(R.string.folders_options)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                options.forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(tr(label)) }, onClick = { menu = false; action() })
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    session: ChatSession, children: List<ChatSession>, activeId: String?, runtime: AgentRuntimeState,
    selected: Set<String>, family: Set<String>, onTap: () -> Unit, onHold: () -> Unit, onMenu: () -> Unit,
    onChild: (ChatSession) -> Unit, showChildren: Boolean, modifier: Modifier = Modifier,
) {
    val active = activeId in family || children.any { it.id == activeId }
    val colors = MaterialTheme.colorScheme
    val isSelected = session.id in selected
    var expanded by rememberSaveable(session.id, showChildren) { mutableStateOf(showChildren) }
    val running = runtime.sessionId in family
    val label = when {
        running && runtime.pendingApproval != null -> tr(R.string.sessions_waiting)
        running && runtime.paused != null -> tr(R.string.task_paused)
        running -> tr(R.string.sessions_running)
        !session.draft.isEmpty -> tr(R.string.sessions_draft)
        session.archived -> tr(R.string.sessions_archived)
        else -> session.boundModelId
    }
    val subtitle = (listOf(label) + session.tags.map { "#$it" }).filter { it.isNotBlank() }.joinToString("  ")
    Surface(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.large,
        color = when {
            isSelected -> colors.tertiaryContainer
            active -> colors.secondaryContainer
            else -> colors.surfaceContainerLow
        },
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .combinedClickable(onClick = onTap, onLongClick = onHold, onLongClickLabel = tr(R.string.sessions_select))
                    .padding(start = 14.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected.isNotEmpty()) {
                    Checkbox(isSelected, null)
                    Spacer(Modifier.width(8.dp))
                } else if (session.isPinned || running) {
                    Icon(if (running) Icons.Rounded.PlayCircle else Icons.Rounded.PushPin, null,
                        modifier = Modifier.size(16.dp), tint = colors.primary)
                    Spacer(Modifier.width(6.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(session.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = if (running) colors.primary else colors.onSurfaceVariant)
                }
                if (children.isNotEmpty()) IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, tr(R.string.session_filter_sub))
                }
                if (selected.isEmpty()) IconButton(onClick = onMenu) {
                    Icon(Icons.Rounded.MoreVert, tr(R.string.sessions_options))
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(start = 16.dp)) {
                    children.forEach { sub ->
                        TextButton(onClick = { onChild(sub) }, enabled = sub.visible, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.SubdirectoryArrowRight, tr(R.string.session_readonly_badge))
                            Spacer(Modifier.width(6.dp))
                            Text(sub.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (sub.id == activeId) Icon(Icons.Rounded.Check, tr(R.string.session_readonly_badge))
                        }
                    }
                }
            }
        }
    }
}
