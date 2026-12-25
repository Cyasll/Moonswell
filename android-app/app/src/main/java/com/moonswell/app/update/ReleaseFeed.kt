package com.moonswell.app.update

import java.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val RELEASE_PAGE = "https://github.com/Cyasll/Moonswell/releases/latest"
internal const val RELEASE_API = "https://api.github.com/repos/Cyasll/Moonswell/releases"
internal const val MANIFEST = "moonswell-android.json"
internal const val MAX_APK = 512L * 1024 * 1024
internal const val MAX_METADATA = 64L * 1024
internal const val CHECK_INTERVAL = 86_400_000L
internal val updateJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal enum class UpdateProblem {
    NETWORK, LIMIT, DATA, STORAGE, DAMAGE, WRONG_APP, SIGNER, PERMISSION, INSTALLER,
}

internal class UpdateFailure(val reason: UpdateProblem, val retryMs: Long = 0L) : IOException(reason.name)

private fun checkData(ok: Boolean) {
    if (!ok) throw UpdateFailure(UpdateProblem.DATA)
}

@Serializable
internal data class ReleaseAsset(
    val id: Long, val name: String, val size: Long, val state: String, val digest: String? = null,
) {
    fun valid(max: Long) = id > 0 && size in 1..max && state == "uploaded"
    fun matches(hash: String) = digest == null || digest.equals("sha256:$hash", ignoreCase = true)
}

@Serializable
internal data class ReleaseListing(
    @SerialName("tag_name") val tag: String, val draft: Boolean, val prerelease: Boolean,
    val assets: List<ReleaseAsset>, val body: String? = null,
) {
    fun metadata(): ReleaseAsset? {
        checkData(!draft && !prerelease && tag.isNotBlank() && tag.length <= 160 && tag.none(Char::isISOControl))
        val entries = assets.filter { it.name == MANIFEST }
        if (entries.isEmpty()) return null
        checkData(entries.size == 1 && entries.first().valid(MAX_METADATA))
        return entries.single()
    }

    /** The listing supplies IDs. No URL, repository, credentials or redirect from the manifest is used. */
    fun resolve(meta: AndroidRelease, application: String): UpdateOffer {
        val manifestId = metadata()?.id ?: throw UpdateFailure(UpdateProblem.DATA)
        checkData(meta.schema == 1 && meta.packageName == application && meta.versionCode in 1L..2_100_000_000L)
        checkData(meta.versionName.matches(Regex("[0-9][0-9A-Za-z.+_-]{0,70}")))
        checkData(meta.apk.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,150}\\.apk")))
        checkData(meta.sha256.matches(Regex("[0-9a-fA-F]{64}")))
        checkData(meta.bridgeProtocol == null || meta.bridgeProtocol > 0)
        val apk = assets.singleOrNull { it.name == meta.apk } ?: throw UpdateFailure(UpdateProblem.DATA)
        checkData(apk.id != manifestId && apk.valid(MAX_APK) && apk.size == meta.size && apk.matches(meta.sha256))
        checkData(assets.count { it.id == apk.id } == 1 && assets.count { it.id == manifestId } == 1)
        val notes = (meta.notes?.takeIf { it.isNotBlank() } ?: body.orEmpty()).trim().take(4000)
        return UpdateOffer(apk.id, meta.versionCode, meta.versionName, meta.size, meta.sha256.lowercase(), notes,
            meta.bridgeProtocol)
    }
}

@Serializable
internal data class AndroidRelease(
    val schema: Int, val packageName: String, val versionCode: Long, val versionName: String,
    val apk: String, val size: Long, val sha256: String, val notes: String? = null, val bridgeProtocol: Int? = null,
)

@Serializable
internal data class UpdateOffer(
    val id: Long, val code: Long, val version: String, val size: Long, val sha256: String,
    val notes: String, val bridgeProtocol: Int? = null,
)

@Serializable
internal data class ReleaseResult(val tag: String = "", val offer: UpdateOffer? = null, val etag: String? = null)

@Serializable
internal data class ReleasePreferences(
    val automatic: Boolean, val result: ReleaseResult? = null, val lastCheck: Long = 0,
    val failures: Int = 0, val retryAt: Long = 0, val ignore: Long = 0,
    val snooze: Long = 0, val snoozeUntil: Long = 0,
) {
    fun checkDue(now: Long) = automatic && when {
        failures > 0 -> now >= retryAt || retryAt - now > 2 * CHECK_INTERVAL
        lastCheck <= 0L || now < lastCheck -> true
        else -> now - lastCheck >= CHECK_INTERVAL
    }

    fun checked(now: Long, value: ReleaseResult) = copy(result = value, lastCheck = now, failures = 0, retryAt = 0)

    fun failed(now: Long, serverDelay: Long): ReleasePreferences {
        val delay = 15L * 60 * 1000 * (1L shl failures.coerceIn(0, 7))
        return copy(failures = (failures + 1).coerceIn(1, 8),
            retryAt = now + maxOf(delay, serverDelay).coerceAtMost(CHECK_INTERVAL))
    }

    fun available(current: Long) = result?.offer?.takeIf { it.code > current }
    fun remind(current: Long, now: Long) = available(current)?.let {
        it.code != ignore && (it.code != snooze || now >= snoozeUntil || snoozeUntil - now > CHECK_INTERVAL)
    } == true

    fun ignore(code: Long) = copy(ignore = code, snooze = 0, snoozeUntil = 0)
    fun later(code: Long, now: Long) = copy(ignore = 0, snooze = code, snoozeUntil = now + CHECK_INTERVAL)
}
