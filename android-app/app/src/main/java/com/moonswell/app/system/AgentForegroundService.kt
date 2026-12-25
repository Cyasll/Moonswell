package com.moonswell.app.system

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.moonswell.app.R
import com.moonswell.app.harness.AgentExecutionManager

/** Keeps active Agent turns alive when Moonswell moves into the background. */
class AgentForegroundService : Service() {
    private var lastStartId = 0
    private var servingTurn: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        startPending = false
        val status = requestedStatus
        // Android expects promotion even when the turn has already finished.
        if (showStatus(status) && status != null) {
            foregroundService = this
        } else {
            finish()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // A delayed callback for a previously stopped instance must not cancel its replacement.
        if (foregroundService !== this || startId != lastStartId) {
            stopSelfResult(startId)
            return
        }
        val timedOut = servingTurn
        requestedStatus = null
        finish()
        if (timedOut != null) AgentExecutionManager.stopActiveTurn(
            applicationContext, taskResources.getString(R.string.task_timeout), timedOut,
        )
    }

    override fun onDestroy() {
        if (foregroundService === this) foregroundService = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (foregroundService === this) refreshPhoneStatus()
    }

    private fun showStatus(@androidx.annotation.StringRes status: Int?): Boolean {
        val text = taskResources.getString(status ?: R.string.notif_bg_processing_default)
        val task = AgentExecutionManager.state.value
        servingTurn = task.pendingMessageId
        val supervising = task.isRunning && task.paused == null && task.pendingApproval == null &&
            MoonswellAccessibilityService.supervising(task.pendingMessageId)
        return runCatching {
            ServiceCompat.startForeground(
                this,
                AppNotificationManager.NOTIFICATION_ID_BACKGROUND,
                AppNotificationManager.buildBackgroundProgressNotification(this, text, task.pendingMessageId, supervising),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }.onFailure { Log.w(TAG, "Could not promote the Agent service", it) }.isSuccess
    }

    private fun finish() {
        if (foregroundService === this) foregroundService = null
        servingTurn = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "AgentForegroundService"
        private val mainHandler = Handler(Looper.getMainLooper())

        // These fields and all service lifecycle callbacks are confined to the main thread.
        private var requestedStatus: Int? = null
        private var startPending = false
        private var foregroundService: AgentForegroundService? = null

        internal fun refreshPhoneStatus() {
            mainHandler.post {
                val status = requestedStatus ?: return@post
                foregroundService?.showStatus(status)
            }
        }

        fun startOrUpdate(context: Context, @androidx.annotation.StringRes statusText: Int) {
            val appContext = context.applicationContext
            val turn = AgentExecutionManager.state.value.pendingMessageId ?: return
            mainHandler.post {
                if (AgentExecutionManager.state.value.pendingMessageId != turn) return@post
                requestedStatus = statusText
                val service = foregroundService
                if (service != null) {
                    service.showStatus(statusText)
                } else if (!startPending) {
                    startPending = runCatching {
                        ContextCompat.startForegroundService(appContext, Intent(appContext, AgentForegroundService::class.java))
                    }.onFailure { Log.w(TAG, "Could not start the Agent service", it) }.isSuccess
                }
            }
        }

        fun stop() {
            mainHandler.post {
                requestedStatus = null
                foregroundService?.finish()
            }
        }
    }
}
