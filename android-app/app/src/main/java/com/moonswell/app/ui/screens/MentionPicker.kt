package com.moonswell.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.MotionStyle
import com.moonswell.app.harness.MentionDirectiveParser
import com.moonswell.app.harness.MentionKind
import com.moonswell.app.harness.MentionOption
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.localizedSubtitle
import com.moonswell.app.ui.i18n.localizedTitle
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalMoonswellMotion

/** Showing all tools for an unmatched @word must not replace part of the draft. */
internal class MentionChoices(catalog: List<MentionOption>, selected: List<String>, query: String?) {
    private val available = catalog.filterNot { it.id in selected }
    private val matches = if (query == null) emptyList() else MentionDirectiveParser.filterOptions(available, query)
    val options = matches.ifEmpty { available }
    val hasQuery = matches.isNotEmpty()

    fun afterPick(input: String): String {
        if (!hasQuery) return input
        val prefix = MentionDirectiveParser.stripTrailingMentionToken(input)
        return if (prefix.isBlank()) "" else "$prefix "
    }
}

@Composable
internal fun MentionPicker(
    open: Boolean, useSheet: Boolean, room: Int, options: List<MentionOption>, connected: Boolean,
    close: () -> Unit, pick: (MentionOption) -> Unit, enablePhone: () -> Unit,
) {
    val motion = LocalMoonswellMotion.current
    val reduced = motion.style == MotionStyle.REDUCED
    val colors = MaterialTheme.colorScheme
    val title = tr(R.string.chat_mention_header)
    @Composable fun choices() {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = close) {
                    Icon(Icons.Rounded.Close, tr(R.string.action_close), Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant)
                }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (useSheet) 330.dp else
                (room * .33f).coerceIn(72f, 208f).dp), contentPadding = PaddingValues(bottom = 5.dp)) {
                items(options, key = { it.id }) { opt ->
                    val needsAccess = opt.requiresAccessibility && !connected
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).bouncyClickable(role = Role.Button, pressedScale = .99f) { pick(opt) }
                                .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val icon = when (opt.kind) {
                                MentionKind.SKILL -> Icons.Rounded.AutoAwesome
                                MentionKind.AGENT_DOC -> Icons.Rounded.Description
                                MentionKind.CAPABILITY -> Icons.Rounded.AlternateEmail
                            }
                            Icon(icon, null, Modifier.size(19.dp), tint = colors.primary)
                            Column(Modifier.weight(1f)) {
                                Text(opt.localizedTitle(), style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (opt.kind != MentionKind.CAPABILITY || opt.requiresAccessibility) {
                                    Text(opt.localizedSubtitle(), style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (needsAccess) TextButton(onClick = enablePhone) {
                            Text(tr(R.string.chat_enable_now), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
    if (useSheet) {
        if (open) MoonswellBottomSheet(onDismissRequest = close) { choices() }
    } else {
        BackHandler(enabled = open, onBack = close)
        AnimatedVisibility(
            visible = open,
            enter = if (reduced) EnterTransition.None else fadeIn(tween(150)) +
                expandVertically(animationSpec = motion.sizeSpring, expandFrom = Alignment.Bottom),
            exit = if (reduced) ExitTransition.None else fadeOut(tween(110)) +
                shrinkVertically(animationSpec = motion.sizeSpring, shrinkTowards = Alignment.Bottom),
        ) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) { choices() }
        }
    }
}
