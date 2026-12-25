package com.moonswell.app.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

internal fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }

internal fun validAssetRedirect(url: HttpUrl) = url.isHttps && url.port == 443 &&
    url.username.isEmpty() && url.password.isEmpty() && url.fragment == null &&
    url.host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com",
        "github-releases.githubusercontent.com")

private fun validTag(value: String?) = value?.takeIf { it.length <= 300 &&
    it.matches(Regex("(?:W/)?\"[!#-~]*\"")) }

/** Independent public client. It has no provider interceptors, private cookies or pairing state. */
internal class ReleaseClient(
    private val application: String,
    client: OkHttpClient = OkHttpClient(),
) {
    private val http = client.newBuilder().cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES).build()

    suspend fun latest(previous: ReleaseResult?): ReleaseResult = withContext(Dispatchers.IO) {
        try {
            val tag = validTag(previous?.etag)
            val result: Index = fetch(null, tag) { response, active ->
                when (response.code) {
                    304 -> if (tag != null && previous != null) Cached(previous) else throw UpdateFailure(UpdateProblem.DATA)
                    404 -> Cached(ReleaseResult())
                    else -> {
                        val root = decode<ReleaseListing>(body(response).bounded(1_048_576, active))
                        val manifest = root.metadata()
                        val etag = validTag(response.header("ETag"))
                        if (manifest == null) Cached(ReleaseResult(root.tag, etag = etag))
                        else Listing(root, manifest, etag)
                    }
                }
            }
            val listing = when (result) {
                is Cached -> return@withContext result.result
                is Listing -> result
            }
            val meta = fetch(listing.file.id) { response, active ->
                val data = body(response).bounded(MAX_METADATA, active)
                val digest = MessageDigest.getInstance("SHA-256").apply { update(data) }.hex()
                if (data.size.toLong() != listing.file.size || !listing.file.matches(digest))
                    throw UpdateFailure(UpdateProblem.DATA)
                decode<AndroidRelease>(data)
            }
            ReleaseResult(listing.root.tag, listing.root.resolve(meta, application), listing.tag)
        } catch (e: UpdateFailure) {
            throw e
        } catch (e: IOException) {
            throw UpdateFailure(UpdateProblem.NETWORK)
        }
    }

    private sealed interface Index
    private data class Cached(val result: ReleaseResult) : Index
    private data class Listing(val root: ReleaseListing, val file: ReleaseAsset, val tag: String?) : Index

    private inline fun <reified T> decode(data: ByteArray): T = try {
        updateJson.decodeFromString<T>(data.decodeToString(throwOnInvalidSequence = true))
    } catch (e: IllegalArgumentException) {
        throw UpdateFailure(UpdateProblem.DATA)
    }

    /** The callback owns its temporary file until all bytes and the checksum have been checked. */
    suspend fun download(offer: UpdateOffer, dir: File, progress: (Long) -> Unit): File = withContext(Dispatchers.IO) {
        if (offer.size !in 1..MAX_APK || offer.id <= 0) throw UpdateFailure(UpdateProblem.DATA)
        if ((!dir.isDirectory && !dir.mkdirs()) || dir.usableSpace < offer.size + 1_048_576)
            throw UpdateFailure(UpdateProblem.STORAGE)
        val temp = try { File.createTempFile("release-", ".part", dir) }
            catch (_: IOException) { throw UpdateFailure(UpdateProblem.STORAGE) }
        try {
            fetch(offer.id) { response, active ->
                val body = body(response)
                if (body.contentLength() >= 0 && body.contentLength() != offer.size)
                    throw UpdateFailure(UpdateProblem.DAMAGE)
                val sum = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                var percent = -1L
                val input = body.byteStream()
                if (!active()) throw CancellationException()
                try {
                    temp.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (!active()) throw CancellationException()
                            val n = try { input.read(buffer) }
                                catch (_: IOException) { throw UpdateFailure(UpdateProblem.NETWORK) }
                            if (n < 0) break
                            bytes += n
                            if (bytes > offer.size) throw UpdateFailure(UpdateProblem.DAMAGE)
                            output.write(buffer, 0, n)
                            sum.update(buffer, 0, n)
                            if (100 * bytes / offer.size != percent) {
                                percent = 100 * bytes / offer.size
                                progress(bytes)
                            }
                        }
                    }
                } catch (e: UpdateFailure) {
                    throw e
                } catch (e: IOException) {
                    throw UpdateFailure(UpdateProblem.STORAGE)
                } finally {
                    if (!active()) temp.delete()
                }
                if (bytes != offer.size || sum.hex() != offer.sha256) throw UpdateFailure(UpdateProblem.DAMAGE)
            }
            currentCoroutineContext().ensureActive()
            val apk = File(dir, temp.nameWithoutExtension + ".apk")
            if (!temp.renameTo(apk)) throw UpdateFailure(UpdateProblem.STORAGE)
            apk
        } finally {
            temp.delete()
        }
    }

    private fun body(response: Response): ResponseBody =
        response.body ?: throw UpdateFailure(UpdateProblem.DATA)

    private fun ResponseBody.bounded(limit: Long, active: () -> Boolean): ByteArray {
        if (contentLength() > limit) throw UpdateFailure(UpdateProblem.DATA)
        val input = byteStream()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            if (!active()) throw CancellationException()
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > limit) throw UpdateFailure(UpdateProblem.DATA)
            out.write(buffer, 0, n)
        }
    }

    private suspend fun <T> fetch(
        id: Long?, etag: String? = null, consume: (Response, () -> Boolean) -> T,
    ): T {
        var url = (if (id == null) "$RELEASE_API/latest" else "$RELEASE_API/assets/$id").toHttpUrl()
        for (hop in 0..3) {
            currentCoroutineContext().ensureActive()
            val request = Request.Builder().url(url)
                .header("Accept", if (id == null) "application/vnd.github+json" else "application/octet-stream")
                .header("User-Agent", "Moonswell-Android").apply {
                    if (etag != null) header("If-None-Match", etag)
                }.build()
            val result = suspendCancellableCoroutine<Pair<HttpUrl?, T?>> { awaiting ->
                val call = http.newCall(request)
                awaiting.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (awaiting.isActive) awaiting.resumeWithException(UpdateFailure(UpdateProblem.NETWORK))
                    }

                    override fun onResponse(call: Call, response: Response) {
                        try {
                            response.use { r ->
                                if (!awaiting.isActive) return
                                when {
                                    id != null && r.isRedirect -> {
                                        val dest = r.header("Location")?.let(r.request.url::resolve)
                                        if (dest == null || !validAssetRedirect(dest)) throw UpdateFailure(UpdateProblem.DATA)
                                        awaiting.resume(dest to null)
                                    }
                                    r.code == 403 || r.code == 429 -> {
                                        val retry = r.header("Retry-After")?.toLongOrNull()?.coerceIn(0L, 86400L)
                                        val reset = r.header("X-RateLimit-Reset")?.toLongOrNull()
                                        val delta = reset?.let { (it - System.currentTimeMillis() / 1000).coerceIn(0L, 86400L) }
                                        throw UpdateFailure(UpdateProblem.LIMIT, (retry ?: delta ?: 900L) * 1000)
                                    }
                                    r.code == 200 || id == null && r.code in setOf(304, 404) ->
                                        awaiting.resume(null to consume(r) { awaiting.isActive })
                                    else -> throw UpdateFailure(if (r.code >= 500) UpdateProblem.NETWORK else UpdateProblem.DATA)
                                }
                            }
                        } catch (e: Exception) {
                            if (awaiting.isActive) awaiting.resumeWithException(when (e) {
                                is UpdateFailure, is CancellationException -> e
                                is IOException -> UpdateFailure(UpdateProblem.NETWORK)
                                else -> UpdateFailure(UpdateProblem.DATA)
                            })
                        }
                    }
                })
            }
            url = result.first ?: return result.second ?: throw UpdateFailure(UpdateProblem.DATA)
        }
        throw UpdateFailure(UpdateProblem.DATA)
    }
}
