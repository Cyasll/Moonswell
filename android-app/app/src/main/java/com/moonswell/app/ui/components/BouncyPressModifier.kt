package com.moonswell.app.ui.components

import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.moonswell.app.ui.theme.MotionTiming
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import com.moonswell.app.data.MotionStyle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import com.moonswell.app.ui.theme.LocalHapticsEnabled

/**
 * Tactile spring press scale + optional subtle haptic tick driven by the active MotionStyle.
 */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    withHaptic: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    focusShape: Shape? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val motion = LocalMoonswellMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current

    val focused by interactionSource.collectIsFocusedAsState()
    val keyboardFocus = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val reduced = motion.style == MotionStyle.REDUCED
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reduced) pressedScale.coerceAtLeast(.94f) else 1f,
        animationSpec = if (isPressed) tween(MotionTiming.PRESS) else motion.expressiveSpring,
        label = "bouncyPressScale",
    )

    // Lay out the hit area before scaling the content so adjacent chips never share a touch target.
    this
        .clickable(
            interactionSource = interactionSource,
            // The touch target often extends beyond the painted surface. Only modulate its content.
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = {
                if (withHaptic && hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        )
        .minimumInteractiveComponentSize()
        .then(if (keyboardFocus) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, focusShape ?: MaterialTheme.shapes.medium) else Modifier)
        .graphicsLayer {
            alpha = if (enabled && isPressed) .86f else 1f
            scaleX = scale
            scaleY = scale
        }
}

@Composable
fun rememberHapticTrigger(): () -> Unit {
    val enabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    return remember(enabled, haptic) {
        {
            if (enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
}
