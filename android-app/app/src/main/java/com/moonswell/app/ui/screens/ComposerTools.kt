package com.moonswell.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PhotoLibrary
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.i18n.localizedQuantity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.ui.graphics.Color
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.ui.theme.LocalMoonswellMotion
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.ThinkingLevel
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.tr

@Composable
internal fun ComposerTools(
    stacked: Boolean, attachments: Int, hasTools: Boolean, canPick: Boolean, picking: Boolean,
    level: ThinkingLevel, tier: String?,
    attach: () -> Unit, pick: () -> Unit, thinking: () -> Unit, latest: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val attachLabel = tr(R.string.chat_attach_sheet_title)
        val count = if (attachments == 0) null else localizedQuantity(R.plurals.file_count, attachments, attachments)
        Action(stacked, Icons.Rounded.Add, listOfNotNull(attachLabel, count).joinToString(" · "),
            null, attachments > 0, attach, attachments)
        if (hasTools) {
            Action(stacked, Icons.Rounded.AlternateEmail, tr(R.string.chat_chip_mention), null, picking, pick, enabled = canPick)
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val label = tier ?: tr(R.string.chat_chip_thinking)
            val high = level == ThinkingLevel.HIGH
            Action(
                stacked, if (high) Icons.Rounded.AutoAwesome else Icons.Rounded.Psychology,
                listOfNotNull(tr(R.string.exec_title), tier).joinToString(" · "),
                label.takeIf { maxWidth.value >= 86 * LocalDensity.current.fontScale },
                level !in listOf(ThinkingLevel.OFF, ThinkingLevel.AUTO), thinking,
            )
        }
        if (latest != null) LatestAction(stacked, latest)
    }
}

@Composable
internal fun LatestAction(stacked: Boolean, onClick: () -> Unit) {
    Action(stacked, Icons.Rounded.VerticalAlignBottom, tr(R.string.chat_scroll_bottom), null, true, onClick)
}

@Composable
private fun Action(
    stacked: Boolean, icon: ImageVector, title: String, label: String?, active: Boolean, onClick: () -> Unit,
    count: Int = 0, enabled: Boolean = true,
) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = title; role = Role.Button }
            .bouncyClickable(enabled = enabled, focusShape = if (label == null) CircleShape else MaterialTheme.shapes.small, onClick = onClick)
            .padding(bottom = if (stacked) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = if (label == null) CircleShape else MaterialTheme.shapes.small,
            color = when {
                active -> c.primaryContainer
                label != null -> c.surfaceContainerHighest
                else -> Color.Transparent
            },
            contentColor = if (!enabled) c.onSurface.copy(alpha = .38f)
                else if (active) c.onPrimaryContainer else c.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        ) {
            Row(
                Modifier.heightIn(min = 32.dp).padding(horizontal = if (label == null) 7.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(if (label == null) 21.dp else 17.dp))
                label?.let { Text(it, style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (count > 0) Badge(
            modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics {},
            containerColor = c.primary, contentColor = c.onPrimary,
        ) { Text(count.toString()) }
    }
}

/** One button owns the target. Transition only the artwork so no stale send/stop actions overlap. */
@Composable
internal fun ComposerSubmit(
    running: Boolean, canSend: Boolean, stacked: Boolean, background: Color, foreground: Color,
    send: () -> Unit, stop: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val label = tr(if (running) R.string.chat_stop else R.string.chat_send)
    val duration = if (LocalMoonswellMotion.current.style == MotionStyle.REDUCED) 0 else 130
    val fill by animateColorAsState(when {
        running -> c.errorContainer
        canSend -> background
        else -> c.onSurface.copy(alpha = .1f)
    }, tween(duration), label = "submit background")
    Box(
        Modifier.size(48.dp).semantics { role = Role.Button; contentDescription = label }
            .bouncyClickable(focusShape = CircleShape, enabled = running || canSend, withHaptic = false, onClick = if (running) stop else send)
            .padding(bottom = if (stacked) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Crossfade(running, animationSpec = tween(duration), label = "submit icon") { active ->
                Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward, null,
                    modifier = Modifier.size(20.dp), tint = when {
                        active -> c.onErrorContainer
                        canSend -> foreground
                        else -> c.onSurface.copy(alpha = .45f)
                    })
            }
        }
    }
}

@Composable
internal fun AttachmentPicker(onDismiss: () -> Unit, onPhotos: () -> Unit, onFiles: () -> Unit) {
    val c = MaterialTheme.colorScheme
    MoonswellBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(R.string.chat_attach_sheet_title), style = MaterialTheme.typography.titleLarge)
            @Composable fun Choice(icon: ImageVector, title: Int, sub: Int, click: () -> Unit) {
                Surface(Modifier.fillMaxWidth().bouncyClickable(onClick = click),
                    color = c.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, Modifier.size(24.dp), tint = c.primary)
                        Column(Modifier.weight(1f)) {
                            Text(tr(title), style = MaterialTheme.typography.titleSmall)
                            Text(tr(sub), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
            Choice(Icons.Rounded.PhotoLibrary, R.string.chat_attach_photos_title,
                R.string.chat_attach_photos_sub, onPhotos)
            Choice(Icons.AutoMirrored.Rounded.InsertDriveFile, R.string.chat_attach_files_title,
                R.string.chat_attach_files_sub, onFiles)
        }
    }
}
