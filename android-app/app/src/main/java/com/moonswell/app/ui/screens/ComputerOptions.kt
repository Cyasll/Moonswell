package com.moonswell.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.moonswell.app.BuildConfig
import com.moonswell.app.R
import com.moonswell.app.computer.*
import com.moonswell.app.data.*
import com.moonswell.app.harness.TokenEstimator
import com.moonswell.app.ui.components.MoonswellBottomSheet
import com.moonswell.app.ui.i18n.tr
import kotlinx.coroutines.*

@Composable
internal fun ComputerProfile.loginLabel() = tr(when (login) {
    LoginKind.CHATGPT -> R.string.computer_subscription
    LoginKind.API_KEY -> R.string.computer_paid
    LoginKind.OTHER -> R.string.computer_other
    LoginKind.SIGNED_OUT -> R.string.computer_signout
    LoginKind.UNKNOWN -> R.string.computer_unknown
})

@Composable
internal fun ComputerCard.statusLine(): String {
    val status = error ?: profile?.issue
    val message = when {
        !autoConnect -> tr(R.string.computer_offline)
        checking -> tr(R.string.computer_checking)
        status != null -> tr(status.messageId())
        profile != null -> tr(R.string.computer_online,profile.latencyMs)
        else -> tr(R.string.computer_checking)
    }
    return listOfNotNull(profile?.loginLabel(),message,
        profile?.quotaRemaining?.takeIf { available && !checking }?.let { tr(R.string.computer_quota_left,it) }).joinToString(" · ")
}

@Composable
internal fun ComputerSection(vault: VaultRepository, openChat: () -> Unit) {
    if (!BuildConfig.COMPUTER_PREVIEW) return
    val context = LocalContext.current
    val directory = remember { ComputerDirectory.get(context) }
    val cards by directory.cards.collectAsStateWithLifecycle()
    val damaged by directory.unavailable.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val label = tr(R.string.chat_new_session)
    var pairing by remember { mutableStateOf(false) }
    var revoke by remember { mutableStateOf<ComputerCard?>(null) }
    var choose by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }

    fun run(id: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = id
        note = 0
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { note = failureOf(e).problem.messageId() }
            finally { busy = null }
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = colors.secondaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = colors.surface,shape = CircleShape) {
                    Icon(Icons.Rounded.Computer,null,Modifier.padding(11.dp).size(21.dp),tint=colors.primary)
                }
                Text(tr(R.string.computer_beta),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
            }
            if (cards.isEmpty()) Text(tr(R.string.computer_hint),style = MaterialTheme.typography.bodyMedium)
            for (item in cards) key(item.id) {
                Surface(shape = MaterialTheme.shapes.large,color = colors.surface) {
                    Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(item.statusLine(), style = MaterialTheme.typography.bodySmall,
                            color = if (item.error != null || item.profile?.issue != null) colors.error else colors.onSurfaceVariant)
                        if (item.available) FilledTonalButton(shape = MaterialTheme.shapes.medium, onClick = { choose = item.id },
                            modifier = Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text(tr(R.string.computer_models)) }
                        if (item.checking || busy == item.id) LinearProgressIndicator(Modifier.fillMaxWidth())
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val enabled = busy == null && !item.checking
                            if (item.autoConnect) TextButton(enabled = enabled, onClick = {
                                run(item.id) { directory.refresh(item.id) }
                            }) { Text(tr(R.string.computer_refresh)) }
                            TextButton(enabled = enabled, onClick = {
                                run(item.id) { directory.enable(item.id,!item.autoConnect) }
                            }) { Text(tr(if (item.autoConnect) R.string.computer_disconnect else R.string.computer_connect)) }
                            TextButton(enabled = busy == null, onClick = { revoke = item }) {
                                Text(tr(R.string.computer_revoke),color=colors.error)
                            }
                        }
                    }
                }
            }
            if (damaged || note != 0) Text(tr(if (damaged) R.string.computer_storage else note),
                color=colors.error,style=MaterialTheme.typography.bodyMedium)
            Button(shape = MaterialTheme.shapes.medium, enabled = !damaged && busy == null, onClick = { note=0; pairing=true },
                modifier = Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                Icon(Icons.Rounded.QrCodeScanner,null,Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr(R.string.computer_add))
            }
        }
    }
    if (pairing) PairSheet(directory,dismiss = { pairing = false }) { id ->
        pairing = false
        choose = id
    }
    revoke?.let { item ->
        AlertDialog(onDismissRequest = { revoke = null },
            title = { Text(tr(R.string.computer_revoke)) },
            text = { Text(tr(R.string.computer_revoke_info,item.name)) },
            confirmButton = {
                TextButton(onClick = {
                    revoke = null
                    run(item.id) { if (!directory.revoke(item.id)) note = R.string.computer_local_only }
                }) { Text(tr(R.string.computer_revoke),color=colors.error) }
            },
            dismissButton = { TextButton(onClick = { revoke=null }) { Text(tr(R.string.action_cancel)) } },
        )
    }
    cards.firstOrNull { it.id == choose }?.let { item ->
        MoonswellBottomSheet(onDismissRequest = { choose=null }) {
            val snapshot by vault.state.collectAsStateWithLifecycle()
            SourceModels(emptyList(), listOf(item), snapshot.activeSession, null, header = {
                if (item.checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (item.available) {
                    Text(tr(R.string.computer_history), style = MaterialTheme.typography.bodySmall)
                } else if (!item.checking) {
                    TextButton(onClick = { run(item.id) { directory.refresh(item.id) } }) {
                        Text(tr(R.string.computer_refresh))
                    }
                }
            }) { choice ->
                if (vault.chooseModel(choice, label)) { choose = null; openChat() }
            }
        }
    }
}

