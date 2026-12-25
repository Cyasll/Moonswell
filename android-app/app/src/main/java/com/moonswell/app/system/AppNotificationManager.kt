package com.moonswell.app.system

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moonswell.app.MainActivity
import com.moonswell.app.R
import java.util.concurrent.atomic.AtomicInteger

object AppNotificationManager {

    const val CHANNEL_ALERTS = "moonswell_alerts"
    const val CHANNEL_APPROVAL = "moonswell_approval"
    const val CHANNEL_BACKGROUND = "moonswell_background"

    const val NOTIFICATION_ID_BACKGROUND = 9101
    const val NOTIFICATION_ID_APPROVAL = 9201

    private const val LEGACY_CHANNEL_TASK = "antigravity_task_done"
    private const val LEGACY_CHANNEL_BRIDGE = "antigravity_bridge_status"
    private const val LEGACY_CHANNEL_ALERTS = "moonflow_alerts"
    private const val LEGACY_CHANNEL_APPROVAL = "moonflow_approval"
    private const val LEGACY_CHANNEL_BACKGROUND = "moonflow_background"
    private const val BRAND_ACCENT_COLOR = 0xFF3186FF.toInt()

    private val idGenerator = AtomicInteger(1000)

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Clean up obsolete notification channels
        runCatching {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_TASK)
            manager.deleteNotificationChannel(LEGACY_CHANNEL_BRIDGE)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.taskResources.getString(R.string.notif_ch_general_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.taskResources.getString(R.string.notif_ch_general_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 120, 70, 150)
        }

        val approvalChannel = NotificationChannel(
            CHANNEL_APPROVAL,
            context.taskResources.getString(R.string.notif_ch_approval_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.taskResources.getString(R.string.notif_ch_approval_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 160, 90, 160)
        }

        val bgChannel = NotificationChannel(
            CHANNEL_BACKGROUND,
            context.taskResources.getString(R.string.notif_ch_bg_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.taskResources.getString(R.string.notif_ch_bg_desc)
            setShowBadge(false)
        }

        registerChannel(manager, alertsChannel, LEGACY_CHANNEL_ALERTS)
        registerChannel(manager, approvalChannel, LEGACY_CHANNEL_APPROVAL)
        registerChannel(manager, bgChannel, LEGACY_CHANNEL_BACKGROUND)
    }

    private fun registerChannel(
        manager: NotificationManager,
        channel: NotificationChannel,
        legacyId: String,
    ) {
        if (manager.getNotificationChannel(channel.id) == null) {
            manager.getNotificationChannel(legacyId)?.let { previous ->
                channel.importance = previous.importance
                channel.setSound(previous.sound, previous.audioAttributes)
                channel.vibrationPattern = previous.vibrationPattern
                channel.enableVibration(previous.shouldVibrate())
                channel.enableLights(previous.shouldShowLights())
                channel.lightColor = previous.lightColor
                channel.setShowBadge(previous.canShowBadge())
                channel.lockscreenVisibility = previous.lockscreenVisibility
            }
        }
        manager.createNotificationChannel(channel)
    }

    private fun postNotification(context: Context, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) throw SecurityException(context.taskResources.getString(R.string.notif_perm_missing_err))
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure { openAppDetailsSettings(context) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure { openAppDetailsSettings(context) }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun showTaskNotification(
        context: Context,
        title: String,
        body: String,
        highPriority: Boolean = true,
    ): Result<Int> = runCatching {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            throw SecurityException(context.taskResources.getString(R.string.notif_perm_missing_err))
        }

        val notificationId = idGenerator.incrementAndGet()
        val channelId = if (highPriority) CHANNEL_ALERTS else CHANNEL_BACKGROUND

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_moonswell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (highPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )
            .setAutoCancel(true)
            .setContentIntent(launchMainPendingIntent(context))

        postNotification(context, notificationId, builder.build())
        notificationId
    }

    fun buildBackgroundProgressNotification(
        context: Context,
        statusText: String,
        turnId: String?,
        supervisingPhone: Boolean = false,
    ): Notification {
        ensureChannels(context)
        val stopIntent = Intent(context, ToolApprovalActionReceiver::class.java).apply {
            action = ToolApprovalActionReceiver.ACTION_STOP_AGENT
            data = android.net.Uri.Builder().scheme("moonswell").authority("agent-stop")
                .appendPath(turnId ?: "finished").build()
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            9109,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_BACKGROUND)
            .setSmallIcon(R.drawable.ic_notification_moonswell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(context.taskResources.getString(if (supervisingPhone) R.string.phone_live_title else R.string.notif_bg_running_title))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .setContentIntent(launchMainPendingIntent(context))
        if (turnId != null) builder.addAction(0, context.taskResources.getString(R.string.chat_stop), stopPending)

        val ordinary = builder.build()
        if (!supervisingPhone || turnId == null || Build.VERSION.SDK_INT < 36) return ordinary
        // Never use a Live Update for chat, tool approval or a paused task. Promotion
        // is optional and must not affect the foreground service or its stop action.
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!hasNotificationPermission(context) || !manager.canPostPromotedNotifications() ||
                (manager.getNotificationChannel(CHANNEL_BACKGROUND)?.importance ?: 0) < NotificationManager.IMPORTANCE_LOW
            ) return ordinary
            requestPhoneUpdate(context, ordinary).takeIf { it.hasPromotableCharacteristics() } ?: ordinary
        }.getOrDefault(ordinary)
    }

    // Notification.EXTRA_REQUEST_PROMOTED_ONGOING is exposed as a symbol in 36.1.
    // Use the public extra so this module can still compile against the base API 36 SDK.
    internal const val REQUEST_PROMOTION = "android.requestPromotedOngoing"

    @androidx.annotation.RequiresApi(36)
    internal fun requestPhoneUpdate(context: Context, base: Notification): Notification {
        val builder = Notification.Builder.recoverBuilder(context, base.clone())
            .setShortCriticalText(context.taskResources.getString(R.string.phone_live_short))
            .addExtras(android.os.Bundle().apply { putBoolean(REQUEST_PROMOTION, true) })
        val candidate = builder.build()
        // Original Android 16.0 required a colorized foreground notification. Later
        // releases expect a standard background. Always prefer the system default.
        if (Build.VERSION.SDK_INT_FULL == Build.VERSION_CODES_FULL.BAKLAVA &&
            !candidate.hasPromotableCharacteristics()
        ) return builder.setColorized(true).build()
        return candidate
    }

    /** A reminder only. All decisions require the current live capsule or chat. */
    fun showToolApprovalNotification(
        context: Context,
        approvalId: String,
    ): Boolean {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(CHANNEL_APPROVAL) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE ||
            channel.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true
        ) return false

        val bodyText = context.taskResources.getString(R.string.release_approve_app)
        val builder = NotificationCompat.Builder(context, CHANNEL_APPROVAL)
            .setSmallIcon(R.drawable.ic_notification_moonswell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(context.taskResources.getString(R.string.phone_waiting))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, NOTIFICATION_ID_APPROVAL, MainActivity.reviewApprovalIntent(context, approvalId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        return runCatching {
            postNotification(context, NOTIFICATION_ID_APPROVAL, builder.build())
        }.isSuccess
    }

    fun cancelApprovalNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_APPROVAL)
        }
    }

    private fun launchMainPendingIntent(context: Context): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
