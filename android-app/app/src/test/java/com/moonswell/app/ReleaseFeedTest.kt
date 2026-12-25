package com.moonswell.app

import com.moonswell.app.update.*
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseFeedTest {
    @get:Rule val temp = TemporaryFolder()
    private val app = "com.moonswell.app"
    private val apk = ByteArray(256_000) { (it % 37).toByte() }
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").apply { update(bytes) }.hex()
    private val name = "Moonswell-1.0.3.apk"
    private val meta = AndroidRelease(1, app, 21, "1.0.3", name, apk.size.toLong(), hash(apk), bridgeProtocol = 1)
    private val data = updateJson.encodeToString(AndroidRelease.serializer(), meta).toByteArray()
    private val assets = listOf(
        ReleaseAsset(100, "Moonswell.dmg", 240, "uploaded"),
        ReleaseAsset(101, MANIFEST, data.size.toLong(), "uploaded", "sha256:" + hash(data)),
        ReleaseAsset(102, name, apk.size.toLong(), "uploaded", "sha256:" + hash(apk)),
    )
    private val root = ReleaseListing("v1.0.3", false, false, assets, "Example")
    private val encoded = updateJson.encodeToString(ReleaseListing.serializer(), root).toByteArray()
    private val offer = root.resolve(meta, app)
    private val prefs = ReleasePreferences(true)
    private val now = 1_800_000_000_000L
    private val cdn = "https://release-assets.githubusercontent.com/test-only"

    private fun client(handler: (Request) -> Response) = ReleaseClient(app, OkHttpClient.Builder()
        .addInterceptor { handler(it.request()) }.build())

    private fun Request.reply(code: Int, bytes: ByteArray = byteArrayOf(), vararg headers: Pair<String, String>) =
        Response.Builder().request(this).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .body(bytes.toResponseBody()).apply { headers.forEach { header(it.first, it.second) } }.build()

    @Test fun onlyIntegerCodeDeterminesUpgradesAndOldTagsHaveNoInstallOption() {
        val old = root.copy(tag = "v1.0.1", assets = assets.take(1))
        assertNull(old.metadata())
        assertNull(prefs.checked(now, ReleaseResult(old.tag)).available(20))
        val brand = root.copy(tag = "v1.0.1-brand").resolve(meta.copy(versionName = "1.0.1-brand", versionCode = 19), app)
        assertNull(prefs.checked(now, ReleaseResult(old.tag, brand)).available(20))
        val latest = prefs.checked(now, ReleaseResult(root.tag, offer))
        assertNull(latest.available(21))
        assertNull(latest.available(22))
        assertEquals(21L, latest.available(20)!!.code)
        assertEquals(102L, offer.id)
        assertEquals("Example", offer.notes)
    }

    @Test fun invalidMetadataOrAssetsCannotBePromoted() {
        fun rejected(block: () -> Unit) {
            assertEquals(UpdateProblem.DATA, assertThrows(UpdateFailure::class.java) { block() }.reason)
        }
        rejected { root.copy(prerelease = true).metadata() }
        rejected { root.copy(draft = true).metadata() }
        rejected { root.copy(assets = assets + assets[1]).metadata() }
        rejected { root.copy(assets = assets + assets.last()).resolve(meta, app) }
        rejected { root.copy(assets = assets + assets[0].copy(id = 102)).resolve(meta, app) }
        rejected { root.copy(assets = assets.dropLast(1)).resolve(meta, app) }
        rejected { root.copy(assets = assets.dropLast(1) + assets.last().copy(state = "open")).resolve(meta, app) }
        for (bad in listOf(meta.copy(schema = 9), meta.copy(versionCode = -1), meta.copy(versionName = "1.2\n"),
            meta.copy(packageName = "other"), meta.copy(apk = "Moonswell.dmg"), meta.copy(apk = "../evil.apk"),
            meta.copy(size = MAX_APK + 1), meta.copy(sha256 = "0".repeat(64)), meta.copy(size = 100L),
            meta.copy(bridgeProtocol = -1))) rejected { root.resolve(bad, app) }
    }

    @Test fun ignoresAndSnoozesExpireByVersionWithoutHidingManualChecks() {
        val checked = prefs.checked(now, ReleaseResult(root.tag, offer))
        assertFalse(checked.checkDue(now + CHECK_INTERVAL - 1))
        assertTrue(checked.checkDue(now + CHECK_INTERVAL))
        assertFalse(checked.copy(automatic = false).checkDue(now + CHECK_INTERVAL))
        assertTrue(checked.checkDue(now - 1))
        assertTrue(checked.remind(20, now))
        val later = checked.later(21, now)
        assertFalse(later.remind(20, now))
        assertTrue(later.remind(20, now + CHECK_INTERVAL))
        val ignored = checked.ignore(21)
        assertFalse(ignored.remind(20, now + CHECK_INTERVAL))
        assertNotNull(ignored.available(20))
        assertTrue(ignored.checked(now, ReleaseResult("new", offer.copy(code = 22))).remind(20, now))
        val retry = checked.failed(now, 3_600_000L)
        assertFalse(retry.checkDue(now + 3_599_999L))
        assertTrue(retry.checkDue(now + 3_600_000L))
        assertEquals(offer, retry.available(20))
        val again = retry.failed(now, 0)
        assertEquals(now + 1_800_000L, again.retryAt)
        assertEquals(0, again.checked(now, ReleaseResult()).failures)
    }

    @Test fun signaturesMustMatchOrRotateForwardAndOnlyForThisPackage() {
        val a = UpdatePackage(app, 20, "1.0.2", setOf("A"), listOf("A"), 30)
        val b = a.copy(code = 21, version = "1.0.3")
        assertNull(a.accepts(b, offer, 30))
        for (bad in listOf(b.copy(code = 22), b.copy(version = "1.0.9"), b.copy(app = "other"),
            b.copy(minSdk = 31), b.copy(split = true))) assertEquals(UpdateProblem.WRONG_APP, a.accepts(bad, offer, 30))
        assertEquals(UpdateProblem.WRONG_APP, b.accepts(b, offer, 36))
        val rotated = b.copy(current = setOf("B"), history = listOf("A", "B"))
        assertNull(a.accepts(rotated, offer, 36))
        for (bad in listOf(rotated.copy(history = emptyList()), rotated.copy(history = listOf("B", "A")),
            rotated.copy(current = emptySet()), rotated.copy(history = listOf("A", "B", "A", "B")),
            rotated.copy(current = setOf("A", "B")), rotated.copy(history = listOf("C", "B"))))
            assertEquals(UpdateProblem.SIGNER, a.accepts(bad, offer, 36))
        assertEquals(UpdateProblem.SIGNER, rotated.copy(code = 19).accepts(b, offer, 36))
        val multi = a.copy(current = setOf("A","B"), history = emptyList())
        assertNull(multi.accepts(b.copy(current = setOf("B","A")), offer, 36))
        assertEquals(UpdateProblem.SIGNER, multi.accepts(b, offer, 36))
    }

    @Test fun publicRequestsUseEtagsAndOnlyDownloadChosenAssets() = runBlocking {
        val log = mutableListOf<Request>()
        val api = client { req ->
            log += req
            when (req.url.toString()) {
                "$RELEASE_API/latest" -> if (req.header("If-None-Match") == "W/\"tag\"") req.reply(304)
                    else req.reply(200, encoded, "ETag" to "W/\"tag\"")
                "$RELEASE_API/assets/101" -> req.reply(200, data)
                "$RELEASE_API/assets/102" -> req.reply(302, byteArrayOf(), "Location" to cdn)
                cdn -> req.reply(200, apk)
                else -> req.reply(404)
            }
        }
        val latest = api.latest(null)
        assertEquals(offer, latest.offer)
        assertEquals(2, log.size)
        assertEquals(latest, api.latest(latest))
        assertEquals(3, log.size)
        val progress = mutableListOf<Long>()
        val file = api.download(offer, temp.root) { progress += it }
        assertEquals(5, log.size)
        assertTrue(log.all { it.header("Authorization") == null && it.header("Cookie") == null && it.method == "GET" })
        assertEquals(apk.size.toLong(), progress.last())
        assertEquals(progress.sorted(), progress)
        assertEquals("apk", file.extension)
        assertArrayEquals(apk, file.readBytes())
    }

    @Test fun malformedOfflineAndRateLimitedResponsesAreDistinct() {
        fun error(handler: (Request) -> Response) = assertThrows(UpdateFailure::class.java) {
            runBlocking { client(handler).latest(null) }
        }
        assertEquals(UpdateProblem.NETWORK, error { throw IOException("test offline") }.reason)
        assertEquals(UpdateProblem.NETWORK, error { it.reply(503) }.reason)
        val limited = error { it.reply(429, byteArrayOf(), "Retry-After" to "2400") }
        assertEquals(UpdateProblem.LIMIT, limited.reason)
        assertEquals(2_400_000L, limited.retryMs)
        assertEquals(UpdateProblem.DATA, error { it.reply(304) }.reason)
        assertEquals(UpdateProblem.DATA, error { it.reply(200, "{}".toByteArray()) }.reason)
        assertEquals(UpdateProblem.DATA, error { it.reply(200, ByteArray(1_048_577)) }.reason)
        assertEquals(UpdateProblem.DATA, error { if (it.url.toString().endsWith("latest")) it.reply(200, encoded)
            else it.reply(200, data.clone().apply { this[0] = 0 }) }.reason)
        assertNull(runBlocking { client { it.reply(404) }.latest(null) }.offer)
    }

    @Test fun cancellationClosesRequestAndLeavesNoPartialDownload() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = java.util.concurrent.CountDownLatch(1)
        val api = client {
            entered.complete(Unit)
            release.await(5, java.util.concurrent.TimeUnit.SECONDS)
            it.reply(200, apk)
        }
        val task = launch { api.download(offer, temp.root) {} }
        withTimeout(5000) { entered.await() }
        task.cancel()
        release.countDown()
        task.join()
        assertTrue(task.isCancelled)
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
        val clean = client { it.reply(200, apk) }.download(offer, temp.root) {}
        assertTrue(clean.isFile)
    }

    @Test fun rejectedRedirectOrBadApkCannotLeaveInstallableFiles() {
        for (dest in listOf("http://release-assets.githubusercontent.com/a", "https://other.local/x",
            "https://user@objects.githubusercontent.com/x","https://objects.githubusercontent.com:444/x",
            "https://objects.githubusercontent.com.example.org/x")) assertFalse(validAssetRedirect(dest.toHttpUrl()))
        fun rejects(problem: UpdateProblem, handler: (Request) -> Response) {
            assertEquals(problem, assertThrows(UpdateFailure::class.java) {
                runBlocking { client(handler).download(offer, temp.root) {} }
            }.reason)
            assertTrue(temp.root.listFiles().orEmpty().isEmpty())
        }
        rejects(UpdateProblem.DATA) { it.reply(302, byteArrayOf(), "Location" to "https://other.local/x") }
        rejects(UpdateProblem.DATA) { it.reply(302, byteArrayOf(), "Location" to cdn) }
        rejects(UpdateProblem.DAMAGE) { it.reply(200, ByteArray(apk.size)) }
        rejects(UpdateProblem.DAMAGE) { it.reply(200, apk.copyOf(100)) }
        rejects(UpdateProblem.DAMAGE) { it.reply(200, apk + byteArrayOf(1)) }
    }
}
