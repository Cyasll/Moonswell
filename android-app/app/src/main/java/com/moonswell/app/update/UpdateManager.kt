package com.moonswell.app.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import com.moonswell.app.BuildConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

internal enum class UpdateStage { INITIAL, IDLE, CHECKING, DOWNLOADING, VERIFYING }

internal data class UpdateUi(
    val settings: ReleasePreferences = ReleasePreferences(automatic = !BuildConfig.DEBUG),
    val stage: UpdateStage = UpdateStage.INITIAL,
    val error: UpdateProblem? = null,
    val bytes: Long = 0,
    val ready: File? = null,
    val now: Long = System.currentTimeMillis(),
) {
    val offer get() = settings.available(BuildConfig.VERSION_CODE.toLong())
    val notify get() = settings.remind(BuildConfig.VERSION_CODE.toLong(), now)
    val idle get() = stage == UpdateStage.IDLE
}

/** Foreground checks only. A settings badge never interrupts a turn, a handoff or a tool approval. */
internal class UpdateManager internal constructor(
    private val app: android.app.Application,
    private val client: ReleaseClient = ReleaseClient(app.packageName),
    private val prefsName: String = "android_releases",
    private val dir: File = app.updateFolder,
) {
    companion object {
        @Volatile private var instance: UpdateManager? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: UpdateManager(context.applicationContext as android.app.Application).also { instance = it }
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(UpdateUi())
    val state = mutable.asStateFlow()
    private var ui: UpdateUi
        get() = mutable.value
        set(value) { mutable.value = value }
    private var prefs: SharedPreferences? = null
    private var operation: Job? = null
    private var automaticCheck = false

    init {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    dir.listFiles()?.forEach {
                        if (it.name.startsWith("release-") && (it.extension == "part" ||
                                it.extension == "apk" && System.currentTimeMillis() - it.lastModified() > CHECK_INTERVAL))
                            it.delete()
                    }
                }
                runCatching {
                    prefs = app.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                    prefs?.getString("state", null)?.let { updateJson.decodeFromString<ReleasePreferences>(it) }
                }.getOrNull()
            }
            ui = ui.copy(settings = loaded ?: ui.settings, stage = UpdateStage.IDLE)
        }
    }

    private fun commit(settings: ReleasePreferences) {
        val json = updateJson.encodeToString(ReleasePreferences.serializer(), settings)
        prefs?.edit { putString("state", json) }
        ui = ui.copy(settings = settings, now = System.currentTimeMillis())
    }

    suspend fun whileVisible() {
        state.first { it.stage != UpdateStage.INITIAL }
        delay(3500)
        while (currentCoroutineContext().isActive) {
            val now = System.currentTimeMillis()
            if (ui.settings.snoozeUntil in (ui.now + 1)..now) ui = ui.copy(now = now)
            if (ui.settings.checkDue(now)) check(manual = false)
            delay(15 * 60 * 1000L)
        }
    }

    fun automatic(enabled: Boolean) {
        if (ui.stage == UpdateStage.INITIAL) return
        if (!enabled && automaticCheck) operation?.cancel()
        commit(ui.settings.copy(automatic = enabled))
        if (enabled && ui.settings.checkDue(ui.now)) check(manual = false)
    }

    fun setReminder(later: Boolean) {
        val offer = ui.offer ?: return
        commit(if (later) ui.settings.later(offer.code, System.currentTimeMillis()) else ui.settings.ignore(offer.code))
    }

    fun restoreReminder() = commit(ui.settings.copy(ignore = 0, snooze = 0, snoozeUntil = 0))

    fun check(manual: Boolean = true) {
        if (!ui.idle || (!manual && !ui.settings.checkDue(System.currentTimeMillis()))) return
        automaticCheck = !manual
        ui = ui.copy(stage = UpdateStage.CHECKING, error = null)
        operation = scope.launch {
            try {
                val next = client.latest(ui.settings.result)
                ensureActive()
                if (next.offer != ui.offer) discard()
                commit(ui.settings.checked(System.currentTimeMillis(), next))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = e as? UpdateFailure
                commit(ui.settings.failed(System.currentTimeMillis(), failure?.retryMs ?: 0L))
                if (manual) ui = ui.copy(error = failure?.reason ?: UpdateProblem.DATA)
            } finally {
                automaticCheck = false
                ui = ui.copy(stage = UpdateStage.IDLE)
            }
        }
    }

    fun cancel() {
        if (ui.stage == UpdateStage.DOWNLOADING || ui.stage == UpdateStage.CHECKING) operation?.cancel()
    }

    private fun discard() {
        val old = ui.ready
        ui = ui.copy(ready = null, bytes = 0)
        if (old != null) scope.launch(Dispatchers.IO) { old.delete() }
    }

    fun download() {
        val offer = ui.offer ?: return
        if (!ui.idle || ui.ready != null) return
        ui = ui.copy(stage = UpdateStage.DOWNLOADING, bytes = 0, error = null)
        operation = scope.launch {
            val owner = coroutineContext.job
            var file: File? = null
            try {
                val fetched = client.download(offer, dir) { bytes ->
                    scope.launch {
                        if (operation === owner && owner.isActive && ui.stage == UpdateStage.DOWNLOADING)
                            ui = ui.copy(bytes = bytes)
                    }
                }
                file = fetched
                ui = ui.copy(stage = UpdateStage.VERIFYING, bytes = offer.size)
                withContext(Dispatchers.IO) { PackageGate.verify(app, fetched, offer) }
                ensureActive()
                ui = ui.copy(ready = fetched)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ui = ui.copy(error = (e as? UpdateFailure)?.reason ?: UpdateProblem.DAMAGE)
            } finally {
                val unused = file?.takeUnless { it == ui.ready }
                if (unused != null) scope.launch(Dispatchers.IO) { unused.delete() }
                ui = ui.copy(stage = UpdateStage.IDLE, bytes = if (ui.ready != null) offer.size else 0)
            }
        }
    }

    /** Called by the visible settings sheet only after an explicit Install tap. */
    suspend fun installer(): Intent? {
        val offer = ui.offer ?: return null
        val file = ui.ready ?: return null
        if (!ui.idle) return null
        ui = ui.copy(stage = UpdateStage.VERIFYING, error = null)
        return try {
            withContext(Dispatchers.IO) {
                PackageGate.verify(app, file, offer)
                PackageGate.installIntent(app, file)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val problem = (e as? UpdateFailure)?.reason ?: UpdateProblem.INSTALLER
            if (problem != UpdateProblem.PERMISSION && problem != UpdateProblem.INSTALLER) discard()
            ui = ui.copy(error = problem)
            null
        } finally {
            ui = ui.copy(stage = UpdateStage.IDLE)
        }
    }

    fun openFailed() { ui = ui.copy(error = UpdateProblem.INSTALLER) }
}
