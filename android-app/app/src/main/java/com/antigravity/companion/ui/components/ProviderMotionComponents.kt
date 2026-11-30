package com.antigravity.companion.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antigravity.companion.R
import com.antigravity.companion.data.MotionStyle
import com.antigravity.companion.data.ProviderType
import com.antigravity.companion.ui.theme.LocalAntigravityMotion
import com.antigravity.companion.ui.theme.LocalProviderIdentity
import com.antigravity.companion.ui.theme.ProviderThemes
import com.antigravity.companion.ui.theme.ProviderVisualIdentity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ProviderBrandLogo(
    provider: ProviderType?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    openAiTint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val drawable = when (provider) {
        ProviderType.OPENAI -> R.drawable.ic_brand_openai
        ProviderType.GOOGLE -> R.drawable.ic_brand_google_ai_studio
        ProviderType.ANTHROPIC -> R.drawable.ic_brand_claude
        ProviderType.DEEPSEEK -> R.drawable.ic_brand_deepseek
        ProviderType.CUSTOM, null -> {
            MoonflowBadgeMark(size = size, modifier = modifier)
            return
        }
    }
    // The Blossom is monochrome, including when shown on a colored theme or selected card.
    val colorFilter = if (provider == ProviderType.OPENAI) {
        ColorFilter.tint(if (openAiTint.luminance() >= 0.4f) Color.White else Color.Black)
    } else null
    Image(
        painter = painterResource(drawable),
        contentDescription = provider.displayName,
        modifier = modifier.size(size),
        colorFilter = colorFilter,
    )
}

/** The app mark uses the same crescent, seafoam accent and deep blue as the launcher. */
@Composable
fun MoonflowBadgeMark(
    size: Dp = 22.dp,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size).clip(shape).background(Color(0xFF0B2530)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_brand_moonflow), contentDescription = "Moonswell", modifier = Modifier.size(size * .76f))
    }
}

/**
 * Pure vector-exact Scheme C crescent + flowing tide ribbon rendered natively in Compose Canvas
 * with theme-derived brushes for the cursor preview.
 */
@Composable
fun MoonflowGlyphMark(
    size: Dp = 24.dp,
    crescentColors: List<Color> = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
    ),
    waveColors: List<Color> = listOf(
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.primary,
    ),
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 108f
        val sy = this.size.height / 108f

        val crescent = androidx.compose.ui.graphics.Path().apply {
            moveTo(58f * sx, 23f * sy)
            cubicTo(37f * sx, 24f * sy, 23f * sx, 39f * sy, 25f * sx, 57f * sy)
            cubicTo(27f * sx, 68f * sy, 35f * sx, 74f * sy, 47f * sx, 73f * sy)
            cubicTo(37f * sx, 65f * sy, 34f * sx, 54f * sy, 37f * sx, 42f * sy)
            cubicTo(40f * sx, 32f * sy, 48f * sx, 26f * sy, 58f * sx, 23f * sy)
            close()
        }
        val wave = androidx.compose.ui.graphics.Path().apply {
            moveTo(26f * sx, 62f * sy)
            cubicTo(33f * sx, 73f * sy, 45f * sx, 77f * sy, 54f * sx, 67f * sy)
            cubicTo(61f * sx, 59f * sy, 68f * sx, 51f * sy, 77f * sx, 55f * sy)
            cubicTo(85f * sx, 59f * sy, 86f * sx, 71f * sy, 78f * sx, 76f * sy)
            cubicTo(72f * sx, 79f * sy, 65f * sx, 75f * sy, 66f * sx, 69f * sy)
            cubicTo(69f * sx, 73f * sy, 75f * sx, 73f * sy, 77f * sx, 69f * sy)
            cubicTo(79f * sx, 65f * sy, 76f * sx, 61f * sy, 72f * sx, 62f * sy)
            cubicTo(66f * sx, 64f * sy, 62f * sx, 73f * sy, 53f * sx, 80f * sy)
            cubicTo(42f * sx, 87f * sy, 30f * sx, 78f * sy, 26f * sx, 62f * sy)
            close()
        }

        drawPath(
            path = crescent,
            brush = Brush.linearGradient(
                colors = crescentColors,
                start = Offset(25f * sx, 24f * sy),
                end = Offset(56f * sx, 74f * sy),
            ),
        )
        drawPath(
            path = wave,
            brush = Brush.linearGradient(
                colors = waveColors,
                start = Offset(26f * sx, 70f * sy),
                end = Offset(85f * sx, 62f * sy),
            ),
        )
    }
}

