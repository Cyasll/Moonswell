package com.moonswell.app.ui.screens

import com.moonswell.app.ui.components.ChoiceGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.ui.theme.LocalBackdropLabel
import com.moonswell.app.data.*
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.components.ProviderBrandLogo
import com.moonswell.app.ui.components.bouncyClickable
import com.moonswell.app.ui.i18n.localizedLabel
import com.moonswell.app.ui.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal val FiltersSaver = listSaver<UsageFilters, String>(
    save = { listOf(it.provider?.name.orEmpty(), it.source?.name.orEmpty(), it.card.orEmpty(), it.search) },
    restore = { values ->
        UsageFilters(ProviderType.entries.find { it.name == values[0] },
            CallSource.entries.find { it.name == values[1] }, values[2].ifBlank { null }, values[3])
    },
)

internal val DatesSaver = listSaver<UsageDates?, Long>(
    save = { if (it == null) emptyList() else listOf(it.first.toEpochDay(), it.last.toEpochDay()) },
    restore = { if (it.size == 2) UsageDates(LocalDate.ofEpochDay(it[0]), LocalDate.ofEpochDay(it[1])) else null },
)

@Composable
internal fun CallSource?.sourceLabel(): String = tr(when (this) {
    CallSource.API -> R.string.usage_api
    CallSource.COMPUTER -> R.string.usage_computer
    null -> R.string.usage_by_source
})

@Composable
private fun FilterOption(
    label: String, active: Boolean, provider: ProviderType? = null, onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val color = if (active) c.onPrimary else c.onSurface
    Box(
        Modifier.semantics { selected = active }.bouncyClickable(focusShape = MaterialTheme.shapes.small, onClick = onClick)
            .sizeIn(minWidth = 74.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(min = 74.dp).heightIn(min = 36.dp)
                .background(if (active) c.primary else c.surfaceContainerHigh, MaterialTheme.shapes.small)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            if (active) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = color)
            else if (provider != null) ProviderBrandLogo(provider, size = 16.dp)
            Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

@Composable
internal fun ProviderOptions(current: ProviderType?, onSelect: (ProviderType?) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterOption(tr(R.string.memory_cat_all), current == null) { onSelect(null) }
        ProviderType.entries.forEach { provider ->
            FilterOption(provider.localizedLabel(), current == provider, provider) {
                onSelect(provider.takeUnless { it == current })
            }
        }
    }
}

@Composable
internal fun UsageFilterSheet(
    filters: UsageFilters, report: UsageReport, onDismiss: () -> Unit, onApply: (UsageFilters) -> Unit,
) {
    var draft by rememberSaveable(stateSaver = FiltersSaver) { mutableStateOf(filters) }
    val cards = remember(report.accounts, draft.source) { report.cards(draft.source) }
    MoonswellBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).weight(1f, fill = false)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(R.string.usage_filter), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = draft.search,
                onValueChange = { draft = draft.copy(search = it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr(R.string.chat_search_models)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (draft.search.isNotEmpty()) IconButton(onClick = { draft = draft.copy(search = "") }) {
                        Icon(Icons.Rounded.Close, tr(R.string.visual_clear))
                    }
                },
                singleLine = true, shape = MaterialTheme.shapes.medium,
            )
            Text(tr(R.string.usage_source_title), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(null) + CallSource.entries).forEach { source ->
                    FilterOption(source.sourceLabel(), draft.source == source) {
                        draft = draft.withSource(source, report.accounts)
                    }
                }
            }
            Text(tr(R.string.usage_provider), style = MaterialTheme.typography.titleSmall)
            ProviderOptions(draft.provider) { draft = draft.copy(provider = it) }
            if (cards.isNotEmpty()) {
                Text(tr(R.string.usage_account), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterOption(tr(R.string.memory_cat_all), draft.card == null) { draft = draft.copy(card = null) }
                    cards.forEach { (id, label) ->
                        FilterOption(label, draft.card == id) { draft = draft.copy(card = id) }
                    }
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = { draft = UsageFilters() }) { Text(tr(R.string.action_reset)) }
            Button(shape = MaterialTheme.shapes.medium, onClick = { onApply(draft.copy(search = draft.search.trim())) }) {
                Text(tr(R.string.usage_apply))
            }
        }
    }
}

