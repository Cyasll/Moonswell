package com.antigravity.companion.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Stable, bounce-free Moonswell ModalBottomSheet wrapper:
 * - Always sets `skipPartiallyExpanded = true` so tall scrollable sheets never oscillate between
 *   PartiallyExpanded and Expanded anchors;
 * - Zeroes Material 3's internal `contentWindowInsets` and applies explicit `statusBarsPadding()` +
 *   `navigationBarsPadding()` + `imePadding()` + 84% viewport max height cap, eliminating Android 15
 *   edge-to-edge top-boundary inset bounce jitter completely.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoonflowBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.84f).dp

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .navigationBarsPadding()
                .imePadding(),
            content = content,
        )
    }
}
