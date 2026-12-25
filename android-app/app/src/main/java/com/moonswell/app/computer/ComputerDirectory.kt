package com.moonswell.app.computer

import android.content.Context
import android.util.AtomicFile
import com.moonswell.app.BuildConfig
import com.moonswell.app.harness.AgentExecutionManager
import com.moonswell.app.harness.SessionGrants
import com.moonswell.app.security.KeystoreCrypto
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

internal data class ComputerCard(
    val id: String, val name: String, val autoConnect: Boolean,
    val profile: ComputerProfile? = null, val checking: Boolean = false,
    val error: LinkProblem? = null, val refreshed: Long = 0L,
) {
    val available get() = autoConnect && profile != null && error == null && profile.issue == null
}

internal class AuthorizedChannel(val peer: PairedComputer, val link: ComputerChannel, val profile: ComputerProfile) {
    fun binding(session: String, branch: String, thread: String, turn: String) =
        TurnBinding(peer.endpoint.bridge,peer.pair,peer.phone,link.generation,profile.identity,session,branch,thread,turn)
    fun sessionParams(session: String, branch: String) = buildJsonObject {
        put("bridge",peer.endpoint.bridge)
        put("phone",peer.phone)
        put("pair",peer.pair)
        put("generation",link.generation)
        put("account",profile.identity)
        put("harness",HarnessKind.CODEX.wire)
        put("session",session)
        put("branch",branch)
    }
}

internal fun PairedComputer.proof(channel: ComputerChannel) = buildJsonObject {
    put("v",LINK_VERSION)
    put("bridge",endpoint.bridge)
    put("phone",phone)
    put("pair",pair)
    put("generation",channel.generation)
    put("token",token)
}

internal suspend fun ComputerChannel.identify(peer: PairedComputer): ComputerProfile {
    val start = System.nanoTime()
    val hello = request("device.open",peer.proof(this))
    ensure(hello.number("v") == LINK_VERSION.toLong(), LinkProblem.VERSION)
    ensure(hello.str("bridge") == peer.endpoint.bridge && hello.str("pair") == peer.pair &&
        hello.str("generation") == generation && hello.str("phone") == peer.phone, LinkProblem.REVOKED)
    val request = buildJsonObject { put("harness",HarnessKind.CODEX.wire); put("generation",generation) }
    val status = request("harness.status",request)
    val elapsed = (System.nanoTime()-start)/1_000_000L
    val models = if (status.str("login") in setOf("chatgpt","apiKey") && status.flag("isolated")) {
        request("models.list", request)
    } else emptyBody
    return MobileAdapters.forKind(HarnessKind.CODEX).profile(status,models,elapsed)
}

