package com.moonswell.app.harness

import com.moonswell.app.data.ChatSession
import com.moonswell.app.data.MessageRole
import com.moonswell.app.data.visible
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

enum class TaskPhase { RUNNING, APPROVAL, PAUSED, HANDOFF, VERIFY, LIMIT, STOPPED, FAILED, COMPLETE }
enum class StepState { DISPATCHING, DONE, DENIED, FAILED, VERIFY }

data class TaskSummary(
    val id: String, val sessionId: String, val phase: TaskPhase, val step: String, val completed: Int,
    val updated: Long, val model: String, val source: String, val round: Int, val tokens: Int,
    val cost: Double, val reason: String, val anchor: String = "",
) {
    // A committed assistant message already describes the outcome. Only an unanswered
    // question left behind by the previous process needs a recovery prompt in chat.
    fun interruptedAt(session: ChatSession): Boolean {
        val last = session.messages.lastOrNull() ?: return false
        return phase == TaskPhase.VERIFY && reason == "restart" && last.role == MessageRole.USER &&
            last.id == anchor && canContinue(session)
    }

    fun canContinue(session: ChatSession): Boolean {
        val last = session.messages.lastOrNull()?.id ?: return false
        return session.visible && !session.isReadOnly && sessionId == session.id &&
            (last == id || anchor.isNotBlank() && last == anchor) &&
            phase in setOf(TaskPhase.VERIFY, TaskPhase.LIMIT, TaskPhase.STOPPED, TaskPhase.FAILED)
    }
}
data class StepSummary(
    val name: String, val decision: String, val recipient: String, val target: String,
    val state: StepState, val timestamp: Long, val risk: String,
)

/**
 * Never store arguments, credentials, raw observations or prompts in the activity log. The session
 * and message IDs point at the user's existing conversation. No persisted job is auto-dispatched.
 */
