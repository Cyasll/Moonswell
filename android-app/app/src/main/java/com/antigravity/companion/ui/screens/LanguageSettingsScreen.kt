package com.antigravity.companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.AppLanguage
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalSurfaceFrosted

@Composable
fun LanguageSettingsScreen(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val frosted = LocalSurfaceFrosted.current
    val surfaceAlpha = if (frosted) 0.80f else 0.94f
    val triggerHaptic = rememberHapticTrigger()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(R.string.lang_section_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onBackground,
                    )
                    Text(
                        text = tr(R.string.lang_section_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(AppLanguage.entries, key = { it.id }) { lang ->
            val selected = selectedLanguage == lang
            val codeBadge = when (lang) {
                AppLanguage.SYSTEM -> "AUTO"
                AppLanguage.ZH_CN -> "ZH"
                AppLanguage.EN -> "EN"
                AppLanguage.JA -> "JA"
                AppLanguage.KO -> "KO"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClickable(pressedScale = 0.985f) {
                        triggerHaptic()
                        if (!selected) {
                            onSelectLanguage(lang)
                        }
                    },
                shape = MaterialTheme.shapes.large,
                color = if (selected) scheme.primaryContainer.copy(alpha = 0.72f) else scheme.surfaceContainer.copy(alpha = surfaceAlpha),
                contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.38f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) scheme.primary else scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lang == AppLanguage.SYSTEM) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = codeBadge,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = lang.localizedLabel(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                        )
                        if (lang == AppLanguage.SYSTEM) {
                            Text(
                                text = tr(R.string.lang_system_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
