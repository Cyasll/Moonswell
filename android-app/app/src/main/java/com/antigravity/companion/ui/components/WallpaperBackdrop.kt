package com.antigravity.companion.ui.components

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.antigravity.companion.data.VisualBrandingConfig
import com.antigravity.companion.data.WallpaperStyle
import com.antigravity.companion.system.PersonalizationStorage

/**
 * Tasteful 4-mode wallpaper fusion layer designed to avoid visual noise behind text:
 * - HEADER_FADE: Atmospheric top 40% photo gently melting into pure Material 3 surface
 * - AMBIENT_MIST: Heavy blur low-opacity painterly color wash (Apple Music lyrics aesthetic)
 * - FROSTED_GLASS: Soft blurred canvas paired with translucent frosted glass cards
 * - CHAT_ONLY: Atmospheric header fade shown exclusively on the main Chat Workspace
 */
@Composable
fun AppBackdropLayer(
    visual: VisualBrandingConfig,
    auroraEnabled: Boolean,
    isDark: Boolean,
    isOnWorkspace: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val imageBitmap = remember(visual.wallpaperPath, visual.wallpaperRevision) {
        PersonalizationStorage.loadWallpaperBitmap(visual.wallpaperPath)?.asImageBitmap()
    }

    val activeBitmap = if (visual.wallpaperStyle != WallpaperStyle.CHAT_ONLY || isOnWorkspace) {
        imageBitmap
    } else null

    Box(modifier = modifier.fillMaxSize()) {
        if (activeBitmap != null) {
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
                                .alpha(1f - visual.wallpaperScrimAlpha * 0.45f)
                                .then(blurMod),
                        )
                        // Smooth atmospheric melt from photo into exact Material 3 background
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to scheme.background.copy(alpha = (visual.wallpaperScrimAlpha * 0.42f).coerceIn(0.12f, 0.55f)),
                                            0.55f to scheme.background.copy(alpha = (visual.wallpaperScrimAlpha * 0.82f).coerceIn(0.45f, 0.88f)),
                                            0.88f to scheme.background.copy(alpha = 0.97f),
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
                            .alpha((1f - visual.wallpaperScrimAlpha * 0.65f).coerceIn(0.18f, 0.42f))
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
                            .background(scheme.background.copy(alpha = visual.wallpaperScrimAlpha.coerceIn(0.35f, 0.84f))),
                    )
                }
            }
        } else {
            AuroraBackdrop(enabled = auroraEnabled, isDark = isDark)
        }
    }
}
