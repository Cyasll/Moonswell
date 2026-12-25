package com.moonswell.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moonswell.app.R
import com.moonswell.app.data.*
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PricingControls(snapshot: VaultSnapshot, pricing: ModelPricingRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ledger = remember(context) { UsageLedger.get(context) }
    var editing by remember { mutableStateOf(false) }
    var recalculate by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    fun apply(change: suspend () -> Unit) {
        if (saving) return
        saving = true
        failure = false
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { change() } }
                .onSuccess { editing = false; recalculate = false }
                .onFailure { failure = true }
            saving = false
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (snapshot.apiCards.isNotEmpty()) {
            FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = { editing = true }) { Text(tr(R.string.usage_set_price)) }
        }
        if (snapshot.usageRecords.isNotEmpty()) {
            TextButton(onClick = { recalculate = true }) { Text(tr(R.string.usage_reprice)) }
        }
    }
    if (recalculate) AlertDialog(
        onDismissRequest = { if (!saving) recalculate = false },
        title = { Text(tr(R.string.usage_reprice)) },
        text = { Text(tr(if (failure) R.string.task_failed_safe else R.string.usage_reprice_body)) },
        confirmButton = {
            Button(shape = MaterialTheme.shapes.medium, enabled = !saving, onClick = { apply { ledger.reprice(latest = true) } }) {
                Text(tr(R.string.action_confirm))
            }
        },
        dismissButton = { TextButton(onClick = { recalculate = false }) { Text(tr(R.string.action_cancel)) } },
    )
    if (editing && snapshot.apiCards.isNotEmpty()) {
        var selected by remember { mutableStateOf(snapshot.activeCardId) }
        val card = snapshot.apiCards.firstOrNull { it.id == selected } ?: snapshot.apiCards.first()
        val pending = remember(snapshot.usageRecords, card.id) {
            snapshot.usageRecords.filter { it.cardId == card.id && it.priceState == PriceState.PENDING }
                .map { it.modelId }.distinct()
        }
        var model by remember(card.id) { mutableStateOf(pending.firstOrNull() ?: card.selectedModelId) }
        val exact = remember(card.id, model) { pricing.lookup(model, card.provider, card.id) }
        var input by remember(card.id, model) { mutableStateOf(exact?.inputPerMillion?.toString().orEmpty()) }
        var output by remember(card.id, model) { mutableStateOf(exact?.outputPerMillion?.toString().orEmpty()) }
        var read by remember(card.id, model) { mutableStateOf(exact?.cacheReadPerMillion?.toString().orEmpty()) }
        var write by remember(card.id, model) { mutableStateOf(exact?.cacheWritePerMillion?.toString().orEmpty()) }
        var alias by remember(card.id, model) { mutableStateOf("") }
        fun rate(text: String) = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it < 1e9 }
        val valid = model.isNotBlank() && if (alias.isNotBlank()) {
            alias.trim() != model.trim() && pricing.lookup(alias.trim(), card.provider, card.id) != null
        } else {
            rate(input) != null && rate(output) != null &&
                (read.isBlank() || rate(read) != null) && (write.isBlank() || rate(write) != null)
        }
        AlertDialog(
            onDismissRequest = { if (!saving) editing = false },
            title = { Text(tr(R.string.usage_set_price)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot.apiCards.forEach { option ->
                            FilterChip(shape = MaterialTheme.shapes.small, selected = option.id == card.id, onClick = { selected = option.id },
                                label = { Text(option.label) })
                        }
                    }
                    if (pending.size > 1) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pending.forEach { id ->
                                FilterChip(shape = MaterialTheme.shapes.small, selected = id == model, onClick = { model = id }, label = { Text(id) })
                            }
                        }
                    }
                    OutlinedTextField(model, { model = it }, label = { Text(tr(R.string.usage_model)) }, singleLine = true)
                    OutlinedTextField(alias, { alias = it }, label = { Text(tr(R.string.usage_alias)) },
                        isError = alias.isNotBlank() && !valid, singleLine = true)
                    if (alias.isBlank()) {
                        val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        OutlinedTextField(input, { input = it }, label = { Text(tr(R.string.usage_rate_in)) },
                            singleLine = true, keyboardOptions = keyboard)
                        OutlinedTextField(output, { output = it }, label = { Text(tr(R.string.usage_rate_out)) },
                            singleLine = true, keyboardOptions = keyboard)
                        OutlinedTextField(read, { read = it }, label = { Text(tr(R.string.usage_rate_read)) },
                            singleLine = true, keyboardOptions = keyboard)
                        OutlinedTextField(write, { write = it }, label = { Text(tr(R.string.usage_rate_write)) },
                            singleLine = true, keyboardOptions = keyboard)
                    }
                    if (failure) Text(tr(R.string.task_failed_safe), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(shape = MaterialTheme.shapes.medium, enabled = valid && !saving, onClick = {
                    val name = model.trim()
                    val id = alias.trim()
                    val rates = listOf(input, output, read, write).map(::rate)
                    apply {
                        pricing.setAlias(card, name, id)
                        if (id.isEmpty()) pricing.setModelOverride(
                            name, requireNotNull(rates[0]), requireNotNull(rates[1]), rates[2], rates[3],
                            providerId = card.provider.id, cardId = card.id,
                        )
                        ledger.reprice()
                    }
                }) { Text(tr(R.string.action_save)) }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { editing = false }) { Text(tr(R.string.action_cancel)) } },
        )
    }
}
