package com.moonswell.app.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntSize
import com.moonswell.app.data.MotionStyle

/** Timings shared by Compose content and the Phone Use window. Direct manipulation is un-timed. */
internal object MotionTiming {
    const val PRESS = 95
    const val CHANGE = 180
    const val EXPAND = 240
    const val QUIET = 110

    fun page(style: MotionStyle): Int = when (style) {
        MotionStyle.BOUNCY -> 320
        MotionStyle.SMOOTH -> 280
        MotionStyle.REDUCED -> QUIET
    }
}

@Immutable
data class MoonswellMotion(
    val style: MotionStyle,
    val expressiveSpring: FiniteAnimationSpec<Float>,
    val spatialSpring: FiniteAnimationSpec<Float>,
    val sizeSpring: FiniteAnimationSpec<IntSize>,
    val colorDurationMs: Int,
) {
    companion object {
        fun from(style: MotionStyle): MoonswellMotion = when (style) {
            MotionStyle.BOUNCY -> MoonswellMotion(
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
            MotionStyle.SMOOTH -> MoonswellMotion(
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
                colorDurationMs = 360,
            )
            MotionStyle.REDUCED -> MoonswellMotion(
                style = style,
                expressiveSpring = tween(durationMillis = 120),
                spatialSpring = tween(durationMillis = 120),
                sizeSpring = tween(durationMillis = 120),
                colorDurationMs = MotionTiming.QUIET,
            )
        }
    }
}

val LocalMoonswellMotion = staticCompositionLocalOf {
    MoonswellMotion.from(MotionStyle.BOUNCY)
}

val LocalHapticsEnabled = staticCompositionLocalOf { true }
