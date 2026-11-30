package com.antigravity.companion.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.companion.R
import com.antigravity.companion.data.AgentDocFile
import com.antigravity.companion.data.ManagedMcpArchive
import com.antigravity.companion.data.McpArchiveRuntime
import com.antigravity.companion.data.McpServerConfig
import com.antigravity.companion.data.MemoryCard
import com.antigravity.companion.data.MemoryCategory
import com.antigravity.companion.data.SkillEntry
import com.antigravity.companion.data.ToolCategory
import com.antigravity.companion.data.ToolRiskLevel
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.data.WorkspaceDocsRepository
import com.antigravity.companion.harness.GitHubMcpInstaller
import com.antigravity.companion.harness.McpHttpClient
import com.antigravity.companion.harness.SkillParser
import com.antigravity.companion.system.AppNotificationManager
import com.antigravity.companion.system.DeviceGalleryManager
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.ui.components.PrivacyDialog
import com.antigravity.companion.system.MoonflowAccessibilityService
import com.antigravity.companion.ui.components.MoonflowBottomSheet
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.LocalLocalizedResources
import com.antigravity.companion.ui.i18n.localizedDescription
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.localizedToolDescription
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
    vaultSnapshot: VaultSnapshot,
    vault: VaultRepository,
    docsRepo: WorkspaceDocsRepository,
) {
    val context = LocalContext.current
    val localizedRes = LocalLocalizedResources.current ?: context.resources
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val triggerHaptic = rememberHapticTrigger()
    val scope = rememberCoroutineScope()

    val docsState by docsRepo.state.collectAsStateWithLifecycle()
    val phoneUseConnected by MoonflowAccessibilityService.serviceConnected.collectAsStateWithLifecycle()

    var phoneDisclosure by remember { mutableStateOf(false) }
    var pluginReview by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    if (phoneDisclosure) {
        val recipient = vaultSnapshot.resolveSessionCard(vaultSnapshot.activeSession)?.let { ReleasePrivacy.recipient(it.baseUrl) }
        PrivacyDialog(
            tr(R.string.release_phone_title), tr(R.string.release_phone_body, recipient.orEmpty().ifBlank { tr(R.string.release_no_endpoint) }),
            onConfirm = { phoneDisclosure = false; MoonflowAccessibilityService.openAccessibilitySettings(context) },
            onDismiss = { phoneDisclosure = false },
        )
    }
    pluginReview?.let { (detail, run) ->
        PrivacyDialog(tr(R.string.release_plugin_title), detail, onConfirm = { pluginReview = null; run() }, onDismiss = { pluginReview = null })
    }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Skills, 1 = MCP, 2 = Memory & Docs
    var showSkillEditor by remember { mutableStateOf(false) }
    var showSkillUrlDialog by remember { mutableStateOf(false) }
    var showAddMcpSheet by remember { mutableStateOf(false) }
    var showGitHubMcpSheet by remember { mutableStateOf(false) }
    var editingAgentDoc by remember { mutableStateOf<AgentDocFile?>(null) }
    var creatingNewAgentDoc by remember { mutableStateOf(false) }
    var editingMemoryCard by remember { mutableStateOf<MemoryCard?>(null) }
    var creatingNewMemoryCard by remember { mutableStateOf(false) }
    var memoryQuery by remember { mutableStateOf("") }
    var memoryFilterMode by remember { mutableStateOf("all") } // "all" | "pinned" | MemoryCategory.id
    var showWebSearchConfigSheet by remember { mutableStateOf(false) }

    var syncingServerId by remember { mutableStateOf<String?>(null) }
    var syncingAllMcps by remember { mutableStateOf(false) }

    var hasNotifPerm by remember { mutableStateOf(AppNotificationManager.hasNotificationPermission(context)) }
    var hasGalleryPerm by remember { mutableStateOf(DeviceGalleryManager.hasGalleryPermission(context)) }
    val termuxInstalled = remember(context) { GitHubMcpInstaller.isTermuxInstalled(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = AppNotificationManager.hasNotificationPermission(context)
                hasGalleryPerm = DeviceGalleryManager.hasGalleryPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val surfaceAlpha = if (frosted) 0.80f else 0.94f

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPerm = granted || AppNotificationManager.hasNotificationPermission(context)
        Toast.makeText(
            context,
            localizedRes.getString(if (hasNotifPerm) R.string.perm_notif_granted_toast else R.string.perm_notif_settings_toast),
            Toast.LENGTH_SHORT,
        ).show()
    }

    val galleryPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        hasGalleryPerm = DeviceGalleryManager.hasGalleryPermission(context)
        Toast.makeText(
            context,
            localizedRes.getString(if (hasGalleryPerm) R.string.perm_gallery_granted_toast else R.string.perm_gallery_settings_toast),
            Toast.LENGTH_SHORT,
        ).show()
    }

    val skillFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error(localizedRes.getString(R.string.plugins_read_file_failed))
            val parsed = SkillParser.parseMarkdown(text, fallbackName = "imported-skill", sourceLabel = "Local")
            vault.addOrUpdateSkill(parsed)
            parsed.name
        }.onSuccess { name ->
            Toast.makeText(context, localizedRes.getString(R.string.plugins_imported_toast, name), Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_import_failed), Toast.LENGTH_LONG).show()
        }
    }

    val remoteServers = remember(vaultSnapshot.mcpServers) {
        vaultSnapshot.mcpServers.filter { !it.isBuiltIn && !it.url.startsWith("declarative://") }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(tr(R.string.plugins_title), style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
        }

        // 3-Way Segmented Tab Switcher: Skills | MCP | Memory & Docs
        item {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    val tabs = listOf(
                        Triple(tr(R.string.plugins_tab_skills), Icons.Rounded.AutoStories, vaultSnapshot.skills.size),
                        Triple(tr(R.string.plugins_tab_mcp), Icons.Rounded.Hub, vaultSnapshot.mcpServers.size),
                        Triple(tr(R.string.plugins_tab_memory), Icons.Rounded.Memory, docsState.memoryCards.size),
                    )
                    tabs.forEachIndexed { idx, (label, icon, _) ->
                        val selected = activeTab == idx
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(pressedScale = 0.96f) { activeTab = idx },
                            shape = CircleShape,
                            color = if (selected) scheme.primaryContainer else Color.Transparent,
                            contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeTab) {
            // TAB 0: Skills
            0 -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                skillFileLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.plugins_import_md), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                showSkillUrlDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.plugins_fetch_url), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                triggerHaptic()
                                showSkillEditor = true
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(tr(R.string.plugins_new), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }

                items(vaultSnapshot.skills, key = { it.id }) { skill ->
                    SkillPluginCard(
                        skill = skill,
                        surfaceAlpha = surfaceAlpha,
                        onToggle = { vault.toggleSkill(skill.id, it) },
                        onDelete = { vault.deleteSkill(skill.id) },
                    )
                }
            }

            // TAB 1: Unified MCP Registry + GitHub Archives
            1 -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                triggerHaptic()
                                showGitHubMcpSheet = true
                            },
                            modifier = Modifier.weight(1.15f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.plugins_github_fetch), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                showAddMcpSheet = true
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.plugins_remote_mcp), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (remoteServers.isEmpty() || syncingAllMcps) return@FilledTonalButton
                                triggerHaptic()
                                val detail = localizedRes.getString(R.string.release_plugin_body, remoteServers.joinToString("\n") { ReleasePrivacy.recipient(it.url) }, localizedRes.getString(R.string.plugins_sync))
                                pluginReview = detail to {
                                    syncingAllMcps = true
                                    scope.launch {
                                        var okCount = 0
                                        remoteServers.forEach { srv ->
                                            val tok = vault.decryptMcpToken(srv)
                                            McpHttpClient.discoverTools(srv, tok)
                                                .onSuccess { tools ->
                                                    vault.updateMcpDiscovery(srv.id, tools, null)
                                                    okCount++
                                                }
                                                .onFailure { err ->
                                                    vault.updateMcpDiscovery(srv.id, null, err.message ?: localizedRes.getString(R.string.plugins_conn_failed))
                                                }
                                        }
                                        Toast.makeText(context, localizedRes.getString(R.string.plugins_sync_remote_done, okCount, remoteServers.size), Toast.LENGTH_SHORT).show()
                                        syncingAllMcps = false
                                    }
                                }
                            },
                            enabled = remoteServers.isNotEmpty() && !syncingAllMcps,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tr(if (syncingAllMcps) R.string.plugins_syncing else R.string.plugins_sync),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                items(vaultSnapshot.mcpServers, key = { it.id }) { srv ->
                    UnifiedMcpServerCard(
                        server = srv,
                        syncing = syncingServerId == srv.id,
                        surfaceAlpha = surfaceAlpha,
                        hasNotifPerm = hasNotifPerm,
                        hasGalleryPerm = hasGalleryPerm,
                        phoneUseConnected = phoneUseConnected,
                        onToggleServer = { enabled ->
                            if (!enabled || srv.isBuiltIn) vault.toggleMcpServer(srv.id, enabled)
                            else {
                                val detail = localizedRes.getString(R.string.release_plugin_body, srv.name + "\n" + srv.url, localizedRes.getString(R.string.release_enable_plugin))
                                pluginReview = detail to { vault.toggleMcpServer(srv.id, true) }
                            }
                        },
                        onToggleTool = { name, on -> vault.toggleMcpTool(srv.id, name, on) },
                        onRequestOsPermission = { perm ->
                            when (perm) {
                                Manifest.permission.POST_NOTIFICATIONS -> {
                                    if (hasNotifPerm) {
                                        AppNotificationManager.openNotificationSettings(context)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        AppNotificationManager.openNotificationSettings(context)
                                    }
                                }
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VIDEO,
                                -> {
                                    if (hasGalleryPerm) {
                                        AppNotificationManager.openAppDetailsSettings(context)
                                    } else {
                                        galleryPermLauncher.launch(DeviceGalleryManager.requiredGalleryPermissions())
                                    }
                                }
                                VaultRepository.PERM_ACCESSIBILITY_PHONE_USE -> {
                                    phoneDisclosure = true
                                }
                                else -> AppNotificationManager.openAppDetailsSettings(context)
                            }
                        },
                        onSync = {
                            if (srv.isBuiltIn || srv.url.startsWith("declarative://")) return@UnifiedMcpServerCard
                            triggerHaptic()
                            val detail = localizedRes.getString(R.string.release_plugin_body, ReleasePrivacy.recipient(srv.url), localizedRes.getString(R.string.plugins_sync))
                            pluginReview = detail to {
                                syncingServerId = srv.id
                                scope.launch {
                                    val tok = vault.decryptMcpToken(srv)
                                    McpHttpClient.discoverTools(srv, tok)
                                        .onSuccess { tools ->
                                            vault.updateMcpDiscovery(srv.id, tools, null)
                                            Toast.makeText(context, localizedRes.getString(R.string.plugins_tools_discovered, tools.size), Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { err ->
                                            vault.updateMcpDiscovery(srv.id, null, err.message ?: localizedRes.getString(R.string.plugins_conn_failed))
                                            Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_sync_failed), Toast.LENGTH_LONG).show()
                                        }
                                    syncingServerId = null
                                }
                            }
                        },
                        onDelete = { vault.deleteMcpServer(srv.id) },
                    )
                }

                if (vaultSnapshot.mcpArchives.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                text = tr(R.string.plugins_github_archives_title, vaultSnapshot.mcpArchives.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onBackground,
                            )
                        }
                    }
                    items(vaultSnapshot.mcpArchives, key = { it.id }) { archive ->
                        ManagedArchiveCard(
                            archive = archive,
                            termuxInstalled = termuxInstalled,
                            surfaceAlpha = surfaceAlpha,
                            onCopyCommand = { cmd ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("MCP Bridge Command", cmd))
                                Toast.makeText(context, localizedRes.getString(R.string.plugins_bridge_copied), Toast.LENGTH_SHORT).show()
                            },
                            onLaunchTermux = {
                                triggerHaptic()
                                val command = GitHubMcpInstaller.reviewedTermuxCommand(archive).orEmpty()
                                pluginReview = localizedRes.getString(R.string.release_plugin_body, archive.repoUrl + "\nTermux", command) to {
                                    GitHubMcpInstaller.launchTermuxBridge(context, archive)
                                        .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
                                        .onFailure { err -> Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_launch_failed), Toast.LENGTH_LONG).show() }
                                }
                            },
                            onDelete = {
                                triggerHaptic()
                                vault.deleteMcpArchive(archive.id)
                                Toast.makeText(context, localizedRes.getString(R.string.plugins_archive_removed, archive.displayName), Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }

            // TAB 2: Card-Based Linked Memory Graph + Multi Agents.md + Optional Web Search Engine Key
            else -> {
                val totalLinksCount = docsState.outgoingLinks.values.sumOf { it.size }
                val cardMap = docsState.memoryCards.associateBy { it.id }
                val filteredMemoryCards = docsState.memoryCards.filter { card ->
                    val modeOk = when (memoryFilterMode) {
                        "all" -> true
                        "pinned" -> card.pinned
                        else -> card.category.id == memoryFilterMode
                    }
                    val q = memoryQuery.trim().lowercase()
                    val queryOk = q.isEmpty() ||
                        card.title.lowercase().contains(q) ||
                        card.id.lowercase().contains(q) ||
                        card.content.lowercase().contains(q) ||
                        card.tags.any { it.lowercase().contains(q) }
                    modeOk && queryOk
                }

                // 1. Linked Memory Graph Header + Search + Category Filter Chips
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                        contentColor = scheme.onSurface,
                        border = BorderStroke(1.2.dp, scheme.primary.copy(alpha = 0.42f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                    Column {
                                        Text(tr(R.string.memory_cards_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                        Text(
                                            text = tr(R.string.memory_cards_subtitle, docsState.memoryCards.size, totalLinksCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        triggerHaptic()
                                        creatingNewMemoryCard = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(R.string.memory_new_card), style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            OutlinedTextField(
                                value = memoryQuery,
                                onValueChange = { memoryQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(tr(R.string.memory_search_hint), style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
                                trailingIcon = {
                                    if (memoryQuery.isNotEmpty()) {
                                        IconButton(onClick = { memoryQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall,
                                shape = MaterialTheme.shapes.medium,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val filterItems = buildList {
                                    add("all" to tr(R.string.memory_cat_all))
                                    add("pinned" to tr(R.string.memory_cat_pinned))
                                    MemoryCategory.entries.forEach { cat ->
                                        add(cat.id to cat.localizedLabel())
                                    }
                                }
                                filterItems.forEach { (key, label) ->
                                    val sel = memoryFilterMode == key
                                    Surface(
                                        modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                            triggerHaptic()
                                            memoryFilterMode = key
                                        },
                                        shape = CircleShape,
                                        color = if (sel) scheme.primaryContainer else scheme.surfaceContainerLow,
                                        contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (sel) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.35f),
                                        ),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredMemoryCards.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = scheme.surfaceContainerLow.copy(alpha = surfaceAlpha),
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.3f)),
                        ) {
                            Text(
                                text = tr(R.string.memory_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                            )
                        }
                    }
                } else {
                    items(filteredMemoryCards, key = { "mem_${it.id}" }) { card ->
                        val catColor = Color(card.category.accentHex)
                        val outLinks = docsState.outgoingLinks[card.id].orEmpty()
                        val inLinks = docsState.backlinks[card.id].orEmpty()
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.985f) { editingMemoryCard = card },
                            shape = MaterialTheme.shapes.large,
                            color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                            contentColor = scheme.onSurface,
                            border = BorderStroke(
                                width = if (card.pinned) 1.35.dp else 1.dp,
                                color = if (card.pinned) catColor.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.36f),
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Category Accent Pill
                                    Surface(
                                        shape = CircleShape,
                                        color = catColor.copy(alpha = 0.14f),
                                        border = BorderStroke(0.8.dp, catColor.copy(alpha = 0.40f)),
                                    ) {
                                        Text(
                                            text = card.category.localizedLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = catColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                                        )
                                    }
                                    Text(
                                        text = card.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            triggerHaptic()
                                            docsRepo.toggleMemoryCardPin(card.id)
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = tr(if (card.pinned) R.string.action_unpin else R.string.action_pin),
                                            tint = if (card.pinned) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                Text(
                                    text = card.content.trim().ifBlank { "-" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                // Tags + Bidirectional Linked Memory Chips (tap any linked chip to jump straight to that card!)
                                if (card.tags.isNotEmpty() || outLinks.isNotEmpty() || inLinks.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        card.tags.take(4).forEach { tag ->
                                            Surface(
                                                shape = CircleShape,
                                                color = scheme.surfaceContainerHigh,
                                            ) {
                                                Text(
                                                    text = "#$tag",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        outLinks.forEach { targetId ->
                                            val targetCard = cardMap[targetId] ?: return@forEach
                                            Surface(
                                                modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                                    triggerHaptic()
                                                    editingMemoryCard = targetCard
                                                },
                                                shape = CircleShape,
                                                color = scheme.primaryContainer.copy(alpha = 0.65f),
                                                border = BorderStroke(0.8.dp, scheme.primary.copy(alpha = 0.35f)),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Link, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(11.dp))
                                                    Text(
                                                        text = "→ ${targetCard.title}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onPrimaryContainer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        inLinks.filterNot { it in outLinks }.forEach { srcId ->
                                            val srcCard = cardMap[srcId] ?: return@forEach
                                            Surface(
                                                modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                                    triggerHaptic()
                                                    editingMemoryCard = srcCard
                                                },
                                                shape = CircleShape,
                                                color = scheme.tertiaryContainer.copy(alpha = 0.60f),
                                            ) {
                                                Text(
                                                    text = "← ${srcCard.title}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onTertiaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Multi Agents.md Section Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
                            Text(
                                text = tr(R.string.agents_docs_title, docsState.agentDocs.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onBackground,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                creatingNewAgentDoc = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.agents_new_doc), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                items(docsState.agentDocs, key = { it.name }) { doc ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(pressedScale = 0.985f) { editingAgentDoc = doc },
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                        contentColor = scheme.onSurface,
                        border = BorderStroke(
                            width = if (doc.isPrimary) 1.4.dp else 1.dp,
                            color = if (doc.isPrimary) scheme.primary.copy(alpha = 0.5f) else scheme.outlineVariant.copy(alpha = 0.38f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = doc.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (doc.isPrimary) {
                                            Surface(
                                                shape = CircleShape,
                                                color = scheme.primaryContainer,
                                                contentColor = scheme.onPrimaryContainer,
                                            ) {
                                                Text(
                                                    text = tr(R.string.agents_primary_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = doc.content.lines().firstOrNull { it.isNotBlank() }?.take(70) ?: tr(R.string.agents_empty_doc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        docsRepo.setPrimaryAgentDoc(doc.name)
                                        Toast.makeText(context, localizedRes.getString(R.string.agents_set_primary_toast, doc.name), Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (doc.isPrimary) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = tr(R.string.agents_set_primary_cd),
                                        tint = if (doc.isPrimary) Color(0xFFF59E0B) else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                if (docsState.agentDocs.size > 1) {
                                    IconButton(
                                        onClick = {
                                            triggerHaptic()
                                            docsRepo.deleteAgentDoc(doc.name)
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.action_delete), tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Optional Enhanced Web Search Engine Card (Zero-Key default + optional Tavily/Brave)
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(pressedScale = 0.985f) { showWebSearchConfigSheet = true },
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                        contentColor = scheme.onSurface,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.38f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Language, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr(R.string.web_search_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                val missingKeyText = tr(R.string.web_search_key_missing)
                                val desc = when (vaultSnapshot.webSearchProvider) {
                                    "tavily" -> "Tavily API (${vaultSnapshot.webSearchKeyHint.ifBlank { missingKeyText }})"
                                    "brave" -> "Brave Search (${vaultSnapshot.webSearchKeyHint.ifBlank { missingKeyText }})"
                                    else -> tr(R.string.web_search_builtin_desc)
                                }
                                Text(desc, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                            Text(tr(R.string.web_search_config_btn), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Memory Card Modal (Multi-Card Linked Memory Graph)
    if (creatingNewMemoryCard || editingMemoryCard != null) {
        val initialCard = editingMemoryCard
        val cardKey = initialCard?.id ?: "__new__"
        var cardTitle by remember(cardKey, creatingNewMemoryCard) { mutableStateOf(initialCard?.title ?: "") }
        var cardCategory by remember(cardKey, creatingNewMemoryCard) {
            mutableStateOf(initialCard?.category ?: MemoryCategory.FACT)
        }
        var cardTagsRaw by remember(cardKey, creatingNewMemoryCard) {
            mutableStateOf(initialCard?.tags?.joinToString(", ") ?: "")
        }
        var cardContent by remember(cardKey, creatingNewMemoryCard) {
            mutableStateOf(initialCard?.content ?: "")
        }
        var cardPinned by remember(cardKey, creatingNewMemoryCard) {
            mutableStateOf(initialCard?.pinned ?: false)
        }
        var selectedLinkedIds by remember(cardKey, creatingNewMemoryCard) {
            mutableStateOf(initialCard?.linkedIds?.toSet() ?: emptySet())
        }

        val savedToast = tr(R.string.memory_saved_toast)
        val deletedToast = tr(R.string.memory_deleted_toast)
        val otherCards = remember(docsState.memoryCards, initialCard?.id) {
            docsState.memoryCards.filter { it.id != initialCard?.id }
        }
        val cardById = remember(docsState.memoryCards) {
            docsState.memoryCards.associateBy { it.id }
        }
        val backlinkIds = remember(docsState.backlinks, initialCard?.id) {
            initialCard?.let { docsState.backlinks[it.id].orEmpty() } ?: emptyList()
        }

        MoonflowBottomSheet(
            onDismissRequest = {
                creatingNewMemoryCard = false
                editingMemoryCard = null
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr(if (initialCard == null) R.string.memory_editor_new else R.string.memory_editor_edit),
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                    )
                    if (initialCard != null) {
                        TextButton(
                            onClick = {
                                triggerHaptic()
                                docsRepo.deleteMemoryCard(initialCard.id)
                                creatingNewMemoryCard = false
                                editingMemoryCard = null
                                Toast.makeText(context, deletedToast, Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text(tr(R.string.action_delete), color = scheme.error)
                        }
                    }
                }

                OutlinedTextField(
                    value = cardTitle,
                    onValueChange = { cardTitle = it },
                    label = { Text(tr(R.string.memory_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )

                // Category selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        val selected = cardCategory == cat
                        val accent = Color(cat.accentHex)
                        Surface(
                            modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                triggerHaptic()
                                cardCategory = cat
                            },
                            shape = CircleShape,
                            color = if (selected) accent.copy(alpha = 0.18f) else scheme.surfaceContainerHigh,
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 0.8.dp,
                                color = if (selected) accent.copy(alpha = 0.72f) else scheme.outlineVariant.copy(alpha = 0.35f),
                            ),
                        ) {
                            Text(
                                text = cat.localizedLabel(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) accent else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = cardTagsRaw,
                    onValueChange = { cardTagsRaw = it },
                    label = { Text(tr(R.string.memory_field_tags)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = if (cardPinned) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = tr(R.string.memory_field_pin),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                        )
                    }
                    Switch(
                        checked = cardPinned,
                        onCheckedChange = {
                            triggerHaptic()
                            cardPinned = it
                        },
                    )
                }

                OutlinedTextField(
                    value = cardContent,
                    onValueChange = { cardContent = it },
                    label = { Text(tr(R.string.memory_field_content)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 11,
                    shape = MaterialTheme.shapes.medium,
                )

                // Interactive Linked Memories Picker (toggle outgoing links)
                if (otherCards.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr(R.string.memory_linked_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            otherCards.forEach { target ->
                                val linked = target.id in selectedLinkedIds
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        triggerHaptic()
                                        selectedLinkedIds = if (linked) {
                                            selectedLinkedIds - target.id
                                        } else {
                                            selectedLinkedIds + target.id
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (linked) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        width = if (linked) 1.2.dp else 0.8.dp,
                                        color = if (linked) scheme.primary.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.38f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = null,
                                            tint = if (linked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = target.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (linked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Read-only Backlinks Section (tap any chip to jump directly to referencing card)
                if (backlinkIds.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr(R.string.memory_backlinks_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            backlinkIds.forEach { srcId ->
                                val srcCard = cardById[srcId] ?: return@forEach
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        triggerHaptic()
                                        creatingNewMemoryCard = false
                                        editingMemoryCard = srcCard
                                    },
                                    shape = CircleShape,
                                    color = scheme.tertiaryContainer.copy(alpha = 0.7f),
                                ) {
                                    Text(
                                        text = "← ${srcCard.title}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val finalTitle = cardTitle.trim().ifBlank {
                            cardContent.trim().lines().firstOrNull { it.isNotBlank() }?.take(24) ?: "Memory"
                        }
                        val tags = cardTagsRaw
                            .split(",", "，", ";", "；")
                            .map { it.trim().removePrefix("#") }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        triggerHaptic()
                        docsRepo.upsertMemoryCard(
                            id = initialCard?.id,
                            title = finalTitle,
                            category = cardCategory,
                            tags = tags,
                            content = cardContent,
                            linkedIds = selectedLinkedIds.toList(),
                            pinned = cardPinned,
                        )
                        creatingNewMemoryCard = false
                        editingMemoryCard = null
                        Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                    },
                    enabled = cardTitle.isNotBlank() || cardContent.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.action_save))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Create / Edit Agents.md Modal
    if (creatingNewAgentDoc || editingAgentDoc != null) {
        val initialDoc = editingAgentDoc
        var docName by remember(initialDoc) { mutableStateOf(initialDoc?.name ?: "AGENTS_CUSTOM.md") }
        var docContent by remember(initialDoc) {
            mutableStateOf(initialDoc?.content ?: "# Custom Rules\n\n- Define Agent behavior guidelines and output style here.\n")
        }
        var asPrimary by remember(initialDoc) { mutableStateOf(initialDoc?.isPrimary ?: false) }

        MoonflowBottomSheet(
            onDismissRequest = {
                creatingNewAgentDoc = false
                editingAgentDoc = null
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (initialDoc == null) tr(R.string.agents_create_title) else tr(R.string.agents_edit_title, initialDoc.name),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                )
                OutlinedTextField(
                    value = docName,
                    onValueChange = { docName = it },
                    label = { Text(tr(R.string.agents_field_name)) },
                    enabled = initialDoc == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = docContent,
                    onValueChange = { docContent = it },
                    label = { Text(tr(R.string.agents_field_body)) },
                    minLines = 6,
                    maxLines = 13,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(R.string.agents_set_global_primary), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                    Switch(checked = asPrimary, onCheckedChange = { asPrimary = it })
                }
                Button(
                    onClick = {
                        val saved = docsRepo.writeAgentDoc(docName, docContent, asPrimary)
                        creatingNewAgentDoc = false
                        editingAgentDoc = null
                        Toast.makeText(context, localizedRes.getString(R.string.agents_saved_toast, saved.name), Toast.LENGTH_SHORT).show()
                    },
                    enabled = docName.isNotBlank() && docContent.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.agents_save_btn))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Optional Web Search Engine Config Sheet
    if (showWebSearchConfigSheet) {
        var provider by remember(vaultSnapshot.webSearchProvider) { mutableStateOf(vaultSnapshot.webSearchProvider) }
        var apiKey by remember { mutableStateOf("") }
        MoonflowBottomSheet(onDismissRequest = { showWebSearchConfigSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.web_search_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("auto" to tr(R.string.web_search_builtin_chip), "tavily" to "Tavily", "brave" to "Brave").forEach { (id, label) ->
                        val sel = provider == id
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(pressedScale = 0.95f) { provider = id },
                            shape = MaterialTheme.shapes.medium,
                            color = if (sel) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (provider != "auto") {
                    val keyPlaceholder = vaultSnapshot.webSearchKeyHint.ifBlank { tr(R.string.web_search_key_hint) }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("${provider.uppercase()} API Key") },
                        placeholder = { Text(keyPlaceholder) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    )
                }
                Button(
                    onClick = {
                        if (!vault.updateWebSearchConfig(provider, apiKey.takeIf { it.isNotBlank() })) return@Button
                        showWebSearchConfigSheet = false
                        Toast.makeText(context, localizedRes.getString(R.string.web_search_saved_toast), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.action_save))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Create Skill Modal
    if (showSkillEditor) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        MoonflowBottomSheet(onDismissRequest = { showSkillEditor = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.skill_new_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr(R.string.skill_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(tr(R.string.skill_field_desc)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(tr(R.string.skill_field_body)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                Button(
                    onClick = {
                        val raw = "---\nname: ${name.trim()}\ndescription: ${desc.trim()}\n---\n${body.trim()}"
                        val entry = SkillParser.parseMarkdown(raw, fallbackName = name, sourceLabel = "Custom")
                        vault.addOrUpdateSkill(entry)
                        showSkillEditor = false
                    },
                    enabled = name.isNotBlank() && body.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.action_save))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Fetch SKILL.md from URL Modal
    if (showSkillUrlDialog) {
        var url by remember { mutableStateOf("") }
        var fetching by remember { mutableStateOf(false) }
        MoonflowBottomSheet(onDismissRequest = { showSkillUrlDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.skill_url_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(tr(R.string.skill_url_hint)) },
                    placeholder = { Text("https://raw.githubusercontent.com/.../SKILL.md") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                Button(
                    onClick = {
                        fetching = true
                        scope.launch {
                            SkillParser.fetchFromUrl(url)
                                .onSuccess { parsed ->
                                    vault.addOrUpdateSkill(parsed)
                                    Toast.makeText(context, localizedRes.getString(R.string.plugins_imported_toast, parsed.name), Toast.LENGTH_SHORT).show()
                                    showSkillUrlDialog = false
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: localizedRes.getString(R.string.skill_fetch_failed), Toast.LENGTH_LONG).show()
                                }
                            fetching = false
                        }
                    },
                    enabled = !fetching && url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(if (fetching) R.string.skill_fetching else R.string.skill_import_btn))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Pull & Configure MCP from GitHub Repo Sheet
    if (showGitHubMcpSheet) {
        var repoUrl by remember { mutableStateOf("") }
        var customName by remember { mutableStateOf("") }
        var installing by remember { mutableStateOf(false) }
        MoonflowBottomSheet(onDismissRequest = { if (!installing) showGitHubMcpSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.mcp_gh_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    label = { Text(tr(R.string.mcp_gh_repo_hint)) },
                    placeholder = { Text("https://github.com/modelcontextprotocol/servers") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text(tr(R.string.mcp_gh_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                Button(
                    onClick = {
                        installing = true
                        scope.launch {
                            GitHubMcpInstaller.inspectAndArchive(context, repoUrl, customName.takeIf { it.isNotBlank() })
                                .onSuccess { archive ->
                                    var finalArchive = archive
                                    when (archive.runtime) {
                                        McpArchiveRuntime.DECLARATIVE_HTTP -> {
                                            val srv = vault.registerDeclarativeMcpServer(archive)
                                            if (srv == null) return@onSuccess
                                            finalArchive = archive.copy(linkedServerId = srv.id)
                                        }
                                        McpArchiveRuntime.REMOTE_HTTP -> {
                                            val endpoint = archive.detectedEndpointUrl.orEmpty()
                                            val srv = vault.addOrUpdateMcpServer(null, archive.displayName, endpoint, null, archive.id)
                                            if (srv == null) return@onSuccess
                                            finalArchive = archive.copy(linkedServerId = srv.id)
                                        }
                                        McpArchiveRuntime.NODE_STDIO, McpArchiveRuntime.PYTHON_STDIO -> {
                                            val bridgeUrl = "http://127.0.0.1:${archive.localPort}/mcp"
                                            val srv = vault.addOrUpdateMcpServer(
                                                null,
                                                localizedRes.getString(R.string.mcp_gh_local_bridge, archive.displayName),
                                                bridgeUrl,
                                                null,
                                                archive.id,
                                            )
                                            if (srv == null) return@onSuccess
                                            finalArchive = archive.copy(linkedServerId = srv.id)
                                        }
                                        McpArchiveRuntime.UNKNOWN -> Unit
                                    }
                                    vault.addOrUpdateMcpArchive(finalArchive)
                                    val rtLabel = localizedRes.getString(
                                        when (finalArchive.runtime) {
                                            McpArchiveRuntime.REMOTE_HTTP -> R.string.mcp_rt_remote_http
                                            McpArchiveRuntime.DECLARATIVE_HTTP -> R.string.mcp_rt_declarative
                                            McpArchiveRuntime.NODE_STDIO -> R.string.mcp_rt_node_stdio
                                            McpArchiveRuntime.PYTHON_STDIO -> R.string.mcp_rt_python_stdio
                                            McpArchiveRuntime.UNKNOWN -> R.string.mcp_rt_unknown
                                        },
                                    )
                                    Toast.makeText(
                                        context,
                                        localizedRes.getString(R.string.mcp_gh_archived_toast, finalArchive.displayName, rtLabel),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    showGitHubMcpSheet = false
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: localizedRes.getString(R.string.skill_fetch_failed), Toast.LENGTH_LONG).show()
                                }
                            installing = false
                        }
                    },
                    enabled = !installing && repoUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(if (installing) R.string.mcp_gh_fetching else R.string.mcp_gh_fetch_btn))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Add Remote MCP Server Sheet
    if (showAddMcpSheet) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var token by remember { mutableStateOf("") }
        MoonflowBottomSheet(onDismissRequest = { showAddMcpSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.mcp_remote_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr(R.string.skill_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(tr(R.string.mcp_endpoint_url)) },
                    placeholder = { Text("https://mcp.example.com/mcp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(tr(R.string.mcp_remote_token_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
                Button(
                    onClick = {
                        val added = vault.addOrUpdateMcpServer(null, name, url, token) ?: return@Button
                        showAddMcpSheet = false
                        syncingServerId = added.id
                        scope.launch {
                            McpHttpClient.discoverTools(added, token.trim())
                                .onSuccess { tools -> vault.updateMcpDiscovery(added.id, tools, null) }
                                .onFailure { err -> vault.updateMcpDiscovery(added.id, null, err.message) }
                            syncingServerId = null
                        }
                    },
                    enabled = url.startsWith("http://") || url.startsWith("https://"),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.mcp_remote_connect_btn))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SkillPluginCard(
    skill: SkillEntry,
    surfaceAlpha: Float,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    var expanded by remember { mutableStateOf(false) }
    val isAgentAuthored = skill.sourceLabel == "Agent 自建" || skill.sourceLabel == "Agent Created"
    val displaySourceLabel = when (skill.sourceLabel) {
        "Agent 自建", "Agent Created" -> tr(R.string.plugins_agent_authored)
        "内置", "Built-in" -> tr(R.string.web_search_builtin_chip)
        "本地", "Local" -> tr(R.string.plugins_local_source)
        "自定义", "Custom" -> tr(R.string.skill_custom_source)
        else -> skill.sourceLabel
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(motion.sizeSpring)
            .bouncyClickable(pressedScale = 0.985f) { expanded = !expanded },
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(
            if (skill.enabled) 1.4.dp else 1.dp,
            if (skill.enabled) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(skill.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Surface(
                            shape = CircleShape,
                            color = if (isAgentAuthored) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (isAgentAuthored) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Text(
                                displaySourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAgentAuthored) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = skill.localizedDescription(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = skill.enabled, onCheckedChange = onToggle)
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = scheme.surfaceContainerLow,
                        contentColor = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = skill.bodyMarkdown,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.action_delete), tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedMcpServerCard(
    server: McpServerConfig,
    syncing: Boolean,
    surfaceAlpha: Float,
    hasNotifPerm: Boolean,
    hasGalleryPerm: Boolean,
    phoneUseConnected: Boolean,
    onToggleServer: (Boolean) -> Unit,
    onToggleTool: (String, Boolean) -> Unit,
    onRequestOsPermission: (String) -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    var expanded by remember { mutableStateOf(server.isBuiltIn) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ToolCategory.ALL) }

    val enabledToolCount = server.discoveredTools.count { it.name !in server.disabledTools }
    val isDeclarative = server.url.startsWith("declarative://")

    val filteredTools = remember(server.discoveredTools, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        server.discoveredTools.filter { t ->
            val catOk = selectedCategory == ToolCategory.ALL || t.category == selectedCategory
            val qOk = q.isEmpty() ||
                t.name.lowercase().contains(q) ||
                t.description.lowercase().contains(q) ||
                t.category.label.lowercase().contains(q)
            catOk && qOk
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(motion.sizeSpring),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(
            width = if (server.isBuiltIn && server.enabled) 1.4.dp else 1.dp,
            color = if (server.isBuiltIn && server.enabled) scheme.primary.copy(alpha = 0.45f)
            else scheme.outlineVariant.copy(alpha = 0.4f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClickable(pressedScale = 0.99f) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (server.isBuiltIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Hub,
                    contentDescription = null,
                    tint = if (server.enabled) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(server.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        val badgeLabel = when {
                            server.isBuiltIn -> tr(R.string.mcp_badge_builtin)
                            isDeclarative -> tr(R.string.mcp_badge_declarative)
                            server.url.contains("127.0.0.1") -> tr(R.string.mcp_badge_bridge)
                            else -> tr(R.string.mcp_badge_remote)
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (server.isBuiltIn) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (server.isBuiltIn) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (server.isBuiltIn) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = if (server.isBuiltIn) {
                            tr(R.string.mcp_enabled_core_count, enabledToolCount, server.discoveredTools.size)
                        } else {
                            server.url
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = server.enabled, onCheckedChange = onToggleServer)
            }

            if (!server.lastError.isNullOrBlank()) {
                Text(
                    text = server.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }

            if (!server.isBuiltIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isDeclarative) {
                        OutlinedButton(
                            onClick = onSync,
                            enabled = !syncing,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (syncing) tr(R.string.plugins_syncing) else tr(R.string.mcp_sync_tools_count, enabledToolCount, server.discoveredTools.size),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        Text(
                            text = tr(R.string.mcp_native_tools_count, enabledToolCount, server.discoveredTools.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (server.discoveredTools.isNotEmpty()) {
                        IconButton(onClick = { expanded = !expanded }) {
                            Icon(Icons.Rounded.ExpandMore, contentDescription = tr(R.string.mcp_expand), tint = scheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.action_delete), tint = scheme.onSurfaceVariant)
                    }
                }
            }

            AnimatedVisibility(visible = expanded && server.discoveredTools.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (server.isBuiltIn || server.discoveredTools.size > 4) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(tr(R.string.mcp_search_tools_hint), style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_clear), modifier = Modifier.size(15.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            shape = MaterialTheme.shapes.medium,
                        )
                    }

                    if (server.isBuiltIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ToolCategory.entries.forEach { cat ->
                                val selected = selectedCategory == cat
                                val count = if (cat == ToolCategory.ALL) {
                                    server.discoveredTools.size
                                } else {
                                    server.discoveredTools.count { it.category == cat }
                                }
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) { selectedCategory = cat },
                                    shape = CircleShape,
                                    color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                ) {
                                    Text(
                                        text = "${cat.localizedLabel()} $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    if (filteredTools.isEmpty()) {
                        Text(
                            text = tr(R.string.mcp_no_matching_tools),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        filteredTools.forEach { t ->
                            val on = t.name !in server.disabledTools
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = scheme.surfaceContainerLow,
                                contentColor = scheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = t.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (server.isBuiltIn) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = scheme.surfaceContainerHigh,
                                                    contentColor = scheme.onSurfaceVariant,
                                                ) {
                                                    Text(
                                                        text = t.category.localizedLabel(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                            val riskColor = when (t.riskLevel) {
                                                ToolRiskLevel.READ_ONLY -> Color(0xFF10B981)
                                                ToolRiskLevel.NOTIFY -> Color(0xFF3B82F6)
                                                ToolRiskLevel.CONFIG_WRITE -> Color(0xFFF59E0B)
                                                ToolRiskLevel.EXTERNAL -> scheme.tertiary
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = riskColor.copy(alpha = 0.14f),
                                                contentColor = riskColor,
                                            ) {
                                                Text(
                                                    text = t.riskLevel.localizedLabel(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = riskColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        val toolDescText = localizedToolDescription(t.name, t.description)
                                        if (toolDescText.isNotBlank()) {
                                            Text(
                                                text = toolDescText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        t.requiredAndroidPermission?.let { osPerm ->
                                            val isGallery = osPerm == Manifest.permission.READ_MEDIA_IMAGES ||
                                                osPerm == Manifest.permission.READ_MEDIA_VIDEO
                                            val isA11y = osPerm == VaultRepository.PERM_ACCESSIBILITY_PHONE_USE
                                            val granted = when {
                                                osPerm == Manifest.permission.POST_NOTIFICATIONS -> hasNotifPerm
                                                isGallery -> hasGalleryPerm
                                                isA11y -> phoneUseConnected
                                                else -> true
                                            }
                                            val badgeText = when {
                                                isA11y && granted -> tr(R.string.mcp_perm_a11y_ready)
                                                isA11y -> tr(R.string.mcp_perm_a11y_enable)
                                                isGallery && granted -> tr(R.string.mcp_perm_gallery_ready)
                                                isGallery -> tr(R.string.mcp_perm_gallery_enable)
                                                granted -> tr(R.string.mcp_perm_notif_ready)
                                                else -> tr(R.string.mcp_perm_notif_enable)
                                            }
                                            val badgeIcon = when {
                                                isA11y -> Icons.Rounded.AccessibilityNew
                                                isGallery -> Icons.Rounded.PhotoLibrary
                                                else -> Icons.Rounded.Shield
                                            }
                                            Surface(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .bouncyClickable(pressedScale = 0.95f) { onRequestOsPermission(osPerm) },
                                                shape = CircleShape,
                                                color = if (granted) Color(0xFF10B981).copy(alpha = 0.14f) else scheme.errorContainer,
                                                contentColor = if (granted) Color(0xFF059669) else scheme.onErrorContainer,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(badgeIcon, contentDescription = null, modifier = Modifier.size(11.dp))
                                                    Text(text = badgeText, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                    Switch(
                                        checked = on && server.enabled,
                                        enabled = server.enabled,
                                        onCheckedChange = { onToggleTool(t.name, it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManagedArchiveCard(
    archive: ManagedMcpArchive,
    termuxInstalled: Boolean,
    surfaceAlpha: Float,
    onCopyCommand: (String) -> Unit,
    onLaunchTermux: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.38f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(archive.displayName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Surface(
                            shape = CircleShape,
                            color = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = archive.runtime.localizedLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = tr(R.string.mcp_archive_files_count, archive.repoFullName, archive.archivedFiles.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.mcp_archive_delete_cd), tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }

            GitHubMcpInstaller.reviewedTermuxCommand(archive)?.let { reviewedCommand ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.surfaceContainerLow,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = reviewedCommand,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.primary,
                        modifier = Modifier.padding(9.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (termuxInstalled) {
                        Button(
                            onClick = onLaunchTermux,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.mcp_termux_launch), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedButton(
                        onClick = { onCopyCommand(reviewedCommand) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr(R.string.mcp_copy_bridge), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                    archive.cloudBridgeCommand?.let { cloudCmd ->
                        OutlinedButton(
                            onClick = { onCopyCommand(cloudCmd) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text(tr(R.string.mcp_cloud_cmd), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
