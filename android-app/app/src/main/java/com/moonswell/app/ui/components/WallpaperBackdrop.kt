package com.moonswell.app.ui.components

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.moonswell.app.ui.theme.LocalBackdropLabel
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.moonswell.app.data.VisualBrandingConfig
import com.moonswell.app.data.WallpaperStyle
import com.moonswell.app.system.PersonalizationStorage

/**
 * A transparent background must still support small labels on the brightest or darkest photo.
 * Reserve just the necessary contrast first, then map the full user slider onto the remaining range.
 */
internal fun wallpaperScrim(surface: Color, label: Color, strength: Float): Float {
    val base = surface.luminance()
    val ink = label.luminance()
    val dark = ink > base
    val extreme = if (dark) Color.White else Color.Black
    var low = 0f
    var high = 1f
    repeat(10) {
        val alpha = (low + high) / 2f
        val bg = surface.copy(alpha = alpha).compositeOver(extreme).luminance()
        val contrast = if (dark) (ink + .05f) / (bg + .05f) else (bg + .05f) / (ink + .05f)
        if (contrast < 4.6f) low = alpha else high = alpha
    }
    val amount = ((strength - .15f) / .75f).coerceIn(0f, 1f)
    return high + (1f - high) * amount * .84f
}

@Composable
fun AppBackdropLayer(
    visual: VisualBrandingConfig,
    auroraEnabled: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    isOnWorkspace: Boolean = true,
    preview: android.graphics.Bitmap? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val activeBitmap = if (preview != null) preview.asImageBitmap()
    else if (visual.wallpaperPath.isBlank() || (visual.wallpaperStyle == WallpaperStyle.CHAT_ONLY && !isOnWorkspace)) null
    else key(visual.wallpaperPath, visual.wallpaperRevision) {
        val image by produceState<android.graphics.Bitmap?>(null) {
            value = withContext(Dispatchers.IO) { PersonalizationStorage.loadWallpaperBitmap(visual.wallpaperPath) }
        }
        image?.asImageBitmap()
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (activeBitmap != null) {
            val label = LocalBackdropLabel.current.takeUnless { it == Color.Unspecified } ?: scheme.onSurface
            val shield = remember(scheme.background, label, visual.wallpaperScrimAlpha) {
                wallpaperScrim(scheme.background, label, visual.wallpaperScrimAlpha)
            }
            when (visual.wallpaperStyle) {
                WallpaperStyle.HEADER_FADE, WallpaperStyle.CHAT_ONLY -> {
                    val blurRadius = visual.wallpaperBlurDp.coerceIn(0f, 20f)
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0.5f) {
                        Modifier.blur(blurRadius.dp)
                    } else Modifier

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.44f)
                            .align(Alignment.TopCenter),
                    ) {
                        Image(
                            bitmap = activeBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(blurMod),
                        )
                        // Smooth atmospheric melt from photo into exact Material 3 background
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to scheme.background.copy(alpha = shield),
                                            0.55f to scheme.background.copy(alpha = shield + (1f - shield) * .36f),
                                            0.88f to scheme.background.copy(alpha = shield + (1f - shield) * .92f),
                                            1.0f to scheme.background,
                                        ),
                                    ),
                                ),
                        )
                    }
                }

                WallpaperStyle.AMBIENT_MIST -> {
                    val heavyBlur = (visual.wallpaperBlurDp + 24f).coerceIn(24f, 48f)
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(heavyBlur.dp)
                    } else Modifier

                    Image(
                        bitmap = activeBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(1f - shield)
                            .then(blurMod),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        scheme.background.copy(alpha = 0.42f),
                                        scheme.background.copy(alpha = 0.72f),
                                        scheme.background.copy(alpha = 0.90f),
                                    ),
                                ),
                            ),
                    )
                }

                WallpaperStyle.FROSTED_GLASS -> {
                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && visual.wallpaperBlurDp > 0.5f) {
                        Modifier.blur(visual.wallpaperBlurDp.coerceIn(4f, 24f).dp)
                    } else Modifier

                    Image(
                        bitmap = activeBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurMod),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scheme.background.copy(alpha = shield)),
                    )
                }
            }
        } else {
            AuroraBackdrop(enabled = auroraEnabled, isDark = isDark)
        }
    }
}
