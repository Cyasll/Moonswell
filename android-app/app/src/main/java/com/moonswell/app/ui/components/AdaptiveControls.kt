package com.moonswell.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.MotionTiming
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** If a title and its action cannot share a line, move the whole action. */
@Composable
internal fun HeadingActions(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun PageHeading(title: String, action: @Composable () -> Unit) {
    HeadingActions {
        Text(title, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground)
        action()
    }
}

/** The focus ring, pressed surface and selected fill use the same outline. */
@Composable
internal fun Modifier.tabFeedback(
    selected: Boolean,
    shape: Shape,
    fill: Color = Color.Transparent,
    onClick: () -> Unit,
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val showFocus = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val motion = LocalMoonswellMotion.current
    val down by animateFloatAsState(if (pressed) 1f else 0f,
        animationSpec = if (motion.style == MotionStyle.REDUCED) snap() else tween(MotionTiming.PRESS),
        label = "tab press")
    val colors = MaterialTheme.colorScheme
    return selectable(selected, interactionSource = interactions, indication = null, role = Role.Tab, onClick = onClick)
        .clip(shape)
        .background(fill)
        .then(if (down > 0f) Modifier.background(colors.onSurface.copy(alpha = down * .09f)) else Modifier)
        .then(if (showFocus) Modifier.border(2.dp, colors.primary, shape) else Modifier)
        .graphicsLayer {
            val scale = if (motion.style == MotionStyle.REDUCED) 1f else 1f - .04f * down
            scaleX = scale
            scaleY = scale
        }
}

internal fun choiceColumns(available: Dp, widths: List<Dp>): Int = when {
    widths.fold(0.dp) { sum, width -> sum + width } <= available -> widths.size
    widths.size == 4 && widths.max() * 2 <= available -> 2
    else -> 1
}

@Composable
internal fun ChoiceGroup(
    labels: List<String>,
    index: Int,
    icons: List<ImageVector> = emptyList(),
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onSelect: (Int) -> Unit,
) {
    if (labels.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val motion = LocalMoonswellMotion.current
    val duration = if (motion.style == MotionStyle.REDUCED) 0 else MotionTiming.EXPAND
    val pill = MaterialTheme.shapes.large
    // Keep all text readable, including when the thumb passes over an intermediate option.
    val fill = scheme.primary.copy(alpha = .18f).compositeOver(background)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widths = labels.mapIndexed { i, label ->
            val text = measurer.measure(label, style = style, softWrap = false).size
            (with(density) { text.width.toDp() } + if (i in icons.indices) 38.dp else 20.dp).coerceAtLeast(50.dp)
        }
        val available = maxWidth - 8.dp
        val total = widths.fold(0.dp) { sum, width -> sum + width }
        val columns = choiceColumns(available, widths)
        val singleRow = columns == labels.size
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(background)
                .selectableGroup().padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (keys in labels.indices.chunked(columns)) {
                Box(Modifier.fillMaxWidth()) {
                    if (singleRow && index in keys) {
                        val before = widths.take(index).fold(0.dp) { sum, width -> sum + width }
                        val start by animateDpAsState(available * (before / total), tween(duration), label = "choice start")
                        val end by animateDpAsState(available * ((total - before - widths[index]) / total),
                            tween(duration), label = "choice end")
                        Box(Modifier.matchParentSize().padding(start = start.coerceAtLeast(0.dp),
                            end = end.coerceAtLeast(0.dp)).background(fill, pill))
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        for (i in keys) {
                            val selected = i == index
                            val color by animateColorAsState(
                                if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                                tween(duration), label = "choice ink",
                            )
                            // Wrapped options crossfade in place, never sweep across unrelated rows.
                            val tint by animateColorAsState(
                                if (!singleRow && selected) fill else Color.Transparent,
                                tween(duration), label = "choice fill",
                            )
                            Row(
                                Modifier.weight(if (singleRow) widths[i].value else 1f)
                                    .fillMaxHeight().heightIn(min = 48.dp)
                                    .tabFeedback(selected, pill, tint) { if (!selected) onSelect(i) }
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                icons.getOrNull(i)?.let {
                                    Icon(it, null, Modifier.size(17.dp), tint = color)
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(labels[i], style = style, color = color, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}
