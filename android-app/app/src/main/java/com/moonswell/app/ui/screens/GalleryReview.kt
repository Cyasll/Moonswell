package com.moonswell.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.moonswell.app.R
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.ui.i18n.tr

/** Only receipts validated by this turn's dispatcher are previewed. Never load model-provided URIs. */
@Composable
internal fun GalleryReview(items: List<Pair<String, Long>>) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (items.isEmpty() || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    val context = LocalContext.current
    if (!DeviceGalleryManager.hasGalleryPermission(context)) return
    var expanded by remember(items) { mutableStateOf<Int?>(null) }
    Text(tr(R.string.gallery_review_count, items.size), style = MaterialTheme.typography.labelLarge)
    val perRow = minOf(items.size, 3)
    for (row in items.indices step perRow) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (column in 0 until perRow) {
                val index = row + column
                val ref = items.getOrNull(index)
                if (ref == null) {
                    Spacer(Modifier.weight(1f))
                    continue
                }
                val (kind, id) = ref
                val label = tr(R.string.gallery_review_item, index + 1, items.size)
                var loaded by remember(ref) { mutableStateOf(false) }
                var bitmap by remember(ref) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(ref) {
                    bitmap = DeviceGalleryManager.loadPreviewBitmap(context, kind, id, maxEdge = 512)
                    loaded = true
                }
                val preview = bitmap
                Surface(
                    onClick = { expanded = index },
                    enabled = preview != null,
                    modifier = Modifier.weight(1f).height(82.dp).semantics { contentDescription = label },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when {
                            preview != null -> Image(preview.asImageBitmap(), contentDescription = null,
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            loaded -> Icon(Icons.Rounded.ImageNotSupported, tr(R.string.gallery_review_unavailable))
                            else -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                if (preview != null && expanded == index) {
                    Dialog(onDismissRequest = { expanded = null }) {
                        Surface(shape = MaterialTheme.shapes.extraLarge) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(label, style = MaterialTheme.typography.titleMedium)
                                Image(preview.asImageBitmap(), contentDescription = label, contentScale = ContentScale.Fit,
                                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                                        .aspectRatio(preview.width.toFloat() / preview.height))
                                TextButton({ expanded = null }, Modifier.align(Alignment.End)) {
                                    Text(tr(R.string.action_close))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
