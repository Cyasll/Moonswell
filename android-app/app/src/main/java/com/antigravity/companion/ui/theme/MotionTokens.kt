package com.antigravity.companion.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntSize
import com.antigravity.companion.data.MotionStyle

@Immutable
data class AntigravityMotion(
    val style: MotionStyle,
    val expressiveSpring: FiniteAnimationSpec<Float>,
    val spatialSpring: FiniteAnimationSpec<Float>,
    val sizeSpring: FiniteAnimationSpec<IntSize>,
    val colorDurationMs: Int,
) {
    companion object {
        fun from(style: MotionStyle): AntigravityMotion = when (style) {
            MotionStyle.BOUNCY -> AntigravityMotion(
                style = style,
                expressiveSpring = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                spatialSpring = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessLow,
                ),
                sizeSpring = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                colorDurationMs = 420,
            )
            MotionStyle.SMOOTH -> AntigravityMotion(
                style = style,
                expressiveSpring = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                spatialSpring = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                sizeSpring = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                colorDurationMs = 320,
            )
            MotionStyle.REDUCED -> AntigravityMotion(
                style = style,
                expressiveSpring = tween(durationMillis = 120),
                spatialSpring = tween(durationMillis = 120),
                sizeSpring = tween(durationMillis = 120),
                colorDurationMs = 140,
            )
        }
    }
}

val LocalAntigravityMotion = staticCompositionLocalOf {
    AntigravityMotion.from(MotionStyle.BOUNCY)
}

val LocalHapticsEnabled = staticCompositionLocalOf { true }
