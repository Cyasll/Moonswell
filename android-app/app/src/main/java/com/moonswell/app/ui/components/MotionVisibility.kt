package com.moonswell.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion

/** Dialogs, another tab and backgrounding should also suspend motion on a retained composition. */
@Composable
internal fun visibleForMotion(): Boolean {
    val current by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return current.isAtLeast(Lifecycle.State.RESUMED) && LocalWindowInfo.current.isWindowFocused
}

@Composable
internal fun allowAmbientMotion(): Boolean {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
    return LocalMoonswellMotion.current.style != MotionStyle.REDUCED &&
        (scale?.let { it > 0f } ?: android.animation.ValueAnimator.areAnimatorsEnabled()) && visibleForMotion()
}
