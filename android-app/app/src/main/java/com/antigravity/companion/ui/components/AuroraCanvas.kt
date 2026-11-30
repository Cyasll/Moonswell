package com.antigravity.companion.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalProviderIdentity
import com.antigravity.companion.ui.theme.ProviderThemes
import com.antigravity.companion.ui.theme.ProviderVisualIdentity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Provider-aware ambient backdrop:
 * - OpenAI: pure clean matte canvas (zero aurora)
 * - Anthropic / Claude: restrained subtle terracotta warmth near the top
 * - Gemini: crisp airy Google Blue / Sky Blue radial wash (no muddy purple fog)
 * - Custom: adaptive Material 3 multi-orb aurora
 */
@Composable
fun AuroraBackdrop(
    enabled: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return

    val identity = LocalProviderIdentity.current
    if (identity == ProviderVisualIdentity.OPENAI) return

    val motion = LocalAntigravityMotion.current
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary

    val phase: Float = if (motion.style == MotionStyle.REDUCED) {
        0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "auroraDrift")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "auroraPhase",
        )
        animated
    }

    when (identity) {
        ProviderVisualIdentity.ANTHROPIC -> {
            val warmAlpha = if (isDark) 0.07f else 0.055f
            Canvas(modifier = modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val center = Offset(w * (0.5f + 0.05f * cos(phase)), h * 0.04f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ProviderThemes.ClaudeCoralDark.copy(alpha = warmAlpha), Color.Transparent),
                        center = center,
                        radius = w * 0.90f,
                    ),
                    radius = w * 0.90f,
                    center = center,
                )
            }
        }

        ProviderVisualIdentity.GEMINI -> {
            val blueGlow = Color(0xFF3186FF)
            val skyGlow = Color(0xFF7FCFFF)
            val a1 = if (isDark) 0.13f else 0.085f
            val a2 = if (isDark) 0.09f else 0.06f
            Canvas(modifier = modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val orb1 = Offset(w * (0.28f + 0.08f * cos(phase)), h * (0.08f + 0.03f * sin(phase)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(blueGlow.copy(alpha = a1), Color.Transparent),
                        center = orb1,
                        radius = w * 0.78f,
                    ),
                    radius = w * 0.78f,
                    center = orb1,
                )
                val orb2 = Offset(w * (0.78f + 0.06f * sin(phase * 0.8f)), h * (0.16f + 0.04f * cos(phase)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(skyGlow.copy(alpha = a2), Color.Transparent),
                        center = orb2,
                        radius = w * 0.64f,
                    ),
                    radius = w * 0.64f,
                    center = orb2,
                )
            }
        }

        else -> {
            val alphaScale = if (isDark) 0.18f else 0.12f
            Canvas(modifier = modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val orb1 = Offset(w * (0.22f + 0.10f * cos(phase)), h * (0.12f + 0.05f * sin(phase)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = alphaScale), Color.Transparent),
                        center = orb1,
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = orb1,
                )
                val orb2 = Offset(w * (0.82f + 0.08f * sin(phase * 0.8f)), h * (0.24f + 0.06f * cos(phase * 0.9f)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiary.copy(alpha = alphaScale * 0.85f), Color.Transparent),
                        center = orb2,
                        radius = w * 0.65f,
                    ),
                    radius = w * 0.65f,
                    center = orb2,
                )
                val orb3 = Offset(w * (0.52f + 0.12f * cos(phase * 0.6f + 1.2f)), h * (0.78f + 0.05f * sin(phase * 0.7f)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondary.copy(alpha = alphaScale * 0.45f), Color.Transparent),
                        center = orb3,
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = orb3,
                )
            }
        }
    }
}