@Composable
private fun PairSheet(directory: ComputerDirectory, dismiss: () -> Unit, complete: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var camera by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var ticket by remember { mutableStateOf<PairingTicket?>(null) }
    var issue by remember { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    fun check(read: () -> String) {
        if (working || ticket != null) return
        camera = false
        working = true
        issue = 0
        scope.launch {
            try {
                ticket = withContext(Dispatchers.IO) { PairingTicket.parse(read(),System.currentTimeMillis(),BuildConfig.DEBUG) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { issue = (e as? LinkError)?.problem?.messageId() ?: R.string.computer_format }
            finally { working = false }
        }
    }
    fun unavailable() {
        camera = false
        issue = R.string.computer_camera
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) camera = true else unavailable()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) check { PairingQr.open(context,uri) }
    }

    MoonswellBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=22.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text(tr(R.string.computer_add),style=MaterialTheme.typography.titleLarge)
            val pending = ticket
            if (pending != null) {
                Text(tr(R.string.computer_match),style=MaterialTheme.typography.bodyMedium)
                Surface(shape = MaterialTheme.shapes.extraLarge,color = colors.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Computer,null,Modifier.size(34.dp))
                        Text(pending.endpoint.name,style=MaterialTheme.typography.titleMedium)
                        Text(remember(pending) { pending.code() },style=MaterialTheme.typography.headlineMedium,
                            fontWeight=FontWeight.Bold)
                    }
                }
                Button(shape = MaterialTheme.shapes.medium, enabled = !working, onClick = {
                    working = true
                    issue = 0
                    scope.launch {
                        try {
                            val id = directory.pair(pending)
                            ticket = null
                            complete(id)
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            issue = failureOf(e).problem.messageId()
                            ticket = null
                        } finally { working = false }
                    }
                },modifier = Modifier.fillMaxWidth().heightIn(min=50.dp)) { Text(tr(R.string.computer_pair)) }
            } else {
                Text(tr(R.string.computer_scan_hint),style=MaterialTheme.typography.bodyMedium)
                if (camera && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max=318.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(MaterialTheme.shapes.extraLarge).background(Color.Black)) {
                        AndroidView(factory = { host -> PairingScanner(host,found={ payload -> check { payload } },unavailable=::unavailable) },
                            onRelease = { it.release() }, modifier = Modifier.matchParentSize(), update = {})
                    }
                } else {
                    Button(shape = MaterialTheme.shapes.medium, enabled = !working, onClick = {
                        issue = 0
                        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                            camera = true else permission.launch(Manifest.permission.CAMERA)
                    },modifier = Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                        Icon(Icons.Rounded.QrCodeScanner,null,Modifier.size(19.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(tr(R.string.computer_scan))
                    }
                }
                OutlinedButton(shape = MaterialTheme.shapes.medium, enabled = !working, onClick = {
                    camera=false
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },modifier = Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Text(tr(R.string.computer_image))
                }
            }
            if (issue != 0) Text(tr(issue),color=colors.error)
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) { Text(tr(R.string.action_cancel)) }
        }
    }
}

private data class ModelRow(val title: String, val subtitle: String, val choice: ModelChoice? = null, val selected: Boolean = false)