@Composable
internal fun RangeSelector(
    range: StatsTimeRange, dates: UsageDates?, onChange: (StatsTimeRange, UsageDates?) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf(false) }
    val primary = listOf(StatsTimeRange.DAY_7, StatsTimeRange.DAY_30, StatsTimeRange.MONTH_TO_DATE)
    val c = MaterialTheme.colorScheme
    val text = MaterialTheme.typography.labelLarge
    val measure = rememberTextMeasurer()
    val labels = primary.map { it.localizedLabel() }
    val fmt = DateTimeFormatter.ofPattern("yyyy/M/d")
    val summary = when {
        dates == null -> range.localizedLabel()
        dates.first == dates.last -> fmt.format(dates.first)
        else -> "${fmt.format(dates.first)} – ${fmt.format(dates.last)}"
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep presets in one line. A single selector leaves room for the active value
        // on narrow windows and when the user's font or language needs more space.
        val space = with(LocalDensity.current) { ((maxWidth - 62.dp) / 3 - 20.dp).roundToPx() }
        val compact = labels.any { measure.measure(it, text).size.width > space }
        val options = if (compact) StatsTimeRange.entries else StatsTimeRange.entries - primary.toSet()
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!compact) Box(Modifier.weight(1f)) {
                    ChoiceGroup(labels, if (dates == null) primary.indexOf(range) else -1) { i ->
                        onChange(primary[i], null)
                    }
                }
                Box {
                    val active = dates != null || range !in primary
                    Row(Modifier.semantics { selected = active }.bouncyClickable { menu = true }
                        .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DateRange, tr(R.string.usage_other_dates), tint = if (active) c.primary else LocalBackdropLabel.current)
                        if (compact) Text(summary, Modifier.weight(1f, fill = false).padding(horizontal = 8.dp), style = text)
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        options.forEach { option ->
                            val chosen = dates == null && range == option
                            DropdownMenuItem(text = { Text(option.localizedLabel()) },
                                modifier = Modifier.semantics { selected = chosen },
                                trailingIcon = if (chosen) { { Icon(Icons.Rounded.Check, null) } } else null,
                                onClick = {
                                    menu = false
                                    onChange(option, null)
                                })
                        }
                        DropdownMenuItem(text = { Text(tr(R.string.usage_custom_dates)) }, onClick = {
                            menu = false
                            picker = true
                        }, leadingIcon = { Icon(Icons.Rounded.EditCalendar, null) })
                    }
                }
            }
            if (!compact && (dates != null || range !in primary)) {
                TextButton(onClick = { if (dates == null) menu = true else picker = true }) {
                    Text(summary, Modifier.weight(1f, fill = false))
                    Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
                }
            }
        }
    }
    if (picker) UsageDatePicker(dates, onDismiss = { picker = false }) {
        onChange(range, it)
        picker = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UsageDatePicker(dates: UsageDates?, onDismiss: () -> Unit, onConfirm: (UsageDates) -> Unit) {
    fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun Long.date() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    val today = LocalDate.now()
    val window = LocalWindowInfo.current.containerSize
    val compact = with(LocalDensity.current) {
        window.width < 392.dp.roundToPx() || window.height < 550.dp.roundToPx() || fontScale > 1.3f
    }
    var useFields by rememberSaveable { mutableStateOf(compact) }
    LaunchedEffect(compact) { if (compact) useFields = true }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = dates?.first?.utcMillis(),
        initialSelectedEndDateMillis = dates?.last?.utcMillis(),
        initialDisplayedMonthMillis = (dates?.first ?: today).utcMillis(),
        yearRange = 1900..today.year,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.utcMillis()
            }
        },
    )
    if (compact || useFields) {
        CompactDates(state.selectedStartDateMillis?.date(), state.selectedEndDateMillis?.date(), today, onDismiss, onConfirm)
        return
    }
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = {
            val start = state.selectedStartDateMillis?.date()
            val last = state.selectedEndDateMillis?.date()
            TextButton(enabled = start != null && last != null && last >= start && last <= today,
                onClick = { if (start != null && last != null) onConfirm(UsageDates(start, last)) }) {
                Text(tr(R.string.usage_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.action_cancel)) } },
    ) {
        DateRangePicker(state, Modifier.weight(1f), title = null)
    }
}

internal fun parseUsageDate(digits: String, today: LocalDate): LocalDate? {
    if (digits.length != 8 || !digits.all { it in '0'..'9' }) return null
    return runCatching { LocalDate.parse(digits, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
        ?.takeIf { it.year >= 1900 && it <= today }
}

/** A calendar needs seven independent targets across. Stack numeric fields if that will not fit. */
@Composable
private fun CompactDates(
    start: LocalDate?, end: LocalDate?, today: LocalDate,
    onDismiss: () -> Unit, onConfirm: (UsageDates) -> Unit,
) {
    val fmt = DateTimeFormatter.BASIC_ISO_DATE
    var from by rememberSaveable { mutableStateOf(start?.format(fmt).orEmpty()) }
    var until by rememberSaveable { mutableStateOf(end?.format(fmt).orEmpty()) }
    val first = parseUsageDate(from, today)
    val last = parseUsageDate(until, today)
    val reversed = first != null && last != null && last < first
    val valid = first != null && last != null && !reversed
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(12.dp).widthIn(max = 400.dp).fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val focus = LocalFocusManager.current
                Text(tr(R.string.usage_custom_dates), style = MaterialTheme.typography.titleLarge)
                @Composable fun Input(label: Int, value: String, isEnd: Boolean, change: (String) -> Unit) {
                    val invalid = value.length == 8 && (if (isEnd) last else first) == null
                    val error = when {
                        invalid -> R.string.usage_check_date
                        isEnd && reversed -> R.string.usage_check_order
                        else -> null
                    }
                    OutlinedTextField(
                        value, { raw ->
                            val next = raw.filter { it in '0'..'9' }
                            if (next.length <= 8) change(next)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr(label)) }, singleLine = true, isError = error != null,
                        placeholder = { Text("YYYYMMDD") },
                        supportingText = if (error == null) null else { { Text(tr(error)) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                            imeAction = if (isEnd) ImeAction.Done else ImeAction.Next),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    )
                }
                Input(R.string.usage_from, from, false) { from = it }
                Input(R.string.usage_until, until, true) { until = it }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(tr(R.string.action_cancel)) }
                    Button(shape = MaterialTheme.shapes.medium, enabled = valid, onClick = {
                        if (first != null && last != null && last >= first) onConfirm(UsageDates(first, last))
                    }) { Text(tr(R.string.usage_apply)) }
                }
            }
        }
    }
}
