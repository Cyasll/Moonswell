package com.moonswell.app.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import com.moonswell.app.data.ReadingPosition
import com.moonswell.app.data.VaultRepository
import com.moonswell.app.data.rememberReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

// The first rendered item may be in the top padding. Pair the offset with its own item key.
private fun LazyListState.readingAnchor(): ReadingPosition? {
    val index = firstVisibleItemIndex
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    val id = item.key as? String ?: return null
    return ReadingPosition(id, firstVisibleItemScrollOffset)
}

@Composable
internal fun TrackReading(
    vault: VaultRepository,
    sessionId: String,
    list: LazyListState,
    following: State<Boolean>,
) {
    // A stopped process may never dispose the chat. Save settled gestures, not every frame of
    // a fling, viewport resize or stream. A later gesture cancels the pending write.
    LaunchedEffect(vault, sessionId, list) {
        snapshotFlow { list.isScrollInProgress to following.value }
            .drop(1)
            .collectLatest { (moving, latest) ->
                if (moving) return@collectLatest
                delay(180)
                val position = if (latest) null else list.readingAnchor() ?: return@collectLatest
                withContext(Dispatchers.IO) {
                    vault.rememberReading(sessionId, position) { isActive }
                }
            }
    }
    DisposableEffect(vault, sessionId, list) {
        onDispose {
            // Also cover an immediate switch to a different conversation.
            val position = if (following.value) null else list.readingAnchor() ?: return@onDispose
            vault.rememberReading(sessionId, position)
        }
    }
}
