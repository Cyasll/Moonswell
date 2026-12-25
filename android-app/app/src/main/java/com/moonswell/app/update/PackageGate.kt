package com.moonswell.app.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class UpdateFileProvider : FileProvider()

internal val Context.updateFolder get() = File(cacheDir, "android-updates")

internal data class UpdatePackage(
    val app: String, val code: Long, val version: String?, val current: Set<String>, val history: List<String>,
    val minSdk: Int, val split: Boolean = false,
) {
    fun accepts(other: UpdatePackage, offer: UpdateOffer, sdk: Int): UpdateProblem? {
        if (app != other.app || other.code != offer.code || code >= other.code || other.version != offer.version ||
            other.minSdk > sdk || other.split) return UpdateProblem.WRONG_APP
        if (current.isEmpty() || other.current.isEmpty()) return UpdateProblem.SIGNER
        if (current == other.current) return null
        // A multi-signer identity must match as a set. With key rotation require the candidate's
        // platform-verified lineage to extend the installed lineage in the forward direction.
        if (current.size != 1 || other.current.size != 1 ||
            history.lastOrNull() != current.single() || other.history.lastOrNull() != other.current.single() ||
            history.size >= other.history.size || other.history.take(history.size) != history ||
            other.history.distinct().size != other.history.size) return UpdateProblem.SIGNER
        return null
    }
}

internal object PackageGate {
    @Suppress("DEPRECATION")
    private fun PackageInfo.identity(): UpdatePackage {
        val signing = signingInfo ?: throw UpdateFailure(UpdateProblem.SIGNER)
        val app = applicationInfo ?: throw UpdateFailure(UpdateProblem.WRONG_APP)
        fun Signature.id() = MessageDigest.getInstance("SHA-256").apply { update(toByteArray()) }.hex()
        return UpdatePackage(packageName, longVersionCode, versionName,
            signing.apkContentsSigners.orEmpty().map { it.id() }.toSet(),
            signing.signingCertificateHistory.orEmpty().map { it.id() }, app.minSdkVersion, !splitNames.isNullOrEmpty())
    }

    @Suppress("DEPRECATION")
    suspend fun verify(context: Context, file: File, offer: UpdateOffer) {
        val hash = MessageDigest.getInstance("SHA-256")
        try {
            if (!file.isFile || file.extension != "apk" || file.length() != offer.size || offer.size !in 1..MAX_APK)
                throw UpdateFailure(UpdateProblem.DAMAGE)
            file.inputStream().use { input ->
                val bytes = ByteArray(65536)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(bytes)
                    if (count < 0) break
                    hash.update(bytes, 0, count)
                }
            }
            if (hash.hex() != offer.sha256) throw UpdateFailure(UpdateProblem.DAMAGE)
            val manager = context.packageManager
            val installed = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val archive = manager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: throw UpdateFailure(UpdateProblem.DAMAGE)
            installed.identity().accepts(archive.identity(), offer, Build.VERSION.SDK_INT)?.let { throw UpdateFailure(it) }
            val flags = archive.applicationInfo?.flags ?: throw UpdateFailure(UpdateProblem.WRONG_APP)
            if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0 &&
                (flags and (ApplicationInfo.FLAG_DEBUGGABLE or ApplicationInfo.FLAG_TEST_ONLY) != 0 ||
                    flags and ApplicationInfo.FLAG_HAS_CODE == 0)) throw UpdateFailure(UpdateProblem.WRONG_APP)
        } catch (e: UpdateFailure) {
            throw e
        } catch (_: IOException) {
            throw UpdateFailure(UpdateProblem.DAMAGE)
        } catch (_: PackageManager.NameNotFoundException) {
            throw UpdateFailure(UpdateProblem.WRONG_APP)
        } catch (_: SecurityException) {
            throw UpdateFailure(UpdateProblem.SIGNER)
        }
    }

    fun installIntent(context: Context, file: File): Intent {
        if (!context.packageManager.canRequestPackageInstalls()) throw UpdateFailure(UpdateProblem.PERMISSION)
        if (!file.isFile || file.parentFile?.canonicalFile != context.updateFolder.canonicalFile ||
            file.extension != "apk") throw UpdateFailure(UpdateProblem.DAMAGE)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".androidupdates", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("Moonswell", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
