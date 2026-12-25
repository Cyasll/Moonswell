package com.moonswell.app

import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.update.*
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateDeviceTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext.applicationContext as android.app.Application
    private val next = BuildConfig.VERSION_CODE + 1L
    private val version = "1.0.3-test"

    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").apply { update(bytes) }.hex()
    private fun fixture(name: String) = runner.context.assets.open("update-fixtures/$name.apk").use { it.readBytes() }

    @Test fun packageManagerRejectsDamagedSameVersionAndForeignApks() = runBlocking<Unit> {
        val original = File(app.applicationInfo.sourceDir)
        val test = File(runner.context.applicationInfo.sourceDir)
        val offer = UpdateOffer(100, next, version, original.length(), hash(original.readBytes()), "")
        suspend fun verify(file: File, payload: UpdateOffer, failure: UpdateProblem) {
            try {
                PackageGate.verify(app, file, payload)
                fail("Accepted ${file.name}")
            } catch (e: UpdateFailure) { assertEquals(failure, e.reason) }
        }
        verify(original, offer, UpdateProblem.WRONG_APP)
        verify(test, offer.copy(size = test.length(), sha256 = hash(test.readBytes())), UpdateProblem.WRONG_APP)
        verify(original, offer.copy(sha256 = "0".repeat(64)), UpdateProblem.DAMAGE)
        val bad = File.createTempFile("broken", ".apk", app.cacheDir)
        try {
            bad.writeText("invalid")
            verify(bad, offer.copy(size = bad.length(), sha256 = hash(bad.readBytes())), UpdateProblem.DAMAGE)
            assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(app, app.packageName + ".androidupdates", bad)
            }
        } finally { bad.delete() }
    }

    /** With tools/update_fixtures.py, exercise real signing checks and the final user handoff. */
    @Test fun releaseLifecycleAndPlatformChecks() = runBlocking<Unit> {
        val generated = runner.context.assets.list("update-fixtures").orEmpty().isNotEmpty()
        val source = if (generated) fixture("next") else byteArrayOf(50,60,70)
        val isolated = "update-test-" + UUID.randomUUID().toString()
        val dir = File(app.updateFolder, isolated).apply { mkdirs() }
        val packageId = app.packageName
        val data = AndroidRelease(1, packageId, next, version, "next.apk", source.size.toLong(), hash(source))
        val meta = updateJson.encodeToString(AndroidRelease.serializer(), data).toByteArray()
        val root = ReleaseListing("v$version", false, false, listOf(
            ReleaseAsset(9, MANIFEST, meta.size.toLong(), "uploaded"),
            ReleaseAsset(10, "next.apk", source.size.toLong(), "uploaded"),
        ), "Local test")
        val index = updateJson.encodeToString(ReleaseListing.serializer(), root).toByteArray()
        val client = ReleaseClient(packageId, OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val bytes = when (request.url.toString()) {
                "$RELEASE_API/latest" -> index
                "$RELEASE_API/assets/9" -> meta
                "$RELEASE_API/assets/10" -> source
                else -> throw java.io.IOException("Unexpected request")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("Local fixture").body(bytes.toResponseBody()).build()
        }.build())
        try {
            val manager = UpdateManager(app, client, isolated, dir)
            suspend fun idle() = withTimeout(10_000) { manager.state.first { it.idle } }
            idle()
            withContext(Dispatchers.Main) { manager.check() }
            assertTrue(idle().notify)
            withContext(Dispatchers.Main) { manager.setReminder(later = false) }
            assertFalse(idle().notify)
            withContext(Dispatchers.Main) { manager.restoreReminder(); manager.download() }
            val state = idle()
            if (generated) {
                assertNull(state.error)
                val archive = requireNotNull(state.ready)
                val content = FileProvider.getUriForFile(app, "$packageId.androidupdates", archive)
                assertEquals("content", content.scheme)
                assertArrayEquals(source, app.contentResolver.openInputStream(content)!!.use { it.readBytes() })
                for (name in listOf("older", "other", "wrong-signer")) {
                    val bytes = fixture(name)
                    val file = File(dir, "$name.apk").apply { writeBytes(bytes) }
                    val offer = state.offer!!.copy(size = file.length(), sha256 = hash(bytes),
                        code = if (name == "older") next - 2 else next)
                    try {
                        PackageGate.verify(app, file, offer)
                        fail("Should reject $name")
                    } catch (error: UpdateFailure) {
                        assertEquals(if (name == "wrong-signer") UpdateProblem.SIGNER else UpdateProblem.WRONG_APP, error.reason)
                    }
                }
                // Use the real provider root. The update manager above is intentionally isolated in
                // a nested directory, which the production installer must refuse even if signed.
                val checked = File.createTempFile("verified-test-", ".apk", app.updateFolder)
                try {
                    checked.writeBytes(source)
                    val expected = requireNotNull(state.offer)
                    PackageGate.verify(app, checked, expected)
                    if (app.packageManager.canRequestPackageInstalls()) {
                        val intent = PackageGate.installIntent(app, checked)
                        assertEquals(Intent.ACTION_VIEW, intent.action)
                        assertEquals("application/vnd.android.package-archive", intent.type)
                        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
                        val uri = requireNotNull(intent.data)
                        assertEquals("content", uri.scheme)
                        assertEquals("$packageId.androidupdates", uri.authority)
                        assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
                        assertArrayEquals(source, app.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
                        assertEquals(UpdateProblem.DAMAGE, assertThrows(UpdateFailure::class.java) {
                            PackageGate.installIntent(app, archive)
                        }.reason)
                        Log.i("UpdateDeviceTest", "Verified read-only installer request. Did not launch it.")
                    } else {
                        assertEquals(UpdateProblem.PERMISSION, assertThrows(UpdateFailure::class.java) {
                            PackageGate.installIntent(app, checked)
                        }.reason)
                        Log.i("UpdateDeviceTest", "Verified missing install permission blocks handoff.")
                    }
                } finally {
                    checked.delete()
                }
                archive.appendText("tampered")
                assertNull(withContext(Dispatchers.Main) { manager.installer() })
                assertEquals(UpdateProblem.DAMAGE, idle().error)
                assertNull(idle().ready)
                Log.i("UpdateDeviceTest", "Signed upgrade accepted. Older, foreign, other signer and modified bytes rejected.")
            } else {
                assertNull(state.ready)
                assertEquals(UpdateProblem.DAMAGE, state.error)
            }
        } finally {
            dir.deleteRecursively()
            app.deleteSharedPreferences(isolated)
        }
        Unit
    }
}
