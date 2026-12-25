package com.moonswell.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

internal enum class ChatPart { TASK, INPUT, EDIT, CONTEXT, HISTORY }

/**
 * Measure the indispensable controls first, then place everything in reading order.
 * Insets, text wrapping, draft rows and the navigation rail all change the space left
 * for the context disclosure. No size is written back to composition on an IME frame.
 */
@Composable
internal fun ChatViewport(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { children, bounds ->
        val width = bounds.maxWidth
        val height = bounds.maxHeight
        val targets = arrayOfNulls<Placeable>(children.size)
        val row = 48.dp.roundToPx()
        val disclosure = 116.dp.roundToPx() // summary and at least one scrollable detail row
        var remaining = height
        fun measure(i: Int, space: Int = remaining) {
            if (space <= 0) return
            val placeable = children[i].measure(Constraints(maxWidth = width, maxHeight = space))
            targets[i] = placeable
            remaining -= placeable.height
        }
        fun reserve(part: ChatPart) {
            val index = children.indexOfFirst { it.layoutId == part }
            if (index >= 0) measure(index)
        }
        reserve(ChatPart.TASK)
        reserve(ChatPart.INPUT)
        reserve(ChatPart.EDIT)
        for (i in children.indices) {
            if (children[i].layoutId == null && remaining >= row) measure(i)
        }
        val context = children.indexOfFirst { it.layoutId == ChatPart.CONTEXT }
        if (context >= 0 && remaining >= disclosure) {
            measure(context, (remaining - row).coerceAtLeast(disclosure))
        }
        val history = children.indexOfFirst { it.layoutId == ChatPart.HISTORY }
        if (history >= 0) targets[history] = children[history].measure(Constraints.fixed(width, remaining))
        layout(width, height) {
            var top = 0
            for (item in targets) {
                if (item == null) continue
                item.placeRelative(0, top)
                top += item.height
            }
        }
    }
}

/**
 * Over a plain background, the two edge fades can be drawn directly in the surface color.
 * Only a wallpaper or a colored backdrop needs an isolated layer to reveal the image below.
 * Keep the mask itself within the two strips, including while the IME resizes the viewport.
 */
internal fun Modifier.historyEdges(compact: Boolean, background: Color): Modifier {
    val mask = background == Color.Unspecified
    val content = if (mask) graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen) else this
    return content.drawWithCache {
        val edge = if (compact) 4.dp.toPx() else 14.dp.toPx()
        if (size.height <= edge * 4f) return@drawWithCache onDrawWithContent { drawContent() }
        val outer = if (mask) Color.Transparent else background
        val inner = if (mask) Color.Black else background.copy(alpha = 0f)
        val mode = if (mask) BlendMode.DstIn else BlendMode.SrcOver
        val strip = Size(size.width, edge)
        val bottom = Offset(0f, size.height - edge)
        val topBrush = Brush.verticalGradient(listOf(outer, inner), endY = edge)
        val bottomBrush = Brush.verticalGradient(listOf(inner, outer), startY = bottom.y, endY = size.height)
        onDrawWithContent {
            drawContent()
            drawRect(brush = topBrush, size = strip, blendMode = mode)
            drawRect(brush = bottomBrush, topLeft = bottom, size = strip, blendMode = mode)
        }
    }
}
