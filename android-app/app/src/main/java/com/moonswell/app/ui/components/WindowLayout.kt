package com.moonswell.app.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

internal data class Hinge(val vertical: Boolean, val start: Int, val end: Int)

internal data class AppWindow(
    val width: Int = 400, val height: Int = 720,
    val rail: Boolean = false, val sidebar: Int = 0, val gutter: Int = 0,
    val start: Int = 0, val top: Int = 0,
    val keepDockAboveIme: Boolean = false,
) {
    val permanent get() = sidebar > 0
    val contentWidth get() = width - (if (rail) 72 else 0)
    val chatWidth get() = (contentWidth - sidebar - gutter).coerceAtMost(980)
    val short get() = height < 480
}

internal val LocalAppWindow = compositionLocalOf { AppWindow() }

// Dock vertical spacing is shared by the list, composer and dock itself.
internal val dockOuterGap = 5.dp
internal val dockInnerGap = 2.dp
internal val dockTarget = 48.dp
internal val dockHeight = dockTarget + (dockOuterGap + dockInnerGap) * 2

// Android can pan the entire lower split pane, leaving a narrow strip behind the IME.
// Use the endpoints so a full keyboard passing through the same height never moves the dock twice.
internal fun splitImeLeavesDockVisible(startPx: Int, endPx: Int, dockPx: Int): Boolean =
    maxOf(startPx, endPx) < dockPx

/** Share the inset between composer and dock. Read the actual keyboard travel in layout. */
@Composable
internal fun primaryBottomInsets(): WindowInsets {
    val window = LocalAppWindow.current
    val extra = WindowInsets(bottom = if (window.rail) 0.dp else dockHeight)
    val system = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
    val bottom = if (window.keepDockAboveIme) system.union(WindowInsets.ime).add(extra)
        else system.add(extra).union(WindowInsets.ime)
    return bottom.only(WindowInsetsSides.Bottom)
}

@Composable
internal fun Modifier.primaryListInsets(): Modifier =
    windowInsetsPadding(primaryBottomInsets().union(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)))

/** Consume changes in layout so the dock tracks the keyboard in the same frame. */
@Composable
internal fun Modifier.behindIme(): Modifier {
    val keyboard = WindowInsets.ime
    if (LocalAppWindow.current.keepDockAboveIme) {
        return windowInsetsPadding(keyboard.only(WindowInsetsSides.Bottom))
    }
    val bar = WindowInsets.navigationBars
    return layout { measurable, constraints ->
        val dock = measurable.measure(constraints)
        val density = this
        val height = dockHeight.roundToPx()
        layout(dock.width, dock.height) {
            val travel = (keyboard.getBottom(density) - bar.getBottom(density)).coerceAtLeast(0)
            if (travel < height) {
                dock.placeWithLayer(0, travel) { alpha = 1f - travel.toFloat() / height }
            }
        }
    }
}

/** All dimensions are usable dp. Reserve a hinge gap even for a zero-width separating fold. */
internal fun appWindow(width: Int, height: Int, chat: Boolean, hinge: Hinge?): AppWindow {
    val rail = width >= 600
    val standard = AppWindow(width, height, rail,
        sidebar = if (chat && width >= 840 && height >= 480) 306 else 0)
    if (hinge == null || hinge.start > hinge.end || hinge.start <= 0) return standard
    val lead = (hinge.start - 6).coerceAtLeast(0)
    if (!hinge.vertical) {
        if (hinge.end >= height) return standard
        val trail = (height - hinge.end - 6).coerceAtLeast(0)
        val useTop = lead >= trail || lead >= 320
        val available = if (useTop) lead else trail
        return appWindow(width, available, chat, null).copy(top = if (useTop) 0 else height - available)
    }
    if (hinge.end >= width) return standard
    val trail = (width - hinge.end - 6).coerceAtLeast(0)
    val sidebar = lead - if (rail) 72 else 0
    if (chat && height >= 400 && sidebar >= 264 && trail >= 320)
        return standard.copy(sidebar = sidebar, gutter = width - lead - trail)
    val useLeft = lead >= trail
    val available = if (useLeft) lead else trail
    return appWindow(available, height, chat, null).copy(start = if (useLeft) 0 else width - available)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WindowLayout(
    onChat: Boolean, navigation: Boolean, destinations: List<NavDockDestination>, selected: String,
    onSelect: (NavDockDestination) -> Unit, content: @Composable BoxScope.() -> Unit,
) {
    val activity = LocalActivity.current
    val folding = remember(activity) {
        activity?.let { host ->
            WindowInfoTracker.getOrCreate(host).windowLayoutInfo(host).map { details ->
                details.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }
            }
        }
    }
    val feature = folding?.collectAsStateWithLifecycle(initialValue = null)?.value
    val density = LocalDensity.current
    val leftInset = WindowInsets.safeDrawing.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        val hinge = feature?.let { fold ->
            val rect = fold.bounds
            val vertical = fold.orientation == FoldingFeature.Orientation.VERTICAL
            val first = if (vertical) rect.left - leftInset else rect.top
            val last = if (vertical) rect.right - leftInset else rect.bottom
            Hinge(vertical, (first / density.density).roundToInt(), (last / density.density).roundToInt())
        }
        val base = appWindow(maxWidth.value.roundToInt(), maxHeight.value.roundToInt(), onChat, hinge)
        val window = if (!base.rail && activity?.isInMultiWindowMode == true) {
            base.copy(keepDockAboveIme = splitImeLeavesDockVisible(
                WindowInsets.imeAnimationSource.getBottom(density),
                WindowInsets.imeAnimationTarget.getBottom(density),
                with(density) { dockHeight.roundToPx() },
            ))
        } else base
        CompositionLocalProvider(LocalAppWindow provides window) {
            Row(Modifier.absoluteOffset(x = window.start.dp, y = window.top.dp)
                .size(window.width.dp, window.height.dp)) {
                if (window.rail && navigation) SideNavigation(destinations, selected, onSelect)
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentAlignment = Alignment.TopCenter) {
                    val bounds = if (onChat) Modifier else Modifier.widthIn(max = 1040.dp)
                    Box(bounds.fillMaxSize(), content = content)
                }
            }
        }
    }
}

@Composable
private fun SideNavigation(
    destinations: List<NavDockDestination>, selected: String, onSelect: (NavDockDestination) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Surface(Modifier.width(72.dp).fillMaxHeight(), color = c.surfaceContainerLow.copy(alpha = .94f)) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .selectableGroup().padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            for (item in destinations) {
                val active = item.route == selected
                val color by androidx.compose.animation.animateColorAsState(
                    if (active) c.primaryContainer else c.surfaceContainerLow, label = "rail selection")
                Box(Modifier.size(56.dp, 48.dp).clip(MaterialTheme.shapes.extraLarge)
                    .background(color).selectable(selected = active, role = Role.Tab, onClick = { onSelect(item) }),
                    contentAlignment = Alignment.Center) {
                    Icon(if (active) item.selectedIcon else item.icon,
                        listOfNotNull(item.label, item.badge).joinToString(" · "),
                        tint = if (active) c.onPrimaryContainer else c.onSurfaceVariant)
                    if (item.badge != null) Badge(Modifier.align(Alignment.TopEnd).padding(9.dp))
                }
            }
        }
    }
}
