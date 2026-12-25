package com.moonswell.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.ChoiceGroup
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr
import com.moonswell.app.ui.theme.LocalMoonswellMotion

internal typealias UpdateTheme = ((ThemeConfig) -> ThemeConfig) -> Unit
internal typealias UpdateLayout = ((LayoutConfig) -> LayoutConfig) -> Unit

internal enum class AppearanceGroup(val title: Int, val icon: ImageVector) {
    COLORS(R.string.appearance_colors, Icons.Rounded.Palette),
    TYPE(R.string.appearance_type, Icons.Rounded.TextFields),
    CHAT(R.string.appearance_chat, Icons.Rounded.DashboardCustomize),
    PHONE(R.string.phone_title_short, Icons.Rounded.TouchApp),
    MOTION(R.string.appearance_motion, Icons.Rounded.Animation),
}

@Composable
private fun AppearanceGroup.summary(prefs: AppPreferencesState): String = with(prefs) {
    val v = visual
    val t = theme
    when (this@summary) {
        AppearanceGroup.COLORS -> listOf(if (t.autoMatchProviderTheme) tr(R.string.appearance_by_provider)
            else t.preset.localizedLabel(), t.darkMode.localizedLabel(), t.cornerStyle.localizedLabel())
        AppearanceGroup.TYPE -> listOf(v.customFontName.takeIf { v.fontOption == FontOption.CUSTOM_FILE && it.isNotBlank() }
            ?: v.fontOption.localizedLabel(), "${(v.fontScale * 100 + .5f).toInt()}%", v.appIcon.localizedLabel())
        AppearanceGroup.CHAT -> listOf(tr(R.string.slider_title), tr(R.string.appearance_composer), tr(R.string.appearance_dock))
        AppearanceGroup.PHONE -> {
            val cursor = if (v.phoneCursorStyle == PhoneCursorStyle.MOONSWELL_DROPLET) v.cursorArt.artName()
                else v.phoneCursorStyle.localizedLabel()
            val capsule = v.capsuleArt.artName()
            if (cursor == capsule) listOf(capsule)
            else listOf("${tr(R.string.phone_cursor)} $cursor", "${tr(R.string.phone_pill)} $capsule")
        }
        AppearanceGroup.MOTION -> listOf(t.motionStyle.localizedLabel(), tr(if (t.hapticsEnabled)
            R.string.appearance_haptic_on else R.string.appearance_haptic_off))
    }.joinToString(" · ")
}

@Composable
internal fun SettingsHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalIconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr(R.string.action_back))
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun AppearanceScreen(
    prefs: AppPreferencesState, isDark: Boolean, initial: AppearanceGroup?,
    onTheme: UpdateTheme, onVisual: UpdateArt, onLayout: UpdateLayout, onBack: () -> Unit,
) {
    var opened by rememberSaveable { mutableStateOf(initial) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initial?.ordinal ?: 0)
    val c = MaterialTheme.colorScheme
    val motion = LocalMoonswellMotion.current
    val reduced = motion.style == MotionStyle.REDUCED
    val media = rememberMediaSettings(onVisual)
    val duration = if (reduced) 0 else 180
    var scrollTarget by remember { mutableStateOf<AppearanceGroup?>(null) }
    LaunchedEffect(scrollTarget) {
        val group = scrollTarget ?: return@LaunchedEffect
        withFrameNanos { }
        if (reduced) list.scrollToItem(group.ordinal) else list.animateScrollToItem(group.ordinal)
        scrollTarget = null
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        SettingsHeader(tr(R.string.appearance_title), onBack)
        media.problem?.let { error ->
            Row(Modifier.fillMaxWidth().background(c.errorContainer).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(error, Modifier.weight(1f), color = c.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = media.dismiss) { Text(tr(R.string.action_close)) }
            }
        }
        if (media.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppearanceGroup.entries.forEach { group ->
                item(key = group.name) {
                    val expanded = opened == group
                    val label = tr(if (expanded) R.string.ui_expanded else R.string.ui_collapsed)
                    Column(Modifier.fillMaxWidth().background(c.surfaceContainerHigh, MaterialTheme.shapes.large)) {
                        Row(
                            Modifier.fillMaxWidth().semantics { stateDescription = label; heading() }
                                .bouncyClickable(pressedScale = .985f) {
                                    opened = if (expanded) null else group
                                    scrollTarget = opened
                                }
                                .heightIn(min = 80.dp).padding(horizontal = 16.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val primary = group == AppearanceGroup.COLORS || group == AppearanceGroup.CHAT
                            val accent = if (primary) c.primary else c.tertiary
                            Icon(group.icon, null, Modifier.background(accent.copy(alpha = .12f), CircleShape)
                                .padding(10.dp).size(21.dp), tint = accent)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(tr(group.title), style = MaterialTheme.typography.titleMedium)
                                if (!expanded) Text(group.summary(prefs), style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant)
                            }
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null,
                                tint = c.onSurfaceVariant)
                        }
                        AnimatedVisibility(visible = expanded,
                            enter = fadeIn(tween(duration)), exit = ExitTransition.None) {
                            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                when (group) {
                                    AppearanceGroup.COLORS -> {
                                        ColorSettings(prefs.theme, isDark, onTheme)
                                        SettingsDivider()
                                        WallpaperSettings(prefs.visual, media, onVisual, onTheme, isDark)
                                    }
                                    AppearanceGroup.TYPE -> FontAndIconSettings(prefs.visual, media, onVisual)
                                    AppearanceGroup.CHAT -> {
                                        SliderPreview(prefs.visual, onVisual)
                                        SettingsDivider()
                                        ChatLayoutSettings(prefs.layout, onLayout)
                                    }
                                    AppearanceGroup.PHONE -> {
                                        PhoneOptions(prefs.visual, onVisual)
                                        SettingsDivider()
                                        CursorSettings(prefs.visual, media, onVisual)
                                    }
                                    AppearanceGroup.MOTION -> MotionSettings(prefs.theme, onTheme)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
}

@Composable
internal fun PreferenceSwitch(
    label: String, active: Boolean, leadingIcon: ImageVector? = null, onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        role = Role.Switch
        toggleableState = androidx.compose.ui.state.ToggleableState(active)
    }.bouncyClickable(pressedScale = .99f) { onChange(!active) }.heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leadingIcon != null) Icon(leadingIcon, null, Modifier.size(18.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(checked = active, onCheckedChange = null)
    }
}

@Composable
internal fun ChatBehaviorScreen(
    edit: EditBehavior, mode: PermissionTemplate,
    onEdit: (EditBehavior) -> Unit, onMode: (PermissionTemplate) -> Unit, onBack: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        SettingsHeader(tr(R.string.ui_chat_prefs), onBack)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(c.surfaceContainerHigh, MaterialTheme.shapes.large).padding(16.dp)) {
                    EditBehaviorPicker(edit, onEdit)
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(c.surfaceContainerHigh, MaterialTheme.shapes.large).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr(R.string.layout_default_perm_template), style = MaterialTheme.typography.labelLarge)
                    val choices = PermissionTemplate.entries.filterNot { it == PermissionTemplate.FULL_ACCESS }
                    ChoiceGroup(choices.map { it.localizedLabel() }, choices.indexOf(mode.safeDefault())) { index ->
                        if (mode != choices[index]) onMode(choices[index])
                    }
                }
            }
        }
    }
}
