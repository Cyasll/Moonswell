package com.moonswell.app.ui.screens

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moonswell.app.BuildConfig
import com.moonswell.app.R
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.components.CustomTabsHelper
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.update.*
import java.util.Date
import kotlinx.coroutines.launch

@Composable
internal fun UpdateRow(manager: UpdateManager, open: () -> Unit) {
    val ui by manager.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    SettingsNavRow(
        icon = Icons.Rounded.SystemUpdate, iconBg = c.tertiaryContainer, iconTint = c.onTertiaryContainer,
        title = tr(R.string.update_title),
        subtitle = if (ui.notify) tr(R.string.update_available, ui.offer!!.version)
            else tr(R.string.update_installed, BuildConfig.VERSION_NAME),
        badgeText = if (ui.notify) tr(R.string.update_badge) else null, onClick = open,
    )
}

private fun UpdateProblem.label() = when (this) {
    UpdateProblem.NETWORK -> R.string.update_network
    UpdateProblem.LIMIT -> R.string.update_limit
    UpdateProblem.DATA -> R.string.update_data
    UpdateProblem.STORAGE -> R.string.update_storage
    UpdateProblem.DAMAGE -> R.string.update_damage
    UpdateProblem.WRONG_APP -> R.string.update_app
    UpdateProblem.SIGNER -> R.string.update_signer
    UpdateProblem.PERMISSION -> R.string.update_permission
    UpdateProblem.INSTALLER -> R.string.update_installer
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun UpdateSheet(manager: UpdateManager, close: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val ui by manager.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val auto = ui.settings.automatic
    val release = ui.settings.result
    val offer = ui.offer
    val last = ui.settings.lastCheck
    val lastLabel = remember(last) {
        val date = Date(last)
        DateFormat.getMediumDateFormat(context).format(date) + " " + DateFormat.getTimeFormat(context).format(date)
    }
    val downloading = ui.stage == UpdateStage.DOWNLOADING
    val checking = ui.stage == UpdateStage.CHECKING
    MoonswellBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
            .padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr(R.string.update_title), style = MaterialTheme.typography.titleLarge)
                Text(tr(R.string.update_installed, BuildConfig.VERSION_NAME), color = c.onSurfaceVariant)
            }
            Surface(shape = MaterialTheme.shapes.large, color = c.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().toggleable(value = auto, role = Role.Switch, enabled = ui.stage != UpdateStage.INITIAL,
                    onValueChange = manager::automatic).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr(R.string.update_auto), style = MaterialTheme.typography.titleSmall)
                        Text(tr(R.string.update_auto_note), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                    Switch(checked = auto, onCheckedChange = null)
                }
            }
            if (last > 0) Text(tr(R.string.update_checked, lastLabel), style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant)
            if (checking || ui.stage == UpdateStage.VERIFYING) {
                Text(tr(if (checking) R.string.update_checking else R.string.update_verifying))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            ui.error?.let { problem ->
                Text(tr(problem.label()), color = c.error, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (offer != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(tr(R.string.update_available, offer.version), style = MaterialTheme.typography.titleMedium, color = c.primary)
                    Text("APK · " + Formatter.formatShortFileSize(context, offer.size) +
                        (offer.bridgeProtocol?.let { " · Bridge v$it" } ?: ""), style = MaterialTheme.typography.labelLarge)
                    if (offer.notes.isNotBlank()) Text(offer.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (downloading) {
                    val progress = (ui.bytes.toFloat() / offer.size).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(Formatter.formatShortFileSize(context, ui.bytes) + " / " +
                        Formatter.formatShortFileSize(context, offer.size), style = MaterialTheme.typography.labelMedium)
                } else if (ui.idle) {
                    if (ui.ready != null) {
                        Text(tr(R.string.update_verified), style = MaterialTheme.typography.bodySmall)
                        Button(shape = MaterialTheme.shapes.medium, onClick = {
                            scope.launch {
                                val intent = manager.installer() ?: return@launch
                                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                                    runCatching { context.startActivity(intent) }.onFailure { manager.openFailed() }
                            }
                        }) { Text(tr(R.string.update_install)) }
                    } else {
                        Button(shape = MaterialTheme.shapes.medium, onClick = manager::download) {
                            Text(tr(if (ui.error != null) R.string.update_retry else R.string.update_download))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ui.notify) {
                            TextButton(onClick = { manager.setReminder(true); close() }) { Text(tr(R.string.update_later)) }
                            TextButton(onClick = { manager.setReminder(false); close() }) { Text(tr(R.string.update_ignore)) }
                        } else TextButton(onClick = manager::restoreReminder) { Text(tr(R.string.update_resume)) }
                    }
                }
            } else if (release != null && ui.idle && ui.error == null) {
                Text(tr(when {
                    release.tag.isBlank() -> R.string.update_none
                    release.offer == null -> R.string.update_legacy
                    else -> R.string.update_current
                }), style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (checking || downloading) OutlinedButton(shape = MaterialTheme.shapes.medium, onClick = manager::cancel) { Text(tr(R.string.action_cancel)) }
                else FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = { manager.check() }, enabled = ui.idle) { Text(tr(R.string.update_check)) }
                TextButton(onClick = {
                    CustomTabsHelper.launchThemedCustomTab(context, RELEASE_PAGE, c, c.surface.luminance() < 0.5f)
                        .onFailure { manager.openFailed() }
                }) { Text(tr(R.string.update_page)) }
            }
        }
    }
}
