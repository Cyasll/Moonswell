package com.antigravity.companion.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.WorkspaceConfig
import com.antigravity.companion.ui.components.CustomTabsHelper
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.tr

@Composable
fun AcpPreviewScreen(
    workspace: WorkspaceConfig,
    isDarkTheme: Boolean,
    onUpdateWorkspace: ((WorkspaceConfig) -> WorkspaceConfig) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val triggerHaptic = rememberHapticTrigger()
    var remoteUrlDraft by remember(workspace.remoteWebUrl) { mutableStateOf(workspace.remoteWebUrl) }
    var acpEndpointDraft by remember(workspace.acpPreviewEndpoint) { mutableStateOf(workspace.acpPreviewEndpoint) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.action_back))
                }
                Text(tr(R.string.acp_title), style = MaterialTheme.typography.headlineSmall, color = scheme.onBackground)
            }
        }

        // Antigravity Remote (Chrome Custom Tab)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = scheme.primary)
                        Text("Antigravity Remote", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }
                    OutlinedTextField(
                        value = remoteUrlDraft,
                        onValueChange = { remoteUrlDraft = it },
                        label = { Text(tr(R.string.acp_remote_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    )
                    val openFailedMsg = tr(R.string.chat_open_remote_failed)
                    Button(
                        onClick = {
                            triggerHaptic()
                            onUpdateWorkspace { it.copy(remoteWebUrl = remoteUrlDraft) }
                            CustomTabsHelper.launchThemedCustomTab(
                                context = context,
                                rawUrl = remoteUrlDraft,
                                colorScheme = scheme,
                                isDarkTheme = isDarkTheme,
                            ).onFailure { err ->
                                Toast.makeText(context, err.message ?: openFailedMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(tr(R.string.acp_open_remote))
                    }
                }
            }
        }

        // ACP Preview Interface
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.tertiaryContainer.copy(alpha = 0.42f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.5f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Science, contentDescription = null, tint = scheme.tertiary)
                            Text("Antigravity ACP", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        }
                        Surface(shape = CircleShape, color = scheme.tertiary, contentColor = scheme.onTertiary) {
                            Text(
                                text = tr(R.string.acp_preview_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = acpEndpointDraft,
                        onValueChange = { acpEndpointDraft = it },
                        label = { Text(tr(R.string.acp_gateway_url)) },
                        placeholder = { Text("wss://agy.example.com/acp") },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    )
                    val savedToast = tr(R.string.acp_saved_toast)
                    Button(
                        onClick = {
                            triggerHaptic()
                            onUpdateWorkspace { it.copy(acpPreviewEndpoint = acpEndpointDraft) }
                            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(tr(R.string.acp_save_config))
                    }
                }
            }
        }
    }
}
