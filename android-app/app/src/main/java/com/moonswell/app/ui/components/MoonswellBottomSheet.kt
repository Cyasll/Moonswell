package com.moonswell.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * Stable, bounce-free Moonswell ModalBottomSheet wrapper:
 * - Always sets `skipPartiallyExpanded = true` so tall scrollable sheets never oscillate between
 *   PartiallyExpanded and Expanded anchors;
 * - Uses horizontal safe insets for notches and applies explicit `statusBarsPadding()` +
 *   `navigationBarsPadding()` + `imePadding()` + 84% viewport max height cap, eliminating Android 15
 *   edge-to-edge top-boundary inset bounce jitter completely.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoonswellBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val maxHeight = with(LocalDensity.current) {
        if (windowHeight > 0) (windowHeight * 0.84f).toDp() else Dp.Unspecified
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle(Modifier.padding(horizontal = 8.dp)) },
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal) },
        modifier = modifier.statusBarsPadding(),
    ) {
        // Clipped rows still participate in Compose's accessibility occlusion pass.
        // Give the fixed handle priority even when the list scrolls underneath it.
        Column(
            modifier = Modifier
                .zIndex(-1f)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .navigationBarsPadding()
                .imePadding(),
            content = content,
        )
    }
}
