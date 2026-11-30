package com.antigravity.companion.system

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
import com.antigravity.companion.R

/** Keeps active Agent turns alive when Moonswell moves into the background. */
class AgentForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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

    override fun onDestroy() {
        if (foregroundService === this) foregroundService = null
        super.onDestroy()
    }

    private fun showStatus(status: String?): Boolean {
        val text = status?.takeIf { it.isNotBlank() } ?: getString(R.string.notif_bg_processing_default)
        return runCatching {
            ServiceCompat.startForeground(
                this,
                AppNotificationManager.NOTIFICATION_ID_BACKGROUND,
                AppNotificationManager.buildBackgroundProgressNotification(this, text),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }.onFailure { Log.w(TAG, "Could not promote the Agent service", it) }.isSuccess
    }

    private fun finish() {
        if (foregroundService === this) foregroundService = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "AgentForegroundService"
        private val mainHandler = Handler(Looper.getMainLooper())

        // These fields and all service lifecycle callbacks are confined to the main thread.
        private var requestedStatus: String? = null
        private var startPending = false
        private var foregroundService: AgentForegroundService? = null

        fun startOrUpdate(context: Context, statusText: String) {
            val appContext = context.applicationContext
            mainHandler.post {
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
