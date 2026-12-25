package com.moonswell.app.ui.screens

import com.moonswell.app.ui.components.HeadingActions
import androidx.compose.ui.draw.clipToBounds
import com.moonswell.app.ui.components.primaryBottomInsets
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.key
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.zIndex
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.data.ApiKeyCard
import com.moonswell.app.data.AppPreferencesState
import com.moonswell.app.data.ChatAttachment
import com.moonswell.app.data.ChatAttachmentKind
import com.moonswell.app.data.ChatMessage
import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.ContextBreakdown
import com.moonswell.app.data.LayoutConfig
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.ModelPricingRepository
import com.moonswell.app.data.NewSessionWidgetOption
import com.moonswell.app.data.PermissionTemplate
import com.moonswell.app.data.StatsTimeRange
import com.moonswell.app.data.SubSessionStatus
import com.moonswell.app.data.ThinkingLevel
import com.moonswell.app.data.ToolCallRecord
import com.moonswell.app.data.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import com.moonswell.app.data.TurnUsageStats
import com.moonswell.app.data.UsageAnalytics
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.data.VaultSnapshot
import com.moonswell.app.data.WorkspaceDocsRepository
import com.moonswell.app.BuildConfig
import com.moonswell.app.computer.*
import com.moonswell.app.harness.ModelConnection
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.harness.DirectApiHarnessBackend
import com.moonswell.app.harness.MentionDirectiveParser
import com.moonswell.app.harness.MentionOption
import com.moonswell.app.security.ReleasePrivacy
import com.moonswell.app.ui.components.PhoneUseDisclosure
import com.moonswell.app.ui.components.PrivacyDialog
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import com.moonswell.app.harness.HoldReason
import com.moonswell.app.harness.explanation
import com.moonswell.app.harness.PendingToolApproval
import com.moonswell.app.harness.TokenEstimator
import com.moonswell.app.harness.TaskSummary
import com.moonswell.app.harness.ToolApprovalDecision
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.R
import com.moonswell.app.ui.theme.LocalBackdropLabel
import com.moonswell.app.data.ThinkingThumbStyle
import com.moonswell.app.data.ThinkingTier
import com.moonswell.app.data.ThinkingTierCatalog
import com.moonswell.app.data.WorkspaceConfig
import com.moonswell.app.system.AttachmentStorage
import com.moonswell.app.system.AttachmentImportFailure
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.system.MoonswellAccessibilityService
import com.moonswell.app.ui.components.GithubHeatmapCard
import com.moonswell.app.ui.components.MiniSevenDayTrendCard
import com.moonswell.app.ui.components.MoonswellBadgeMark
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.components.LocalAppWindow
import com.moonswell.app.ui.components.ProviderBrandLogo
import com.moonswell.app.ui.components.ProviderThinkingIndicator
import com.moonswell.app.ui.components.RichMarkdownView
import com.moonswell.app.ui.components.ThinkingLevelSlider
import com.moonswell.app.ui.components.TodaySummaryCard
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.components.providerLivingBorder
import com.moonswell.app.ui.components.rememberHapticTrigger
import com.moonswell.app.ui.components.shimmerOverlay
import com.moonswell.app.ui.i18n.LocalLocalizedResources
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.localizedToolDescription
import com.moonswell.app.ui.i18n.localizedSummary
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.composerRadius
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.LocalProviderIdentity
import com.moonswell.app.ui.theme.LocalSurfaceFrosted
import com.moonswell.app.ui.theme.ProviderThemes
import com.moonswell.app.ui.theme.ProviderVisualIdentity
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
    onOpenAppearance: () -> Unit,
    onUpdateWorkspace: ((WorkspaceConfig) -> WorkspaceConfig) -> Unit = {},
    onNavigateKeys: () -> Unit,
    onDrawerVisibility: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val localizedRes = LocalLocalizedResources.current ?: androidx.compose.ui.platform.LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val identity = LocalProviderIdentity.current
    val triggerHaptic = rememberHapticTrigger()
    val scope = rememberCoroutineScope()

    val window = LocalAppWindow.current
    val keyboardInsets = WindowInsets.ime
    // Only cross density breakpoints on window resize. IME insets move the composer at layout time.
    val short = window.height < 460
    val narrowHeader = window.chatWidth < 365 || window.chatWidth < 340 * density.fontScale
    val room by remember(window.height, density, keyboardInsets) {
        derivedStateOf {
            val available = window.height - keyboardInsets.getBottom(density) / density.density
            // The thresholds only remove controls that would obscure input in genuinely small windows.
            when {
                available >= 500 -> 500
                available >= 370 -> 370
                available >= 280 -> 280
                available >= 240 -> 240
                available >= 214 -> 214
                else -> 0
            }
        }
    }
    val keyboardOnly = room < 280
    val composerBottomMargin = 4.dp

    val activeSession = vaultSnapshot.activeSession ?: ChatSession(
        id = "sess_default",
        permissionTemplate = prefs.layout.defaultPermissionTemplate,
    )
    val boundCard = vaultSnapshot.resolveSessionCard(activeSession)
    val computers = remember { ComputerDirectory.get(context.applicationContext) }
    val devices by computers.cards.collectAsStateWithLifecycle()
    val computerBackend = remember(vault,pricingRepo,docsRepo) {
        ComputerAgent(context.applicationContext,vault,pricingRepo,docsRepo)
    }
    val isComputer = activeSession.remoteDeviceId != null
    val computer = devices.find { it.id == activeSession.remoteDeviceId }
    val profile = computer?.profile?.takeIf { it.identity == activeSession.remoteAccountId }
    val computerModel = profile?.model(activeSession.boundModelId)
    val computerReady = BuildConfig.COMPUTER_PREVIEW && computer?.available == true && computerModel != null
    // A turn is marked pending even on a successful request. Only a pending task that is
    // still unresolved when the user sends again needs a fresh warning.
    var computerConsent by remember(activeSession.id, activeSession.permissionRevision, activeSession.remoteDeviceId,
        activeSession.remoteAccountId, activeSession.boundModelId) { mutableStateOf<String?>(null) }
    var pendingSend by remember(activeSession.id, activeSession.permissionRevision, boundCard?.baseUrl, boundCard?.id,
        boundCard?.encryptedApiKey, activeSession.remoteDeviceId,
        activeSession.remoteAccountId, activeSession.boundModelId) { mutableStateOf<Pair<String, List<MentionOption>>?>(null) }
    var phoneDisclosure by remember { mutableStateOf(false) }
    val endpointLabel = if (isComputer) computer?.let { it.name + " · Codex" } ?: tr(R.string.computer_offline)
        else boundCard?.let { ReleasePrivacy.recipient(it.baseUrl) }.orEmpty().ifBlank { tr(R.string.release_no_endpoint) }
    if (phoneDisclosure) PhoneUseDisclosure(endpointLabel) { phoneDisclosure = false }
    val activeModelId = activeSession.boundModelId.ifBlank { boundCard?.selectedModelId.orEmpty() }
    val customTiersMap = remember(prefs.workspace.customThinkingTiersJson) {
        ThinkingTierCatalog.decodeCustomMap(prefs.workspace.customThinkingTiersJson)
    }
    val activeThinkingProfileKey = remember(boundCard?.provider, activeModelId) {
        ThinkingTierCatalog.profileKeyFor(boundCard?.provider, activeModelId)
    }
    val activeTiers = remember(boundCard?.provider, activeModelId, customTiersMap, isComputer, computerModel) {
        if (isComputer) computerModel?.tiers().orEmpty()
        else ThinkingTierCatalog.resolveTiers(boundCard?.provider, activeModelId, customTiersMap)
    }
    val activeThinkingTier = remember(activeTiers, activeSession.thinkingTierWire, activeSession.thinkingLevel, computerModel) {
        val wire = if (computerModel == null) activeSession.thinkingTierWire
            else computerModel.effort(activeSession.thinkingTierWire) ?: "auto"
        ThinkingTierCatalog.resolveActiveTier(activeTiers, wire, activeSession.thinkingLevel)
    }
    val enabledMcps = remember(vaultSnapshot.mcpServers, activeSession.coreTools, activeSession.toolPermissionOverrides,
        activeSession.remoteDeviceId, computerReady, profile?.tools, computerModel?.tools, computerModel?.images) {
        if (!isComputer) vaultSnapshot.serversFor(activeSession) else {
            val names = coreOffer(vaultSnapshot, activeSession,
                computerReady && profile?.tools == true && computerModel?.tools == true, images = computerModel?.images == true)
                .mapTo(mutableSetOf()) { it.name }
            vaultSnapshot.serversFor(activeSession).map { server ->
                server.copy(discoveredTools = server.discoveredTools.filter { it.name in names })
            }
        }
    }
    val available = remember(enabledMcps) { DirectApiHarnessBackend.collectRegisteredTools(enabledMcps).map { it.name }.toSet() }
    val enabledSkills = remember(vaultSnapshot.skills, available) {
        vaultSnapshot.skills.filter { it.enabled && "skill_list" in available && "skill_read" in available }
    }

    val docsState by docsRepo.state.collectAsStateWithLifecycle()
    val phoneUseConnected by MoonswellAccessibilityService.serviceConnected.collectAsStateWithLifecycle()
    val phoneUseActive by MoonswellAccessibilityService.phoneUseActive.collectAsStateWithLifecycle()

    // Collect process-wide background Agent runtime state (survives tab switch & backgrounding!)
    val runtime by AgentExecutionManager.state.collectAsStateWithLifecycle()
    val isStreaming = runtime.isRunning && runtime.sessionId == activeSession.id
    // Strict deduplication guard: never show streaming row once the matching message id is committed
    val showStreamingRow = isStreaming && activeSession.messages.none { it.id == runtime.pendingMessageId }
    val isAnyRunning = runtime.isRunning

    val language = localizedRes.configuration.locales[0].language
    val mentionCatalog = remember(enabledSkills, docsState.agentDocs, available, isComputer, language) {
        MentionDirectiveParser.localized(
            MentionDirectiveParser.availableCatalog(enabledSkills, docsState.agentDocs, available, isComputer), language,
        )
    }
    var actionMessage by remember(activeSession.id) { mutableStateOf<ChatMessage?>(null) }
    var editing by remember(activeSession.id) { mutableStateOf<EditContext?>(null) }
    var undo by remember(activeSession.id) { mutableStateOf<RevisionResult?>(null) }
    var confirmEditMode by remember(activeSession.id) { mutableStateOf(false) }
    // Only save the number of visible steps by message ID. Streaming and saved turns
    // use the same ID, even when LazyColumn evicts the row or a resize recreates the screen.
    var visibleSteps by rememberSaveable(activeSession.id) { mutableStateOf(mapOf<String, Int>()) }
    val composerFocus = remember { FocusRequester() }
    var inputText by remember(activeSession.id) { mutableStateOf(activeSession.draft.text) }
    var composerFocused by remember { mutableStateOf(false) }
    var selectedMentionIds by remember(activeSession.id) { mutableStateOf(activeSession.draft.mentionIds) }
    val selectedMentions = remember(mentionCatalog, selectedMentionIds) {
        selectedMentionIds.mapNotNull { id -> mentionCatalog.firstOrNull { it.id == id } }
    }
    var pendingAttachments by remember(activeSession.id) { mutableStateOf(activeSession.draft.attachments) }
    fun currentDraft() = editing?.draft ?: SessionDraft(inputText, selectedMentions.map { it.id }, pendingAttachments)
    fun restoreDraft(value: SessionDraft) {
        inputText = value.text
        selectedMentionIds = value.mentionIds
        pendingAttachments = value.attachments
    }
    val latestMessage = activeSession.messages.lastOrNull()?.id
    LaunchedEffect(latestMessage, isStreaming) {
        if (!isStreaming && activeSession.remoteDeviceId != null && editing == null &&
            currentDraft().isEmpty && !activeSession.draft.isEmpty && runtime.errorBanner != null) {
            restoreDraft(activeSession.draft)
        }
    }
    LaunchedEffect(undo, isStreaming) {
        if (undo != null && !isStreaming) { delay(12_000); undo = null }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val windowInfo = LocalWindowInfo.current
    fun cancelEdit() {
        val draft = editing?.draft ?: return
        editing = null
        restoreDraft(draft)
        focusManager.clearFocus()
    }
    BackHandler(enabled = editing != null) { cancelEdit() }
    LaunchedEffect(editing?.original?.id) {
        if (editing == null) return@LaunchedEffect
        // Modal sheets temporarily own the window containing the keyboard.
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        withFrameNanos { }
        composerFocus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(activeSession.id, latestMessage, inputText, selectedMentions, pendingAttachments, editing?.original?.id) {
        val value = currentDraft()
        if (value != activeSession.draft) {
            delay(400)
            kotlinx.coroutines.withContext(Dispatchers.IO) { vault.saveDraft(activeSession.id, value, latestMessage) }
        }
    }
    DisposableEffect(activeSession.id, latestMessage) {
        onDispose {
            val draft = currentDraft()
            if (vault.state.value.sessions.firstOrNull { it.id == activeSession.id }?.draft != draft) {
                vault.saveDraft(activeSession.id, draft, latestMessage)
            }
        }
    }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var importingAttachment by remember(activeSession.id) { mutableStateOf(false) }
    var attachmentIssue by rememberSaveable(activeSession.id) { mutableStateOf<Int?>(null) }
    var manualMentionPickerOpen by remember(activeSession.id) { mutableStateOf(false) }
    var mentionDismissed by remember(activeSession.id, inputText) { mutableStateOf(false) }
    var showThinkingSheet by rememberSaveable { mutableStateOf(false) }
    var hudExpanded by remember(activeSession.id) { mutableStateOf(false) }
    var showModelPicker by rememberSaveable(activeSession.id) { mutableStateOf(false) }
    var newChatGroup by rememberSaveable(activeSession.id) { mutableStateOf<String?>(null) }
    fun dismissModelPicker() {
        showModelPicker = false
        newChatGroup = null
    }
    var showSessionManager by remember { mutableStateOf(false) }
    var showPermissionsSheet by rememberSaveable { mutableStateOf(false) }
    var editingMetaSession by remember { mutableStateOf<ChatSession?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    fun importAttachmentUris(uris: List<android.net.Uri>) {
        if (uris.isEmpty() || importingAttachment) return
        val free = (6 - pendingAttachments.size).coerceAtLeast(0)
        if (free == 0) {
            attachmentIssue = R.string.chat_max_attachments_toast
            return
        }
        attachmentIssue = null
        importingAttachment = true
        scope.launch {
            try {
                val added = mutableListOf<ChatAttachment>()
                var failure: Int? = null
                for (uri in uris.take(free)) {
                    AttachmentStorage.importFromUri(context, uri)
                        .onSuccess { added.add(it) }
                        .onFailure { error ->
                            if (failure == null) failure = (error as? AttachmentImportFailure)?.messageId
                                ?: R.string.file_unreadable
                        }
                }
                if (added.isNotEmpty()) {
                    pendingAttachments = pendingAttachments + added
                    triggerHaptic()
                }
                attachmentIssue = failure ?: R.string.chat_max_attachments_toast.takeIf { uris.size > free }
            } finally {
                importingAttachment = false
            }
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

    val trailingMentionQuery = remember(inputText) {
        MentionDirectiveParser.extractTrailingMentionQuery(inputText)
    }
    val mentionChoices = remember(mentionCatalog, trailingMentionQuery, selectedMentionIds) {
        MentionChoices(mentionCatalog, selectedMentionIds, trailingMentionQuery)
    }
    val shortPicker = window.height < 400
    val showMentionPopup = !activeSession.isReadOnly && mentionChoices.options.isNotEmpty() &&
        (manualMentionPickerOpen || (!shortPicker && !keyboardOnly && mentionChoices.hasQuery && !mentionDismissed))
    fun dismissMentions() {
        manualMentionPickerOpen = false
        mentionDismissed = true
    }

    // Switching or creating a fresh session immediately disarms any prior aborted turn's Kill Switch state
    LaunchedEffect(activeSession.id) {
        if (!isAnyRunning) {
            MoonswellAccessibilityService.resetForNewTurn(activeSession.id, null)
        }
    }

    val connectionProblem = if (isComputer && !isStreaming && (!computerReady || activeSession.remotePendingTurn != null)) {
        tr(when {
            computer == null -> R.string.computer_revoked
            computer.checking -> R.string.computer_checking
            !computer.available -> (computer.error ?: computer.profile?.issue ?: LinkProblem.OFFLINE).messageId()
            profile == null -> R.string.computer_changed
            computerModel == null -> R.string.computer_model
            else -> R.string.computer_stale
        })
    } else null
    val showConnectionNotice = connectionProblem != null && !keyboardOnly
    val activeErrorBanner = attachmentIssue?.let { tr(it) }
        ?: (localError ?: runtime.errorBanner)?.takeUnless { it == connectionProblem }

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

    val initialReading = remember(activeSession.id) { activeSession.readingStart() }
    val listState = rememberSaveable(activeSession.id, saver = LazyListState.Saver) {
        LazyListState(initialReading?.first ?: 0, initialReading?.second ?: 0)
    }
    val following = rememberSaveable(activeSession.id) { mutableStateOf(initialReading == null) }
    var autoFollowBottom by following
    TrackReading(vault, activeSession.id, listState, following)

    // Opening a timeline is an explicit reading action. Preserve the position of its header
    // as it grows, including when a currently streaming round becomes a saved message.
    var resumeAfterTools by rememberSaveable(activeSession.id) { mutableStateOf(false) }
    fun showSteps(id: String, limit: Int) {
        if (limit > 0) {
            // Loading the next page is also a reading gesture, even from the last row.
            resumeAfterTools = resumeAfterTools || autoFollowBottom
            autoFollowBottom = false
            visibleSteps = visibleSteps + (id to limit)
        } else {
            visibleSteps = visibleSteps - id
            if (visibleSteps.isEmpty() && resumeAfterTools) {
                resumeAfterTools = false
                autoFollowBottom = true
            }
        }
    }

    // Detect genuine finger scroll immediately so users can freely scroll up OR down while Agent streams!
    val userScrollInterceptor = remember(activeSession.id) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    resumeAfterTools = false
                    autoFollowBottom = false
                }
                return Offset.Zero
            }
        }
    }

    // Reading history belongs to the user until a scroll ends at the bottom. Resizing the window
    // alone must not re-enable following. Observe measured overflow instead of restarting a scroll
    // for every token or keyboard frame, including when the last row changes height asynchronously.
    LaunchedEffect(listState) {
        var wasMoving = false
        snapshotFlow { listState.isScrollInProgress }.collect { moving ->
            if (wasMoving && !moving && !listState.canScrollForward) autoFollowBottom = true
            wasMoving = moving
        }
    }
    LaunchedEffect(listState, autoFollowBottom) {
        if (!autoFollowBottom) return@LaunchedEffect
        snapshotFlow {
            if (listState.canScrollForward && !listState.isScrollInProgress)
                listState.layoutInfo.totalItemsCount - 1 else -1
        }.collect { last ->
            if (last >= 0 && autoFollowBottom && !listState.isScrollInProgress) {
                listState.scrollToItem(last)
            }
        }
    }
    val showScrollToBottom by remember(listState) {
        derivedStateOf { !autoFollowBottom && listState.canScrollForward }
    }

    val reduceMotion = LocalMoonswellMotion.current.style == MotionStyle.REDUCED
    var jumping by remember(listState) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun jumpToLatest() {
        if (jumping?.isActive == true) return
        resumeAfterTools = false
        jumping = scope.launch {
            val anchor = listState.layoutInfo.totalItemsCount - 1
            if (anchor >= 0) {
                if (reduceMotion) listState.scrollToItem(anchor) else listState.animateScrollToItem(anchor)
            }
            // User drag cancels the animation and keeps the new reading position.
            autoFollowBottom = true
        }
    }

    fun sendPrompt(rawPrompt: String, chips: List<MentionOption> = selectedMentions) {
        val trimmed = rawPrompt.trim()
        val attachmentsToSend = pendingAttachments
        if (activeSession.isReadOnly || (trimmed.isEmpty() && chips.isEmpty() && attachmentsToSend.isEmpty()) || isAnyRunning) return
        val card = boundCard
        val connection = if (isComputer) {
            if (!computerReady || !computers.isCurrent(computer.id,profile.identity)) {
                localError = localizedRes.getString(R.string.task_no_source)
                return
            }
            if (computerConsent == null || (activeSession.remotePendingTurn != null && computerConsent != activeSession.remotePendingTurn)) {
                pendingSend = rawPrompt to chips.toList()
                return
            }
            ModelConnection.Computer(computer.id,profile.identity,endpointLabel)
        } else {
            if (card == null) {
                localError = localizedRes.getString(R.string.chat_need_key_toast)
                return
            }
            if (!ReleasePrivacy.permitsEndpoint(context, card)) {
                pendingSend = rawPrompt to chips.toList()
                return
            }
            ModelConnection.Direct(card)
        }
        val (resolvedMentions, explicitDirectives) = MentionDirectiveParser.resolveTurnDirectives(
            selectedOptions = chips,
            rawUserText = trimmed,
            enabledSkills = enabledSkills,
            agentDocs = docsState.agentDocs,
            available = mentionCatalog,
        )
        val submitted = MentionDirectiveParser.submittedText(trimmed, resolvedMentions)
        val prompt = submitted.content
        if (prompt.isEmpty() && attachmentsToSend.isEmpty()) return

        if (resolvedMentions.any { it.requiresAccessibility } && !phoneUseConnected) {
            Toast.makeText(context, localizedRes.getString(R.string.chat_need_a11y_toast), Toast.LENGTH_LONG).show()
        }

        val modelToUse = activeModelId.ifBlank { card?.selectedModelId.orEmpty() }
        triggerHaptic()
        focusManager.clearFocus()
        localError = null
        AgentExecutionManager.clearError()

        attachmentIssue = null
        manualMentionPickerOpen = false

        val userMsg = ChatMessage(
            id = "msg_${UUID.randomUUID().toString().take(10)}",
            role = MessageRole.USER,
            content = prompt,
            attachments = attachmentsToSend,
            recipientId = connection.id,
            mentionIds = submitted.chipIds,
            mentionPrefix = submitted.prefix,
        )
        val newTitle = if (activeSession.followsFirstMessage && activeSession.messages.none { it.role == MessageRole.USER })
            userMsg.suggestedTitle(localizedRes.getString(R.string.chat_attachment_session_title)) else activeSession.title
        val edit = editing
        val before = activeSession.copy(boundCardId = card?.id, boundModelId = modelToUse)
        val sessionBeforeTurn = if (edit != null) {
            val result = vault.revise(
                source = activeSession, messageId = edit.original.id, draft = SessionDraft(),
                branch = edit.behavior == EditBehavior.BRANCH, replacement = userMsg, previousDraft = edit.draft,
                emptyTitle = localizedRes.getString(R.string.chat_new_session),
            ) ?: return
            if (result.before != null) undo = result
            else restoreDraft(edit.draft)
            editing = null
            result.session
        } else {
            val saved = vault.updateSession(activeSession.id) { s ->
                s.copy(
                    title = newTitle, automaticTitle = s.followsFirstMessage, boundCardId = card?.id,
                    boundModelId = modelToUse, messages = s.messages + userMsg,
                    draft = SessionDraft(), scroll = null,
                )
            }
            if (!saved) return
            undo = null
            before
        }
        if (sessionBeforeTurn.id == activeSession.id) {
            autoFollowBottom = true
            restoreDraft(if (edit == null) SessionDraft() else sessionBeforeTurn.draft)
        }

        AgentExecutionManager.startTurn(
            appContext = context.applicationContext,
            vault = vault,
            harness = if (isComputer) computerBackend else harness,
            connection = connection,
            session = sessionBeforeTurn,
            userText = prompt,
            card = card,
            modelId = modelToUse,
            explicitDirectives = explicitDirectives,
            userAttachments = attachmentsToSend,
        )
    }

    actionMessage?.let { message ->
        MessageActions(activeSession, message, vaultSnapshot.editBehavior, isStreaming,
            hasDraft = !currentDraft().isEmpty,
            copy = { copyText(context, it, localizedRes.getString(R.string.action_copied)) },
            dismiss = { actionMessage = null },
        ) { action, mode ->
            actionMessage = null
            val value = currentDraft()
            if (isStreaming) AgentExecutionManager.stopActiveTurn(context)
            val current = vault.state.value.sessions.firstOrNull { it.id == activeSession.id } ?: return@MessageActions
            val recovered = MentionDirectiveParser.draftFor(message, mentionCatalog)
            when (action) {
                MessageAction.EDIT -> {
                    editing = EditContext(message, value, mode)
                    restoreDraft(recovered)
                }
                MessageAction.RECALL, MessageAction.FORK, MessageAction.COPY_CHAT -> {
                    val result = vault.revise(
                        current, message.id, recovered, branch = action != MessageAction.RECALL,
                        standalone = action == MessageAction.COPY_CHAT, previousDraft = value,
                        emptyTitle = localizedRes.getString(R.string.chat_new_session),
                    )
                    if (result != null) {
                        editing = null
                        if (result.session.id == current.id) {
                            undo = result
                            restoreDraft(recovered)
                        }
                    }
                }
            }
        }
    }

    if (confirmEditMode) {
        AlertDialog(
            onDismissRequest = { confirmEditMode = false },
            title = { Text(tr(R.string.message_change)) },
            text = {
                val remaining = activeSession.messages.lastIndex - activeSession.messages.indexOfFirst { it.id == editing?.original?.id }
                Text(localizedQuantity(R.plurals.message_impact, remaining.coerceAtLeast(0), remaining.coerceAtLeast(0)))
            },
            confirmButton = {
                TextButton(onClick = { editing = editing?.copy(behavior = EditBehavior.OVERWRITE); confirmEditMode = false }) {
                    Text(tr(R.string.message_overwrite))
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = editing?.copy(behavior = EditBehavior.BRANCH); confirmEditMode = false }) {
                    Text(tr(R.string.message_keep))
                }
            },
        )
    }

    pendingSend?.let { (text, mentions) ->
        PrivacyDialog(
            tr(R.string.release_recipient_title),
            if (isComputer) listOfNotNull(tr(R.string.computer_private,computer?.name ?: endpointLabel),
                profile?.loginLabel(),activeSession.remotePendingTurn?.let { tr(R.string.computer_stale) }).joinToString("\n\n")
            else tr(R.string.release_recipient_body, endpointLabel),
            onConfirm = {
                pendingSend = null
                if (isComputer && computerReady) {
                    computerConsent = activeSession.remotePendingTurn.orEmpty()
                    sendPrompt(text, mentions)
                } else boundCard?.let {
                    ReleasePrivacy.allowEndpoint(context, it)
                    sendPrompt(text, mentions)
                }
            },
            onDismiss = { pendingSend = null },
        )
    }

    val surfaceAlpha = if (frosted) 0.78f else 0.94f

    fun newChat(group: String) {
        // Never inherit a revoked device, silently move to a billed API, or create an unusable chat.
        if ((isComputer && !computerReady) || (!isComputer && boundCard == null)) {
            showSessionManager = false
            newChatGroup = group
            showModelPicker = true
            return
        }
        val source = activeSession.boundCardId?.takeIf { id -> vaultSnapshot.apiCards.any { it.id == id } }
            ?: vaultSnapshot.activeCard?.id
        vault.createNewSession(
            title = localizedRes.getString(R.string.chat_new_session),
            boundCardId = source,
            boundModelId = activeModelId.takeIf { source == activeSession.boundCardId || activeSession.remoteDeviceId != null },
            groupName = group, remoteDeviceId = activeSession.remoteDeviceId,
            remoteAccountId = activeSession.remoteAccountId,
        )
    }
    fun prepareRecoveryDraft(task: TaskSummary) {
        val current = vault.state.value.sessions.firstOrNull { task.canContinue(it) } ?: return
        if (AgentExecutionManager.state.value.isRunning) return
        val same = current.id == activeSession.id
        val draft = if (same) currentDraft() else current.draft
        if (!draft.isEmpty || editing != null || importingAttachment) {
            Toast.makeText(context, localizedRes.getString(R.string.task_save_draft), Toast.LENGTH_LONG).show()
            return
        }
        val hint = if (current.remoteDeviceId != null) localizedRes.getQuantityString(R.plurals.task_computer_progress, task.completed, task.completed)
            else localizedRes.getString(R.string.task_progress, task.round, task.completed)
        val resumeDraft = SessionDraft(text = (hint + " · " + task.step.takeIf { it.isNotBlank() }.orEmpty())
            .trimEnd(' ', '·') + "\n" + localizedRes.getString(R.string.task_continue))
        if (vault.saveDraft(current.id, resumeDraft, current.messages.lastOrNull()?.id)) {
            if (same) restoreDraft(resumeDraft) else vault.selectSession(current.id)
        }
    }
    val interrupted = interruptedTurn(activeSession, isAnyRunning)
    ConversationLayout(
        vaultSnapshot, vault, runtime, showSessionManager, { showSessionManager = it }, onDrawerVisibility,
        onEdit = { editingMetaSession = it }, onNew = ::newChat,
        onContinue = ::prepareRecoveryDraft,
    ) {
    ChatViewport(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(primaryBottomInsets()),
    ) {
        // Chat header
        if (!keyboardOnly) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (narrowHeader) 9.dp else 14.dp, vertical = if (short) 3.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (narrowHeader) 5.dp else 8.dp),
        ) {
            if (!window.permanent) Surface(
                modifier = Modifier.bouncyClickable(focusShape = CircleShape, pressedScale = 0.92f) { showSessionManager = true },
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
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
                    .heightIn(min = 48.dp)
                    .bouncyClickable(focusShape = CircleShape, pressedScale = 0.97f) { showModelPicker = true },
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
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = if (short) 3.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isStreaming && !runtime.awaitingHandoff && runtime.paused == null && runtime.pendingApproval == null) {
                        ProviderThinkingIndicator(size = 18.dp, active = true)
                    } else {
                        ProviderBrandLogo(provider = if (isComputer) ProviderType.OPENAI else boundCard?.provider, size = 18.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = computerModel?.label ?: activeModelId.ifBlank { boundCard?.provider?.displayName ?: tr(R.string.computer_choose) },
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!short || density.fontScale < 1.3f) Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = when {
                                    activeSession.isReadOnly -> tr(R.string.chat_readonly_sub)
                                    isComputer -> computer?.name ?: tr(R.string.usage_computer)
                                    else -> boundCard?.label ?: tr(R.string.chat_unbound_key)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeSession.isReadOnly) scheme.tertiary else scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!narrowHeader && window.chatWidth >= density.fontScale * 370) Text(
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
                modifier = Modifier.bouncyClickable(focusShape = CircleShape, pressedScale = 0.92f) { showPermissionsSheet = true },
                shape = CircleShape,
                color = if (phoneUseActive) Color(0xFF10B981).copy(alpha = 0.22f) else scheme.surfaceContainerHigh.copy(alpha = surfaceAlpha),
                contentColor = if (phoneUseActive) Color(0xFF10B981) else scheme.onSurface,
                border = BorderStroke(
                    1.dp,
                    if (phoneUseConnected) Color(0xFF10B981).copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.4f),
                ),
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = tr(R.string.chat_permissions_title) + " · " + activeSession.permissionTemplate.localizedLabel(),
                        tint = when {
                            activeSession.permissionTemplate == PermissionTemplate.FULL_ACCESS -> scheme.error
                            phoneUseConnected -> scheme.primary
                            else -> scheme.onSurface
                        },
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            if (!narrowHeader && !window.permanent) Surface(
                modifier = Modifier.bouncyClickable(focusShape = CircleShape, pressedScale = 0.92f) {
                    newChat(activeSession.groupName)
                },
                shape = CircleShape,
                color = scheme.primaryContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onPrimaryContainer,
                border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.28f)),
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = tr(R.string.chat_new_session),
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (showConnectionNotice) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(connectionProblem,Modifier.weight(1f),
                    style=MaterialTheme.typography.bodySmall,color=scheme.error)
                TextButton(onClick=onNavigateKeys) { Text(tr(R.string.computer_manage)) }
            }
        }

        // 2. Estimate only when the strip is shown. Ignore devices whose account no longer matches.
        if (prefs.layout.showTelemetryHudBar && room >= (if (runtime.isRunning) 370 else 280)) {
            val prices by pricingRepo.catalog.collectAsStateWithLifecycle()
            val breakdown = if (isComputer) null else key(activeSession.id, activeModelId, boundCard?.id) {
                val computed by produceState<ContextBreakdown?>(
                    null, activeSession.messages, activeSession.compactedThroughId, activeSession.compactedSummary,
                    activeSession.attachedAgentDocNames, enabledSkills, enabledMcps, docsState, prices, boundCard?.provider,
                ) {
                    value = withContext(Dispatchers.Default) {
                        harness.estimateContext(activeSession, activeModelId, enabledSkills, enabledMcps, boundCard)
                    }
                }
                computed
            }
            ContextPanel(
                breakdown, activeSession, boundCard, profile, computerModel, computerReady,
                if (showStreamingRow) runtime.streamingUsage else interruptedUsage(interrupted, vaultSnapshot.usageRecords),
                surfaceAlpha, hudExpanded,
                modifier = Modifier.layoutId(ChatPart.CONTEXT),
                connectionNoticeVisible = showConnectionNotice,
                detailLimit = if (room < 500) 122.dp else if (runtime.isRunning) 165.dp else 223.dp,
                onExpand = { hudExpanded = true },
                onClose = { hudExpanded = false },
                onManage = { hudExpanded = false; onNavigateKeys() },
                canCompact = !isStreaming && !activeSession.isReadOnly && activeSession.contextMessages.size > 4,
                onCompact = {
                    hudExpanded = false
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            vault.updateSession(activeSession.id) { current ->
                                if (current.remoteDeviceId != null || current.isReadOnly ||
                                    current.messages != activeSession.messages) current else current.compactHistory()
                            }
                        }
                        if (saved) Toast.makeText(context, localizedRes.getString(R.string.chat_compacted_toast), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        if (room >= (if (runtime.isRunning) 500 else 370))
            VersionSwitcher(vaultSnapshot, activeSession, vault::selectSession)
        if (runtime.isRunning) {
            Row(Modifier.layoutId(ChatPart.TASK).fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val running = vaultSnapshot.sessions.firstOrNull { it.id == runtime.sessionId }
                val phase = when {
                    runtime.paused != null && running?.remoteDeviceId != null -> R.string.computer_paused
                    runtime.paused != null -> R.string.task_paused
                    runtime.awaitingHandoff -> R.string.phone_handoff_notice
                    runtime.pendingApproval != null -> R.string.sessions_waiting
                    else -> R.string.sessions_running
                }
                TextButton(modifier = Modifier.weight(1f), onClick = {
                    if (isStreaming) jumpToLatest() else running?.let { vault.selectSession(it.id) }
                }) {
                    Text(tr(phase) + " · " + (running?.title ?: activeModelId), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TaskButtons(runtime, compact = !isStreaming || narrowHeader || short)
            }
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
                            when {
                                attachmentIssue != null -> attachmentIssue = null
                                localError != null -> localError = null
                                else -> AgentExecutionManager.clearError()
                            }
                        }) {
                            Text(tr(R.string.action_close), color = scheme.onErrorContainer)
                        }
                    }
                }
            }
        }

        // Keep the history viewport free of floating controls, including the last visible copy action.
        // Clipped message actions can extend beyond the list in the platform accessibility tree.
        // Let fixed controls claim their full targets before the scrollable content does.
        Box(modifier = Modifier.layoutId(ChatPart.HISTORY).zIndex(-1f).clipToBounds()) {
            if (activeSession.messages.isEmpty() && !showStreamingRow) {
                val greeting = when (identity) {
                    ProviderVisualIdentity.OPENAI -> tr(R.string.chat_welcome_openai)
                    ProviderVisualIdentity.ANTHROPIC -> tr(R.string.chat_welcome_anthropic)
                    ProviderVisualIdentity.GEMINI -> tr(R.string.chat_welcome_default)
                    ProviderVisualIdentity.DEEPSEEK -> tr(R.string.chat_welcome_deepseek)
                    ProviderVisualIdentity.CUSTOM -> tr(R.string.chat_welcome_default)
                }
                val openConnections: () -> Unit = {
                    if (devices.isNotEmpty() || vaultSnapshot.apiCards.isNotEmpty()) showModelPicker = true
                    else onNavigateKeys()
                }
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when {
                        maxHeight < 48.dp -> Unit
                        maxHeight < 160.dp * density.fontScale.coerceIn(1f, 1.5f) -> {
                            if (boundCard == null && !isComputer) {
                                Button(onClick = openConnections, shape = MaterialTheme.shapes.medium) {
                                    Text(tr(if (BuildConfig.COMPUTER_PREVIEW) R.string.computer_choose else R.string.action_add_key))
                                }
                            } else {
                                Text(greeting, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        else -> EmptyMoonswellWelcome(
                            greeting = greeting,
                            boundCard = boundCard,
                            computer = isComputer,
                            vaultSnapshot = vaultSnapshot,
                            widgetOption = prefs.layout.newSessionWidget,
                            showQuickPrompts = prefs.layout.showQuickPrompts,
                            capabilities = mentionCatalog,
                            isDarkTheme = isDarkTheme,
                            surfaceAlpha = surfaceAlpha,
                            onPickPrompt = { sendPrompt(it) },
                            onGoAddKey = openConnections,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .nestedScroll(userScrollInterceptor)
                        .historyEdges(
                            compact = short,
                            background = if (prefs.visual.wallpaperPath.isBlank() &&
                                (!prefs.theme.auroraBackdrop || identity == ProviderVisualIdentity.OPENAI)
                            ) scheme.background else Color.Unspecified,
                        ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (short) 5.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(if (short) 7.dp else 16.dp),
                ) {
                    items(activeSession.messages, key = { it.id }) { msg ->
                        ChatMessageRow(
                            message = msg,
                            showMedia = hasGalleryPerm && msg.approvedMedia.isNotEmpty() &&
                                vaultSnapshot.allowsCore(activeSession, "gallery_search_media"),
                            onLongPress = { triggerHaptic(); actionMessage = msg },
                            stepLimit = visibleSteps[msg.id] ?: 0,
                            onChangeSteps = { showSteps(msg.id, it) },
                            identity = identity,
                            frostedAlpha = surfaceAlpha,
                            onCopy = { txt -> copyText(context, txt, localizedRes.getString(R.string.action_copied)) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = if (reduceMotion) null else tween(160),
                                placementSpec = if (reduceMotion) null else spring(stiffness = 420f),
                                fadeOutSpec = null,
                            ),
                        )
                    }
                    if (showStreamingRow) {
                        item(key = runtime.pendingMessageId ?: "streaming_turn") {
                            StreamingAssistantRow(
                                text = runtime.streamingText,
                                thinking = runtime.streamingThinking,
                                tools = runtime.streamingTools,
                                stepLimit = visibleSteps[runtime.pendingMessageId.orEmpty()] ?: 0,
                                onChangeSteps = { showSteps(runtime.pendingMessageId.orEmpty(), it) },
                                pendingApproval = runtime.pendingApproval,
                                awaitingHandoff = runtime.awaitingHandoff,
                                paused = runtime.paused, connected = phoneUseConnected,
                                reviewAccess = { phoneDisclosure = true },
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
                    if (interrupted != null && editing == null) {
                        item(key = "interrupted_" + interrupted.id) {
                            InterruptedTurnNotice(interrupted, isComputer, ::prepareRecoveryDraft)
                        }
                    }
                    // Anchor at the true bottom of the stream so tall messages always scroll cleanly to their last line
                    item(key = "bottom_anchor") {
                        Spacer(modifier = Modifier.height(1.dp))
                    }
                }

            }
        }

        undo?.takeUnless { isStreaming || editing != null || it.session.draft != currentDraft() }?.let { revision ->
            Row(Modifier.layoutId(ChatPart.EDIT).fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(if (revision.session.draft.isEmpty) R.string.message_updated else R.string.message_recalled),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = {
                    if (vault.undoRevision(revision)) restoreDraft(revision.before?.draft ?: SessionDraft())
                    undo = null
                }) { Text(tr(R.string.message_undo)) }
            }
        }
        editing?.let { edit ->
            Box(Modifier.layoutId(ChatPart.EDIT)) {
                EditStatus(edit.behavior, cancel = ::cancelEdit, change = { confirmEditMode = true })
            }
        }
        // Composer and subtask status
        if (activeSession.isReadOnly) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .layoutId(ChatPart.INPUT)
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = composerBottomMargin),
                shape = MaterialTheme.shapes.large,
                color = scheme.secondaryContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSecondaryContainer,
                border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.3f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showScrollToBottom) LatestAction(stacked = false, onClick = ::jumpToLatest)
                    else Icon(Icons.Rounded.SubdirectoryArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(R.string.chat_back_to_parent), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        } else {
            val composerCorner = prefs.theme.cornerStyle.composerRadius(short)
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

            MentionPicker(
                open = showMentionPopup, useSheet = shortPicker, room = room,
                options = mentionChoices.options, connected = phoneUseConnected, close = ::dismissMentions,
                pick = { option ->
                    if (showMentionPopup && mentionChoices.options.any { it.id == option.id }) {
                        selectedMentionIds = selectedMentionIds + option.id
                        inputText = mentionChoices.afterPick(inputText)
                        dismissMentions()
                    }
                },
                enablePhone = { phoneDisclosure = true },
            )

            val inlineTools = short && window.chatWidth >= 442
            val stacked = !inlineTools && !keyboardOnly
            // Keep two non-overlapping 48 dp hit rows. Paint a tighter surface behind them,
            // independently of the editable and toolbar touch bounds.
            Box(Modifier.layoutId(ChatPart.INPUT).fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = composerBottomMargin)) {
                Surface(
                    modifier = Modifier.matchParentSize()
                        .padding(vertical = if (stacked) 4.dp else 0.dp)
                        .providerLivingBorder(active = isStreaming, cornerRadius = composerCorner, strokeWidth = 1.3.dp),
                    shape = composerShape,
                    color = composerBg,
                    border = if (isStreaming) null else BorderStroke(
                        1.dp, if (composerFocused) scheme.primary.copy(alpha = .6f) else scheme.outlineVariant.copy(alpha = .58f),
                    ),
                    tonalElevation = if (identity == ProviderVisualIdentity.OPENAI) 0.dp else 1.dp,
                ) {}
                Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp)
                    .padding(top = if (pendingAttachments.isNotEmpty() || importingAttachment ||
                        selectedMentions.isNotEmpty()) 8.dp else 0.dp)) {
                    // Pending Attachments Preview Strip (Images / PDFs / Text & Code files)
                    if ((pendingAttachments.isNotEmpty() || importingAttachment) && (!keyboardOnly || room >= 214)) {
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
                                        pendingAttachments = pendingAttachments.filterNot { it.id == att.id }
                                        attachmentIssue = null
                                    },
                                )
                            }
                            if (importingAttachment) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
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
                    if (selectedMentions.isNotEmpty() && (!keyboardOnly || room >= 240)) {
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
                                    shape = MaterialTheme.shapes.small,
                                    color = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .bouncyClickable(focusShape = MaterialTheme.shapes.small, pressedScale = 0.95f) {
                                                selectedMentionIds = selectedMentionIds - chip.id
                                            }
                                            .heightIn(min = 48.dp)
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

                    val tools: @Composable () -> Unit = {
                        ComposerTools(
                            stacked = stacked,
                            attachments = pendingAttachments.size,
                            hasTools = mentionCatalog.isNotEmpty(),
                            canPick = mentionChoices.options.isNotEmpty(),
                            picking = showMentionPopup || selectedMentions.isNotEmpty(),
                            level = if (activeTiers.isEmpty()) ThinkingLevel.AUTO else ThinkingTierCatalog.toLegacyLevel(
                                activeThinkingTier, activeTiers.indexOf(activeThinkingTier), activeTiers.size),
                            tier = if (activeTiers.isEmpty()) null else activeThinkingTier.localizedLabel(),
                            attach = { if (!importingAttachment) showAttachmentSheet = true },
                            pick = {
                                if (showMentionPopup) dismissMentions() else {
                                    if (keyboardOnly || shortPicker) keyboard?.hide()
                                    manualMentionPickerOpen = true
                                }
                            },
                            thinking = { showThinkingSheet = true },
                            latest = if (stacked && showScrollToBottom) ::jumpToLatest else null,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = if (inlineTools) Alignment.CenterVertically else Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (inlineTools) Box(Modifier.width(158.dp)) { tools() }
                        Column(modifier = Modifier.weight(1f)) {
                            val fieldTextStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
                            val placeholderText = when {
                                isComputer && !computerReady -> tr(R.string.chat_remote_draft)
                                !isComputer && boundCard == null -> tr(R.string.computer_choose)
                                pendingAttachments.isNotEmpty() -> tr(R.string.chat_input_with_attachment)
                                else -> tr(R.string.chat_input_placeholder)
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 9.dp)
                                    .focusRequester(composerFocus)
                                    .onFocusChanged { composerFocused = it.isFocused },
                                textStyle = fieldTextStyle,
                                cursorBrush = SolidColor(scheme.primary),
                                maxLines = if (keyboardOnly) 1 else if (short || room < 370) 2 else 5,
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp, bottom = 4.dp),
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

                            if (stacked) tools()
                        }

                        if (!stacked && showScrollToBottom) LatestAction(stacked = false, onClick = ::jumpToLatest)
                        ComposerSubmit(
                            running = isStreaming,
                            canSend = (inputText.isNotBlank() || selectedMentions.isNotEmpty() || pendingAttachments.isNotEmpty()) &&
                                (boundCard != null || computerReady) && !importingAttachment && !isAnyRunning,
                            stacked = stacked, background = sendBg, foreground = sendFg,
                            send = { sendPrompt(inputText) },
                            stop = {
                                triggerHaptic()
                                AgentExecutionManager.stopActiveTurn(
                                    context = context,
                                    interruptReason = localizedRes.getString(R.string.chat_user_stopped_reason),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    }

    if (showAttachmentSheet) {
        AttachmentPicker(
            onDismiss = { showAttachmentSheet = false },
            onPhotos = {
                showAttachmentSheet = false
                photoAttachmentLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onFiles = {
                showAttachmentSheet = false
                fileAttachmentLauncher.launch(arrayOf("*/*"))
            },
        )
    }

    if (showThinkingSheet) {
        val editable = !isComputer && activeTiers.isNotEmpty() && !activeSession.isReadOnly
        val configured = remember(activeThinkingProfileKey, activeModelId, customTiersMap) {
            ThinkingTierCatalog.configuredTiers(boundCard?.provider, activeModelId, customTiersMap)
        }
        var showTierEditor by remember(activeSession.id, activeModelId) { mutableStateOf(false) }
        var newTierLabel by remember { mutableStateOf("") }
        var newTierWire by remember { mutableStateOf("") }

        MoonswellBottomSheet(onDismissRequest = { showThinkingSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr(R.string.exec_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)

                ThinkingLevelSlider(
                    tiers = activeTiers,
                    selectedTier = activeThinkingTier,
                    thumbStyle = prefs.visual.thinkingThumbStyle,
                    style = prefs.visual.thinkingStyle,
                    onSelectTier = { tier, idx ->
                        val legacy = ThinkingTierCatalog.toLegacyLevel(tier, idx, activeTiers.size)
                        vault.updateSession(activeSession.id) {
                            it.copy(thinkingLevel = legacy, thinkingTierWire = tier.wireValue)
                        }
                    },
                    compact = false,
                )

                ExecutionEntry(activeSession, isStreaming) { value ->
                    vault.updateSession(activeSession.id) { it.copy(execution = value) }
                }
                SliderStyleLink(prefs.visual.thinkingStyle) {
                    showThinkingSheet = false
                    onOpenAppearance()
                }
                if (editable) {
                    TextButton(onClick = { triggerHaptic(); showTierEditor = !showTierEditor }) {
                        Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(R.string.thinking_customize_tiers))
                    }
                }

                // Inline Dynamic Tier Customization Panel (Add / Delete / Reset per Model Profile)
                AnimatedVisibility(visible = editable && showTierEditor) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.38f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HeadingActions {
                                Text(
                                    text = "${tr(R.string.thinking_customize_tiers)} (${configured.size}/8)",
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
                                configured.forEachIndexed { idx, tier ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = scheme.surfaceContainerHigh,
                                        border = BorderStroke(0.8.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = if (configured.size > 2) 4.dp else 10.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = "${tier.localizedLabel()} (${tier.wireValue})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurface,
                                            )
                                            if (configured.size > 2) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = tr(R.string.action_delete),
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .bouncyClickable(focusShape = CircleShape) {
                                                            val nextList = configured.toMutableList().apply { removeAt(idx) }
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

                            if (configured.size < 8) {
                                val wireInput = newTierWire.trim().ifBlank { newTierLabel.trim().lowercase() }
                                val choices = configured + ThinkingTier("candidate", "candidate", wireInput)
                                val accepted = wireInput.matches(Regex("[A-Za-z0-9_:-]{1,40}")) &&
                                    configured.none { it.wireValue.equals(wireInput, true) } &&
                                    com.moonswell.app.data.ThinkingParameters.supported(boundCard?.provider, activeModelId, choices)
                                        .any { it.id == "candidate" }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = newTierLabel,
                                        onValueChange = { newTierLabel = it.take(80) },
                                        modifier = Modifier.weight(1f),
                                        placeholder = { Text(tr(R.string.thinking_tier_label_hint), style = MaterialTheme.typography.labelSmall) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = MaterialTheme.shapes.medium,
                                    )
                                    OutlinedTextField(
                                        value = newTierWire,
                                        onValueChange = { newTierWire = it.take(40) },
                                        modifier = Modifier.weight(1.25f),
                                        placeholder = { Text(tr(R.string.thinking_tier_wire_hint), style = MaterialTheme.typography.labelSmall) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = MaterialTheme.shapes.medium,
                                    )
                                }
                                if (wireInput.isNotBlank() && !accepted) Text(tr(R.string.slider_duplicate),
                                    style = MaterialTheme.typography.bodySmall, color = scheme.error)
                                FilledTonalButton(
                                    onClick = {
                                        val lbl = newTierLabel.trim()
                                        val wire = wireInput
                                        if (lbl.isNotEmpty() && accepted && configured.size < 8) {
                                            triggerHaptic()
                                            val added = ThinkingTier(
                                                id = "custom_${System.currentTimeMillis() % 100000}",
                                                label = lbl,
                                                wireValue = wire,
                                                description = wire,
                                            )
                                            val nextList = configured + added
                                            val nextMap = customTiersMap.toMutableMap().apply { put(activeThinkingProfileKey, nextList) }
                                            onUpdateWorkspace {
                                                it.copy(customThinkingTiersJson = ThinkingTierCatalog.encodeCustomMap(nextMap))
                                            }
                                            newTierLabel = ""
                                            newTierWire = ""
                                        }
                                    },
                                    enabled = newTierLabel.isNotBlank() && accepted,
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
        val prices by pricingRepo.catalog.collectAsStateWithLifecycle()
        val modelDevices = if (BuildConfig.COMPUTER_PREVIEW) devices else emptyList()
        LaunchedEffect(Unit) { computers.refreshDue() }
        MoonswellBottomSheet(onDismissRequest = ::dismissModelPicker) {
            SourceModels(
                vaultSnapshot.apiCards, modelDevices, activeSession.takeIf { newChatGroup == null }, prices,
                header = {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(R.string.chat_select_model),Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { dismissModelPicker(); onNavigateKeys() }) {
                            Text(tr(if (BuildConfig.COMPUTER_PREVIEW) R.string.computer_manage else R.string.action_manage_keys))
                        }
                    }
                    if (newChatGroup == null && (activeSession.messages.isNotEmpty() || !currentDraft().isEmpty) &&
                        (vaultSnapshot.apiCards.size + modelDevices.size > 1 || boundCard == null && !isComputer)) {
                        Text(tr(R.string.computer_history),style = MaterialTheme.typography.bodySmall)
                    }
                    if (newChatGroup == null && activeTiers.size >= 2 && !activeSession.isReadOnly) {
                        ThinkingLevelSlider(tiers = activeTiers, selectedTier = activeThinkingTier,
                            thumbStyle = prefs.visual.thinkingThumbStyle, style = prefs.visual.thinkingStyle,
                            onSelectTier = { tier, index ->
                                vault.updateSession(activeSession.id) {
                                    it.copy(thinkingLevel = ThinkingTierCatalog.toLegacyLevel(tier,index,activeTiers.size),
                                        thinkingTierWire = tier.wireValue)
                                }
                            },compact = true)
                    }
                    if (vaultSnapshot.apiCards.isEmpty() && modelDevices.isEmpty()) {
                        Button(shape = MaterialTheme.shapes.medium, onClick = { dismissModelPicker(); onNavigateKeys() },
                            modifier = Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                            Text(tr(if (BuildConfig.COMPUTER_PREVIEW) R.string.computer_title else R.string.action_add_key))
                        }
                    }
                },
            ) { selected ->
                val preserve = currentDraft()
                if (!preserve.isEmpty) vault.saveDraft(activeSession.id, preserve, latestMessage)
                if (vault.chooseModel(
                    selected, localizedRes.getString(R.string.chat_new_session),
                    activeSession.id, !preserve.isEmpty, newChatGroup,
                )) {
                    triggerHaptic()
                    dismissModelPicker()
                }
            }
        }
    }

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
                                modifier = Modifier.bouncyClickable(focusShape = MaterialTheme.shapes.small, pressedScale = 0.94f) { groupDraft = preset },
                                shape = MaterialTheme.shapes.small,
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
    shape = MaterialTheme.shapes.medium,
                    onClick = {
                        if (titleDraft.trim() != target.title) vault.renameSession(target.id, titleDraft)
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

        MoonswellBottomSheet(onDismissRequest = { showPermissionsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr(R.string.perm_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)

                ApprovalSettings(vault, activeSession, endpointLabel,
                    available.count { !it.startsWith("mcp__") }, prefs.layout.defaultPermissionTemplate) { mode ->
                    onUpdateLayout { it.copy(defaultPermissionTemplate = mode) }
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
                                    modifier = Modifier.bouncyClickable(focusShape = MaterialTheme.shapes.small, pressedScale = 0.94f) {
                                        if (!doc.isPrimary) {
                                            val cur = activeSession.attachedAgentDocNames.toMutableList()
                                            if (doc.name in cur) cur.remove(doc.name) else cur.add(doc.name)
                                            vault.setSessionAttachedAgentDocs(activeSession.id, cur)
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small,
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
                        HeadingActions {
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
                                        text = tr(when {
                                            !phoneUseConnected -> R.string.perm_phone_use_off
                                            Build.VERSION.SDK_INT < 34 -> R.string.phone_manual_short
                                            else -> R.string.perm_phone_use_on
                                        }),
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
    shape = MaterialTheme.shapes.medium,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyMoonswellWelcome(
    greeting: String,
    computer: Boolean,
    boundCard: ApiKeyCard?,
    vaultSnapshot: VaultSnapshot,
    widgetOption: NewSessionWidgetOption,
    showQuickPrompts: Boolean,
    capabilities: List<MentionOption>,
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
        if (boundCard != null || computer) {
            ProviderBrandLogo(provider = boundCard?.provider ?: ProviderType.OPENAI, size = 40.dp)
        } else {
            MoonswellBadgeMark(size = 44.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground,
        )
        Spacer(Modifier.height(16.dp))

        when (widgetOption) {
            NewSessionWidgetOption.GITHUB_HEATMAP -> {
                val grid by produceState<List<List<com.moonswell.app.data.HeatmapCell>>?>(null, vaultSnapshot.usageRecords) {
                    value = withContext(Dispatchers.Default) { UsageAnalytics.buildGithubHeatmap(vaultSnapshot.usageRecords, 16) }
                }
                grid?.let { heatmap -> GithubHeatmapCard(
                    grid = heatmap,
                    isDarkTheme = isDarkTheme,
                    compact = true,
                    surfaceAlpha = surfaceAlpha,
                ) }
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.TODAY_SUMMARY -> {
                val summary by produceState<com.moonswell.app.data.TodayUsageSummary?>(null, vaultSnapshot.usageRecords) {
                    value = withContext(Dispatchers.Default) { UsageAnalytics.summarizeToday(vaultSnapshot.usageRecords) }
                }
                summary?.let { TodaySummaryCard(summary = it, surfaceAlpha = surfaceAlpha) }
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.MINI_TREND -> {
                val series by produceState<List<com.moonswell.app.data.StatsBucket>?>(null, vaultSnapshot.usageRecords) {
                    value = withContext(Dispatchers.Default) {
                        UsageAnalytics.aggregateSeries(vaultSnapshot.usageRecords, StatsTimeRange.DAY_14)
                    }
                }
                series?.let { MiniSevenDayTrendCard(buckets = it, surfaceAlpha = surfaceAlpha) }
                Spacer(Modifier.height(14.dp))
            }
            NewSessionWidgetOption.NONE -> Unit
        }

        if (boundCard == null && !computer) {
            Button(
                onClick = onGoAddKey,
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr(if (BuildConfig.COMPUTER_PREVIEW) R.string.computer_choose else R.string.action_add_key))
            }
        } else if (showQuickPrompts) {
            val prompts = listOfNotNull(
                tr(R.string.chat_quick_prompt_1).takeIf { capabilities.any { it.id == "gen_ui" } },
                tr(R.string.chat_quick_prompt_2).takeIf { capabilities.any { it.id == "gen_ui" } },
                tr(R.string.chat_quick_prompt_3).takeIf { capabilities.any { it.id == "web_search" } },
                tr(R.string.chat_quick_prompt_4).takeIf { capabilities.any { it.id == "phone_use" } },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                prompts.forEach { p ->
                    Surface(
                        modifier = Modifier.bouncyClickable(focusShape = CircleShape, pressedScale = 0.96f) {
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
        Box(modifier = Modifier.size(56.dp).bouncyClickable(focusShape = MaterialTheme.shapes.small, pressedScale = 0.9f, onClick = onRemove)) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 4.dp, end = 4.dp),
                shape = MaterialTheme.shapes.small,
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
                    .size(22.dp),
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
            shape = MaterialTheme.shapes.small,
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
                        .size(48.dp)
                        .clip(CircleShape)
                        .bouncyClickable(focusShape = CircleShape, pressedScale = 0.88f, onClick = onRemove),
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
                        shape = MaterialTheme.shapes.small,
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
                        shape = MaterialTheme.shapes.small,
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
    showMedia: Boolean,
    onLongPress: () -> Unit,
    stepLimit: Int, onChangeSteps: (Int) -> Unit,
    identity: ProviderVisualIdentity,
    frostedAlpha: Float,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val framelessAssistant = identity == ProviderVisualIdentity.OPENAI || identity == ProviderVisualIdentity.ANTHROPIC

    if (message.role == MessageRole.USER) {
        val actionsLabel = tr(R.string.message_options)
        val copyLabel = tr(R.string.action_copy)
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
                shape = MaterialTheme.shapes.large,
                color = userBubbleColor,
                contentColor = userTextColor,
                modifier = Modifier.fillMaxWidth(0.84f)
                    .clip(MaterialTheme.shapes.large)
                    .combinedClickable(onLongClick = onLongPress, onLongClickLabel = actionsLabel,
                        hapticFeedbackEnabled = false, onClick = {})
                    .semantics {
                        customActions = buildList {
                            if (message.content.isNotEmpty()) add(CustomAccessibilityAction(copyLabel) { onCopy(message.content); true })
                            add(CustomAccessibilityAction(actionsLabel) { onLongPress(); true })
                        }
                    },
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
        ToolTimeline(message.toolCalls, message.elapsedMs, stepLimit, onChangeSteps)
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
                    RichMarkdownView(text = message.content, onCopyCode = onCopy,
                        approvedMedia = if (showMedia) message.approvedMedia else emptySet())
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
                        RichMarkdownView(text = message.content, onCopyCode = onCopy,
                        approvedMedia = if (showMedia) message.approvedMedia else emptySet())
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
        val costText = when {
            u?.subscription == true -> tr(R.string.usage_sub)
            u?.pendingPricing == true -> tr(R.string.usage_pending)
            u?.unknownCost == true -> tr(R.string.usage_price_unknown)
            u?.unknownTokens == true -> tr(R.string.usage_unknown)
            else -> "$${String.format(java.util.Locale.US, "%.4f", u?.costUsd ?: 0.0)}"
        }
        val meta = if (u == null) "" else buildList {
            if (!u.unknownTokens || u.totalTokens > 0) {
                add("${TokenEstimator.formatCompactCount(u.totalInputTokens)} → ${TokenEstimator.formatCompactCount(u.outputTokens)}" + cacheBadge)
            }
            if (u.unknownTokens) add(tr(R.string.usage_unknown))
            if (!u.unknownTokens || u.subscription || u.pendingPricing) add(costText)
        }.joinToString(" · ")
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = LocalBackdropLabel.current,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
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
    stepLimit: Int, onChangeSteps: (Int) -> Unit,
    pendingApproval: PendingToolApproval?,
    awaitingHandoff: Boolean,
    paused: HoldReason?, connected: Boolean, reviewAccess: () -> Unit,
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
                isRunning = text.isBlank() && paused == null && pendingApproval == null && !awaitingHandoff,
                identity = identity,
                frostedAlpha = frostedAlpha,
            )
        }
        ToolTimeline(tools, 0L, stepLimit, onChangeSteps, streaming = true)

        // The timeline and the decision card already announce pending approval.
        val showStatus = pendingApproval == null || paused != null || awaitingHandoff
        if (showStatus || text.isNotBlank()) Surface(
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
                if (showStatus) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when {
                        paused != null -> Icon(Icons.Rounded.Pause, null, Modifier.size(18.dp))
                        awaitingHandoff -> Icon(Icons.Rounded.PanTool, null, Modifier.size(18.dp))
                        else -> ProviderThinkingIndicator(size = 18.dp, active = true)
                    }
                    Text(
                        text = when {
                            paused != null -> tr(paused.explanation(connected))
                            awaitingHandoff -> tr(R.string.phone_handoff_chat)
                            text.isBlank() -> tr(R.string.stream_thinking)
                            else -> tr(R.string.stream_generating)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                    )
                }
                if (paused == HoldReason.DISCONNECTED && !connected) {
                    OutlinedButton(shape = MaterialTheme.shapes.medium, onClick = reviewAccess) { Text(tr(R.string.phone_restore)) }
                }
                if (text.isNotBlank()) {
                    RichMarkdownView(text = text, onCopyCode = onCopyCode)
                }
            }
        }
        // Insert at full height before auto-follow. The approval actions must remain below any
        // streaming text so even a response taller than the screen keeps the controls in view.
        pendingApproval?.let { pa ->
            key(pa.id) { ToolApprovalGateCard(pending = pa, onDecision = onApprove) }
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
                        text = if (isRunning) tr(R.string.stream_thinking) else localizedQuantity(R.plurals.thinking_process_chars, thinking.length, thinking.length),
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

private fun copyText(context: Context, text: String, copiedLabel: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Moonswell", text))
    Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
}
