package com.moonswell.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moonswell.app.data.CornerStyle

// Chips, actions, content and grouped settings use successive radii. Navigation and icons stay round.
private fun radii(detail: Int, chip: Int, button: Int, card: Int, block: Int) = Shapes(
    extraSmall = RoundedCornerShape(detail.dp),
    small = RoundedCornerShape(chip.dp),
    medium = RoundedCornerShape(button.dp),
    large = RoundedCornerShape(card.dp),
    extraLarge = RoundedCornerShape(block.dp),
)

fun shapesForStyle(style: CornerStyle): Shapes = when (style) {
    CornerStyle.EXPRESSIVE -> radii(8, 11, 15, 19, 23)
    CornerStyle.BALANCED -> radii(6, 9, 12, 16, 20)
    CornerStyle.MINIMAL -> radii(4, 6, 9, 12, 15)
}

fun CornerStyle.composerRadius(compact: Boolean): Dp = when (this) {
    CornerStyle.EXPRESSIVE -> if (compact) 19.dp else 25.dp
    CornerStyle.BALANCED -> if (compact) 16.dp else 22.dp
    CornerStyle.MINIMAL -> if (compact) 12.dp else 16.dp
}