@Composable
internal fun SourceModels(
    cards: List<ApiKeyCard>, computers: List<ComputerCard>, selected: ChatSession?,
    prices: PricingCatalogSnapshot?,
    header: @Composable ColumnScope.() -> Unit,
    pick: (ModelChoice) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val statuses = computers.associate { it.id to it.statusLine() }
    val customLabel = tr(R.string.provider_custom)
    val priceText = tr(R.string.chat_model_meta_pricing)
    val rows = remember(cards,computers,selected?.id,selected?.boundModelId,selected?.boundCardId,selected?.remoteAccountId,
        selected?.remoteDeviceId,prices,q,statuses,priceText,customLabel) {
        val groups = mutableListOf<Pair<Boolean,List<ModelRow>>>()
        for (item in computers) {
            val p = item.profile
            val isCurrent = item.id == selected?.remoteDeviceId && p?.identity == selected?.remoteAccountId
            val matches = p?.models.orEmpty().filter {
                q.isEmpty() || it.id.contains(q,true) || it.label.contains(q,true) || item.name.contains(q,true)
            }.sortedByDescending { it.id == p?.defaultModel }
            if (matches.isEmpty() && q.isNotBlank()) continue
            groups.add(isCurrent to buildList {
                add(ModelRow(item.name + " · Codex",statuses[item.id].orEmpty()))
                if (item.available) matches.forEach { model ->
                    val features = listOfNotNull(model.id.takeIf { model.label != it },
                        model.context?.let { TokenEstimator.formatCompactCount(it) }).joinToString(" · ")
                    add(ModelRow(model.label,features,item.choice(model.id),isCurrent && model.id == selected?.boundModelId))
                }
            })
        }
        for (item in cards) {
            val isCurrent = selected?.remoteDeviceId == null && item.id == selected?.boundCardId
            val matches = (item.availableModels + item.selectedModelId).filter {
                it.isNotBlank() && (q.isEmpty() || it.contains(q,true) || item.label.contains(q,true))
            }.distinct()
            if (matches.isEmpty() && q.isNotBlank()) continue
            groups.add(isCurrent to buildList {
                add(ModelRow(item.label,listOf(if (item.provider == ProviderType.CUSTOM) customLabel else item.provider.displayName,item.keyHint).filter { it.isNotBlank() }.joinToString(" · ")))
                matches.forEach { id ->
                    val price = prices?.exactPrice(item.provider,id,item.id)
                    val info = if (price == null) "" else priceText.format(
                        TokenEstimator.formatCompactCount(price.contextWindow),price.inputPerMillion.toString(),price.outputPerMillion.toString())
                    add(ModelRow(id,info,ModelChoice(id,card=item.id),isCurrent && id == selected?.boundModelId))
                }
            })
        }
        groups.sortedByDescending { it.first }.flatMap { it.second }
    }
    // A fixed slider and search field leave no space for results on small landscape windows.
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp),
    ) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = header)
        }
        if (query.isNotEmpty() || rows.size > 7) item(key = "search") {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isEmpty()) null else {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, tr(R.string.models_clear)) } }
                },
                placeholder = { Text(tr(R.string.chat_search_models)) },
                shape = MaterialTheme.shapes.medium,
            )
        }
        items(rows) { row ->
            val choice = row.choice
            val layout: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=15.dp,vertical=9.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(row.title, style = if (choice == null) MaterialTheme.typography.labelLarge
                            else MaterialTheme.typography.titleSmall, maxLines=2,overflow=TextOverflow.Ellipsis)
                        if (row.subtitle.isNotEmpty()) Text(row.subtitle,style=MaterialTheme.typography.bodySmall)
                    }
                    if (row.selected) Icon(Icons.Rounded.CheckCircle,tr(R.string.chat_selected_cd), tint=colors.primary)
                }
            }
            if (choice == null) layout()
            else Surface(onClick = { pick(choice) },shape=MaterialTheme.shapes.large,
                color=if (row.selected) colors.primaryContainer else colors.surfaceContainerHigh,content=layout)
        }
        if (rows.isEmpty() && q.isNotBlank()) item {
            Text(tr(R.string.models_no_match), Modifier.padding(14.dp))
        } else if (rows.isEmpty() && (cards.isNotEmpty() || computers.isNotEmpty())) item {
            Text(tr(R.string.computer_no_models), Modifier.padding(14.dp))
        }
    }
}
