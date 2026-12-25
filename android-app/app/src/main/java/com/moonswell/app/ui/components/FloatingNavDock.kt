package com.moonswell.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.MotionTiming
import kotlin.math.abs

data class NavDockDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val badge: String? = null,
)

/** Keep the provider accent where it is distinct, including on a monochrome surface. */
internal fun dockSelectionColor(scheme: ColorScheme): Color {
    val surface = scheme.surfaceContainerHigh
    return if (abs(scheme.primaryContainer.luminance() - surface.luminance()) < .035f) {
        scheme.onSurface.copy(alpha = .14f).compositeOver(surface)
    } else scheme.primaryContainer
}

private val dockGap = 2.dp
private val sideInset = 6.dp

/** Reserve space for every icon before allocating any label width. */
internal fun dockExpansion(width: Dp, labels: List<Dp>, tallest: Dp, iconsOnly: Boolean): Dp {
    if (iconsOnly || labels.isEmpty() || tallest > 32.dp) return 0.dp
    val available = width - sideInset * 2 - dockGap * (labels.size - 1) - dockTarget * labels.size
    val extra = labels.max() + 10.dp
    return if (extra <= available) extra else 0.dp
}

@Composable
fun FloatingNavDock(
    destinations: List<NavDockDestination>,
    selectedRoute: String,
    modifier: Modifier = Modifier,
    compactIconOnly: Boolean = false,
    applyNavigationBarsPadding: Boolean = true,
    onSelect: (NavDockDestination) -> Unit,
) {
    if (destinations.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val motion = LocalMoonswellMotion.current
    val reduced = motion.style == MotionStyle.REDUCED
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptic = rememberHapticTrigger()
    val fill = dockSelectionColor(scheme)
    val activeInk = if (fill == scheme.primaryContainer) scheme.onPrimaryContainer else scheme.onSurface
    BoxWithConstraints(
        modifier = modifier
            .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = if (applyNavigationBarsPadding) 10.dp else 2.dp, vertical = dockOuterGap),
        contentAlignment = Alignment.Center,
    ) {
        val style = MaterialTheme.typography.labelLarge
        val sizes = destinations.map { measure.measure(it.label, style, maxLines = 1, softWrap = false).size }
        // The same allocation for all labels keeps the dock centred during the transition.
        val room = with(density) {
            dockExpansion(maxWidth, sizes.map { it.width.toDp() }, sizes.maxOf { it.height }.toDp(), compactIconOnly)
        }
        val selection = updateTransition(selectedRoute, label = "dock selection")
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh.copy(alpha = .97f),
            contentColor = scheme.onSurface,
            tonalElevation = 5.dp,
            shadowElevation = 9.dp,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = .42f)),
        ) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).selectableGroup()
                    .padding(horizontal = sideInset, vertical = dockInnerGap),
                horizontalArrangement = Arrangement.spacedBy(dockGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { i, dest ->
                    val selected = dest.route == selectedRoute
                    val progress by selection.animateFloat(
                        transitionSpec = { if (reduced) snap() else tween(MotionTiming.EXPAND) },
                        label = "dock pill",
                    ) { if (it == dest.route) 1f else 0f }
                    val scale by selection.animateFloat(
                        transitionSpec = { if (reduced) snap() else motion.spatialSpring },
                        label = "dock icon",
                    ) { if (it == dest.route && !reduced) 1.08f else 1f }
                    val tint by animateColorAsState(
                        if (selected) activeInk else scheme.onSurfaceVariant,
                        animationSpec = if (reduced) snap() else tween(MotionTiming.CHANGE), label = "dock tint",
                    )
                    val expansion = if (room > 0.dp) progress.coerceIn(0f, 1f) else 0f
                    Row(
                        Modifier.width(dockTarget + room * expansion).height(dockTarget)
                            .tabFeedback(selected, CircleShape, fill.copy(alpha = progress.coerceIn(0f, 1f))) {
                                if (!selected) { haptic(); onSelect(dest) }
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                            Icon(
                                if (selected) dest.selectedIcon else dest.icon,
                                listOfNotNull(dest.label, dest.badge).joinToString(" · "),
                                Modifier.size(21.dp), tint = tint,
                            )
                            if (dest.badge != null) Badge(Modifier.align(Alignment.TopEnd))
                        }
                        if (expansion > 0f) {
                            val labelWidth = with(density) { sizes[i].width.toDp() } + 6.dp
                            Box(Modifier.width(labelWidth * expansion).clipToBounds()
                                .graphicsLayer { alpha = ((expansion - .36f) / .64f).coerceIn(0f, 1f) }) {
                                Text(dest.label, style = style, color = tint, maxLines = 1, softWrap = false,
                                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                                        .padding(start = 6.dp).clearAndSetSemantics {})
                            }
                        }
                    }
                }
            }
        }
    }
}
