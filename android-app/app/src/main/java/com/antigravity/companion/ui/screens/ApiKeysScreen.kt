package com.antigravity.companion.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.companion.R
import com.antigravity.companion.data.ApiKeyCard
import com.antigravity.companion.data.ModelPricing
import com.antigravity.companion.data.ModelPricingRepository
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.data.VaultRepository
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.harness.ProviderApiClient
import com.antigravity.companion.harness.TokenEstimator
import com.antigravity.companion.ui.components.MoonflowBottomSheet
import com.antigravity.companion.ui.components.ProviderBrandLogo
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.LocalLocalizedResources
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted
import com.antigravity.companion.ui.theme.ProviderThemes
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeysScreen(
    vaultSnapshot: VaultSnapshot,
    vault: VaultRepository,
    pricingRepo: ModelPricingRepository,
) {
    val context = LocalContext.current
    val localizedRes = LocalLocalizedResources.current ?: context.resources
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val triggerHaptic = rememberHapticTrigger()
    val scope = rememberCoroutineScope()

    val catalog by pricingRepo.catalog.collectAsStateWithLifecycle()
    var syncingPricing by remember { mutableStateOf(false) }
    var testingCardId by remember { mutableStateOf<String?>(null) }
    var editingCard by remember { mutableStateOf<ApiKeyCard?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showPricingSheet by remember { mutableStateOf(false) }

    var pendingSync by remember { mutableStateOf<ApiKeyCard?>(null) }
    fun syncModels(card: ApiKeyCard) {
        testingCardId = card.id
        scope.launch {
            val plain = vault.decryptApiKey(card)
            ProviderApiClient.fetchModels(card, plain)
                .onSuccess { list ->
                    vault.updateCardModels(card.id, list)
                    Toast.makeText(context, localizedRes.getString(R.string.keys_models_synced_toast, list.size), Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_conn_failed), Toast.LENGTH_LONG).show()
                }
            testingCardId = null
        }
    }
    pendingSync?.let { card ->
        com.antigravity.companion.ui.components.PrivacyDialog(
            tr(R.string.release_recipient_title),
            tr(R.string.release_sync_recipient, com.antigravity.companion.security.ReleasePrivacy.recipient(card.baseUrl)),
            onConfirm = {
                pendingSync = null
                syncModels(card)
            },
            onDismiss = { pendingSync = null },
        )
    }
    val surfaceAlpha = if (frosted) 0.80f else 0.94f
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.keys_title), style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
                FilledTonalButton(
                    onClick = {
                        triggerHaptic()
                        editingCard = null
                        showCreateSheet = true
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr(R.string.action_add), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }
        }

        // Model Pricing Live Sync Banner
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.AttachMoney, contentDescription = null, tint = scheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(R.string.keys_pricing_banner, catalog.models.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = if (catalog.source == "models.dev") {
                                tr(R.string.keys_pricing_synced_at, dateFmt.format(Date(catalog.updatedAtMs)))
                            } else {
                                tr(R.string.keys_pricing_builtin)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showPricingSheet = true }) { Text(tr(R.string.keys_view)) }
                    IconButton(
                        enabled = !syncingPricing,
                        onClick = {
                            triggerHaptic()
                            syncingPricing = true
                            scope.launch {
                                pricingRepo.syncFromModelsDev()
                                    .onSuccess { n ->
                                        Toast.makeText(context, localizedRes.getString(R.string.keys_pricing_synced_toast, n), Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: localizedRes.getString(R.string.plugins_sync_failed), Toast.LENGTH_LONG).show()
                                    }
                                syncingPricing = false
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = tr(R.string.keys_sync_pricing_cd), tint = scheme.onSurface)
                    }
                }
            }
        }

        if (vaultSnapshot.apiCards.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = scheme.surfaceContainerLow.copy(alpha = surfaceAlpha),
                    contentColor = scheme.onSurface,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(32.dp))
                        Text(tr(R.string.keys_empty_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        Button(
                            onClick = {
                                editingCard = null
                                showCreateSheet = true
                            },
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr(R.string.action_add_key))
                        }
                    }
                }
            }
        } else {
            items(vaultSnapshot.apiCards, key = { it.id }) { card ->
                val isActive = card.id == vaultSnapshot.activeCard?.id
                val isTesting = testingCardId == card.id
                ApiKeyVaultCard(
                    card = card,
                    isActive = isActive,
                    isTesting = isTesting,
                    surfaceAlpha = surfaceAlpha,
                    onActivate = {
                        triggerHaptic()
                        vault.selectActiveCard(card.id)
                    },
                    onFetchModels = {
                        triggerHaptic()
                        pendingSync = card
                    },
                    onEdit = {
                        editingCard = card
                        showCreateSheet = true
                    },
                    onResetSpend = {
                        triggerHaptic()
                        vault.resetCardSpend(card.id)
                        Toast.makeText(context, localizedRes.getString(R.string.keys_spend_reset_toast), Toast.LENGTH_SHORT).show()
                    },
                    onDelete = {
                        triggerHaptic()
                        vault.deleteApiCard(card.id)
                    },
                )
            }
        }
    }

    // Add / Edit API Key Card Modal
    if (showCreateSheet) {
        ApiKeyEditorSheet(
            initial = editingCard,
            onDismiss = { showCreateSheet = false },
            onSave = { label, provider, baseUrl, plainKey, budget, blockOnExceed, modelId ->
                vault.addOrUpdateApiCard(
                    existingId = editingCard?.id,
                    label = label,
                    provider = provider,
                    baseUrl = baseUrl,
                    plainApiKey = plainKey,
                    budgetLimitUsd = budget,
                    blockWhenExceeded = blockOnExceed,
                    selectedModelId = modelId,
                ) ?: return@ApiKeyEditorSheet
                showCreateSheet = false
                Toast.makeText(context, localizedRes.getString(R.string.keys_saved_encrypted_toast), Toast.LENGTH_SHORT).show()
            },
        )
    }

    // Pricing Catalog Inspection Sheet
    if (showPricingSheet) {
        var query by remember { mutableStateOf("") }
        MoonflowBottomSheet(onDismissRequest = { showPricingSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr(R.string.keys_pricing_sheet_title), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(tr(R.string.keys_pricing_search_hint)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
                val filtered = remember(catalog.models, query) {
                    val q = query.trim().lowercase()
                    catalog.models.values
                        .filter { q.isEmpty() || it.modelId.lowercase().contains(q) || it.providerId.lowercase().contains(q) }
                        .sortedWith(compareByDescending<ModelPricing> { it.isCustomOverride }.thenBy { it.providerId }.thenBy { it.modelId })
                        .take(80)
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    items(filtered, key = { it.modelId }) { m ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = scheme.surfaceContainerLow,
                            contentColor = scheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = m.modelId,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (m.isCustomOverride) tr(R.string.skill_custom_source) else m.providerId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.primary,
                                    )
                                }
                                Text(
                                    text = tr(
                                        R.string.keys_pricing_row_meta,
                                        m.inputPerMillion.toString(),
                                        m.outputPerMillion.toString(),
                                        m.cacheReadPerMillion.toString(),
                                        TokenEstimator.formatCompactCount(m.contextWindow),
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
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
private fun ApiKeyVaultCard(
    card: ApiKeyCard,
    isActive: Boolean,
    isTesting: Boolean,
    surfaceAlpha: Float,
    onActivate: () -> Unit,
    onFetchModels: () -> Unit,
    onEdit: () -> Unit,
    onResetSpend: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(motion.sizeSpring)
            .bouncyClickable(pressedScale = 0.985f, onClick = onActivate),
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerLow.copy(alpha = surfaceAlpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) scheme.primary else scheme.outlineVariant.copy(alpha = 0.4f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                    ) {
                        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            ProviderBrandLogo(provider = card.provider, size = 21.dp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = card.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isActive) {
                                Surface(
                                    shape = CircleShape,
                                    color = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(11.dp), tint = scheme.primary)
                                        Text(tr(R.string.keys_default_badge), style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer)
                                    }
                                }
                            }
                        }
                        Text(
                            text = "${card.keyHint} · ${card.selectedModelId}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = tr(R.string.action_edit), tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = tr(R.string.action_delete), tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                // Budget Cap Progress Meter
                val limit = card.budgetLimitUsd
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (limit != null) {
                                "$${String.format("%.4f", card.spentUsd)} / $${String.format("%.2f", limit)}"
                            } else {
                                tr(R.string.keys_spent_only, String.format("%.4f", card.spentUsd))
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (card.isBudgetExceeded) scheme.error else scheme.onSurface,
                        )
                        if (card.spentUsd > 0.0) {
                            TextButton(
                                onClick = onResetSpend,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(tr(R.string.keys_reset_spend), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (limit != null && limit > 0.0) {
                        val barColor = when {
                            card.budgetUsageRatio >= 1.0f -> scheme.error
                            card.budgetUsageRatio >= 0.8f -> Color(0xFFF59E0B)
                            else -> Color(0xFF22C55E)
                        }
                        LinearProgressIndicator(
                            progress = { card.budgetUsageRatio.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = barColor,
                            trackColor = scheme.surfaceContainerHighest,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onFetchModels,
                    enabled = !isTesting,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isTesting) tr(R.string.plugins_syncing) else tr(R.string.keys_sync_models_count, card.availableModels.size),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ApiKeyEditorSheet(
    initial: ApiKeyCard?,
    onDismiss: () -> Unit,
    onSave: (
        label: String,
        provider: ProviderType,
        baseUrl: String,
        plainKey: String?,
        budgetLimitUsd: Double?,
        blockOnExceed: Boolean,
        modelId: String,
    ) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var provider by remember { mutableStateOf(initial?.provider ?: ProviderType.OPENAI) }
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: provider.defaultBaseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var budgetText by remember { mutableStateOf(initial?.budgetLimitUsd?.toString() ?: "") }
    var blockOnExceed by remember { mutableStateOf(initial?.blockWhenBudgetExceeded ?: true) }
    var modelId by remember { mutableStateOf(initial?.selectedModelId ?: provider.defaultModels.first()) }
    val keyRequired = initial?.reusableEncryptedKey(provider, baseUrl) == null

    MoonflowBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = tr(if (initial == null) R.string.keys_new else R.string.keys_edit),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface,
                )
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProviderType.entries.forEach { pt ->
                        val selected = provider == pt
                        Surface(
                            modifier = Modifier.bouncyClickable(pressedScale = 0.95f) {
                                provider = pt
                                if (initial == null) {
                                    baseUrl = pt.defaultBaseUrl
                                    modelId = pt.defaultModels.firstOrNull().orEmpty()
                                }
                            },
                            shape = CircleShape,
                            color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ProviderBrandLogo(
                                    provider = pt,
                                    size = 15.dp,
                                    openAiTint = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                )
                                Text(
                                    text = pt.localizedLabel(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.keys_field_name)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(tr(if (keyRequired) R.string.keys_field_required else R.string.keys_field_new_key_hint))
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.keys_base_url)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.keys_field_default_model)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(tr(R.string.keys_field_budget_hint)) },
                    placeholder = { Text("10.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(tr(R.string.keys_field_block_exceed), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                    Switch(checked = blockOnExceed, onCheckedChange = { blockOnExceed = it })
                }
            }
            item {
                Button(
                    onClick = {
                        onSave(
                            label,
                            provider,
                            baseUrl,
                            apiKey.takeIf { it.isNotBlank() },
                            budgetText.trim().toDoubleOrNull(),
                            blockOnExceed,
                            modelId,
                        )
                    },
                    enabled = !keyRequired || apiKey.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(tr(R.string.action_save))
                }
            }
        }
    }
}
