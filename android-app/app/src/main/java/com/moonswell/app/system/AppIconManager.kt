package com.moonswell.app.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.moonswell.app.MainActivity
import com.moonswell.app.data.AppIconOption

object AppIconManager {

    fun restoreLauncherIcon(context: Context, selected: AppIconOption) {
        val launcher = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        val active = context.packageManager.queryIntentActivities(launcher, 0)
        if (active.singleOrNull()?.activityInfo?.name != selected.aliasClassName) {
            applyLauncherIcon(context, selected)
        }
    }

    /**
     * Switches the active launcher icon via activity-alias.
     * Enables the target alias FIRST before disabling others so there is always an active launcher entry.
     */
    fun applyLauncherIcon(context: Context, selected: AppIconOption): Result<Unit> = runCatching {
        val pm = context.packageManager
        val targetComponent = ComponentName(context.packageName, selected.aliasClassName)
        pm.setComponentEnabledSetting(
            targetComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        AppIconOption.entries
            .filter { it != selected }
            .forEach { other ->
                val comp = ComponentName(context.packageName, other.aliasClassName)
                pm.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
    }

    /**
     * Pins a custom home-screen shortcut using any user-chosen gallery photo as the App icon.
     */
    fun pinCustomImageShortcut(
        context: Context,
        label: String,
        iconBitmap: Bitmap,
    ): Result<Boolean> = runCatching {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return@runCatching false
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
        }
        val shortcut = ShortcutInfoCompat.Builder(
            context,
            "custom_logo_${System.currentTimeMillis()}",
        )
            .setShortLabel(label.ifBlank { "Moonswell" })
            .setIcon(IconCompat.createWithAdaptiveBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
