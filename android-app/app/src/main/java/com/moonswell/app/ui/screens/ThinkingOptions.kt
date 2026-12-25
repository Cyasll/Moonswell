package com.moonswell.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.ThinkingLevelSlider
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.localizedQuantity
import com.moonswell.app.ui.i18n.tr

internal typealias UpdateArt = ((VisualBrandingConfig) -> VisualBrandingConfig) -> Unit

@Composable
internal fun ArtworkStyle.artName() = tr(when (this) {
    ArtworkStyle.MOONSWELL -> R.string.art_moon
    ArtworkStyle.EXPRESSIVE -> R.string.art_expressive
    ArtworkStyle.ORBIT -> R.string.art_orbit
    ArtworkStyle.ECLIPSE -> R.string.art_eclipse
})

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArtOptions(selected: ArtworkStyle?, choose: (ArtworkStyle) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (style in ArtworkStyle.entries) {
            FilterChip(shape = MaterialTheme.shapes.small, selected = selected == style, onClick = { choose(style) },
                label = { Text(style.artName()) },
                leadingIcon = if (selected == style) {
                    { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                } else null)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoonOptions(visual: VisualBrandingConfig, update: UpdateArt) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (thumb in ThinkingThumbStyle.entries) {
            FilterChip(shape = MaterialTheme.shapes.small, selected = visual.thinkingThumbStyle == thumb,
                onClick = { update { it.copy(thinkingThumbStyle = thumb) } },
                leadingIcon = { Icon(if (thumb == ThinkingThumbStyle.LUNAR_PHASE) Icons.Rounded.DarkMode
                    else Icons.Rounded.Circle, null, Modifier.size(16.dp)) },
                label = { Text(thumb.localizedLabel()) })
        }
    }
}

@Composable
internal fun SliderStyleLink(selected: ArtworkStyle, onOpen: () -> Unit) {
    SettingRow(Icons.Rounded.Palette, tr(R.string.slider_style), selected.artName(), true, click = onOpen)
}

@Composable
internal fun SliderPreview(visual: VisualBrandingConfig, update: UpdateArt) {
    val tiers = remember { ThinkingTierCatalog.defaultTiersFor(ProviderType.CUSTOM, "") }
    var preview by rememberSaveable { mutableIntStateOf(3.coerceAtMost(tiers.lastIndex)) }
    if (tiers.isNotEmpty()) ThinkingLevelSlider(tiers, tiers[preview.coerceIn(tiers.indices)], { _, index -> preview = index },
        thumbStyle = visual.thinkingThumbStyle, compact = false, style = visual.thinkingStyle)
    ArtOptions(visual.thinkingStyle) { art -> update { it.copy(thinkingStyle = art) } }
    if (visual.thinkingStyle == ArtworkStyle.MOONSWELL) MoonOptions(visual, update)
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String,
                       enabled: Boolean, expanded: Boolean? = null, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, enabled = enabled, color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.large) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(when (expanded) {
                null -> Icons.Rounded.ChevronRight
                false -> Icons.Rounded.ExpandMore
                true -> Icons.Rounded.ExpandLess
            }, null)
        }
    }
}

@Composable
internal fun ExecutionEntry(session: ChatSession, running: Boolean, apply: (ExecutionLimits) -> Unit) {
    var opened by rememberSaveable(session.id) { mutableStateOf(false) }
    val remote = session.remoteDeviceId != null
    val limits = session.execution
    val summary = when {
        remote -> tr(R.string.exec_remote)
        limits.unlimited -> tr(R.string.exec_unlimited)
        limits.rounds != null -> localizedQuantity(R.plurals.exec_count, limits.rounds, limits.rounds)
        else -> tr(R.string.exec_default)
    }
    val label = listOfNotNull(summary, limits.minutes?.let { tr(R.string.exec_duration, it) },
        limits.costUsd?.takeUnless { remote }?.let { "USD $it" }).joinToString(" · ")
    SettingRow(Icons.Rounded.Tune, tr(R.string.exec_settings), label, !running && !session.isReadOnly) { opened = true }
    if (opened && !running) LimitEditor(limits, remote, dismiss = { opened = false }) {
        apply(it)
        opened = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LimitEditor(initial: ExecutionLimits, remote: Boolean, dismiss: () -> Unit, save: (ExecutionLimits) -> Unit) {
    var rounds by rememberSaveable { mutableStateOf(initial.rounds?.toString().orEmpty()) }
    var unlimited by rememberSaveable { mutableStateOf(initial.unlimited) }
    var minutes by rememberSaveable { mutableStateOf(initial.minutes?.toString().orEmpty()) }
    var cost by rememberSaveable { mutableStateOf(initial.costUsd?.toString().orEmpty()) }
    val invalidRounds = !remote && !unlimited && rounds.isNotBlank() && (rounds.toIntOrNull() ?: 0) <= 0
    val invalidTime = minutes.isNotBlank() && (minutes.toIntOrNull() ?: 0) <= 0
    val parsedCost = cost.replace(',', '.').toDoubleOrNull()
    val invalidCost = !remote && cost.isNotBlank() && (parsedCost == null || parsedCost <= 0 || !parsedCost.isFinite())
    val valid = !(invalidRounds || invalidTime || invalidCost)
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(onDismissRequest = dismiss, title = { Text(tr(R.string.exec_settings)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (remote) Text(tr(R.string.exec_remote))
            if (!remote) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in listOf(28, 80, 300)) {
                        FilterChip(shape = MaterialTheme.shapes.small, selected = !unlimited && rounds == n.toString(),
                            onClick = { unlimited = false; rounds = n.toString() }, label = { Text(localizedQuantity(R.plurals.exec_count, n, n)) })
                    }
                }
                OutlinedTextField(value = rounds, onValueChange = { rounds = it.filter(Char::isDigit) },
                    label = { Text(tr(R.string.exec_custom)) }, enabled = !unlimited, singleLine = true,
                    keyboardOptions = number, isError = invalidRounds, modifier = Modifier.fillMaxWidth())
                PreferenceSwitch(tr(R.string.exec_no_cap), unlimited) { unlimited = it }
                if (unlimited) Text(tr(R.string.exec_limits), color = MaterialTheme.colorScheme.primary)
                else if (rounds.isEmpty()) Text(tr(R.string.exec_auto_limits), style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit) },
                label = { Text(tr(R.string.exec_min)) }, singleLine = true, keyboardOptions = number,
                isError = invalidTime, modifier = Modifier.fillMaxWidth())
            if (!remote) {
                OutlinedTextField(cost, { cost = it.trim() }, label = { Text(tr(R.string.exec_price)) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = invalidCost, modifier = Modifier.fillMaxWidth())
                if (cost.isNotBlank() && !invalidCost) Text(tr(R.string.exec_tip), style = MaterialTheme.typography.bodySmall)
            }
            if (!valid) Text(tr(R.string.exec_invalid), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { unlimited = false; rounds = ""; minutes = ""; cost = "" }) { Text(tr(R.string.exec_restore)) }
        }
    }, dismissButton = { TextButton(onClick = dismiss) { Text(tr(R.string.action_cancel)) } },
        confirmButton = {
            Button(shape = MaterialTheme.shapes.medium, enabled = valid, onClick = {
                val value = if (remote) initial.copy(minutes = minutes.toIntOrNull())
                else ExecutionLimits(rounds.toIntOrNull().takeUnless { unlimited }, unlimited, minutes.toIntOrNull(), parsedCost)
                if (value.isValid()) save(value)
            }) { Text(tr(R.string.exec_save)) }
        })
}