class TaskJournal internal constructor(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 2) {
    companion object {
        @Volatile private var instance: TaskJournal? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: TaskJournal(context.applicationContext, "agent_tasks.db").also { instance = it }
        }
    }

    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    private fun changed() = revision.update { it + 1 }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE task(
            id TEXT PRIMARY KEY, session TEXT NOT NULL, source TEXT NOT NULL, model TEXT NOT NULL,
            phase TEXT NOT NULL, step TEXT NOT NULL DEFAULT '', completed INTEGER NOT NULL DEFAULT 0,
            updated INTEGER NOT NULL, round INTEGER NOT NULL DEFAULT 0, tokens INTEGER NOT NULL DEFAULT 0,
            cost REAL NOT NULL DEFAULT 0, reason TEXT NOT NULL DEFAULT '', anchor TEXT NOT NULL DEFAULT '')""")
        db.execSQL("""CREATE TABLE step(
            task TEXT NOT NULL, call TEXT NOT NULL, name TEXT NOT NULL, decision TEXT NOT NULL,
            recipient TEXT NOT NULL, target TEXT NOT NULL, risk TEXT NOT NULL, state TEXT NOT NULL,
            updated INTEGER NOT NULL, PRIMARY KEY(task,call))""")
        db.execSQL("CREATE INDEX latest_task ON task(updated DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE task ADD COLUMN anchor TEXT NOT NULL DEFAULT ''")
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // One helper per process. Anything still in flight belongs to a process that died.
        db.execSQL("UPDATE task SET phase='VERIFY', reason='restart' WHERE phase IN ('RUNNING','APPROVAL','PAUSED','HANDOFF')")
        db.execSQL("UPDATE step SET state='VERIFY' WHERE state='DISPATCHING'")
    }

    fun begin(id: String, sessionId: String, source: String, model: String, anchor: String) {
        writableDatabase.insertOrThrow("task", null, ContentValues().apply {
            put("id", id)
            put("session", sessionId)
            put("anchor", anchor)
            put("model", model.take(128))
            put("source", source.take(128))
            put("phase", TaskPhase.RUNNING.name)
            put("updated", System.currentTimeMillis())
        })
        changed()
    }

    fun update(id: String, phase: TaskPhase, round: Int, tokens: Int, cost: Double, reason: String = "", step: String? = null) {
        val values = ContentValues().apply {
            put("phase", phase.name)
            put("updated", System.currentTimeMillis())
            put("round", round)
            put("tokens", tokens)
            put("cost", cost)
            put("reason", reason)
            if (step != null) put("step", step.take(128))
        }
        val active = "id=? AND phase IN ('RUNNING','APPROVAL','PAUSED','HANDOFF')"
        if (writableDatabase.update("task", values, active, arrayOf(id)) != 0) changed()
    }

    /** Returns false on a duplicate delivery. A failed insert never falls through to the tool. */
    fun claim(task: String, id: String, req: AccessRequest, decision: String, state: StepState): Boolean {
        val values = ContentValues().apply {
            put("task", task)
            put("call", id)
            put("name", req.scope.tool.take(128))
            put("decision", decision)
            put("recipient", req.displayRecipient.take(256))
            put("target", if (req.phone) req.scope.target.take(120) else "")
            put("risk", req.scope.risk.name)
            put("state", state.name)
            put("updated", System.currentTimeMillis())
        }
        val inserted = writableDatabase.insertWithOnConflict("step", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        if (inserted) changed()
        return inserted
    }

    fun finishStep(task: String, call: String, state: StepState) {
        val db = writableDatabase
        db.transaction {
            val count = db.update("step", ContentValues().apply {
                put("state", state.name)
                put("updated", System.currentTimeMillis())
            }, "task=? AND call=? AND state='DISPATCHING'", arrayOf(task, call))
            if (count == 1 && state == StepState.DONE) {
                db.execSQL("UPDATE task SET completed=completed+1 WHERE id=?", arrayOf(task))
            }
        }
        changed()
    }

    fun awaitingReceipt(task: String, call: String) {
        val db = writableDatabase
        db.transaction {
            val changed = db.update("step", ContentValues().apply { put("state", StepState.VERIFY.name) },
                "task=? AND call=? AND state='DONE'", arrayOf(task, call))
            if (changed == 1) db.execSQL("UPDATE task SET completed=MAX(0,completed-1) WHERE id=?", arrayOf(task))
        }
        changed()
    }

    suspend fun recent(): List<TaskSummary> = summaries("ORDER BY updated DESC LIMIT 100", null)

    suspend fun interrupted(session: ChatSession): TaskSummary? {
        val last = session.messages.lastOrNull() ?: return null
        if (last.role != MessageRole.USER || session.isReadOnly || !session.visible) return null
        return summaries("WHERE session=? AND anchor=? ORDER BY updated DESC, rowid DESC LIMIT 1",
            arrayOf(session.id, last.id)).firstOrNull()?.takeIf { it.interruptedAt(session) }
    }

    private suspend fun summaries(clause: String, args: Array<String>?) = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT id,session,phase,step,completed,updated,model,source,round,tokens,cost,reason,anchor FROM task $clause",
            args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(TaskSummary(c.getString(0), c.getString(1), TaskPhase.valueOf(c.getString(2)),
                    c.getString(3), c.getInt(4), c.getLong(5), c.getString(6), c.getString(7), c.getInt(8),
                    c.getInt(9), c.getDouble(10), c.getString(11), c.getString(12)))
            }
        }
    }

    suspend fun audit(session: String): List<StepSummary> = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            """SELECT name,decision,recipient,target,state,updated,risk FROM step
               WHERE task IN (SELECT id FROM task WHERE session=?) ORDER BY updated DESC LIMIT 200""", arrayOf(session),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(StepSummary(c.getString(0), c.getString(1), c.getString(2),
                    c.getString(3), StepState.valueOf(c.getString(4)), c.getLong(5), c.getString(6)))
            }
        }
    }

    suspend fun clear(session: String) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val filter = "session=? AND phase NOT IN ('RUNNING','APPROVAL','PAUSED','HANDOFF')"
        db.transaction {
            db.delete("step", "task IN (SELECT id FROM task WHERE $filter)", arrayOf(session))
            db.delete("task", filter, arrayOf(session))
        }
        changed()
    }
}
