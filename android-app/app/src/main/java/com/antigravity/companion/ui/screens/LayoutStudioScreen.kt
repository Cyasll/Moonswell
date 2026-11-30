package com.antigravity.companion.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.antigravity.companion.R
import com.antigravity.companion.data.DockTabId
import com.antigravity.companion.data.LayoutConfig
import com.antigravity.companion.data.LayoutSanitizer
import com.antigravity.companion.data.NewSessionWidgetOption
import com.antigravity.companion.data.PermissionTemplate
import com.antigravity.companion.ui.components.FloatingNavDock
import com.antigravity.companion.ui.components.NavDockDestination
import com.antigravity.companion.ui.components.bouncyClickable
import com.antigravity.companion.ui.components.rememberHapticTrigger
import com.antigravity.companion.ui.i18n.localizedLabel
import com.antigravity.companion.ui.i18n.tr
import com.antigravity.companion.ui.theme.LocalAntigravityMotion

private fun DockTabId.previewDestination(displayLabel: String = label): NavDockDestination = when (this) {
    DockTabId.WORKSPACE -> NavDockDestination(id, displayLabel, Icons.Outlined.AutoAwesome, Icons.Rounded.AutoAwesome)
    DockTabId.STATS -> NavDockDestination(id, displayLabel, Icons.Outlined.BarChart, Icons.Rounded.BarChart)
    DockTabId.PLUGINS -> NavDockDestination(id, displayLabel, Icons.Outlined.Extension, Icons.Rounded.Extension)
    DockTabId.KEYS -> NavDockDestination(id, displayLabel, Icons.Outlined.Key, Icons.Rounded.Key)
    DockTabId.SETTINGS -> NavDockDestination(id, displayLabel, Icons.Outlined.Tune, Icons.Rounded.Tune)
}

