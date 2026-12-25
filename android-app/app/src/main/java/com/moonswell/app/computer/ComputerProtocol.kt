package com.moonswell.app.computer

import com.moonswell.app.data.Billing
import com.moonswell.app.data.ThinkingTier
import com.moonswell.app.harness.ToolPermissionOutcome
import java.net.URI
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal const val LINK_VERSION = 1
internal const val PAIR_PREFIX = "moonswell-pair:"
internal val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
internal val emptyBody = JsonObject(emptyMap())
internal fun newId() = UUID.randomUUID().toString()

/** Only local, fixed failure codes are rendered. RPC exceptions never contain server payloads. */
internal enum class LinkProblem {
    FORMAT, EXPIRED, USED, VERSION, CERTIFICATE, NETWORK, DENIED, OFFLINE, EMPTY, ACCOUNT,
    AUTH, QUOTA, MODEL, ISOLATION, INTERRUPTED, UNSUPPORTED, REVOKED, PROTOCOL, TOO_LARGE, BUSY, STORAGE,
}

internal class LinkError(val problem: LinkProblem) : Exception(problem.name)
internal fun ensure(condition: Boolean, problem: LinkProblem = LinkProblem.PROTOCOL) {
    if (!condition) throw LinkError(problem)
}
internal fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.flag(key: String) = (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull == true
internal fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
private val stableId = Regex("[A-Za-z0-9_./:@+-]{1,160}")
internal fun JsonObject.id(key: String): String = str(key)?.takeIf(stableId::matches) ?: throw LinkError(LinkProblem.PROTOCOL)
internal fun String.displayName(max: Int = 72) = replace(Regex("[\\p{Cc}\\p{Cf}]")," ").trim().take(max)
internal fun String.validSecret() = matches(Regex("[A-Za-z0-9_-]{32,256}"))

@Serializable
internal data class ComputerAddress(
    val bridge: String,
    val name: String,
    val address: String,
    val certificate: String,
) {
    fun validate(allowTestLoopback: Boolean): URI {
        ensure(bridge.matches(stableId) && name.isNotBlank() && name == name.displayName(), LinkProblem.FORMAT)
        ensure(address.length <= 160 && certificate.length in 100..4200,LinkProblem.FORMAT)
        val uri = runCatching { URI(address) }.getOrNull() ?: throw LinkError(LinkProblem.FORMAT)
        val ip = uri.host ?: throw LinkError(LinkProblem.FORMAT)
        // The preview is LAN-only. Do not follow a QR code to a public service, proxy, or DNS alias.
        val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
        ensure(parts.size == 4 && parts.joinToString(".") == ip && parts.all { it in 0..255 },LinkProblem.FORMAT)
        val local = parts[0] == 10 || parts[0] == 172 && parts[1] in 16..31 ||
            parts[0] == 192 && parts[1] == 168 || (allowTestLoopback && ip == "127.0.0.1")
        ensure(local && uri.port in 1..65535 && address == "wss://$ip:${uri.port}/moonswell/v1",LinkProblem.FORMAT)
        return uri
    }

    fun identity(): X509Certificate = try {
        val der = Base64.getUrlDecoder().decode(certificate)
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
        ensure(cert.encoded.contentEquals(der), LinkProblem.CERTIFICATE)
        cert.checkValidity()
        cert
    } catch (_: Exception) {
        throw LinkError(LinkProblem.CERTIFICATE)
    }
}

@Serializable
internal class PairingTicket(
    val v: Int,
    val endpoint: ComputerAddress,
    val ticket: String,
    val expiresMs: Long,
) {
    fun checkTime(now: Long) {
        ensure(expiresMs > now && expiresMs <= now + 300_000L, LinkProblem.EXPIRED)
    }
    fun code(): String {
        val text = listOf("Moonswell/v1", endpoint.bridge, endpoint.name, endpoint.address, endpoint.certificate,
            ticket, expiresMs.toString()).joinToString("\n")
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(4)
            .joinToString("") { "%02X".format(java.util.Locale.ROOT, it) }.chunked(4).joinToString(" ")
    }
    companion object {
        fun parse(raw: String, now: Long, loopback: Boolean = false): PairingTicket {
            val data = raw.trim()
            ensure(data.length in 60..6200 && data.startsWith(PAIR_PREFIX), LinkProblem.FORMAT)
            val parsed = try {
                codec.decodeFromString<PairingTicket>(data.removePrefix(PAIR_PREFIX))
            } catch (_: Exception) { throw LinkError(LinkProblem.FORMAT) }
            ensure(parsed.v == LINK_VERSION, LinkProblem.VERSION)
            ensure(parsed.ticket.validSecret(), LinkProblem.FORMAT)
            parsed.checkTime(now)
            parsed.endpoint.validate(loopback)
            parsed.endpoint.identity()
            return parsed
        }
    }
}

/** Never place one-time secrets, session credentials, or pairing metadata in an API key card. */
@Serializable
internal class PairedComputer(
    val endpoint: ComputerAddress,
    val phone: String, val pair: String, val token: String,
    val autoConnect: Boolean = true,
) {
    val id: String get() = "computer_$phone"
}

internal enum class LoginKind(val billing: Billing) {
    CHATGPT(Billing.SUBSCRIPTION), API_KEY(Billing.API), OTHER(Billing.UNKNOWN), UNKNOWN(Billing.UNKNOWN), SIGNED_OUT(Billing.UNKNOWN),
}

internal data class ModelDescriptor(
    val id: String, val label: String, val levels: List<String>, val defaultLevel: String?,
    val images: Boolean, val tools: Boolean, val context: Int?,
) {
    fun tiers() = buildList {
        if (defaultLevel == null && levels.size > 1 && "auto" !in levels) add(ThinkingTier("auto", "Auto", "auto"))
        levels.forEach { add(ThinkingTier(it, it, it)) }
    }
    fun effort(wire: String?) = wire?.takeIf(levels::contains) ?: defaultLevel ?: levels.singleOrNull()
}

internal data class ComputerProfile(
    val account: String,
    val login: LoginKind,
    val harnessVersion: String,
    val models: List<ModelDescriptor>,
    val defaultModel: String?,
    val tools: Boolean,
    val forks: Boolean,
    val quotaRemaining: Int?,
    val latencyMs: Long,
    val issue: LinkProblem? = null,
) {
    // A switch from ChatGPT sign-in to API billing must invalidate an existing binding.
    val identity get() = "${login.name}:$account"
    fun model(id: String?) = models.find { it.id == id }
    fun check(accountKey: String, model: String): ModelDescriptor {
        issue?.let { throw LinkError(it) }
        ensure(identity == accountKey,LinkProblem.ACCOUNT)
        ensure(quotaRemaining != 0,LinkProblem.QUOTA)
        return model(model) ?: throw LinkError(LinkProblem.MODEL)
    }
}

/** Each adapter maps normalized methods from its own isolated Bridge worker, never a desktop login file. */
internal enum class HarnessKind(val wire: String) { CODEX("codex"), CLAUDE_CODE("claude-code"), ANTIGRAVITY("antigravity") }
internal interface MobileAdapter {
    val kind: HarnessKind
    fun profile(status: JsonObject, catalogue: JsonObject, elapsed: Long): ComputerProfile
    fun input(model: ModelDescriptor, effort: String?): JsonObject
}
internal object MobileAdapters {
    private val registered = listOf(CodexAdapter).associateBy { it.kind }
    fun forKind(kind: HarnessKind): MobileAdapter = registered[kind] ?: throw LinkError(LinkProblem.UNSUPPORTED)
}
internal object CodexAdapter : MobileAdapter {
    override val kind = HarnessKind.CODEX
    override fun profile(status: JsonObject, catalogue: JsonObject, elapsed: Long): ComputerProfile {
        ensure(status.str("harness") == kind.wire,LinkProblem.VERSION)
        val login = when (status.str("login")) {
            "chatgpt" -> LoginKind.CHATGPT
            "apiKey" -> LoginKind.API_KEY
            "signedOut" -> LoginKind.SIGNED_OUT
            "other" -> LoginKind.OTHER
            else -> LoginKind.UNKNOWN
        }
        val account = status.str("account")?.takeIf { stableId.matches(it) }.orEmpty()
        val quota = status.number("remainingPercent")?.takeIf { it in 0..100L }?.toInt()
        val list = catalogue["models"] as? JsonArray ?: JsonArray(emptyList())
        ensure(list.size <= 512)
        val models = list.map { item ->
            val row = item as? JsonObject ?: throw LinkError(LinkProblem.PROTOCOL)
            val id = row.id("id")
            val levels = (row["reasoning"] as? JsonArray)?.map {
                (it as? JsonPrimitive)?.takeIf { v -> v.isString && v.content.matches(Regex("[a-zA-Z0-9_-]{1,24}")) }
                    ?.content ?: throw LinkError(LinkProblem.PROTOCOL)
            }?.distinct().orEmpty()
            ensure(levels.size <= 16)
            val level = row.str("defaultReasoning")?.takeIf(levels::contains)
            ModelDescriptor(id,row.str("label")?.displayName()?.ifBlank { id } ?: id,levels,level,
                row.flag("images"),row.flag("tools"),row.number("context")?.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt())
        }
        ensure(models.distinctBy { it.id }.size == models.size)
        val issue = when {
            login.billing == Billing.UNKNOWN || account.isBlank() -> LinkProblem.AUTH
            !status.flag("isolated") -> LinkProblem.ISOLATION
            quota == 0 || status.flag("exhausted") -> LinkProblem.QUOTA
            models.isEmpty() -> LinkProblem.EMPTY
            else -> null
        }
        return ComputerProfile(account,login,status.str("version")?.displayName(28).orEmpty(),models,
            catalogue.str("defaultModel")?.takeIf { id -> models.any { it.id == id } },
            status.flag("tools"),status.flag("forks"),quota,elapsed.coerceAtLeast(0L),issue)
    }
    override fun input(model: ModelDescriptor, effort: String?) = buildJsonObject {
        put("model", model.id)
        model.effort(effort)?.let { put("reasoning",it) }
    }
}

internal fun cliPermission(wire: String?) = when (wire) {
    "allow" -> ToolPermissionOutcome.ALLOW
    "ask" -> ToolPermissionOutcome.ASK
    else -> ToolPermissionOutcome.DENY
}

/** Immutable scope for a live subscription. Activation and approvals always carry the full scope. */
internal data class TurnBinding(
    val bridge: String, val pair: String, val phone: String, val generation: String,
    val account: String, val session: String, val branch: String, val thread: String, val turn: String,
) {
    fun fields() = buildJsonObject {
        put("bridge",bridge); put("pair",pair); put("phone",phone); put("generation",generation)
        put("account",account); put("session",session); put("branch",branch)
        put("thread",thread); put("turn",turn)
    }
    fun accepts(frame: JsonObject) = fields().all { (k,v) -> frame[k] == v }
}

internal enum class Delivery { ACCEPT, REPEAT, GAP }
internal class SequenceCursor {
    var acknowledged: Long = 0
        private set
    fun delivery(seq: Long): Delivery {
        ensure(seq > 0L)
        return when {
            seq <= acknowledged -> Delivery.REPEAT
            seq != acknowledged + 1 -> Delivery.GAP
            else -> Delivery.ACCEPT
        }
    }
    fun complete(seq: Long) {
        ensure(delivery(seq) == Delivery.ACCEPT)
        acknowledged = seq
    }
}
