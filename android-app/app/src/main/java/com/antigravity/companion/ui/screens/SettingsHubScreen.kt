package com.antigravity.companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.antigravity.companion.BuildConfig
import com.antigravity.companion.R
import com.antigravity.companion.data.AppPreferencesState
import com.antigravity.companion.data.FontOption
import com.antigravity.companion.data.VaultSnapshot
import com.antigravity.companion.ui.components.MoonflowBadgeMark
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted

@Composable
fun SettingsHubScreen(
    prefs: AppPreferencesState,
    vaultSnapshot: VaultSnapshot,
    onOpenPrivacy: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenVisualStudio: () -> Unit,
    onOpenLayoutStudio: () -> Unit,
    onOpenLanguageSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenKeys: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenAcpPreview: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val surfaceAlpha = if (frosted) 0.78f else 0.94f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = tr(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.onBackground,
            )
        }

        // Moonswell Brand Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerLow.copy(alpha = surfaceAlpha),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    scheme.primaryContainer.copy(alpha = 0.45f),
                                    scheme.surfaceContainerLow.copy(alpha = 0.85f),
                                    scheme.tertiaryContainer.copy(alpha = 0.28f),
                                ),
                            ),
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MoonflowBadgeMark(
                        size = 48.dp,
                        shape = MaterialTheme.shapes.medium,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Moonswell", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        Text(
                            text = tr(
                                R.string.settings_overview_summary,
                                vaultSnapshot.apiCards.size,
                                vaultSnapshot.skills.count { it.enabled },
                                prefs.layout.defaultPermissionTemplate.localizedLabel(),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        item {
            SettingsGroupSection(surfaceAlpha = surfaceAlpha) {
                SettingsNavRow(
                    icon = Icons.Rounded.Shield,
                    iconBg = scheme.secondaryContainer,
                    iconTint = scheme.onSecondaryContainer,
                    title = tr(R.string.release_privacy_title),
                    subtitle = tr(R.string.settings_privacy_summary),
                    onClick = onOpenPrivacy,
                )
            }
        }

        // Group 1: Appearance, Layout & Language
        item {
            SettingsGroupSection(title = tr(R.string.settings_theme_title), surfaceAlpha = surfaceAlpha) {
                SettingsNavRow(
                    icon = Icons.Rounded.Palette,
                    iconBg = scheme.primaryContainer,
                    iconTint = scheme.onPrimaryContainer,
                    title = tr(R.string.settings_theme_title),
                    subtitle = if (prefs.theme.autoMatchProviderTheme) tr(R.string.theme_auto_match) else prefs.theme.preset.localizedLabel(),
                    onClick = onOpenThemeStudio,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Brush,
                    iconBg = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    title = tr(R.string.settings_visual_title),
                    subtitle = if (prefs.visual.customFontName.isNotBlank() && prefs.visual.fontOption == FontOption.CUSTOM_FILE) {
                        prefs.visual.customFontName
                    } else {
                        "${prefs.visual.fontOption.localizedLabel()} · ${prefs.visual.thinkingThumbStyle.localizedLabel()}"
                    },
                    onClick = onOpenVisualStudio,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.DashboardCustomize,
                    iconBg = scheme.secondaryContainer,
                    iconTint = scheme.onSecondaryContainer,
                    title = tr(R.string.settings_layout_title),
                    subtitle = tr(R.string.settings_layout_subtitle),
                    onClick = onOpenLayoutStudio,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Language,
                    iconBg = scheme.primaryContainer,
                    iconTint = scheme.onPrimaryContainer,
                    title = tr(R.string.lang_section_title),
                    subtitle = prefs.workspace.appLanguage.localizedLabel(),
                    onClick = onOpenLanguageSettings,
                )
            }
        }

        // Group 2: Workspace & Integrations
        item {
            SettingsGroupSection(title = tr(R.string.tab_workspace), surfaceAlpha = surfaceAlpha) {
                SettingsNavRow(
                    icon = Icons.Rounded.BarChart,
                    iconBg = scheme.surfaceContainerHighest,
                    iconTint = scheme.onSurface,
                    title = tr(R.string.stats_title),
                    subtitle = tr(R.string.settings_usage_summary, vaultSnapshot.usageRecords.size),
                    onClick = onOpenStats,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Key,
                    iconBg = scheme.surfaceContainerHighest,
                    iconTint = scheme.onSurface,
                    title = tr(R.string.keys_title),
                    subtitle = tr(R.string.settings_keys_summary, vaultSnapshot.apiCards.size),
                    onClick = onOpenKeys,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Extension,
                    iconBg = scheme.surfaceContainerHighest,
                    iconTint = scheme.onSurface,
                    title = tr(R.string.plugins_title),
                    subtitle = tr(R.string.settings_plugins_summary, vaultSnapshot.skills.size, vaultSnapshot.mcpServers.size),
                    onClick = onOpenPlugins,
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Science,
                    iconBg = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    title = tr(R.string.settings_acp_title),
                    subtitle = tr(R.string.settings_acp_subtitle),
                    badgeText = tr(R.string.acp_preview_badge),
                    onClick = onOpenAcpPreview,
                )
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Moonswell · ${tr(R.string.settings_brand_subtitle, BuildConfig.VERSION_NAME)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroupSection(
    title: String? = null,
    surfaceAlpha: Float,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainer.copy(alpha = surfaceAlpha),
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
internal fun SettingsNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(pressedScale = 0.985f, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = scheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badgeText != null) {
                        Surface(
                            shape = CircleShape,
                            color = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
