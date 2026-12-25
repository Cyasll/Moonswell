package com.moonswell.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabaseCorruptException
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One row per actual request attempt or identifiable remote usage event. No messages or keys. */
class UsageLedger internal constructor(
    context: Context,
    name: String = "model_usage.db",
    private val vault: VaultRepository = VaultRepository.get(context),
    private val prices: StateFlow<PricingCatalogSnapshot> = ModelPricingRepository.get(context).catalog,
) : SQLiteOpenHelper(context, name, null, 1, DatabaseErrorHandler {
    // Preserve the only durable copy. Never drop and silently recreate a user's billing history.
    throw SQLiteDatabaseCorruptException("Usage storage needs recovery")
}) {
    companion object {
        @Volatile private var instance: UsageLedger? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: UsageLedger(context.applicationContext).also { instance = it }
        }
    }

    private val codec = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observerStarted = AtomicBoolean()
    private val lock = Mutex()
    private val loadedOnce = MutableStateFlow(false)
    val ready = loadedOnce.asStateFlow()
    private val rows = linkedMapOf<String, UsageRecord>()
    private val work = MutableStateFlow(0)
    val pending = work.asStateFlow()
    private val failed = MutableStateFlow(false)
    val unavailable = failed.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE request(
            id TEXT PRIMARY KEY, time INTEGER NOT NULL, card TEXT NOT NULL,
            turn TEXT NOT NULL, model TEXT NOT NULL, state TEXT NOT NULL, record TEXT NOT NULL)""")
        db.execSQL("CREATE INDEX request_time ON request(time)")
        db.execSQL("CREATE INDEX request_turn ON request(turn)")
        db.execSQL("CREATE TABLE migration(id INTEGER PRIMARY KEY, imported INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun start() {
        if (!observerStarted.compareAndSet(false, true)) return
        io.launch {
            prices.collect { catalog ->
                try {
                    reprice(catalog)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed.value = true
                    vault.reportLedgerError()
                }
            }
        }
    }

    suspend fun retry() {
        try {
            reprice()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed.value = true
            vault.reportLedgerError()
        }
    }

    private inline fun transaction(action: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            action(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun write(db: SQLiteDatabase, row: UsageRecord, ignore: Boolean = false) {
        val values = ContentValues().apply {
            put("id", row.id)
            put("time", row.timestampMs)
            put("card", row.cardId)
            put("turn", row.turnId)
            put("model", row.modelId)
            put("state", row.state.name)
            put("record", codec.encodeToString(row))
        }
        val conflict = if (ignore) SQLiteDatabase.CONFLICT_IGNORE else SQLiteDatabase.CONFLICT_REPLACE
        val inserted = db.insertWithOnConflict("request", null, values, conflict)
        check(ignore || inserted != -1L)
    }

    private fun load() {
        if (loadedOnce.value) return
        val snapshot = vault.state.value
        val legacy = if (snapshot.ledgerVersion == 0) {
            val rows = snapshot.usageRecords.associateBy { it.id }
            check(snapshot.usageRecords.all { rows[it.id] == it && it.id.isNotBlank() })
            rows.values
        } else emptyList()
        val loaded = linkedMapOf<String, UsageRecord>()
        transaction { db ->
            val imported = db.rawQuery("SELECT imported FROM migration WHERE id=1", null).use { it.moveToFirst() }
            check(db.rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" })
            check(imported || snapshot.ledgerVersion == 0)
            if (!imported) legacy.forEach { write(db, it.forLegacyImport(), ignore = true) }
            db.rawQuery("SELECT record,id,time FROM request ORDER BY time, rowid", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val item = codec.decodeFromString<UsageRecord>(cursor.getString(0))
                    check(item.id.isNotBlank() && item.id == cursor.getString(1) && item.timestampMs == cursor.getLong(2))
                    check(loaded.put(item.id, item) == null)
                }
            }
            // An interruption can leave the DB committed while the old vault is still current.
            check(legacy.all { old ->
                val saved = loaded[old.id] ?: return@all false
                saved.legacyCostUsd == old.costUsd && saved.inputTokens == old.inputTokens &&
                    saved.outputTokens == old.outputTokens && saved.cacheReadTokens == old.cacheReadTokens &&
                    saved.cacheWriteTokens == old.cacheWriteTokens && saved.modelId == old.modelId && saved.cardId == old.cardId
            })
            if (!imported) {
                db.execSQL("INSERT INTO migration(id, imported) VALUES(1, ?)", arrayOf(legacy.size))
            }
            // Also repairs imports committed before turn links were available.
            for (linked in matchLegacyTurns(snapshot.sessions, loaded.values)) {
                write(db, linked)
                loaded[linked.id] = linked
            }
            // Interrupted attempts count, but never masquerade as a known zero-token success.
            for (row in loaded.values.filter { it.state == RequestState.RUNNING }) {
                val interrupted = row.copy(state = RequestState.INTERRUPTED, measurement = Measurement.UNKNOWN, priceState = PriceState.UNKNOWN)
                write(db, interrupted)
                loaded[row.id] = interrupted
            }
        }
        vault.publishUsage(loaded.values.toList(), migrating = true)
        rows.putAll(loaded)
        loadedOnce.value = true
    }

    /** Registration is durable before network I/O. Completion updates the same ID in place. */
    suspend fun begin(item: UsageRecord): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            load()
            if (rows.containsKey(item.id)) return@withLock false
            val row = item.copy(state = RequestState.RUNNING, measurement = Measurement.UNKNOWN, priceState = PriceState.UNKNOWN)
            write(writableDatabase, row)
            rows[row.id] = row
            vault.publishAttempt(rows.values.toList(), row)
            true
        }
    }

    suspend fun finish(item: UsageRecord): UsageRecord = withContext(Dispatchers.IO) {
        lock.withLock {
            load()
            val previous = rows[item.id]
            if (previous != null && previous.state != RequestState.RUNNING) return@withLock previous
            check(item.state != RequestState.RUNNING)
            val priced = item.priceWith(prices.value)
            write(writableDatabase, priced)
            rows[priced.id] = priced
            vault.publishAttempt(rows.values.toList(), priced)
            priced
        }
    }

    suspend fun reprice(catalog: PricingCatalogSnapshot = prices.value, latest: Boolean = false) = withContext(Dispatchers.IO) {
        lock.withLock {
            load()
            val changes = rows.values.mapNotNull { row ->
                row.priceWith(catalog, reprice = latest).takeIf { it != row }
            }
            work.value = changes.size
            try {
                changes.chunked(300).forEach { batch ->
                    transaction { db -> batch.forEach { write(db, it) } }
                    batch.forEach { rows[it.id] = it }
                    work.value -= batch.size
                }
                failed.value = false
            } finally {
                if (changes.isNotEmpty()) vault.publishUsage(rows.values.toList(), migrating = false)
                work.value = 0
            }
        }
    }
}