internal class ComputerDirectory private constructor(private val context: android.app.Application) {
    companion object {
        @Volatile private var instance: ComputerDirectory? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: ComputerDirectory(context.applicationContext as android.app.Application).also { instance = it }
        }
    }
    private val storage = AtomicFile(File(context.noBackupFilesDir,"computer-pairs-v1"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val pairing = Mutex()
    private val records = ConcurrentHashMap<String,PairedComputer>()
    private val connecting = ConcurrentHashMap<String, Mutex>()
    private val channels = ConcurrentHashMap<ComputerChannel,String>()
    private val items = MutableStateFlow<List<ComputerCard>>(emptyList())
    val cards = items.asStateFlow()
    private val loaded = MutableStateFlow(!BuildConfig.COMPUTER_PREVIEW)
    val ready = loaded.asStateFlow()
    private val damaged = MutableStateFlow(false)
    val unavailable = damaged.asStateFlow()

    init {
        if (BuildConfig.COMPUTER_PREVIEW) scope.launch {
            try {
                if (storage.baseFile.isFile || File(storage.baseFile.path + ".bak").isFile) {
                    val stored = storage.readFully().decodeToString()
                    ensure(!KeystoreCrypto.needsEncryption(stored),LinkProblem.STORAGE)
                    val list = codec.decodeFromString<List<PairedComputer>>(KeystoreCrypto.decrypt(stored))
                    ensure(list.all { it.token.validSecret() && it.phone.isNotBlank() },LinkProblem.STORAGE)
                    list.forEach { records[it.id] = it }
                    items.value = list.map { it.card() }
                }
            } catch (_: Exception) {
                damaged.value = true
            } finally {
                loaded.value = true
            }
            refreshDue()
        }
    }

    private fun PairedComputer.card() = ComputerCard(id,endpoint.name,autoConnect)
    private fun persist(next: List<PairedComputer>) {
        ensure(!damaged.value,LinkProblem.STORAGE)
        try {
            val data = KeystoreCrypto.encrypt(codec.encodeToString(next)).toByteArray()
            val out = storage.startWrite()
            try {
                out.write(data)
                storage.finishWrite(out)
            } catch (e: Exception) {
                storage.failWrite(out)
                throw e
            }
        } catch (_: Exception) { throw LinkError(LinkProblem.STORAGE) }
    }

    fun isCurrent(id: String, account: String) = records[id]?.autoConnect == true &&
        cards.value.any { it.id == id && it.available && it.profile?.identity == account }

    /** Called by a foreground lifecycle observer. An explicit disconnect survives a cold launch. */
    suspend fun whileVisible() {
        cards.map { list -> list.any { it.autoConnect } }.distinctUntilChanged().collectLatest { active ->
            if (active) {
                refreshDue()
                while (true) {
                    delay(30_000)
                    refreshDue(retryOnly = true)
                }
            }
        }
    }

    fun refreshDue(retryOnly: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        items.value.filter { it.autoConnect && !it.checking &&
            (!retryOnly || it.error in setOf(LinkProblem.NETWORK, LinkProblem.OFFLINE)) &&
            (it.refreshed == 0L || now - it.refreshed >= 60_000L) }.forEach { card ->
            scope.launch { runCatching { refresh(card.id) } }
        }
    }

    suspend fun pair(ticket: PairingTicket): String = withContext(Dispatchers.IO) {
        loaded.first { it }
        ensure(BuildConfig.COMPUTER_PREVIEW && !damaged.value,LinkProblem.STORAGE)
        pairing.withLock {
            ticket.checkTime(System.currentTimeMillis())
            ensure(records.values.none { it.endpoint.bridge == ticket.endpoint.bridge }, LinkProblem.USED)
            val endpoint = ticket.endpoint
            val phone = newId()
            val record = ComputerSocket.connect(endpoint).use { link ->
                ticket.checkTime(System.currentTimeMillis())
                val reply = link.request("device.pair",buildJsonObject {
                    put("v", LINK_VERSION)
                    put("generation",link.generation)
                    put("bridge",endpoint.bridge)
                    put("phone",phone)
                    put("ticket",ticket.ticket)
                })
                ensure(reply.number("v") == LINK_VERSION.toLong(),LinkProblem.VERSION)
                ensure(reply.str("generation") == link.generation && reply.str("bridge") == endpoint.bridge &&
                    reply.str("phone") == phone && reply.str("token")?.validSecret() == true)
                PairedComputer(endpoint,phone,reply.id("pair"),reply.str("token")!!)
            }
            withContext(NonCancellable) {
                lock.withLock {
                    persist(records.values.toList() + record)
                    records[record.id] = record
                    items.update { it + record.card() }
                }
                scope.launch { runCatching { refresh(record.id) } }
            }
            record.id
        }
    }

    private fun invalidate(id: String) {
        SessionGrants.invalidateSource(id)
        AgentExecutionManager.stopComputer(context,id)
        channels.forEach { (socket, owner) -> if (id == owner) { channels.remove(socket); socket.close() } }
    }

    suspend fun enable(id: String, auto: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = records[id] ?: throw LinkError(LinkProblem.REVOKED)
            val change = PairedComputer(current.endpoint,current.phone,current.pair,current.token,auto)
            persist(records.values.filter { it.id != id } + change)
            records[id] = change
            items.update { all -> all.map { if (it.id == id) change.card() else it } }
        }
        if (auto) refresh(id) else invalidate(id)
    }

    /** Drop local access first. An unreachable peer must be reported distinctly to the user. */
    suspend fun revoke(id: String): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        val peer = lock.withLock {
            val existing = records[id] ?: throw LinkError(LinkProblem.REVOKED)
            persist(records.values.filter { it.id != id })
            records.remove(id)
            items.update { all -> all.filterNot { it.id == id } }
            existing
        }
        invalidate(id)
        runCatching {
            ComputerSocket.connect(peer.endpoint).use { link ->
                val response = link.request("device.revoke",peer.proof(link),8_000)
                response.str("pair") == peer.pair && response.flag("revoked")
            }
        }.getOrDefault(false)
    }

    private fun update(peer: PairedComputer, body: (ComputerCard) -> ComputerCard) {
        items.update { all -> all.map { card ->
            if (card.id == peer.id && records[peer.id] === peer) body(card) else card
        } }
    }

    private fun updateProfile(peer: PairedComputer, profile: ComputerProfile) {
        val previous = cards.value.find { it.id == peer.id }?.profile
        if (previous != null && (previous.identity != profile.identity || profile.issue != null)) {
            SessionGrants.invalidateSource(peer.id)
        }
        update(peer) { it.copy(profile = profile, error = null, checking = false,
            refreshed = android.os.SystemClock.elapsedRealtime()) }
    }

    private fun recordProblem(peer: PairedComputer, problem: LinkProblem) {
        if (records[peer.id] !== peer) return
        update(peer) { it.copy(error = problem, checking = false,
            refreshed = android.os.SystemClock.elapsedRealtime()) }
        if (problem == LinkProblem.REVOKED) invalidate(peer.id)
    }

    suspend fun refresh(id: String) = withContext(Dispatchers.IO) {
        val guard = connecting.getOrPut(id) { Mutex() }
        if (!guard.tryLock()) return@withContext
        try {
            refreshPeer(id)
        } finally {
            guard.unlock()
        }
    }

    private suspend fun refreshPeer(id: String) {
        val peer = records[id]?.takeIf { it.autoConnect } ?: return
        if (cards.value.find { it.id == id }?.checking == true || channels.containsValue(id)) return
        update(peer) { it.copy(checking = true) }
        try {
            val profile = ComputerSocket.connect(peer.endpoint).use { it.identify(peer) }
            updateProfile(peer,profile)
        } catch (e: CancellationException) {
            update(peer) { it.copy(checking = false) }
            throw e
        } catch (e: Exception) {
            recordProblem(peer,failureOf(e).problem)
        }
    }

    suspend fun open(id: String, account: String, model: String): AuthorizedChannel =
        connecting.getOrPut(id) { Mutex() }.withLock { openPeer(id, account, model) }

    private suspend fun openPeer(id: String, account: String, model: String): AuthorizedChannel {
        val peer = records[id]?.takeIf { it.autoConnect } ?: throw LinkError(LinkProblem.OFFLINE)
        var channel: ComputerChannel? = null
        try {
            val socket = ComputerSocket.connect(peer.endpoint)
            channel = socket
            channels[socket] = id
            ensure(records[id] === peer,LinkProblem.REVOKED)
            val profile = socket.identify(peer)
            ensure(records[id] === peer,LinkProblem.REVOKED)
            updateProfile(peer,profile)
            profile.check(account,model)
            return AuthorizedChannel(peer,socket,profile)
        } catch (e: Exception) {
            channel?.let { close(it) }
            if (e is CancellationException) throw e
            val reason = failureOf(e)
            if (reason.problem !in setOf(LinkProblem.ACCOUNT,LinkProblem.MODEL)) recordProblem(peer,reason.problem)
            throw reason
        }
    }

    fun close(channel: ComputerChannel) {
        channels.remove(channel)
        channel.close()
    }

    fun lost(id: String, reason: LinkProblem) {
        records[id]?.let { recordProblem(it,reason) }
    }
}