/** A moving arc indicates activity while the provider initials remain upright. */
@Composable
fun ProviderThinkingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    identity: ProviderVisualIdentity = LocalProviderIdentity.current,
    active: Boolean = true,
) {
    val motion = LocalAntigravityMotion.current
    val scheme = MaterialTheme.colorScheme
    val reduced = motion.style == MotionStyle.REDUCED || !active

    val transition = rememberInfiniteTransition(label = "providerIndicator")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (identity) {
                    ProviderVisualIdentity.ANTHROPIC -> 4800
                    ProviderVisualIdentity.OPENAI -> 5400
                    ProviderVisualIdentity.GEMINI -> 6800
                    ProviderVisualIdentity.DEEPSEEK -> 3200
                    ProviderVisualIdentity.CUSTOM -> 6000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val effSpin = if (reduced) 0f else spin
    val effPulse = if (reduced) 1f else pulse

    val provider = when (identity) {
        ProviderVisualIdentity.OPENAI -> ProviderType.OPENAI
        ProviderVisualIdentity.ANTHROPIC -> ProviderType.ANTHROPIC
        ProviderVisualIdentity.GEMINI -> ProviderType.GOOGLE
        ProviderVisualIdentity.DEEPSEEK -> ProviderType.DEEPSEEK
        ProviderVisualIdentity.CUSTOM -> null
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (!reduced && provider != null) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val width = 1.dp.toPx()
                drawArc(
                    color = scheme.primary,
                    startAngle = effSpin - 90f,
                    sweepAngle = 66f,
                    useCenter = false,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(this.size.width - width, this.size.height - width),
                    style = Stroke(width, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
            }
        }
        ProviderBrandLogo(
            provider = provider,
            size = size,
            openAiTint = scheme.onSurface,
            modifier = Modifier.graphicsLayer {
                scaleX = effPulse
                scaleY = effPulse
            },
        )
    }
}

/**
 * Subtle animated shimmer sheen overlay for active thinking blocks & running tool cards.
 */
@Composable
fun Modifier.shimmerOverlay(active: Boolean): Modifier {
    val motion = LocalAntigravityMotion.current
    if (!active || motion.style == MotionStyle.REDUCED) return this
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "shimmerSweep")
    val progress by transition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )

    return this.drawWithContent {
        drawContent()
        val w = size.width
        val x = w * progress
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                scheme.primary.copy(alpha = 0.11f),
                Color.Transparent,
            ),
            start = Offset(x - w * 0.35f, 0f),
            end = Offset(x + w * 0.35f, size.height),
        )
        drawRect(brush = brush)
    }
}

/**
 * Animated spectral / warm terracotta / ocean blue / monochrome border with exact half-stroke inset so
 * all four straight edges and rounded corners render with 100% uniform thickness (zero edge clipping).
 */
@Composable
fun Modifier.providerLivingBorder(
    active: Boolean,
    cornerRadius: Dp = 24.dp,
    strokeWidth: Dp = 1.5.dp,
    identity: ProviderVisualIdentity = LocalProviderIdentity.current,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAntigravityMotion.current
    if (!active) return this

    val transition = rememberInfiniteTransition(label = "livingBorder")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "borderAngle",
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowAlpha",
    )

    val reduced = motion.style == MotionStyle.REDUCED

    return this.drawWithContent {
        drawContent()
        val strokePx = strokeWidth.toPx()
        val half = strokePx / 2f
        val rectTopLeft = Offset(half, half)
        val rectSize = Size(
            width = (size.width - strokePx).coerceAtLeast(0f),
            height = (size.height - strokePx).coerceAtLeast(0f),
        )
        val insetRadius = (cornerRadius.toPx() - half).coerceAtLeast(0f)
        val cr = CornerRadius(insetRadius, insetRadius)

        when (identity) {
            ProviderVisualIdentity.GEMINI -> {
                val rad = (if (reduced) 45f else angle) * (PI / 180.0)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val span = size.maxDimension * 0.7f
                val brush = Brush.linearGradient(
                    colors = ProviderThemes.GeminiPrismColors,
                    start = Offset(cx - (cos(rad) * span).toFloat(), cy - (sin(rad) * span).toFloat()),
                    end = Offset(cx + (cos(rad) * span).toFloat(), cy + (sin(rad) * span).toFloat()),
                )
                drawRoundRect(
                    brush = brush,
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            ProviderVisualIdentity.DEEPSEEK -> {
                val rad = (if (reduced) 45f else angle) * (PI / 180.0)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val span = size.maxDimension * 0.7f
                val brush = Brush.linearGradient(
                    colors = ProviderThemes.DeepSeekOceanColors,
                    start = Offset(cx - (cos(rad) * span).toFloat(), cy - (sin(rad) * span).toFloat()),
                    end = Offset(cx + (cos(rad) * span).toFloat(), cy + (sin(rad) * span).toFloat()),
                )
                drawRoundRect(
                    brush = brush,
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            ProviderVisualIdentity.ANTHROPIC -> {
                drawRoundRect(
                    color = ProviderThemes.ClaudeCoralDark.copy(alpha = if (reduced) 0.72f else glowAlpha),
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            ProviderVisualIdentity.OPENAI -> {
                drawRoundRect(
                    color = scheme.onSurface.copy(alpha = 0.38f),
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
            ProviderVisualIdentity.CUSTOM -> {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            scheme.primary.copy(alpha = glowAlpha),
                            scheme.tertiary.copy(alpha = glowAlpha),
                        ),
                    ),
                    topLeft = rectTopLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
        }
    }
}