@Composable
fun LayoutStudioScreen(
    layout: LayoutConfig,
    onUpdateLayout: ((LayoutConfig) -> LayoutConfig) -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    val triggerHaptic = rememberHapticTrigger()
    val density = LocalDensity.current

    val orderedDock = LayoutSanitizer.sanitizeDockOrder(layout.dockOrder)
    val latestOrder by rememberUpdatedState(orderedDock)
    var previewSelectedRoute by remember { mutableStateOf(DockTabId.WORKSPACE.id) }

    // Live drag-and-drop state
    var draggedTab by remember { mutableStateOf<DockTabId?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowStepPx = with(density) { 64.dp.toPx() }

    val previewDestinations = layout.visibleDockTabs.map { it.previewDestination(it.localizedLabel()) }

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
                Text(
                    text = tr(R.string.layout_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        triggerHaptic()
                        onUpdateLayout { LayoutConfig() }
                    },
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr(R.string.action_reset))
                }
            }
        }

        // Live Interactive Dock Preview
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerLow.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 16.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(tr(R.string.layout_live_preview), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    FloatingNavDock(
                        destinations = previewDestinations,
                        selectedRoute = previewSelectedRoute,
                        compactIconOnly = layout.compactDockIconsOnly,
                        applyNavigationBarsPadding = false,
                        onSelect = { previewSelectedRoute = it.route },
                    )
                }
            }
        }

        // Modern Drag-and-Drop Dock Reorder Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(motion.sizeSpring),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Dock, contentDescription = null, tint = scheme.primary)
                            Text(tr(R.string.layout_drag_reorder), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(tr(R.string.layout_icons_only), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            Switch(
                                checked = layout.compactDockIconsOnly,
                                onCheckedChange = { v ->
                                    triggerHaptic()
                                    onUpdateLayout { it.copy(compactDockIconsOnly = v) }
                                },
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        orderedDock.forEach { tab ->
                            val visible = tab.required || tab !in layout.hiddenDockTabs
                            val isDragging = draggedTab == tab
                            val scale by animateFloatAsState(
                                targetValue = if (isDragging) 1.03f else 1f,
                                animationSpec = motion.spatialSpring,
                                label = "dragScale",
                            )
                            val elev by animateDpAsState(
                                targetValue = if (isDragging) 10.dp else 0.dp,
                                label = "dragElevation",
                            )

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isDragging) scheme.primaryContainer else scheme.surfaceContainerLow,
                                contentColor = if (isDragging) scheme.onPrimaryContainer else scheme.onSurface,
                                shadowElevation = elev,
                                border = if (isDragging) BorderStroke(1.5.dp, scheme.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        scaleX = scale
                                        scaleY = scale
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Tactile Drag Handle
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .pointerInput(tab) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        triggerHaptic()
                                                        draggedTab = tab
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggedTab = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragEnd = {
                                                        draggedTab = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount
                                                        val currentList = latestOrder
                                                        val curIdx = currentList.indexOf(tab)
                                                        if (curIdx >= 0) {
                                                            if (dragOffsetY > rowStepPx * 0.65f && curIdx < currentList.lastIndex) {
                                                                triggerHaptic()
                                                                val moved = LayoutSanitizer.moveItem(currentList, curIdx, curIdx + 1)
                                                                onUpdateLayout { it.copy(dockOrder = moved) }
                                                                dragOffsetY -= rowStepPx
                                                            } else if (dragOffsetY < -rowStepPx * 0.65f && curIdx > 0) {
                                                                triggerHaptic()
                                                                val moved = LayoutSanitizer.moveItem(currentList, curIdx, curIdx - 1)
                                                                onUpdateLayout { it.copy(dockOrder = moved) }
                                                                dragOffsetY += rowStepPx
                                                            }
                                                        }
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragIndicator,
                                            contentDescription = tr(R.string.layout_drag_cd),
                                            tint = if (isDragging) scheme.primary else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }

                                    Icon(
                                        imageVector = tab.previewDestination().selectedIcon,
                                        contentDescription = null,
                                        tint = if (isDragging) scheme.onPrimaryContainer else scheme.primary,
                                        modifier = Modifier.size(19.dp),
                                    )

                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = tab.localizedLabel(),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isDragging) scheme.onPrimaryContainer else scheme.onSurface,
                                        )
                                        if (tab.required) {
                                            Surface(
                                                shape = CircleShape,
                                                color = scheme.primaryContainer,
                                                contentColor = scheme.onPrimaryContainer,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = tr(R.string.session_filter_pinned),
                                                    tint = scheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp).size(11.dp),
                                                )
                                            }
                                        }
                                    }

                                    Switch(
                                        checked = visible,
                                        enabled = !tab.required,
                                        onCheckedChange = { show ->
                                            triggerHaptic()
                                            onUpdateLayout { cur ->
                                                val nextHidden = cur.hiddenDockTabs.toMutableSet()
                                                if (show) nextHidden.remove(tab) else nextHidden.add(tab)
                                                cur.copy(hiddenDockTabs = nextHidden)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Workspace Modules & Defaults
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainer.copy(alpha = 0.94f),
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, tint = scheme.primary)
                        Text(tr(R.string.layout_workspace_modules), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(tr(R.string.layout_telemetry_hud), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Switch(
                            checked = layout.showTelemetryHudBar,
                            onCheckedChange = { v ->
                                triggerHaptic()
                                onUpdateLayout { it.copy(showTelemetryHudBar = v) }
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(tr(R.string.layout_quick_prompts), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Switch(
                            checked = layout.showQuickPrompts,
                            onCheckedChange = { v ->
                                triggerHaptic()
                                onUpdateLayout { it.copy(showQuickPrompts = v) }
                            },
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr(R.string.layout_new_session_widget), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NewSessionWidgetOption.entries.forEach { opt ->
                                val sel = layout.newSessionWidget == opt
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.95f) {
                                            onUpdateLayout { it.copy(newSessionWidget = opt) }
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (sel) scheme.primaryContainer else scheme.surfaceContainerLow,
                                    contentColor = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                    border = BorderStroke(
                                        if (sel) 1.5.dp else 1.dp,
                                        if (sel) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                ) {
                                    Text(
                                        text = opt.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sel) scheme.onPrimaryContainer else scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr(R.string.layout_default_perm_template), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PermissionTemplate.entries.forEach { tmpl ->
                                val sel = layout.defaultPermissionTemplate == tmpl
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(pressedScale = 0.95f) {
                                            onUpdateLayout { it.copy(defaultPermissionTemplate = tmpl) }
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (sel) scheme.secondaryContainer else scheme.surfaceContainerLow,
                                    contentColor = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                                    border = BorderStroke(
                                        if (sel) 1.5.dp else 1.dp,
                                        if (sel) scheme.secondary else scheme.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                ) {
                                    Text(
                                        text = tmpl.localizedLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sel) scheme.onSecondaryContainer else scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
