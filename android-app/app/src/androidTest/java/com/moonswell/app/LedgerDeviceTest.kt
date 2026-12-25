package com.moonswell.app

import android.database.sqlite.SQLiteFullException
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Every file in these tests belongs to an isolated synthetic fixture. No singleton or account. */
@RunWith(AndroidJUnit4::class)
class LedgerDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prices = MutableStateFlow(PricingCatalogSnapshot())
    private val model = ModelPricing("m", "openai", "Mock", 2.0, 8.0)
    private val fixed = PricingCatalogSnapshot(11L, "offline", mapOf(
        "m" to model, "free" to ModelPricing("free", "openai", "Free", 0.0, 0.0)))
    private val card = ApiKeyCard("key", "Synthetic", ProviderType.OPENAI, encryptedApiKey = "", keyHint = "")
    private val now = System.currentTimeMillis()
    private val row = UsageRecord("sample", now - 5000, card.id, card.label, card.provider, "m",
        "session", 10_000, 2_000, turnId = "turn", measurement = Measurement.REPORTED)
    private val initial = VaultSnapshot(apiCards = listOf(card), sessions = listOf(ChatSession("session")))

    private inner class Fixture {
        val id = "ledger-fixture-${UUID.randomUUID()}"
        val root = File(context.cacheDir,id).apply { check(mkdir()) }
        val file = File(root, "fixture.json")
        val database = "$id.db"
        fun repo() = VaultRepository(file, { PermissionTemplate.ON_DEMAND })
        fun ledger(repo: VaultRepository) = UsageLedger(context, database, repo, prices)
    }

    private fun fixture(body: suspend Fixture.() -> Unit) = runBlocking {
        val fixture = Fixture()
        try {
            fixture.body()
        } finally {
            context.deleteDatabase(fixture.database)
            fixture.root.deleteRecursively()
        }
        Unit
    }

    @Test fun committedMigrationWithOldVaultCanBeRetriedWithoutDoubleCharging() = fixture {
        val old = row.copy(measurement = Measurement.LEGACY, turnId = "")
        val session = ChatSession(old.sessionId, messages = listOf(
            ChatMessage("old-q", MessageRole.USER, timestampMs = old.timestampMs - 250),
            ChatMessage("old-a", MessageRole.ASSISTANT, timestampMs = old.timestampMs + 30,
                modelId = old.modelId, provider = old.provider,
                usage = TurnUsageStats(old.inputTokens, old.outputTokens, reasoningTokens = 85)),
        ), totalInputTokens = old.inputTokens, totalOutputTokens = old.outputTokens)
        val original = Json.encodeToString(initial.copy(sessions = listOf(session), usageRecords = listOf(old,old)))
        file.writeText(original)
        val first = repo()
        ledger(first).use { it.reprice() }
        assertTrue(first.state.value.sessions.single().messages.last().usage!!.pendingPricing)
        assertTrue(first.state.value.usageRecords.single().turnId.isNotBlank())
        assertTrue(File(root,"fixture.json.before-102").isFile)
        // Crash between the DB transaction and vault cutover.
        file.writeText(original)
        val again = repo()
        ledger(again).use { ledger ->
            ledger.reprice()
            assertEquals(1,again.state.value.usageRecords.size)
            assertEquals(PriceState.PENDING, again.state.value.apiCards.single().unresolvedSpend)
            again.resetCardSpend(card.id)
            assertNull(again.state.value.apiCards.single().unresolvedSpend)
            prices.value = fixed
            repeat(2) { ledger.reprice() }
            assertEquals(0.036,again.state.value.usageRecords.single().costUsd,1e-9)
            val linked = again.state.value.sessions.single()
            assertEquals(0.036, linked.totalCostUsd, 1e-9)
            assertEquals(85, linked.messages.last().usage!!.reasoningTokens)
            assertFalse(linked.messages.last().usage!!.pendingPricing)
            assertEquals(0.0,again.state.value.apiCards.single().spentUsd,0.0)
            assertNull(again.state.value.apiCards.single().unresolvedSpend)
            val live = row.copy(id = "new",timestampMs = System.currentTimeMillis() + 1)
            assertTrue(ledger.begin(live))
            assertFalse(ledger.begin(live))
            assertEquals(RequestState.RUNNING,again.state.value.usageRecords.last().state)
            assertEquals(ledger.finish(live),ledger.finish(live))
            assertEquals(0.036,again.state.value.apiCards.single().spentUsd,1e-9)
            assertTrue(ledger.begin(live.copy(id = "power-loss")))
        }
        val boot = repo()
        ledger(boot).use { it.reprice() }
        val records = boot.state.value.usageRecords
        assertEquals(3,records.size)
        assertEquals(0.036, boot.state.value.sessions.single().totalCostUsd, 1e-9)
        assertEquals(0.036, boot.state.value.sessions.single().messages.last().usage!!.costUsd, 1e-9)
        assertEquals(RequestState.INTERRUPTED,records.single { it.id == "power-loss" }.state)
        assertEquals(0.036,boot.state.value.apiCards.single().spentUsd,1e-9)
    }

    @Test fun invalidPagesAndFullStorageNeverReplaceHistory() = fixture {
        file.writeText(Json.encodeToString(initial))
        val path = context.getDatabasePath(database)
        path.parentFile?.mkdirs()
        val invalid = ByteArray(4096) { (it + 1).toByte() }
        path.writeBytes(invalid)
        val vault = repo()
        ledger(vault).use { ledger -> assertTrue(runCatching { ledger.reprice() }.isFailure) }
        assertArrayEquals(invalid,path.readBytes())
        context.deleteDatabase(database)
        ledger(vault).use { ledger ->
            ledger.reprice()
            assertTrue(ledger.begin(row))
            ledger.finish(row)
            val db = ledger.writableDatabase
            db.maximumSize = db.pageSize
            val failed = runCatching { ledger.begin(row.copy(id = "full", cardLabel = "x".repeat(512_000))) }
            assertTrue(failed.exceptionOrNull() is SQLiteFullException)
            assertEquals(row.id,vault.state.value.usageRecords.single().id)
        }
        val recovered = repo()
        ledger(recovered).use { it.reprice(fixed) }
        assertEquals(0.036,recovered.state.value.usageRecords.single().costUsd,1e-9)
    }

    @Test fun tenThousandAttemptsAreRepricedOffMainAndSurviveRestart() = fixture {
        file.writeText(Json.encodeToString(initial))
        val vault = repo()
        val count = 10_240
        ledger(vault).use { helper ->
            helper.reprice()
            // Simulate a previous installation with a large, mixed history. Use a single
            // transaction to seed only our fixture, then exercise the production read path.
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.compileStatement("INSERT INTO request(id,time,card,turn,model,state,record) VALUES(?,?,?,?,?,?,?)").use { insert ->
                    repeat(count) { index ->
                        val base = row.copy(id = "attempt$index", timestampMs = now-index, turnId = "u${index/8}")
                        val item = when (index%8) {
                            0 -> base.copy(modelId = "free")
                            1 -> base.copy(modelId = "missing")
                            2 -> base.copy(state = RequestState.FAILED,measurement = Measurement.UNKNOWN)
                            3 -> base.copy(state = RequestState.RUNNING)
                            4 -> base.copy(source = CallSource.COMPUTER, billing = Billing.SUBSCRIPTION,measurement = Measurement.THREAD)
                            5 -> base.copy(measurement = Measurement.ESTIMATED, attempt = 2)
                            6 -> base.copy(turnId = "child$index",parentTurnId = base.turnId)
                            else -> base
                        }
                        insert.bindString(1,item.id)
                        insert.bindLong(2,item.timestampMs)
                        insert.bindString(3,item.cardId)
                        insert.bindString(4,item.turnId)
                        insert.bindString(5,item.modelId)
                        insert.bindString(6,item.state.name)
                        insert.bindString(7,Json.encodeToString(item))
                        insert.executeInsert()
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        val active = repo()
        ledger(active).use { ledger ->
            ledger.reprice()
            assertEquals(count, active.state.value.usageRecords.size)
            val started = SystemClock.elapsedRealtime()
            prices.value = fixed
            val frames = coroutineScope {
                val writer = async(Dispatchers.Default) { ledger.reprice() }
                var ticks = 0
                while (writer.isActive) {
                    withContext(Dispatchers.Main) { ticks++ }
                    if (ticks == 2) assertTrue(active.saveDraft("session",SessionDraft("sample"),null))
                    delay(10)
                }
                writer.await()
                ticks
            }
            assertTrue(frames >= 2)
            android.util.Log.i("LedgerDeviceTest", "rows=$count mainTicks=$frames repriceMs=${SystemClock.elapsedRealtime()-started}")
            ledger.reprice()
            val group = count/8
            val snapshot = active.state.value
            val report = UsageReport.compute(snapshot.usageRecords,StatsTimeRange.DAY_14,StatsMetric.TOKENS)
            assertEquals(count,report.count)
            assertEquals(group,report.turns)
            assertEquals(group,report.free)
            assertEquals(group,report.missing)
            assertEquals(group*2,report.failed)
            assertEquals(group*2,report.unknown)
            assertEquals(group,report.threads)
            assertEquals(group*7,report.requests)
            assertEquals(group*0.036,report.equivalent!!,1e-6)
            assertEquals(group*3*0.036,snapshot.apiCards.single().spentUsd,1e-6)
            assertEquals("sample",snapshot.activeSession?.draft?.text)
        }
        val after = repo()
        ledger(after).use { it.reprice() }
        assertEquals(count,after.state.value.usageRecords.size)
        assertEquals((count/8)*3*0.036,after.state.value.apiCards.single().spentUsd,1e-6)
    }
}
