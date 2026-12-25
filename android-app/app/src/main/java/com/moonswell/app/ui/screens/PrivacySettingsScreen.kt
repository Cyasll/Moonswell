package com.moonswell.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Storage
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.moonswell.app.R
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.security.ReleasePrivacy
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.ui.components.PrivacyDialog
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalSurfaceFrosted

@Composable
fun PrivacySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settingsContext = LocalActivity.current ?: context
    val scheme = MaterialTheme.colorScheme
    val surfaceAlpha = if (LocalSurfaceFrosted.current) 0.78f else 0.94f
    val permission = Manifest.permission.ACCESS_MEDIA_LOCATION
    fun allowed() = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    var showData by rememberSaveable { mutableStateOf(false) }
    var revoke by rememberSaveable { mutableStateOf(false) }
    var revoked by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        granted = allowed()
        if (granted) denied = false
        onPauseOrDispose { }
    }
    var showLocation by rememberSaveable { mutableStateOf(false) }
    var showNotices by rememberSaveable { mutableStateOf(false) }
    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.action_back))
                }
                Text(tr(R.string.release_privacy_title), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            SettingsGroupSection(surfaceAlpha = surfaceAlpha) {
                SettingsNavRow(
                    icon = Icons.Rounded.Storage,
                    iconBg = scheme.primaryContainer,
                    iconTint = scheme.onPrimaryContainer,
                    title = tr(R.string.privacy_data),
                    onClick = { showData = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.LocationOn,
                    iconBg = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    title = tr(R.string.privacy_photo),
                    subtitle = tr(when {
                        granted -> R.string.privacy_granted
                        denied -> R.string.privacy_location_settings
                        else -> R.string.privacy_not_granted
                    }),
                    onClick = {
                        if (denied || granted) AppNotificationManager.openAppDetailsSettings(settingsContext)
                        else showLocation = true
                    },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Shield,
                    iconBg = scheme.secondaryContainer,
                    iconTint = scheme.onSecondaryContainer,
                    title = tr(R.string.release_revoke),
                    subtitle = if (revoked) tr(R.string.release_revoked) else null,
                    onClick = { revoke = true },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Settings,
                    iconBg = scheme.primaryContainer,
                    iconTint = scheme.onPrimaryContainer,
                    title = tr(R.string.release_os_settings),
                    onClick = { AppNotificationManager.openAppDetailsSettings(settingsContext) },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Description,
                    iconBg = scheme.surfaceContainerHighest,
                    iconTint = scheme.onSurface,
                    title = tr(R.string.release_notices),
                    onClick = { showNotices = true },
                )
            }
        }
    }

    if (showData) {
        AlertDialog(onDismissRequest = { showData = false },
            title = { Text(tr(R.string.privacy_data)) },
            text = { Text(tr(R.string.release_privacy_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = { showData = false }) { Text(tr(R.string.action_close)) }
            })
    }
    if (revoke) {
        PrivacyDialog(
            title = tr(R.string.release_revoke),
            detail = tr(R.string.privacy_revoke_body),
            confirm = tr(R.string.privacy_stop_revoke),
            onConfirm = {
                revoke = false
                AgentExecutionManager.stopActiveTurn(context)
                ReleasePrivacy.revoke(context)
                revoked = true
            },
            onDismiss = { revoke = false },
        )
    }
    if (showLocation) {
        PrivacyDialog(
            title = tr(R.string.release_photo_location),
            detail = tr(R.string.release_photo_explain),
            onConfirm = {
                showLocation = false
                if (allowed()) {
                    AppNotificationManager.openAppDetailsSettings(settingsContext)
                } else {
                    requestLocation.launch(permission)
                }
            },
            onDismiss = { showLocation = false },
        )
    }
    if (showNotices) {
        val notices = remember { context.assets.open("third-party-notices.txt").bufferedReader().use { it.readLines() } }
        AlertDialog(
            onDismissRequest = { showNotices = false },
            title = { Text(tr(R.string.release_notices)) },
            text = {
                LazyColumn {
                    items(notices.size) { index -> Text(notices[index], style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotices = false }) { Text(tr(R.string.action_confirm)) }
            },
        )
    }
}
