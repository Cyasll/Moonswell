package com.antigravity.companion.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.companion.data.ApiKeyCard
import com.antigravity.companion.data.AppPreferencesState
import com.antigravity.companion.data.ChatAttachment
import com.antigravity.companion.data.ChatAttachmentKind
import com.antigravity.companion.data.ChatMessage
import com.antigravity.companion.data.ChatSession
import com.antigravity.companion.data.ContextBreakdown
import com.antigravity.companion.data.LayoutConfig
import com.antigravity.companion.data.MessageRole
import com.antigravity.companion.data.ModelPricingRepository
import com.antigravity.companion.data.NewSessionWidgetOption
import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.data.StatsTimeRange
import com.antigravity.companion.data.SubSessionStatus
import com.antigravity.companion.data.ThinkingLevel
import com.antigravity.companion.data.ToolCallRecord
import com.antigravity.companion.data.ToolCategory
import com.antigravity.companion.data.ToolPermissionOverride
import com.antigravity.companion.data.TurnUsageStats
import com.antigravity.companion.data.UsageAnalytics
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.data.WorkspaceDocsRepository
import com.antigravity.companion.harness.AgentExecutionManager
import com.antigravity.companion.harness.DirectApiHarnessBackend
import com.antigravity.companion.harness.MentionDirectiveParser
import com.antigravity.companion.harness.MentionKind
import com.antigravity.companion.harness.MentionOption
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.ui.components.PrivacyDialog
import com.antigravity.companion.harness.PendingToolApproval
import com.antigravity.companion.harness.TokenEstimator
import com.antigravity.companion.harness.ToolApprovalDecision
import com.antigravity.companion.system.AppNotificationManager
import com.antigravity.companion.R
import com.antigravity.companion.data.ThinkingThumbStyle
import com.antigravity.companion.data.ThinkingTier
import com.antigravity.companion.data.ThinkingTierCatalog
import com.antigravity.companion.data.VisualBrandingConfig
import com.antigravity.companion.data.WorkspaceConfig
import com.antigravity.companion.system.AttachmentStorage
import com.antigravity.companion.system.DeviceGalleryManager
import com.antigravity.companion.system.MoonflowAccessibilityService
import com.antigravity.companion.ui.components.CustomTabsHelper
import com.antigravity.companion.ui.components.GithubHeatmapCard
import com.antigravity.companion.ui.components.MiniSevenDayTrendCard
import com.antigravity.companion.ui.components.MoonflowBadgeMark
import com.antigravity.companion.ui.components.MoonflowBottomSheet
import com.antigravity.companion.ui.components.ProviderBrandLogo
import com.antigravity.companion.ui.components.ProviderThinkingIndicator
import com.antigravity.companion.ui.components.RichMarkdownView
import com.antigravity.companion.ui.components.ThinkingLevelSlider
import com.antigravity.companion.ui.components.TodaySummaryCard
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.providerLivingBorder
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.components.shimmerOverlay
import com.antigravity.companion.ui.i18n.LocalLocalizedResources
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.localizedQuantity
import com.antigravity.companion.ui.i18n.localizedToolDescription
import com.antigravity.companion.ui.i18n.localizedSubtitle
import com.antigravity.companion.ui.i18n.localizedSummary
import com.antigravity.companion.ui.i18n.localizedTitle
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalProviderIdentity
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted
import com.antigravity.companion.ui.theme.ProviderThemes
import com.antigravity.companion.ui.theme.ProviderVisualIdentity
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatWorkspaceScreen(
    prefs: AppPreferencesState,
    vaultSnapshot: VaultSnapshot,
    vault: VaultRepository,
    pricingRepo: ModelPricingRepository,
    docsRepo: WorkspaceDocsRepository,
    harness: DirectApiHarnessBackend,
    isDarkTheme: Boolean,
    onUpdateLayout: ((LayoutConfig) -> LayoutConfig) -> Unit,
    onUpdateVisual: ((VisualBrandingConfig) -> VisualBrandingConfig) -> Unit = {},
    onUpdateWorkspace: ((WorkspaceConfig) -> WorkspaceConfig) -> Unit = {},
    onNavigateKeys: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val localizedRes = LocalLocalizedResources.current ?: context.resources
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val identity = LocalProviderIdentity.current
    val triggerHaptic = rememberHapticTrigger()
    val scope = rememberCoroutineScope()

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val composerBottomMargin by animateDpAsState(
        targetValue = if (isImeVisible) 8.dp else 72.dp,
        animationSpec = tween(220),
        label = "composerBottomMargin",
    )

    val activeSession = vaultSnapshot.activeSession ?: ChatSession(
        id = "sess_default",
        permissionTemplate = prefs.layout.defaultPermissionTemplate,
    )
    val boundCard = vaultSnapshot.resolveSessionCard(activeSession)
    var pendingSend by remember(activeSession.id, boundCard?.baseUrl) { mutableStateOf<Pair<String, List<MentionOption>>?>(null) }
    var phoneDisclosure by remember { mutableStateOf(false) }
    val endpointLabel = boundCard?.let { ReleasePrivacy.recipient(it.baseUrl) }.orEmpty().ifBlank { tr(R.string.release_no_endpoint) }
    if (phoneDisclosure) PrivacyDialog(
        tr(R.string.release_phone_title), tr(R.string.release_phone_body, endpointLabel),
        onConfirm = { phoneDisclosure = false; MoonflowAccessibilityService.openAccessibilitySettings(context) },
        onDismiss = { phoneDisclosure = false },
    )
    val activeModelId = activeSession.boundModelId.ifBlank { boundCard?.selectedModelId.orEmpty() }
    val customTiersMap = remember(prefs.workspace.customThinkingTiersJson) {
        ThinkingTierCatalog.decodeCustomMap(prefs.workspace.customThinkingTiersJson)
    }
    val activeThinkingProfileKey = remember(boundCard?.provider, activeModelId) {
        ThinkingTierCatalog.profileKeyFor(boundCard?.provider, activeModelId)
    }
    val activeTiers = remember(boundCard?.provider, activeModelId, customTiersMap) {
        ThinkingTierCatalog.resolveTiers(boundCard?.provider, activeModelId, customTiersMap)
    }
    val activeThinkingTier = remember(activeTiers, activeSession.thinkingTierWire, activeSession.thinkingLevel) {
        ThinkingTierCatalog.resolveActiveTier(activeTiers, activeSession.thinkingTierWire, activeSession.thinkingLevel)
    }
    val enabledSkills = remember(vaultSnapshot.skills) { vaultSnapshot.skills.filter { it.enabled } }
    val enabledMcps = remember(vaultSnapshot.mcpServers) { vaultSnapshot.mcpServers.filter { it.enabled } }
    val registeredTools = remember(enabledMcps) { DirectApiHarnessBackend.collectRegisteredTools(enabledMcps) }
    val registeredToolMeta = remember(enabledMcps) {
        buildMap {
            enabledMcps.forEach { srv ->
                srv.discoveredTools.filter { it.name !in srv.disabledTools }.forEach { t ->
                    val wireName = if (srv.isBuiltIn) t.name else "mcp__${srv.id}__${t.name}"
                    put(wireName, t.category to t.description)
                }
            }
        }
    }

    val docsState by docsRepo.state.collectAsStateWithLifecycle()
    val phoneUseConnected by MoonflowAccessibilityService.serviceConnected.collectAsStateWithLifecycle()
    val phoneUseActive by MoonflowAccessibilityService.phoneUseActive.collectAsStateWithLifecycle()

    val contextBreakdown = remember(
        activeSession.messages,
        activeSession.compactedSummary,
        activeSession.attachedAgentDocNames,
        activeModelId,
        enabledSkills,
        enabledMcps,
        docsState.primaryAgentDocName,
        docsState.memoryUpdatedAtMs,
    ) {
        harness.estimateContext(activeSession, activeModelId, enabledSkills, enabledMcps)
    }

    // Collect process-wide background Agent runtime state (survives tab switch & backgrounding!)
    val runtime by AgentExecutionManager.state.collectAsStateWithLifecycle()
    val isStreaming = runtime.isRunning && runtime.sessionId == activeSession.id
    // Strict deduplication guard: never show streaming row once the matching message id is committed
    val showStreamingRow = isStreaming && activeSession.messages.none { it.id == runtime.pendingMessageId }
    val isAnyRunning = runtime.isRunning

    var inputText by remember { mutableStateOf("") }
    var composerFocused by remember { mutableStateOf(false) }
    var selectedMentions by remember(activeSession.id) { mutableStateOf<List<MentionOption>>(emptyList()) }
    var pendingAttachments by remember(activeSession.id) { mutableStateOf<List<ChatAttachment>>(emptyList()) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var importingAttachment by remember { mutableStateOf(false) }
    var manualMentionPickerOpen by remember { mutableStateOf(false) }
    var showThinkingSheet by remember { mutableStateOf(false) }
    var hudExpanded by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showSessionManager by remember { mutableStateOf(false) }
    var showPermissionsSheet by remember { mutableStateOf(false) }
    var editingMetaSession by remember { mutableStateOf<ChatSession?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    fun importAttachmentUris(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            importingAttachment = true
            val added = mutableListOf<ChatAttachment>()
            val errors = mutableListOf<String>()
            val remainingSlots = (6 - pendingAttachments.size).coerceAtLeast(0)
            if (remainingSlots == 0) {
                Toast.makeText(context, localizedRes.getString(R.string.chat_max_attachments_toast), Toast.LENGTH_SHORT).show()
                importingAttachment = false
                return@launch
            }
            for (u in uris.take(remainingSlots)) {
                val res = AttachmentStorage.importFromUri(context, u)
                res.onSuccess { added.add(it) }
                    .onFailure { errors.add(it.message ?: localizedRes.getString(R.string.chat_read_failed)) }
            }
            if (added.isNotEmpty()) {
                pendingAttachments = pendingAttachments + added
                triggerHaptic()
            }
            if (errors.isNotEmpty()) {
                Toast.makeText(context, errors.first(), Toast.LENGTH_LONG).show()
            }
            importingAttachment = false
        }
    }

    val photoAttachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4),
    ) { uris ->
        importAttachmentUris(uris)
    }

    val fileAttachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        importAttachmentUris(uris)
    }

    val mentionCatalog = remember(enabledSkills, docsState.agentDocs) {
        MentionDirectiveParser.buildCatalog(enabledSkills, docsState.agentDocs)
    }
    val trailingMentionQuery = remember(inputText) {
        MentionDirectiveParser.extractTrailingMentionQuery(inputText)
    }
    val showMentionPopup = !activeSession.isReadOnly && (manualMentionPickerOpen || trailingMentionQuery != null)
    val filteredMentions = remember(mentionCatalog, trailingMentionQuery, selectedMentions) {
        val selectedIds = selectedMentions.map { it.id }.toSet()
        MentionDirectiveParser.filterOptions(mentionCatalog, trailingMentionQuery.orEmpty())
            .filter { it.id !in selectedIds }
    }

    // Switching or creating a fresh session immediately disarms any prior aborted turn's Kill Switch state
    LaunchedEffect(activeSession.id) {
        if (!isAnyRunning) {
            MoonflowAccessibilityService.resetForNewTurn(activeSession.id, null)
        }
    }

    val activeErrorBanner = localError ?: runtime.errorBanner

    // Live Android OS permission states (refreshed automatically on resume from System Settings!)
    var hasNotifPerm by remember { mutableStateOf(AppNotificationManager.hasNotificationPermission(context)) }
    var hasGalleryPerm by remember { mutableStateOf(DeviceGalleryManager.hasGalleryPermission(context)) }
    var hasBatteryWhitelist by remember { mutableStateOf(AppNotificationManager.isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = AppNotificationManager.hasNotificationPermission(context)
                hasGalleryPerm = DeviceGalleryManager.hasGalleryPermission(context)
                hasBatteryWhitelist = AppNotificationManager.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    val listState = rememberLazyListState()
    var autoFollowBottom by remember(activeSession.id) { mutableStateOf(true) }

    // Detect genuine finger scroll immediately so users can freely scroll up OR down while Agent streams!
    val userScrollInterceptor = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    autoFollowBottom = false
                }
                return Offset.Zero
            }
        }
    }

    // Re-engage auto-follow once the user scrolls back to the bottom edge
    LaunchedEffect(listState.isScrollInProgress, listState.canScrollForward) {
        if (!listState.isScrollInProgress && !listState.canScrollForward) {
            autoFollowBottom = true
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            listState.canScrollForward
        }
    }

    LaunchedEffect(
        activeSession.messages.size,
        runtime.streamingText.length,
        runtime.streamingThinking.length,
        runtime.streamingTools.size,
        runtime.pendingApproval != null,
        autoFollowBottom,
    ) {
        if (!autoFollowBottom || listState.isScrollInProgress) return@LaunchedEffect
        val bottomIndex = activeSession.messages.size + if (showStreamingRow) 1 else 0
        if (bottomIndex > 0) {
            // Scroll directly to the trailing bottom_anchor item so tall streaming bubbles never yank back up!
            listState.scrollToItem(bottomIndex)
        }
    }

    fun sendPrompt(rawPrompt: String, chips: List<MentionOption> = selectedMentions) {
        autoFollowBottom = true
        val trimmed = rawPrompt.trim()
        val attachmentsToSend = pendingAttachments
        if ((trimmed.isEmpty() && chips.isEmpty() && attachmentsToSend.isEmpty()) || isAnyRunning) return
        val card = boundCard
        if (card == null) {
            localError = localizedRes.getString(R.string.chat_need_key_toast)
            return
        }
        if (!ReleasePrivacy.permitsEndpoint(context, card.baseUrl)) {
            pendingSend = rawPrompt to chips.toList()
            return
        }
        val (resolvedMentions, explicitDirectives) = MentionDirectiveParser.resolveTurnDirectives(
            selectedOptions = chips,
            rawUserText = trimmed,
            enabledSkills = enabledSkills,
            agentDocs = docsState.agentDocs,
        )
        // Ensure chip tags are visibly recorded in the user's message bubble if not already typed inline
        val missingTags = chips.map { it.tag }.filterNot { trimmed.contains(it, ignoreCase = true) }
        val prompt = buildString {
            if (missingTags.isNotEmpty()) {
                append(missingTags.joinToString(" "))
                if (trimmed.isNotEmpty()) append(" ")
            }
            append(trimmed)
        }.trim()
        if (prompt.isEmpty() && attachmentsToSend.isEmpty()) return

        if (resolvedMentions.any { it.requiresAccessibility } && !phoneUseConnected) {
            Toast.makeText(context, localizedRes.getString(R.string.chat_need_a11y_toast), Toast.LENGTH_LONG).show()
        }

        val modelToUse = activeModelId.ifBlank { card.selectedModelId }
        triggerHaptic()
        focusManager.clearFocus()
        localError = null
        AgentExecutionManager.clearError()

        manualMentionPickerOpen = false

        val userMsg = ChatMessage(
            id = "msg_${UUID.randomUUID().toString().take(10)}",
            role = MessageRole.USER,
            content = prompt,
            attachments = attachmentsToSend,
        )
        val fallbackTitle = attachmentsToSend.firstOrNull()?.displayName ?: localizedRes.getString(R.string.chat_attachment_session_title)
        val newTitle = if (activeSession.messages.isEmpty()) prompt.ifBlank { fallbackTitle }.take(24) else activeSession.title
        val sessionBeforeTurn = activeSession.copy(
            boundCardId = activeSession.boundCardId ?: card.id,
            boundModelId = modelToUse,
        )
        val saved = vault.updateSession(activeSession.id) { s ->
            s.copy(
                title = newTitle,
                boundCardId = s.boundCardId ?: card.id,
                boundModelId = modelToUse,
                messages = s.messages + userMsg,
            )
        }

        if (!saved) return
        inputText = ""
        selectedMentions = emptyList()
        pendingAttachments = emptyList()

        AgentExecutionManager.startTurn(
            appContext = context.applicationContext,
            vault = vault,
            harness = harness,
            session = sessionBeforeTurn,
            userText = prompt,
            card = card,
            modelId = modelToUse,
            enabledSkills = enabledSkills,
            enabledMcpServers = enabledMcps,
            explicitDirectives = explicitDirectives,
            userAttachments = attachmentsToSend,
        )
    }

    pendingSend?.let { (text, mentions) ->
        PrivacyDialog(
            tr(R.string.release_recipient_title), tr(R.string.release_recipient_body, endpointLabel),
            onConfirm = {
                pendingSend = null
                boundCard?.let {
                    ReleasePrivacy.allowEndpoint(context, it.baseUrl)
                    sendPrompt(text, mentions)
                }
            },
            onDismiss = { pendingSend = null },
        )
    }

    val surfaceAlpha = if (frosted) 0.78f else 0.94f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        // 1. Minimal SaaS Top Bar (Session Manager | Model Pill | Permissions & Phone Use | Remote)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier.bouncyClickable(pressedScale = 0.92f) { showSessionManager = true },
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = tr(R.string.chat_sessions_title),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .bouncyClickable(pressedScale = 0.97f) { showModelPicker = true },
                shape = CircleShape,
                color = if (identity == ProviderVisualIdentity.OPENAI) {
                    scheme.surfaceContainerLow.copy(alpha = surfaceAlpha)
                } else {
                    scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha)
                },
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.42f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isStreaming) {
                        ProviderThinkingIndicator(size = 18.dp, active = true)
                    } else {
                        ProviderBrandLogo(provider = boundCard?.provider, size = 18.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeModelId.ifBlank { boundCard?.provider?.displayName ?: tr(R.string.chat_setup_key) },
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = if (activeSession.isReadOnly) tr(R.string.chat_readonly_sub) else (boundCard?.label ?: tr(R.string.chat_unbound_key)),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeSession.isReadOnly) scheme.tertiary else scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                text = "· ${activeSession.permissionTemplate.localizedLabel()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Dedicated Permissions, Mounted Agents.md & Phone Use Button
            Surface(
                modifier = Modifier.bouncyClickable(pressedScale = 0.92f) { showPermissionsSheet = true },
                shape = CircleShape,
                color = if (phoneUseActive) Color(0xFF10B981).copy(alpha = 0.22f) else scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                contentColor = if (phoneUseActive) Color(0xFF10B981) else scheme.onSurface,
                border = BorderStroke(
                    1.dp,
                    if (phoneUseConnected) Color(0xFF10B981).copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.4f),
                ),
            ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = tr(R.string.chat_permissions_title),
                        tint = if (phoneUseConnected) Color(0xFF10B981) else scheme.onSurface,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier.bouncyClickable(pressedScale = 0.92f) {
                    CustomTabsHelper.launchThemedCustomTab(
                        context = context,
                        rawUrl = prefs.workspace.remoteWebUrl,
                        colorScheme = scheme,
                        isDarkTheme = isDarkTheme,
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: localizedRes.getString(R.string.chat_open_remote_failed), Toast.LENGTH_SHORT).show()
                    }
                },
                shape = CircleShape,
                color = scheme.primaryContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onPrimaryContainer,
                border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.28f)),
            ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = tr(R.string.acp_open_remote),
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // 2. Compact Telemetry HUD Strip
        if (prefs.layout.showTelemetryHudBar) {
            HarnessTelemetryHud(
                breakdown = contextBreakdown,
                session = activeSession,
                activeCard = boundCard,
                liveUsage = if (isStreaming) runtime.streamingUsage else null,
                expanded = hudExpanded,
                frostedAlpha = surfaceAlpha,
                onToggleExpand = {
                    triggerHaptic()
                    hudExpanded = !hudExpanded
                },
                onCompact = {
                    if (activeSession.messages.size <= 4) {
                        Toast.makeText(context, localizedRes.getString(R.string.chat_compact_not_needed), Toast.LENGTH_SHORT).show()
                    } else {
                        scope.launch {
                            val compacted = harness.compactSessionLocally(activeSession)
                            vault.updateSession(activeSession.id) { compacted }
                            Toast.makeText(context, localizedRes.getString(R.string.chat_compacted_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        // Animated error banner
        AnimatedVisibility(
            visible = activeErrorBanner != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
        ) {
            activeErrorBanner?.let { msg ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = scheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            localError = null
                            AgentExecutionManager.clearError()
                        }) {
                            Text(tr(R.string.action_close), color = scheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        // 3. Conversation Stream (Ghost-free LazyColumn + Subtle Vertical Fading Edge + Scroll-to-Bottom Pill)
        Box(modifier = Modifier.weight(1f)) {
            if (activeSession.messages.isEmpty() && !showStreamingRow) {
                EmptyMoonflowWelcome(
                    boundCard = boundCard,
                    identity = identity,
                    vaultSnapshot = vaultSnapshot,
                    widgetOption = prefs.layout.newSessionWidget,
                    showQuickPrompts = prefs.layout.showQuickPrompts,
                    isDarkTheme = isDarkTheme,
                    surfaceAlpha = surfaceAlpha,
                    onPickPrompt = { sendPrompt(it) },
                    onGoAddKey = onNavigateKeys,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(userScrollInterceptor)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val edgePx = 14.dp.toPx()
                            if (size.height > edgePx * 4f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        (edgePx / size.height) to Color.Black,
                                        (1f - edgePx / size.height) to Color.Black,
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(activeSession.messages, key = { it.id }) { msg ->
                        ChatMessageRow(
                            message = msg,
                            identity = identity,
                            frostedAlpha = surfaceAlpha,
                            onCopy = { txt -> copyText(context, txt, localizedRes.getString(R.string.action_copied)) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = spring(stiffness = 420f),
                                fadeOutSpec = null,
                            ),
                        )
                    }
                    if (showStreamingRow) {
                        item(key = "streaming_turn") {
                            StreamingAssistantRow(
                                text = runtime.streamingText,
                                thinking = runtime.streamingThinking,
                                tools = runtime.streamingTools,
                                pendingApproval = runtime.pendingApproval,
                                identity = identity,
                                frostedAlpha = surfaceAlpha,
                                onCopyCode = { txt -> copyText(context, txt, localizedRes.getString(R.string.action_copied)) },
                                onApprove = { decision ->
                                    triggerHaptic()
                                    if (decision != ToolApprovalDecision.DENY && runtime.pendingApproval?.returnToExternalApp == true) {
                                        activity?.moveTaskToBack(true)
                                    }
                                    AgentExecutionManager.resolveApproval(
                                        context = context,
                                        approvalId = runtime.pendingApproval?.id,
                                        decision = decision,
                                    )
                                },
                            )
                        }
                    }
                    // Anchor at the true bottom of the stream so tall messages always scroll cleanly to their last line
                    item(key = "bottom_anchor") {
                        Spacer(modifier = Modifier.height(1.dp))
                    }
                }

                // Floating spring Scroll-to-Bottom button when reading older history
                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToBottom,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 10.dp),
                    enter = fadeIn(tween(160)) + scaleIn(spring(stiffness = 500f), initialScale = 0.8f),
                    exit = fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.8f),
                ) {
                    Surface(
                        modifier = Modifier.bouncyClickable(pressedScale = 0.90f) {
                            triggerHaptic()
                            autoFollowBottom = true
                            scope.launch {
                                val bottomIdx = activeSession.messages.size + if (showStreamingRow) 1 else 0
                                if (bottomIdx > 0) listState.animateScrollToItem(bottomIdx)
                            }
                        },
                        shape = CircleShape,
                        color = scheme.surfaceContainerHighest.copy(alpha = 0.92f),
                        contentColor = scheme.onSurface,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                        shadowElevation = 4.dp,
                    ) {
                        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = tr(R.string.chat_scroll_bottom), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 4. Read-Only Sub-Session Status Footer OR Provider-faithful Floating Composer
        if (activeSession.isReadOnly) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = composerBottomMargin),
                shape = RoundedCornerShape(22.dp),
                color = scheme.secondaryContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSecondaryContainer,
                border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.3f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.SubdirectoryArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tr(R.string.chat_readonly_sub)} · ${activeSession.subSessionStatus.localizedLabel()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSecondaryContainer,
                        )
                        Text(
                            text = tr(R.string.chat_readonly_sub_banner),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                    }
                    activeSession.parentSessionId?.let { parentId ->
                        FilledTonalButton(
                            onClick = {
                                triggerHaptic()
                                vault.selectSession(parentId)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = CircleShape,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.chat_back_to_parent), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        } else {
            val composerCorner = when (identity) {
                ProviderVisualIdentity.OPENAI -> 28.dp
                ProviderVisualIdentity.ANTHROPIC -> 20.dp
                else -> 26.dp
            }
            val composerShape = RoundedCornerShape(composerCorner)
            val composerBg = when (identity) {
                ProviderVisualIdentity.OPENAI -> scheme.surfaceContainerHigh.copy(alpha = if (frosted) 0.84f else 0.98f)
                ProviderVisualIdentity.ANTHROPIC -> scheme.surfaceContainerLowest.copy(alpha = if (frosted) 0.86f else 0.98f)
                else -> scheme.surfaceContainer.copy(alpha = if (frosted) 0.84f else 0.98f)
            }
            val sendBg = when (identity) {
                ProviderVisualIdentity.ANTHROPIC -> ProviderThemes.ClaudeTerracotta
                else -> scheme.primary
            }
            val sendFg = when (identity) {
                ProviderVisualIdentity.ANTHROPIC -> Color.White
                else -> scheme.onPrimary
            }

            // Floating @ Capability / Skill / Agents.md Autocomplete Menu above composer
            AnimatedVisibility(
                visible = showMentionPopup && filteredMentions.isNotEmpty(),
                enter = fadeIn(tween(150)) + expandVertically(LocalAntigravityMotion.current.sizeSpring),
                exit = fadeOut(tween(110)) + shrinkVertically(LocalAntigravityMotion.current.sizeSpring),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainerHigh.copy(alpha = if (frosted) 0.94f else 0.99f),
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                    tonalElevation = 6.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = tr(R.string.chat_mention_header),
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.primary,
                            )
                            IconButton(
                                onClick = {
                                    manualMentionPickerOpen = false
                                    if (trailingMentionQuery != null) {
                                        inputText = MentionDirectiveParser.stripTrailingMentionToken(inputText)
                                    }
                                },
                                modifier = Modifier.size(22.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = tr(R.string.action_close), tint = scheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                        ) {
                            items(filteredMentions, key = { it.id }) { opt ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable(pressedScale = 0.98f) {
                                            triggerHaptic()
                                            selectedMentions = selectedMentions + opt
                                            if (trailingMentionQuery != null) {
                                                val stripped = MentionDirectiveParser.stripTrailingMentionToken(inputText)
                                                inputText = if (stripped.isNotBlank()) "$stripped " else ""
                                            }
                                            manualMentionPickerOpen = false
                                        },
                                    color = Color.Transparent,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val badgeBg = when (opt.kind) {
                                            MentionKind.CAPABILITY -> scheme.primaryContainer
                                            MentionKind.SKILL -> scheme.secondaryContainer
                                            MentionKind.AGENT_DOC -> scheme.tertiaryContainer
                                        }
                                        val badgeFg = when (opt.kind) {
                                            MentionKind.CAPABILITY -> scheme.onPrimaryContainer
                                            MentionKind.SKILL -> scheme.onSecondaryContainer
                                            MentionKind.AGENT_DOC -> scheme.onTertiaryContainer
                                        }
                                        Surface(shape = CircleShape, color = badgeBg) {
                                            Text(
                                                text = opt.tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeFg,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                maxLines = 1,
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(opt.localizedTitle(), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(opt.localizedSubtitle(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (opt.requiresAccessibility && !phoneUseConnected) {
                                            TextButton(
                                                onClick = { phoneDisclosure = true },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            ) {
                                                Text(tr(R.string.chat_enable_now), style = MaterialTheme.typography.labelSmall, color = scheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = composerBottomMargin)
                    .providerLivingBorder(active = isStreaming, cornerRadius = composerCorner, strokeWidth = 1.6.dp),
                shape = composerShape,
                color = composerBg,
                contentColor = scheme.onSurface,
                border = if (!isStreaming) {
                    BorderStroke(
                        width = if (composerFocused) 1.2.dp else 1.dp,
                        color = if (composerFocused) scheme.primary.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.55f),
                    )
                } else null,
                tonalElevation = if (identity == ProviderVisualIdentity.OPENAI) 0.dp else 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 7.dp),
                ) {
                    // Pending Attachments Preview Strip (Images / PDFs / Text & Code files)
                    if (pendingAttachments.isNotEmpty() || importingAttachment) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 6.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            pendingAttachments.forEach { att ->
                                PendingAttachmentChip(
                                    attachment = att,
                                    onRemove = {
                                        triggerHaptic()
                                        pendingAttachments = pendingAttachments.filterNot { it.id == att.id }
                                    },
                                )
                            }
                            if (importingAttachment) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = scheme.surfaceContainerHighest,
                                ) {
                                    Text(
                                        text = tr(R.string.chat_parsing_attachments),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Active Selected @ Mention Chips
                    if (selectedMentions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 4.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            selectedMentions.forEach { chip ->
                                Surface(
                                    shape = CircleShape,
                                    color = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .bouncyClickable(pressedScale = 0.95f) {
                                                selectedMentions = selectedMentions.filterNot { it.id == chip.id }
                                            }
                                            .padding(start = 9.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(chip.tag, style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer)
                                        Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_remove), modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val fieldTextStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
                            val placeholderText = when {
                                boundCard == null -> tr(R.string.action_add_key)
                                pendingAttachments.isNotEmpty() -> tr(R.string.chat_input_with_attachment)
                                else -> tr(R.string.chat_input_placeholder)
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, top = 6.dp, bottom = 8.dp)
                                    .onFocusChanged { composerFocused = it.isFocused },
                                textStyle = fieldTextStyle,
                                cursorBrush = SolidColor(scheme.primary),
                                maxLines = 5,
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (inputText.isEmpty()) {
                                            Text(
                                                text = placeholderText,
                                                style = fieldTextStyle.copy(
                                                    color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )

                            // Compact bottom-left utility pills: Attachment + @ Capability + Thinking Level
                            Row(
                                modifier = Modifier.padding(bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        triggerHaptic()
                                        showAttachmentSheet = true
                                    },
                                    shape = CircleShape,
                                    color = if (pendingAttachments.isNotEmpty()) {
                                        scheme.primaryContainer
                                    } else {
                                        scheme.surfaceContainerHigh
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AttachFile,
                                            contentDescription = tr(R.string.chat_attach_sheet_title),
                                            tint = if (pendingAttachments.isNotEmpty()) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (pendingAttachments.isNotEmpty()) "${tr(R.string.chat_chip_attach)}·${pendingAttachments.size}" else tr(R.string.chat_chip_attach),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pendingAttachments.isNotEmpty()) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        triggerHaptic()
                                        manualMentionPickerOpen = !manualMentionPickerOpen
                                    },
                                    shape = CircleShape,
                                    color = if (showMentionPopup || selectedMentions.isNotEmpty()) {
                                        scheme.primaryContainer
                                    } else {
                                        scheme.surfaceContainerHigh
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AlternateEmail,
                                            contentDescription = tr(R.string.chat_chip_mention),
                                            tint = if (showMentionPopup || selectedMentions.isNotEmpty()) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = tr(R.string.chat_chip_mention),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (showMentionPopup || selectedMentions.isNotEmpty()) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }

                                val thinkLvl = activeSession.thinkingLevel
                                val thinkAccent = when (thinkLvl) {
                                    ThinkingLevel.OFF, ThinkingLevel.AUTO -> scheme.onSurfaceVariant
                                    ThinkingLevel.LOW -> scheme.primary
                                    ThinkingLevel.MEDIUM -> lerp(scheme.primary, scheme.tertiary, 0.35f)
                                    ThinkingLevel.HIGH -> lerp(scheme.primary, scheme.tertiary, 0.65f)
                                }
                                val thinkBg = when (thinkLvl) {
                                    ThinkingLevel.OFF, ThinkingLevel.AUTO -> scheme.surfaceContainerHigh
                                    ThinkingLevel.LOW -> scheme.primaryContainer.copy(alpha = 0.52f)
                                    ThinkingLevel.MEDIUM -> scheme.primaryContainer.copy(alpha = 0.75f)
                                    ThinkingLevel.HIGH -> scheme.primaryContainer
                                }
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        triggerHaptic()
                                        showThinkingSheet = true
                                    },
                                    shape = CircleShape,
                                    color = thinkBg,
                                    border = when (thinkLvl) {
                                        ThinkingLevel.MEDIUM -> BorderStroke(0.9.dp, scheme.primary.copy(alpha = 0.35f))
                                        ThinkingLevel.HIGH -> BorderStroke(1.1.dp, thinkAccent.copy(alpha = 0.65f))
                                        else -> null
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (thinkLvl == ThinkingLevel.HIGH) Icons.Rounded.AutoAwesome else Icons.Rounded.Psychology,
                                            contentDescription = tr(R.string.chat_thinking_sheet_title),
                                            tint = if (thinkLvl == ThinkingLevel.HIGH) scheme.onPrimaryContainer else thinkAccent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "${tr(R.string.chat_chip_thinking)}·${activeThinkingTier.localizedLabel()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (thinkLvl == ThinkingLevel.HIGH) scheme.onPrimaryContainer else thinkAccent,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = isAnyRunning,
                            transitionSpec = {
                                (scaleIn(spring(stiffness = 550f), initialScale = 0.75f) + fadeIn(tween(130))) togetherWith
                                    (scaleOut(tween(110), targetScale = 0.75f) + fadeOut(tween(110)))
                            },
                            label = "sendStopMorph",
                        ) { running ->
                            if (running) {
                                FilledIconButton(
                                    onClick = {
                                        triggerHaptic()
                                        AgentExecutionManager.stopActiveTurn(
                                            context = context,
                                            interruptReason = localizedRes.getString(R.string.chat_user_stopped_reason),
                                        )
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = scheme.errorContainer,
                                        contentColor = scheme.onErrorContainer,
                                    ),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = tr(R.string.chat_stop), modifier = Modifier.size(19.dp))
                                }
                            } else {
                                FilledIconButton(
                                    onClick = { sendPrompt(inputText) },
                                    enabled = (inputText.isNotBlank() || selectedMentions.isNotEmpty() || pendingAttachments.isNotEmpty()) && boundCard != null && !importingAttachment,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = sendBg,
                                        contentColor = sendFg,
                                    ),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = tr(R.string.chat_send), modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Upload Attachment Chooser Modal Bottom Sheet (Bug 1 Fix: IntrinsicSize.Max + fillMaxHeight for pixel-aligned equal cards!)
    if (showAttachmentSheet) {
        MoonflowBottomSheet(onDismissRequest = { showAttachmentSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.chat_attach_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                Text(
                    text = tr(R.string.chat_attach_sheet_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .bouncyClickable(pressedScale = 0.96f) {
                                triggerHaptic()
                                showAttachmentSheet = false
                                photoAttachmentLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = scheme.onPrimaryContainer,
                        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.25f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(28.dp))
                            Text(
                                text = tr(R.string.chat_attach_photos_title),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr(R.string.chat_attach_photos_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .bouncyClickable(pressedScale = 0.96f) {
                                triggerHaptic()
                                showAttachmentSheet = false
                                fileAttachmentLauncher.launch(arrayOf("*/*"))
                            },
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.secondaryContainer.copy(alpha = 0.78f),
                        contentColor = scheme.onSecondaryContainer,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, contentDescription = null, modifier = Modifier.size(28.dp))
                            Text(
                                text = tr(R.string.chat_attach_files_title),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr(R.string.chat_attach_files_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSecondaryContainer.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Thinking / Reasoning Effort Level V2 Liquid Glass Slider + Thumb Style & Custom Tier Editor
    if (showThinkingSheet) {
        var showTierEditor by remember { mutableStateOf(false) }
        var newTierLabel by remember { mutableStateOf("") }
        var newTierWire by remember { mutableStateOf("") }

        MoonflowBottomSheet(onDismissRequest = { showThinkingSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr(R.string.chat_thinking_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                        Text(
                            text = tr(R.string.chat_thinking_sheet_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                ThinkingLevelSlider(
                    tiers = activeTiers,
                    selectedTier = activeThinkingTier,
                    thumbStyle = prefs.visual.thinkingThumbStyle,
                    onSelectTier = { tier, idx ->
                        val legacy = ThinkingTierCatalog.toLegacyLevel(tier, idx, activeTiers.size)
                        vault.updateSession(activeSession.id) {
                            it.copy(thinkingLevel = legacy, thinkingTierWire = tier.wireValue)
                        }
                    },
                    compact = false,
                )

                // Quick Thumb Body Style Toggle (Lunar Phase vs Solid Orb) + Customize Tiers Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThinkingThumbStyle.entries.forEach { style ->
                        val sel = prefs.visual.thinkingThumbStyle == style
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(pressedScale = 0.95f) {
                                    triggerHaptic()
                                    onUpdateVisual { it.copy(thinkingThumbStyle = style) }
                                },
                            shape = CircleShape,
                            color = if (sel) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                            border = BorderStroke(
                                if (sel) 1.3.dp else 1.dp,
                                if (sel) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (style == ThinkingThumbStyle.LUNAR_PHASE) Icons.Rounded.DarkMode else Icons.Rounded.Circle,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = style.localizedLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.bouncyClickable(pressedScale = 0.95f) {
                            triggerHaptic()
                            showTierEditor = !showTierEditor
                        },
                        shape = CircleShape,
                        color = if (showTierEditor) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (showTierEditor) scheme.onSecondaryContainer else scheme.onSurface,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(
                                text = tr(R.string.thinking_customize_tiers),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Inline Dynamic Tier Customization Panel (Add / Delete / Reset per Model Profile)
                AnimatedVisibility(visible = showTierEditor) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.38f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tr(R.string.thinking_customize_tiers)} (${activeTiers.size}/8)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.onSurface,
                                )
                                TextButton(
                                    onClick = {
                                        triggerHaptic()
                                        val nextMap = customTiersMap.toMutableMap().apply { remove(activeThinkingProfileKey) }
                                        onUpdateWorkspace { it.copy(customThinkingTiersJson = ThinkingTierCatalog.encodeCustomMap(nextMap)) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(R.string.thinking_tier_reset), style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                activeTiers.forEachIndexed { idx, tier ->
                                    Surface(
                                        shape = CircleShape,
                                        color = scheme.surfaceContainerHigh,
                                        border = BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = if (activeTiers.size > 2) 4.dp else 10.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = "${tier.localizedLabel()} (${tier.wireValue})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurface,
                                            )
                                            if (activeTiers.size > 2) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = tr(R.string.action_delete),
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .bouncyClickable {
                                                            triggerHaptic()
                                                            val nextList = activeTiers.toMutableList().apply { removeAt(idx) }
                                                            val nextMap = customTiersMap.toMutableMap().apply { put(activeThinkingProfileKey, nextList) }
                                                            onUpdateWorkspace {
                                                                it.copy(customThinkingTiersJson = ThinkingTierCatalog.encodeCustomMap(nextMap))
                                                            }
                                                        }
                                                        .padding(2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (activeTiers.size < 8) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = newTierLabel,
                                        onValueChange = { newTierLabel = it },
                                        modifier = Modifier.weight(1f),
                                        placeholder = { Text(tr(R.string.thinking_tier_label_hint), style = MaterialTheme.typography.labelSmall) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = MaterialTheme.shapes.medium,
                                    )
                                    OutlinedTextField(
                                        value = newTierWire,
                                        onValueChange = { newTierWire = it },
                                        modifier = Modifier.weight(1.25f),
                                        placeholder = { Text(tr(R.string.thinking_tier_wire_hint), style = MaterialTheme.typography.labelSmall) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = MaterialTheme.shapes.medium,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val lbl = newTierLabel.trim()
                                        val wire = newTierWire.trim().ifBlank { lbl.lowercase() }
                                        if (lbl.isNotEmpty() && activeTiers.size < 8) {
                                            triggerHaptic()
                                            val added = ThinkingTier(
                                                id = "custom_${System.currentTimeMillis() % 100000}",
                                                label = lbl,
                                                wireValue = wire,
                                                description = wire,
                                            )
                                            val nextList = activeTiers + added
                                            val nextMap = customTiersMap.toMutableMap().apply { put(activeThinkingProfileKey, nextList) }
                                            onUpdateWorkspace {
                                                it.copy(customThinkingTiersJson = ThinkingTierCatalog.encodeCustomMap(nextMap))
                                            }
                                            newTierLabel = ""
                                            newTierWire = ""
                                        }
                                    },
                                    enabled = newTierLabel.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(R.string.thinking_add_tier_title), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showThinkingSheet = false },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.action_done))
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Structured Searchable Model Picker Modal Bottom Sheet
    if (showModelPicker) {
        var modelQuery by remember { mutableStateOf("") }
        MoonflowBottomSheet(onDismissRequest = { showModelPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        ProviderBrandLogo(provider = boundCard?.provider, size = 21.dp)
                        Column {
                            Text(
                                text = boundCard?.label ?: tr(R.string.chat_select_model),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            if (boundCard != null) {
                                Text(
                                    text = "${boundCard.availableModels.size} · ${boundCard.keyHint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    TextButton(onClick = {
                        showModelPicker = false
                        onNavigateKeys()
                    }) {
                        Text(tr(R.string.action_manage_keys))
                    }
                }

                // Inline V2 Liquid Glass Thinking Slider right inside Model Picker!
                ThinkingLevelSlider(
                    tiers = activeTiers,
                    selectedTier = activeThinkingTier,
                    thumbStyle = prefs.visual.thinkingThumbStyle,
                    onSelectTier = { tier, idx ->
                        val legacy = ThinkingTierCatalog.toLegacyLevel(tier, idx, activeTiers.size)
                        vault.updateSession(activeSession.id) {
                            it.copy(thinkingLevel = legacy, thinkingTierWire = tier.wireValue)
                        }
                    },
                    compact = true,
                )

                if (boundCard == null) {
                    Button(
                        onClick = {
                            showModelPicker = false
                            onNavigateKeys()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(R.string.action_add_key))
                    }
                } else {
                    if (boundCard.availableModels.size > 5) {
                        OutlinedTextField(
                            value = modelQuery,
                            onValueChange = { modelQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(tr(R.string.chat_search_models)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = CircleShape,
                        )
                    }

                    val filteredModels = remember(boundCard.availableModels, modelQuery) {
                        val q = modelQuery.trim().lowercase()
                        if (q.isEmpty()) boundCard.availableModels
                        else boundCard.availableModels.filter { it.lowercase().contains(q) }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        items(filteredModels, key = { it }) { mId ->
                            val selected = activeModelId == mId
                            val pricing = pricingRepo.lookup(mId)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClickable(pressedScale = 0.98f) {
                                        vault.selectActiveCard(boundCard.id, mId)
                                        vault.updateSession(activeSession.id) { s ->
                                            s.copy(boundCardId = boundCard.id, boundModelId = mId)
                                        }
                                        showModelPicker = false
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f) else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = BorderStroke(
                                    if (selected) 1.2.dp else 1.dp,
                                    if (selected) scheme.primary.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = mId,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (pricing != null) {
                                            Text(
                                                text = tr(
                                                    R.string.chat_model_meta_pricing,
                                                    TokenEstimator.formatCompactCount(pricing.contextWindow),
                                                    pricing.inputPerMillion.toString(),
                                                    pricing.outputPerMillion.toString(),
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) {
                                                    scheme.onPrimaryContainer.copy(alpha = 0.78f)
                                                } else {
                                                    scheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = tr(R.string.chat_selected_cd),
                                            tint = scheme.primary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (vaultSnapshot.apiCards.size > 1) {
                        OutlinedButton(
                            onClick = {
                                showModelPicker = false
                                showSessionManager = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr(R.string.chat_new_session_switch_key))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // SHEET A: Modern Dedicated Session Manager (Search + Groups/Tags + Pinning + Sub-Session Tree + Instant Delete)
    if (showSessionManager) {
        var sessionSearch by remember { mutableStateOf("") }
        var selectedFilter by remember { mutableStateOf("ALL") } // ALL, PINNED, SUB, or group/tag name
        var showQuickCreate by remember { mutableStateOf(false) }
        var newCardId by remember(boundCard?.id) {
            mutableStateOf(boundCard?.id ?: vaultSnapshot.apiCards.firstOrNull()?.id)
        }
        var newPermTemplate by remember(prefs.layout.defaultPermissionTemplate) {
            mutableStateOf(prefs.layout.defaultPermissionTemplate)
        }
        LaunchedEffect(showQuickCreate, prefs.layout.defaultPermissionTemplate) {
            if (showQuickCreate) {
                newPermTemplate = prefs.layout.defaultPermissionTemplate
            }
        }
        var newGroupInput by remember { mutableStateOf("") }

        val dynamicBuckets = remember(vaultSnapshot.sessions) {
            buildSet {
                vaultSnapshot.sessions.forEach { s ->
                    if (s.groupName.isNotBlank()) add(s.groupName)
                    s.tags.filter { it != "子会话" }.forEach { add("#$it") }
                }
            }.toList().sorted()
        }

        val orderedSessions = remember(vaultSnapshot.sessions, sessionSearch, selectedFilter) {
            val q = sessionSearch.trim().lowercase()
            val all = vaultSnapshot.sessions
            val matching = all.filter { s ->
                val filterOk = when {
                    selectedFilter == "ALL" -> true
                    selectedFilter == "PINNED" -> s.isPinned
                    selectedFilter == "SUB" -> s.isSubSession
                    selectedFilter.startsWith("#") -> {
                        val tagTarget = selectedFilter.removePrefix("#")
                        s.tags.any { it.equals(tagTarget, ignoreCase = true) }
                    }
                    else -> s.groupName.equals(selectedFilter, ignoreCase = true)
                }
                val qOk = q.isEmpty() ||
                    s.title.lowercase().contains(q) ||
                    s.groupName.lowercase().contains(q) ||
                    s.tags.any { it.lowercase().contains(q) }
                filterOk && qOk
            }
            // Keep pinned first; place child sub-sessions right under their parent when in ALL view
            if (selectedFilter == "SUB") {
                matching.sortedByDescending { it.updatedAtMs }
            } else {
                val parents = matching.filterNot { it.isSubSession }
                    .sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAtMs })
                val childrenByParent = matching.filter { it.isSubSession }.groupBy { it.parentSessionId }
                val out = mutableListOf<ChatSession>()
                val usedChildIds = mutableSetOf<String>()
                parents.forEach { p ->
                    out.add(p)
                    childrenByParent[p.id]?.sortedByDescending { it.updatedAtMs }?.forEach { c ->
                        out.add(c)
                        usedChildIds.add(c.id)
                    }
                }
                matching.filter { it.isSubSession && it.id !in usedChildIds }.forEach { out.add(it) }
                out
            }
        }

        MoonflowBottomSheet(onDismissRequest = { showSessionManager = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header: Title + Compact "+ New" trigger
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr(R.string.session_mgr_title, vaultSnapshot.sessions.size),
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                    )
                    Button(
                        onClick = {
                            triggerHaptic()
                            showQuickCreate = !showQuickCreate
                        },
                        enabled = !isAnyRunning,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        shape = CircleShape,
                    ) {
                        Icon(if (showQuickCreate) Icons.Rounded.Close else Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr(if (showQuickCreate) R.string.session_collapse else R.string.chat_new_session), style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Collapsible Inline New Session Creator (keeps session list visible on first screen!)
                AnimatedVisibility(visible = showQuickCreate) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainer,
                        contentColor = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (vaultSnapshot.apiCards.isEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        showSessionManager = false
                                        onNavigateKeys()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(tr(R.string.session_add_key_first))
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    vaultSnapshot.apiCards.forEach { card ->
                                        val sel = card.id == newCardId
                                        Surface(
                                            modifier = Modifier.bouncyClickable(pressedScale = 0.95f) { newCardId = card.id },
                                            shape = CircleShape,
                                            color = if (sel) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                            contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                ProviderBrandLogo(
                                                    provider = card.provider,
                                                    size = 14.dp,
                                                    openAiTint = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                                )
                                                Text(card.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PermissionTemplate.entries.forEach { tmpl ->
                                    val sel = newPermTemplate == tmpl
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .bouncyClickable(pressedScale = 0.95f) { newPermTemplate = tmpl },
                                        shape = MaterialTheme.shapes.medium,
                                        color = if (sel) scheme.primary else scheme.surfaceContainerLow,
                                        contentColor = if (sel) scheme.onPrimary else scheme.onSurface,
                                    ) {
                                        Text(
                                            text = tmpl.localizedLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (sel) scheme.onPrimary else scheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = newGroupInput,
                                    onValueChange = { newGroupInput = it },
                                    placeholder = { Text(tr(R.string.session_group_hint), style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                    shape = MaterialTheme.shapes.medium,
                                )
                                Button(
                                    onClick = {
                                        if (!isAnyRunning) {
                                            triggerHaptic()
                                            val chosen = vaultSnapshot.apiCards.firstOrNull { it.id == newCardId }
                                            vault.createNewSession(
                                                boundCardId = chosen?.id,
                                                boundModelId = chosen?.selectedModelId,
                                                permissionTemplate = newPermTemplate,
                                                groupName = newGroupInput,
                                            ) ?: return@Button
                                            showSessionManager = false
                                        }
                                    },
                                    enabled = !isAnyRunning,
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Text(tr(R.string.session_create))
                                }
                            }
                        }
                    }
                }

                // Search bar + Group/Tag Filter Chips
                OutlinedTextField(
                    value = sessionSearch,
                    onValueChange = { sessionSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr(R.string.session_search_hint), style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    trailingIcon = {
                        if (sessionSearch.isNotEmpty()) {
                            IconButton(onClick = { sessionSearch = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_clear), modifier = Modifier.size(15.dp))
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = MaterialTheme.shapes.medium,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val fixedChips = listOf(
                        "ALL" to tr(R.string.session_filter_all),
                        "PINNED" to tr(R.string.session_filter_pinned),
                        "SUB" to tr(R.string.session_filter_sub),
                    )
                    (fixedChips + dynamicBuckets.map { it to it }).forEach { (key, label) ->
                        val sel = selectedFilter == key
                        Surface(
                            modifier = Modifier.bouncyClickable(pressedScale = 0.94f) { selectedFilter = key },
                            shape = CircleShape,
                            color = if (sel) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Immediately Visible Scrollable Session List (Zero scrolling past permissions to delete!)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (orderedSessions.isEmpty()) {
                        item {
                            Text(
                                text = tr(R.string.session_empty_filtered),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 20.dp),
                            )
                        }
                    } else {
                        items(orderedSessions, key = { it.id }) { sess ->
                            val selected = sess.id == activeSession.id
                            val sessCard = vaultSnapshot.resolveSessionCard(sess)
                            val indentStart = if (sess.isSubSession && selectedFilter != "SUB") 16.dp else 0.dp
                            val displayTitle = if (sess.title == "新会话" || sess.title == "New Chat") {
                                tr(R.string.chat_new_session)
                            } else {
                                sess.title
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = indentStart)
                                    .bouncyClickable(pressedScale = 0.98f) {
                                        vault.selectSession(sess.id)
                                        showSessionManager = false
                                    },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f)
                                else scheme.surfaceContainerLow,
                                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                border = if (sess.isPinned && !selected) {
                                    BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f))
                                } else null,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (sess.isSubSession) {
                                        Icon(
                                            Icons.Rounded.SubdirectoryArrowRight,
                                            contentDescription = null,
                                            tint = if (selected) scheme.onPrimaryContainer else scheme.tertiary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        ProviderBrandLogo(
                                            provider = sessCard?.provider,
                                            size = 18.dp,
                                            openAiTint = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (sess.isReadOnly) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = scheme.tertiaryContainer,
                                                    contentColor = scheme.onTertiaryContainer,
                                                ) {
                                                    Text(
                                                        text = sess.subSessionStatus.localizedLabel(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                        val defaultCardLabel = tr(R.string.session_default_card)
                                        val metaChips = buildList {
                                            if (sess.groupName.isNotBlank()) add(sess.groupName)
                                            sess.tags.filter { it != "子会话" }.take(2).forEach { add("#$it") }
                                            add(sessCard?.label ?: defaultCardLabel)
                                            add("$${String.format("%.4f", sess.totalCostUsd)}")
                                        }.joinToString(" · ")
                                        Text(
                                            text = metaChips,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) {
                                                scheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                scheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!sess.isSubSession) {
                                        IconButton(
                                            onClick = {
                                                triggerHaptic()
                                                vault.togglePinSession(sess.id)
                                            },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.PushPin,
                                                contentDescription = tr(R.string.action_pin),
                                                tint = if (sess.isPinned) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                triggerHaptic()
                                                editingMetaSession = sess
                                            },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Label,
                                                contentDescription = tr(R.string.session_meta_cd),
                                                tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            triggerHaptic()
                                            vault.deleteSession(sess.id, prefs.layout.defaultPermissionTemplate)
                                        },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = tr(R.string.action_delete),
                                            tint = if (selected) scheme.onPrimaryContainer else scheme.error.copy(alpha = 0.85f),
                                            modifier = Modifier.size(17.dp),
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

    // Session Rename / Group / Tags Editor Dialog
    editingMetaSession?.let { target ->
        var titleDraft by remember(target.id) { mutableStateOf(target.title) }
        var groupDraft by remember(target.id) { mutableStateOf(target.groupName) }
        var tagsDraft by remember(target.id) { mutableStateOf(target.tags.filter { it != "子会话" }.joinToString(", ")) }

        AlertDialog(
            onDismissRequest = { editingMetaSession = null },
            title = { Text(tr(R.string.session_edit_meta_title), style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text(tr(R.string.session_field_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = groupDraft,
                        onValueChange = { groupDraft = it },
                        label = { Text(tr(R.string.session_field_group)) },
                        placeholder = { Text(tr(R.string.session_group_examples)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val groupPresets = listOf(
                            tr(R.string.session_group_work),
                            tr(R.string.session_group_dev),
                            tr(R.string.session_group_research),
                            tr(R.string.session_group_life),
                        )
                        groupPresets.forEach { preset ->
                            Surface(
                                modifier = Modifier.bouncyClickable(pressedScale = 0.94f) { groupDraft = preset },
                                shape = CircleShape,
                                color = if (groupDraft == preset) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                contentColor = if (groupDraft == preset) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            ) {
                                Text(preset, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = tagsDraft,
                        onValueChange = { tagsDraft = it },
                        label = { Text(tr(R.string.session_field_tags)) },
                        placeholder = { Text(tr(R.string.session_tags_examples)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vault.renameSession(target.id, titleDraft)
                        val parsedTags = tagsDraft.split(",", "，", " ").map { it.trim() }.filter { it.isNotEmpty() }
                        vault.setSessionGroupAndTags(target.id, groupDraft, parsedTags)
                        editingMetaSession = null
                    },
                ) { Text(tr(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingMetaSession = null }) { Text(tr(R.string.action_cancel)) }
            },
        )
    }

    // SHEET B: Dedicated Current Session Permissions, Mounted Agents.md & Android System Permissions (incl. Phone Use)
    if (showPermissionsSheet) {
        var showGranularTools by remember { mutableStateOf(false) }

        MoonflowBottomSheet(onDismissRequest = { showPermissionsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr(R.string.perm_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)

                // A. Current Session Granular Permission Matrix
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
                                Text(tr(R.string.perm_current_session), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            }
                            Text(
                                text = activeSession.permissionTemplate.localizedSummary(),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PermissionTemplate.entries.forEach { tmpl ->
                                val sel = activeSession.permissionTemplate == tmpl
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.95f) {
                                            vault.updateSession(activeSession.id) { it.copy(permissionTemplate = tmpl) }
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (sel) scheme.secondaryContainer else scheme.surfaceContainerLow,
                                    contentColor = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                                    border = BorderStroke(
                                        if (sel) 1.3.dp else 0.8.dp,
                                        if (sel) scheme.secondary else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                ) {
                                    Text(
                                        text = tmpl.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    )
                                }
                            }
                        }

                        // Explicit always-visible Global Default Permission Template for all New Conversations
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr(R.string.perm_default_new_chat),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                                Text(
                                    text = prefs.layout.defaultPermissionTemplate.localizedLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.primary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PermissionTemplate.entries.forEach { tmpl ->
                                    val isDefault = prefs.layout.defaultPermissionTemplate == tmpl
                                    val tmplLabel = tmpl.localizedLabel()
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .bouncyClickable(pressedScale = 0.95f) {
                                                triggerHaptic()
                                                com.antigravity.companion.data.AppSettingsRepository
                                                    .writeDefaultPermissionTemplateMirror(context, tmpl)
                                                onUpdateLayout { it.copy(defaultPermissionTemplate = tmpl) }
                                                vault.syncEmptySessionsPermission(tmpl)
                                                Toast.makeText(context, localizedRes.getString(R.string.perm_default_updated_toast, tmplLabel), Toast.LENGTH_SHORT).show()
                                            },
                                        shape = CircleShape,
                                        color = if (isDefault) scheme.primaryContainer else scheme.surfaceContainerLow,
                                        contentColor = if (isDefault) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        border = BorderStroke(
                                            if (isDefault) 1.2.dp else 0.8.dp,
                                            if (isDefault) scheme.primary else scheme.outlineVariant.copy(alpha = 0.32f),
                                        ),
                                    ) {
                                        Text(
                                            text = tmplLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDefault) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                        )
                                    }
                                }
                            }
                        }

                        val arrowRot by animateFloatAsState(if (showGranularTools) 180f else 0f, label = "granularArrow")
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.99f) { showGranularTools = !showGranularTools },
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tr(R.string.perm_granular_header, registeredTools.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurface,
                                )
                                Icon(
                                    Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer { rotationZ = arrowRot },
                                )
                            }
                        }

                        AnimatedVisibility(visible = showGranularTools) {
                            var permToolQuery by remember { mutableStateOf("") }
                            var permCategory by remember { mutableStateOf(ToolCategory.ALL) }
                            val filteredSessionTools = remember(registeredTools, registeredToolMeta, permToolQuery, permCategory) {
                                val q = permToolQuery.trim().lowercase()
                                registeredTools.filter { tool ->
                                    val (cat, desc) = registeredToolMeta[tool.name] ?: (ToolCategory.PLUGIN to tool.description)
                                    val catOk = permCategory == ToolCategory.ALL || cat == permCategory
                                    val qOk = q.isEmpty() ||
                                        tool.name.lowercase().contains(q) ||
                                        desc.lowercase().contains(q) ||
                                        cat.label.lowercase().contains(q)
                                    catOk && qOk
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = permToolQuery,
                                    onValueChange = { permToolQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text(tr(R.string.perm_tool_search_hint), style = MaterialTheme.typography.labelMedium) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    trailingIcon = {
                                        if (permToolQuery.isNotEmpty()) {
                                            IconButton(onClick = { permToolQuery = "" }, modifier = Modifier.size(26.dp)) {
                                                Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_clear), modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium,
                                    shape = MaterialTheme.shapes.medium,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ToolCategory.entries.forEach { cat ->
                                        val selected = permCategory == cat
                                        Surface(
                                            modifier = Modifier.bouncyClickable(pressedScale = 0.94f) { permCategory = cat },
                                            shape = CircleShape,
                                            color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                            contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        ) {
                                            Text(
                                                text = cat.localizedLabel(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                                if (filteredSessionTools.isEmpty()) {
                                    Text(
                                        text = tr(R.string.perm_tool_empty),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 6.dp),
                                    )
                                } else {
                                    filteredSessionTools.forEach { tool ->
                                        val currentRule = activeSession.toolPermissionOverrides[tool.name]
                                            ?: ToolPermissionOverride.INHERIT
                                        val (toolCat, rawToolDesc) = registeredToolMeta[tool.name] ?: (ToolCategory.PLUGIN to tool.description)
                                        val toolDesc = localizedToolDescription(tool.name, rawToolDesc)
                                        Surface(
                                            shape = MaterialTheme.shapes.medium,
                                            color = scheme.surfaceContainerLow,
                                            contentColor = scheme.onSurface,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = tool.name,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = scheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = scheme.surfaceContainerHigh,
                                                        contentColor = scheme.onSurfaceVariant,
                                                    ) {
                                                        Text(
                                                            text = toolCat.localizedLabel(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = scheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                        )
                                                    }
                                                }
                                                if (toolDesc.isNotBlank()) {
                                                    Text(
                                                        text = toolDesc,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    ToolPermissionOverride.entries.forEach { rule ->
                                                        val sel = currentRule == rule
                                                        val chipBg = when {
                                                            !sel -> scheme.surfaceContainerHigh
                                                            rule == ToolPermissionOverride.DENY -> scheme.errorContainer
                                                            rule == ToolPermissionOverride.ALLOW -> Color(0xFF10B981).copy(alpha = 0.22f)
                                                            else -> scheme.primaryContainer
                                                        }
                                                        val chipFg = when {
                                                            !sel -> scheme.onSurfaceVariant
                                                            rule == ToolPermissionOverride.DENY -> scheme.onErrorContainer
                                                            rule == ToolPermissionOverride.ALLOW -> Color(0xFF059669)
                                                            else -> scheme.onPrimaryContainer
                                                        }
                                                        Surface(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .bouncyClickable(pressedScale = 0.94f) {
                                                                    triggerHaptic()
                                                                    vault.setSessionToolPermission(activeSession.id, tool.name, rule)
                                                                },
                                                            shape = CircleShape,
                                                            color = chipBg,
                                                            contentColor = chipFg,
                                                        ) {
                                                            Text(
                                                                text = rule.localizedLabel(),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = chipFg,
                                                                textAlign = TextAlign.Center,
                                                                maxLines = 1,
                                                                modifier = Modifier.padding(vertical = 5.dp),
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
                    }
                }

                // B. Session Mounted Agents.md Selector
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
                            Text(tr(R.string.perm_mounted_agents), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            docsState.agentDocs.forEach { doc ->
                                val isMounted = doc.isPrimary || doc.name in activeSession.attachedAgentDocNames
                                Surface(
                                    modifier = Modifier.bouncyClickable(pressedScale = 0.94f) {
                                        if (!doc.isPrimary) {
                                            triggerHaptic()
                                            val cur = activeSession.attachedAgentDocNames.toMutableList()
                                            if (doc.name in cur) cur.remove(doc.name) else cur.add(doc.name)
                                            vault.setSessionAttachedAgentDocs(activeSession.id, cur)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (isMounted) scheme.primaryContainer else scheme.surfaceContainerHigh,
                                    contentColor = if (isMounted) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                ) {
                                    Text(
                                        text = if (doc.isPrimary) tr(R.string.perm_primary_suffix, doc.name) else doc.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMounted) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // C. Android System Permissions (Notification, Gallery, Phone Use Accessibility, Battery)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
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
                            Text(tr(R.string.perm_system_section), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            TextButton(
                                onClick = { AppNotificationManager.openAppDetailsSettings(context) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr(R.string.perm_system_settings), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // 1) Phone Use Accessibility Service Row
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.98f) {
                                    phoneDisclosure = true
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.AccessibilityNew,
                                    contentDescription = null,
                                    tint = if (phoneUseConnected) Color(0xFF10B981) else scheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.perm_phone_use_title), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text(
                                        text = tr(if (phoneUseConnected) R.string.perm_phone_use_on else R.string.perm_phone_use_off),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }

                        // 2) Notification Permission Row
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.98f) {
                                    if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        AppNotificationManager.openNotificationSettings(context)
                                    }
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (hasNotifPerm) Color(0xFF10B981) else scheme.error,
                                    modifier = Modifier.size(19.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.perm_notif_title), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text(
                                        text = tr(if (hasNotifPerm) R.string.perm_notif_on else R.string.perm_notif_off),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        triggerHaptic()
                                        AppNotificationManager.showTaskNotification(
                                            context = context,
                                            title = localizedRes.getString(R.string.perm_notif_test_title),
                                            body = localizedRes.getString(R.string.perm_notif_test_body),
                                        ).onSuccess {
                                            Toast.makeText(context, localizedRes.getString(R.string.perm_notif_test_sent), Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, err.message ?: localizedRes.getString(R.string.perm_notif_need_perm), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp),
                                ) {
                                    Text(tr(R.string.perm_notif_test_btn), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        // 3) Gallery Photos & Videos Permission Row
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.98f) {
                                    if (!hasGalleryPerm) {
                                        galleryPermLauncher.launch(DeviceGalleryManager.requiredGalleryPermissions())
                                    } else {
                                        AppNotificationManager.openAppDetailsSettings(context)
                                    }
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = if (hasGalleryPerm) Color(0xFF10B981) else scheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.perm_gallery_title), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text(
                                        text = tr(if (hasGalleryPerm) R.string.perm_gallery_on else R.string.perm_gallery_off),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }

                        // 4) Background Battery Optimization Whitelist Row
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.98f) {
                                    AppNotificationManager.openBatteryOptimizationSettings(context)
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = if (hasBatteryWhitelist) Color(0xFF10B981) else scheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.perm_battery_title), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text(
                                        text = tr(if (hasBatteryWhitelist) R.string.perm_battery_on else R.string.perm_battery_off),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun HarnessTelemetryHud(
    breakdown: ContextBreakdown,
    session: ChatSession,
    activeCard: ApiKeyCard?,
    liveUsage: TurnUsageStats?,
    expanded: Boolean,
    frostedAlpha: Float,
    onToggleExpand: () -> Unit,
    onCompact: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current

    val cachePct = ((liveUsage?.cacheHitRate ?: session.sessionCacheHitRate) * 100f).roundToInt()
    val liveCost = session.totalCostUsd + (liveUsage?.costUsd ?: 0.0)
    val ctxPct = (breakdown.usageRatio * 100f).roundToInt()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .animateContentSize(motion.sizeSpring)
            .bouncyClickable(pressedScale = 0.99f, onClick = onToggleExpand),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer.copy(alpha = frostedAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.32f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HudMetricChip(
                        label = tr(R.string.chat_ctx),
                        value = "${TokenEstimator.formatCompactCount(breakdown.usedTokens)} ($ctxPct%)",
                        tint = if (ctxPct >= 80) scheme.error else scheme.primary,
                    )
                    HudMetricChip(
                        label = tr(R.string.chat_cache),
                        value = "$cachePct%",
                        tint = scheme.tertiary,
                    )
                    HudMetricChip(
                        label = tr(R.string.chat_cost),
                        value = "$${String.format("%.4f", liveCost)}",
                        tint = scheme.secondary,
                    )
                }
                val chevronDeg by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "hud_chevron",
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronDeg },
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180)) + expandVertically(motion.sizeSpring),
                exit = fadeOut(tween(120)) + shrinkVertically(motion.sizeSpring),
            ) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    val segSystem = Color(0xFF6366F1)
                    val segSkills = Color(0xFF10B981)
                    val segMcp = Color(0xFFF59E0B)
                    val segHistory = scheme.primary
                    val segTools = Color(0xFFEC4899)
                    val denom = breakdown.usedTokens.coerceAtLeast(1).toFloat()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHighest),
                    ) {
                        listOf(
                            breakdown.systemTokens to segSystem,
                            breakdown.skillsTokens to segSkills,
                            breakdown.mcpSchemaTokens to segMcp,
                            breakdown.historyTokens to segHistory,
                            breakdown.toolOutputTokens to segTools,
                        ).forEach { (tok, col) ->
                            val weight = (tok / denom).coerceAtLeast(0f)
                            if (weight > 0.005f) {
                                Box(modifier = Modifier.weight(weight).fillMaxHeight().background(col))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LegendDot(segSystem, tr(R.string.chat_hud_sys, TokenEstimator.formatCompactCount(breakdown.systemTokens)))
                        LegendDot(segSkills, "Skill ${TokenEstimator.formatCompactCount(breakdown.skillsTokens)}")
                        LegendDot(segMcp, "MCP ${TokenEstimator.formatCompactCount(breakdown.mcpSchemaTokens)}")
                        LegendDot(segHistory, tr(R.string.chat_hud_chat, TokenEstimator.formatCompactCount(breakdown.historyTokens)))
                        LegendDot(segTools, tr(R.string.chat_hud_tools, TokenEstimator.formatCompactCount(breakdown.toolOutputTokens)))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val budgetInfo = activeCard?.budgetLimitUsd?.let { lim ->
                            tr(R.string.chat_hud_budget, String.format("%.3f", activeCard.spentUsd), String.format("%.2f", lim))
                        } ?: tr(R.string.chat_hud_window, TokenEstimator.formatCompactCount(breakdown.contextWindow))
                        Text(budgetInfo, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        TextButton(
                            onClick = onCompact,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("/compact", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMetricChip(label: String, value: String, tint: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tint))
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyMoonflowWelcome(
    boundCard: ApiKeyCard?,
    identity: ProviderVisualIdentity,
    vaultSnapshot: VaultSnapshot,
    widgetOption: NewSessionWidgetOption,
    showQuickPrompts: Boolean,
    isDarkTheme: Boolean,
    surfaceAlpha: Float,
    onPickPrompt: (String) -> Unit,
    onGoAddKey: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (boundCard != null) {
            ProviderBrandLogo(provider = boundCard.provider, size = 40.dp)
        } else {
            MoonflowBadgeMark(size = 44.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = when (identity) {
                ProviderVisualIdentity.OPENAI -> tr(R.string.chat_welcome_openai)
                ProviderVisualIdentity.ANTHROPIC -> tr(R.string.chat_welcome_anthropic)
                ProviderVisualIdentity.GEMINI -> tr(R.string.chat_welcome_default)
                ProviderVisualIdentity.DEEPSEEK -> tr(R.string.chat_welcome_deepseek)
                ProviderVisualIdentity.CUSTOM -> tr(R.string.chat_welcome_default)
            },
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground,
        )
        Spacer(Modifier.height(16.dp))

        when (widgetOption) {
            NewSessionWidgetOption.GITHUB_HEATMAP -> {
                val grid = remember(vaultSnapshot.usageRecords) {
                    UsageAnalytics.buildGithubHeatmap(vaultSnapshot.usageRecords, weeks = 16)
                }
                GithubHeatmapCard(
                    grid = grid,
                    isDarkTheme = isDarkTheme,
                    compact = true,
                    surfaceAlpha = surfaceAlpha,
                )
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.TODAY_SUMMARY -> {
                val summary = remember(vaultSnapshot.usageRecords) {
                    UsageAnalytics.summarizeToday(vaultSnapshot.usageRecords)
                }
                TodaySummaryCard(summary = summary, surfaceAlpha = surfaceAlpha)
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.MINI_TREND -> {
                val series = remember(vaultSnapshot.usageRecords) {
                    UsageAnalytics.aggregateSeries(vaultSnapshot.usageRecords, StatsTimeRange.DAY_14)
                }
                MiniSevenDayTrendCard(buckets = series, surfaceAlpha = surfaceAlpha)
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.NONE -> Unit
        }

        if (boundCard == null) {
            Button(
                onClick = onGoAddKey,
                shape = MaterialTheme.shapes.large,
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr(R.string.action_add_key))
            }
        } else if (showQuickPrompts) {
            val prompts = listOf(
                tr(R.string.chat_quick_prompt_1),
                tr(R.string.chat_quick_prompt_2),
                tr(R.string.chat_quick_prompt_3),
                tr(R.string.chat_quick_prompt_4),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                prompts.forEach { p ->
                    Surface(
                        modifier = Modifier.bouncyClickable(pressedScale = 0.96f) {
                            onPickPrompt(p)
                        },
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                        contentColor = scheme.onSurface,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = p,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: ChatAttachment,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (attachment.kind == ChatAttachmentKind.IMAGE) {
        val thumb = remember(attachment.localPath) {
            AttachmentStorage.loadThumbnail(attachment.localPath, maxEdge = 160)
        }
        Box(modifier = Modifier.size(56.dp)) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp, end = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = scheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = attachment.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .bouncyClickable(pressedScale = 0.86f, onClick = onRemove),
                shape = CircleShape,
                color = scheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_remove_image), tint = scheme.onSurface, modifier = Modifier.size(12.dp))
                }
            }
        }
    } else {
        val isPdf = attachment.kind == ChatAttachmentKind.PDF
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier.padding(start = 9.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.width(126.dp)) {
                    Text(
                        text = attachment.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isPdf && attachment.pageImagePaths.isNotEmpty()) {
                            val count = attachment.pageImagePaths.size
                            localizedQuantity(R.plurals.chat_pages_count, count, AttachmentStorage.formatSize(attachment.sizeBytes), count)
                        } else {
                            AttachmentStorage.formatSize(attachment.sizeBytes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSecondaryContainer.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .bouncyClickable(pressedScale = 0.88f, onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = tr(R.string.chat_remove_file), modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

@Composable
private fun MessageAttachmentsStrip(
    attachments: List<ChatAttachment>,
    contentTint: Color,
) {
    val scheme = MaterialTheme.colorScheme
    val imageAtts = attachments.filter { it.kind == ChatAttachmentKind.IMAGE }
    val fileAtts = attachments.filter { it.kind != ChatAttachmentKind.IMAGE }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (imageAtts.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                imageAtts.forEach { img ->
                    val bmp = remember(img.localPath) {
                        AttachmentStorage.loadThumbnail(img.localPath, maxEdge = 320)
                    }
                    Surface(
                        modifier = Modifier.size(104.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = img.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (fileAtts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                fileAtts.forEach { file ->
                    val isPdf = file.kind == ChatAttachmentKind.PDF
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, contentTint.copy(alpha = 0.16f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = contentTint,
                                modifier = Modifier.size(17.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val kindLabel = file.kind.localizedLabel()
                                val parsedPagesSuffix = if (isPdf && file.pageImagePaths.isNotEmpty()) {
                                    val count = file.pageImagePaths.size
                                    " · " + localizedQuantity(R.plurals.chat_parsed_pages, count, count)
                                } else ""
                                Text(
                                    text = "$kindLabel · ${AttachmentStorage.formatSize(file.sizeBytes)}$parsedPagesSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentTint.copy(alpha = 0.72f),
                                    maxLines = 1,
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
private fun ChatMessageRow(
    message: ChatMessage,
    identity: ProviderVisualIdentity,
    frostedAlpha: Float,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val framelessAssistant = identity == ProviderVisualIdentity.OPENAI || identity == ProviderVisualIdentity.ANTHROPIC

    if (message.role == MessageRole.USER) {
        val userBubbleColor = when (identity) {
            ProviderVisualIdentity.OPENAI -> scheme.surfaceContainerHigh.copy(alpha = frostedAlpha)
            ProviderVisualIdentity.ANTHROPIC -> scheme.secondaryContainer.copy(alpha = frostedAlpha)
            else -> scheme.primaryContainer.copy(alpha = frostedAlpha)
        }
        val userTextColor = when (identity) {
            ProviderVisualIdentity.OPENAI -> scheme.onSurface
            ProviderVisualIdentity.ANTHROPIC -> scheme.onSecondaryContainer
            else -> scheme.onPrimaryContainer
        }
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = userBubbleColor,
                contentColor = userTextColor,
                modifier = Modifier.fillMaxWidth(0.84f),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (message.attachments.isNotEmpty()) {
                        MessageAttachmentsStrip(
                            attachments = message.attachments,
                            contentTint = userTextColor,
                        )
                    }
                    if (message.content.isNotBlank()) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = userTextColor,
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (message.thinking.isNotBlank()) {
            CollapsibleThinkingCard(
                thinking = message.thinking,
                isRunning = false,
                identity = identity,
                frostedAlpha = frostedAlpha,
            )
        }
        message.toolCalls.forEach { tc ->
            ToolCallCapsuleCard(record = tc, frostedAlpha = frostedAlpha)
        }
        if (message.content.isNotBlank()) {
            if (framelessAssistant) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        ProviderBrandLogo(provider = message.provider, size = 18.dp)
                        Text(
                            text = message.modelId ?: message.provider?.displayName ?: "Moonswell",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    RichMarkdownView(text = message.content, onCopyCode = onCopy)
                    MessageMetaFooter(message = message, onCopy = { onCopy(message.content) })
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainerLow.copy(alpha = frostedAlpha),
                    contentColor = scheme.onSurface,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            ProviderBrandLogo(provider = message.provider, size = 17.dp)
                            Text(
                                text = message.modelId ?: "Gemini",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        RichMarkdownView(text = message.content, onCopyCode = onCopy)
                        MessageMetaFooter(message = message, onCopy = { onCopy(message.content) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageMetaFooter(
    message: ChatMessage,
    onCopy: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val u = message.usage
        val cacheBadge = if (u != null && u.cacheReadTokens > 0) {
            tr(R.string.chat_cache_hit_badge, (u.cacheHitRate * 100).roundToInt())
        } else ""
        val meta = buildString {
            if (u != null) {
                append("${TokenEstimator.formatCompactCount(u.totalInputTokens)}→${TokenEstimator.formatCompactCount(u.outputTokens)}")
                append(cacheBadge)
                append(" · $${String.format("%.4f", u.costUsd)}")
            }
        }
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
            Icon(
                Icons.Rounded.ContentCopy,
                contentDescription = tr(R.string.action_copy),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun StreamingAssistantRow(
    text: String,
    thinking: String,
    tools: List<ToolCallRecord>,
    pendingApproval: PendingToolApproval?,
    identity: ProviderVisualIdentity,
    frostedAlpha: Float,
    onCopyCode: (String) -> Unit,
    onApprove: (ToolApprovalDecision) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (thinking.isNotBlank()) {
            CollapsibleThinkingCard(
                thinking = thinking,
                isRunning = text.isBlank(),
                identity = identity,
                frostedAlpha = frostedAlpha,
            )
        }
        tools.forEach { tc ->
            ToolCallCapsuleCard(record = tc, frostedAlpha = frostedAlpha)
        }

        AnimatedVisibility(
            visible = pendingApproval != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
        ) {
            pendingApproval?.let { pa ->
                ToolApprovalGateCard(
                    record = pa.record,
                    recipient = pa.recipient,
                    onDecision = onApprove,
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (identity == ProviderVisualIdentity.OPENAI || identity == ProviderVisualIdentity.ANTHROPIC) {
                Color.Transparent
            } else {
                scheme.surfaceContainerLow.copy(alpha = frostedAlpha)
            },
            contentColor = scheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(if (identity == ProviderVisualIdentity.GEMINI) 14.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProviderThinkingIndicator(size = 18.dp, active = true)
                    Text(
                        text = when {
                            pendingApproval != null -> tr(R.string.stream_awaiting_approval)
                            text.isBlank() -> tr(R.string.stream_thinking)
                            else -> tr(R.string.stream_generating)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                    )
                }
                if (text.isNotBlank()) {
                    RichMarkdownView(text = text, onCopyCode = onCopyCode)
                }
            }
        }
    }
}

@Composable
private fun ToolApprovalGateCard(
    record: ToolCallRecord,
    recipient: String?,
    onDecision: (ToolApprovalDecision) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.primaryContainer.copy(alpha = 0.55f),
        contentColor = scheme.onPrimaryContainer,
        border = BorderStroke(1.4.dp, scheme.primary),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = tr(R.string.tool_request_exec, record.name),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (recipient != null) {
                Text(tr(R.string.release_tool_destination, recipient), style = MaterialTheme.typography.bodyMedium)
            }
            if (record.argumentsJson.isNotBlank() && record.argumentsJson != "{}") {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.surfaceContainerLow,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = record.argumentsJson.take(240),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(9.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = { onDecision(ToolApprovalDecision.ALLOW_ONCE) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr(R.string.tool_approve_once), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onDecision(ToolApprovalDecision.ALLOW_SESSION) },
                    modifier = Modifier.weight(1.15f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.tool_approve_session), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onDecision(ToolApprovalDecision.DENY) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                    border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.5f)),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = tr(R.string.tool_deny), modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun CollapsibleThinkingCard(
    thinking: String,
    isRunning: Boolean,
    identity: ProviderVisualIdentity,
    frostedAlpha: Float,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(isRunning) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shimmerOverlay(active = isRunning)
            .bouncyClickable(pressedScale = 0.99f) { expanded = !expanded },
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainer.copy(alpha = frostedAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            if (identity == ProviderVisualIdentity.ANTHROPIC) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(if (expanded) 80.dp else 36.dp)
                        .background(ProviderThemes.ClaudeCoralDark),
                )
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp).weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isRunning) tr(R.string.stream_thinking) else tr(R.string.thinking_process_chars, thinking.length),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
                AnimatedVisibility(visible = expanded) {
                    Text(
                        text = thinking,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolCallCapsuleCard(
    record: ToolCallRecord,
    frostedAlpha: Float,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }

    val cardColor = when {
        record.isError -> scheme.errorContainer.copy(alpha = 0.65f)
        record.awaitingApproval -> scheme.tertiaryContainer.copy(alpha = 0.65f)
        else -> scheme.secondaryContainer.copy(alpha = frostedAlpha * 0.72f)
    }
    val textColor = when {
        record.isError -> scheme.onErrorContainer
        record.awaitingApproval -> scheme.onTertiaryContainer
        else -> scheme.onSecondaryContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shimmerOverlay(active = record.running)
            .bouncyClickable(pressedScale = 0.99f) { expanded = !expanded },
        shape = MaterialTheme.shapes.medium,
        color = cardColor,
        contentColor = textColor,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    record.running -> ProviderThinkingIndicator(size = 16.dp, active = true)
                    record.awaitingApproval -> Icon(Icons.Rounded.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                    record.deniedByUser -> Icon(Icons.Rounded.Block, contentDescription = null, tint = scheme.error, modifier = Modifier.size(16.dp))
                    record.isError -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.size(16.dp))
                    else -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                }
                Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(14.dp), tint = textColor.copy(alpha = 0.75f))
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val suffix = when {
                    record.running -> tr(R.string.tool_status_running)
                    record.awaitingApproval -> tr(R.string.tool_status_pending)
                    record.deniedByUser -> tr(R.string.tool_status_denied)
                    else -> "${record.durationMs}ms"
                }
                Text(suffix, style = MaterialTheme.typography.labelSmall, color = textColor.copy(alpha = 0.78f))
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = record.argumentsJson,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = textColor.copy(alpha = 0.85f),
                    )
                    if (!record.resultText.isNullOrBlank()) {
                        Text(
                            text = record.resultText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                        )
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, text: String, copiedLabel: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Moonswell", text))
    Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
}
