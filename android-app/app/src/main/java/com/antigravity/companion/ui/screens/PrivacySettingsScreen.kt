package com.antigravity.companion.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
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
import com.antigravity.companion.R
import com.antigravity.companion.harness.AgentExecutionManager
import com.antigravity.companion.security.ReleasePrivacy
import com.antigravity.companion.system.AppNotificationManager
import com.antigravity.companion.ui.components.PrivacyDialog
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted

@Composable
fun PrivacySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settingsContext = LocalActivity.current ?: context
    val scheme = MaterialTheme.colorScheme
    val surfaceAlpha = if (LocalSurfaceFrosted.current) 0.78f else 0.94f
    val revokedMessage = tr(R.string.release_revoked)
    var showLocation by rememberSaveable { mutableStateOf(false) }
    var showNotices by rememberSaveable { mutableStateOf(false) }
    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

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
            Text(
                text = tr(R.string.release_privacy_body),
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        item {
            SettingsGroupSection(surfaceAlpha = surfaceAlpha) {
                SettingsNavRow(
                    icon = Icons.Rounded.Shield,
                    iconBg = scheme.secondaryContainer,
                    iconTint = scheme.onSecondaryContainer,
                    title = tr(R.string.release_revoke),
                    onClick = {
                        AgentExecutionManager.stopActiveTurn(context)
                        ReleasePrivacy.revoke(context)
                        Toast.makeText(context, revokedMessage, Toast.LENGTH_SHORT).show()
                    },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Settings,
                    iconBg = scheme.primaryContainer,
                    iconTint = scheme.onPrimaryContainer,
                    title = tr(R.string.release_os_settings),
                    onClick = { AppNotificationManager.openAppDetailsSettings(settingsContext) },
                )
                SettingsNavRow(
                    icon = Icons.Rounded.LocationOn,
                    iconBg = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    title = tr(R.string.release_photo_location),
                    onClick = { showLocation = true },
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

    if (showLocation) {
        PrivacyDialog(
            title = tr(R.string.release_photo_location),
            detail = tr(R.string.release_photo_explain),
            onConfirm = {
                showLocation = false
                val permission = Manifest.permission.ACCESS_MEDIA_LOCATION
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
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
