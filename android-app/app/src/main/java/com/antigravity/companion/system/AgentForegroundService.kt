package com.antigravity.companion.system

import com.antigravity.companion.BuildConfig

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.antigravity.companion.R

/**
 * Lightweight Android 14/15 `dataSync` foreground service that keeps active Agent turns
 * and multi-round tool calls alive when Moonswell moves to the background or the screen locks.
 */
class AgentForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val defaultStatus = getString(R.string.notif_bg_processing_default)
        val status = intent?.getStringExtra(EXTRA_STATUS_TEXT)?.ifBlank { defaultStatus } ?: defaultStatus
        val notification = AppNotificationManager.buildBackgroundProgressNotification(this, status)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    AppNotificationManager.NOTIFICATION_ID_BACKGROUND,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(AppNotificationManager.NOTIFICATION_ID_BACKGROUND, notification)
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val ACTION_UPDATE = "${BuildConfig.APPLICATION_ID}.action.FGS_UPDATE"
        private const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.action.FGS_STOP"
        private const val EXTRA_STATUS_TEXT = "extra_status_text"

        fun startOrUpdate(context: Context, statusText: String) {
            val intent = Intent(context, AgentForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_STATUS_TEXT, statusText)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AgentForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
