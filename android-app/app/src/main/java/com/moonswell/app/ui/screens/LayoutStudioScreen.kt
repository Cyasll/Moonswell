package com.moonswell.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.*
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr

private fun DockTabId.previewDestination(displayLabel: String = label): NavDockDestination = when (this) {
    DockTabId.WORKSPACE -> NavDockDestination(id, displayLabel, Icons.Outlined.AutoAwesome, Icons.Rounded.AutoAwesome)
    DockTabId.STATS -> NavDockDestination(id, displayLabel, Icons.Outlined.BarChart, Icons.Rounded.BarChart)
    DockTabId.PLUGINS -> NavDockDestination(id, displayLabel, Icons.Outlined.Extension, Icons.Rounded.Extension)
    DockTabId.KEYS -> NavDockDestination(id, displayLabel, Icons.Outlined.Key, Icons.Rounded.Key)
    DockTabId.SETTINGS -> NavDockDestination(id, displayLabel, Icons.Outlined.Tune, Icons.Rounded.Tune)
}

@Composable
internal fun ChatLayoutSettings(layout: LayoutConfig, update: UpdateLayout) {
    val c = MaterialTheme.colorScheme
    PreferenceSwitch(tr(R.string.layout_telemetry_hud), layout.showTelemetryHudBar) { value ->
        update { it.copy(showTelemetryHudBar = value) }
    }
    PreferenceSwitch(tr(R.string.layout_quick_prompts), layout.showQuickPrompts) { value ->
        update { it.copy(showQuickPrompts = value) }
    }
    Text(tr(R.string.layout_new_session_widget), style = MaterialTheme.typography.titleSmall)
    ChoiceGroup(NewSessionWidgetOption.entries.map { it.localizedLabel() }, layout.newSessionWidget.ordinal) { i ->
        update { it.copy(newSessionWidget = NewSessionWidgetOption.entries[i]) }
    }
    SettingsDivider()
    Text(tr(R.string.appearance_dock), style = MaterialTheme.typography.titleMedium)
    val order = LayoutSanitizer.sanitizeDockOrder(layout.dockOrder)
    var working by remember(order) { mutableStateOf(order) }
    var preview by rememberSaveable { mutableStateOf(DockTabId.WORKSPACE.id) }
    val items = layout.copy(dockOrder = working).visibleDockTabs.map { it.previewDestination(it.localizedLabel()) }
    val selected = items.firstOrNull { it.route == preview }?.route ?: items.first().route
    Column(Modifier.fillMaxWidth().background(c.surface, MaterialTheme.shapes.medium).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)
            .background(c.surfaceContainerHigh, MaterialTheme.shapes.medium).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Text(tr(R.string.chat_input_placeholder), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant)
            Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
        }
        FloatingNavDock(destinations = items, selectedRoute = selected, compactIconOnly = layout.compactDockIconsOnly,
            applyNavigationBarsPadding = false, onSelect = { preview = it.route })
    }
    PreferenceSwitch(tr(R.string.layout_icons_only), layout.compactDockIconsOnly) { value ->
        update { it.copy(compactDockIconsOnly = value) }
    }
    DockOrder(layout, working, onPreview = { working = it }, update)
    TextButton(onClick = {
        update { it.copy(dockOrder = DockTabId.entries, hiddenDockTabs = emptySet(), compactDockIconsOnly = false) }
    }) { Text(tr(R.string.appearance_reset_dock)) }
}

@Composable
private fun DockOrder(layout: LayoutConfig, order: List<DockTabId>, onPreview: (List<DockTabId>) -> Unit, update: UpdateLayout) {
    val c = MaterialTheme.colorScheme
    val heights = remember { mutableMapOf<DockTabId, Float>() }
    val haptic = rememberHapticTrigger()
    var dragged by remember { mutableStateOf<DockTabId?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    var pending by remember { mutableStateOf(order) }
    val actual = LayoutSanitizer.sanitizeDockOrder(layout.dockOrder)
    fun save(next: List<DockTabId>) {
        onPreview(next)
        if (next != actual) update { it.copy(dockOrder = next) }
    }
    val up = tr(R.string.appearance_up)
    val down = tr(R.string.appearance_down)
    Text(tr(R.string.layout_drag_reorder), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
    Column {
        order.forEachIndexed { index, tab ->
            key(tab) {
                val visible = tab.required || tab !in layout.hiddenDockTabs
                val moving = dragged == tab
                val label = tab.localizedLabel()
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().onSizeChanged { heights[tab] = it.height.toFloat() }
                    .zIndex(if (moving) 1f else 0f)
                    .graphicsLayer { translationY = if (moving) shift else 0f }
                    .background(if (moving) c.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                        MaterialTheme.shapes.medium).heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        Box(Modifier.size(48.dp).pointerInput(tab, actual) {
                            detectVerticalDragGestures(
                                onDragStart = { pending = actual; dragged = tab; shift = 0f; haptic() },
                                onDragCancel = { dragged = null; shift = 0f; onPreview(actual) },
                                onDragEnd = { dragged = null; shift = 0f; save(pending) },
                                onVerticalDrag = { event, dy ->
                                    event.consume()
                                    shift += dy
                                    val i = pending.indexOf(tab)
                                    val direction = if (shift > 0) 1 else -1
                                    val target = pending.getOrNull(i + direction)
                                    val distance = target?.let { heights[it] }
                                    if (distance != null && kotlin.math.abs(shift) > distance * .64f) {
                                        pending = LayoutSanitizer.moveItem(pending, i, i + direction)
                                        shift -= direction * distance
                                        onPreview(pending)
                                    }
                                },
                            )
                        }.bouncyClickable { menu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.DragIndicator, tr(R.string.layout_drag_cd) + " · " + label,
                                tint = c.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            listOf(-1 to up, 1 to down).forEach { (direction, title) ->
                                DropdownMenuItem(text = { Text(title) }, enabled = index + direction in order.indices,
                                    onClick = {
                                        menu = false
                                        save(LayoutSanitizer.moveItem(order, index, index + direction))
                                    })
                            }
                        }
                    }
                    Icon(tab.previewDestination().selectedIcon, null, Modifier.size(18.dp), tint = c.primary)
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (tab.required) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Lock, tr(R.string.session_filter_pinned), Modifier.size(18.dp),
                            tint = c.onSurfaceVariant)
                    } else Switch(checked = visible, modifier = Modifier.semantics { contentDescription = label },
                        onCheckedChange = { show ->
                            update { cur ->
                                cur.copy(hiddenDockTabs = if (show) cur.hiddenDockTabs - tab else cur.hiddenDockTabs + tab)
                            }
                        })
                }
            }
        }
    }
}
