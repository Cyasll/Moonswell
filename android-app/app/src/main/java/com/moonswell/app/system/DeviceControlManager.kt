package com.moonswell.app.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.moonswell.app.R
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Sanctioned Android 11–15 on-device capability controller governed under Moonswell Core MCP:
 * - Flashlight toggle via CameraManager.setTorchMode (no CAMERA runtime permission required)
 * - Device telemetry status (battery, network transport, volume, OS & permission readiness)
 * - Launcher app discovery & launch using compliant ACTION_MAIN/CATEGORY_LAUNCHER queries
 * - Native Android Settings.Panel floating overlays for Wi-Fi / Internet / Volume / Bluetooth
 */
object DeviceControlManager {

    private val json = Json { prettyPrint = false }

    @Volatile
    private var lastKnownTorchOn: Boolean = false

    private val COMMON_APP_ALIASES: Map<String, List<String>> = mapOf(
        "微信" to listOf("wechat", "com.tencent.mm"),
        "wechat" to listOf("微信", "com.tencent.mm"),
        "支付宝" to listOf("alipay", "com.eg.android.AlipayGphone"),
        "alipay" to listOf("支付宝", "com.eg.android.AlipayGphone"),
        "qq" to listOf("com.tencent.mobileqq"),
        "淘宝" to listOf("taobao", "com.taobao.taobao"),
        "抖音" to listOf("douyin", "com.ss.android.ugc.aweme"),
        "哔哩哔哩" to listOf("bilibili", "b站", "tv.danmaku.bili"),
        "b站" to listOf("bilibili", "哔哩哔哩", "tv.danmaku.bili"),
        "高德地图" to listOf("amap", "高德", "com.autonavi.minimap"),
        "高德" to listOf("amap", "高德地图", "com.autonavi.minimap"),
        "小红书" to listOf("xiaohongshu", "rednote", "com.xingin.xhs"),
        "相机" to listOf("camera"),
        "相册" to listOf("gallery", "photos", "图库"),
        "图库" to listOf("gallery", "photos", "相册"),
        "设置" to listOf("settings", "com.android.settings"),
        "浏览器" to listOf("chrome", "browser", "edge"),
        "日历" to listOf("calendar"),
        "时钟" to listOf("clock", "闹钟"),
        "计算器" to listOf("calculator"),
        "音乐" to listOf("music", "spotify", "网易云", "qq音乐"),
    )

    fun setFlashlight(context: Context, enabled: Boolean): Result<String> = runCatching {
        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: error("设备不支持 CameraManager")
        val cameraId = findFlashCameraId(camMgr)
            ?: error("未检测到可用闪光灯硬件")
        camMgr.setTorchMode(cameraId, enabled)
        lastKnownTorchOn = enabled
        if (enabled) "已开启手机手电筒。" else "已关闭手机手电筒。"
    }

    fun getDeviceStatus(context: Context): Result<String> = runCatching {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val networkType = when {
            caps == null -> "离线"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "蜂窝移动网络"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
            else -> "已联网"
        }

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = audio?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (it.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
        } ?: -1
        val ringVol = audio?.let {
            val max = it.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
            (it.getStreamVolume(AudioManager.STREAM_RING) * 100) / max
        } ?: -1

        val obj = buildJsonObject {
            put("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            put("android_version", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            put("battery_percent", batteryPct)
            put("charging", isCharging)
            put("network", networkType)
            put("media_volume_percent", mediaVol)
            put("ring_volume_percent", ringVol)
            put("flashlight_on", lastKnownTorchOn)
            put("notification_permission", AppNotificationManager.hasNotificationPermission(context))
            put("gallery_permission", DeviceGalleryManager.hasGalleryPermission(context))
            put("termux_installed", isPackageInstalled(context, "com.termux"))
        }
        json.encodeToString(obj)
    }

    fun listInstalledApps(
        context: Context,
        query: String? = null,
        limit: Int = 30,
    ): Result<String> = runCatching {
        val apps = queryLauncherApps(context)
        val q = query?.trim()?.lowercase().orEmpty()
        val expandedTerms = buildSet {
            if (q.isNotEmpty()) {
                add(q)
                COMMON_APP_ALIASES[q]?.forEach { add(it.lowercase()) }
            }
        }
        val filtered = if (expandedTerms.isEmpty()) {
            apps
        } else {
            apps.filter { (label, pkg) ->
                val lLow = label.lowercase()
                val pLow = pkg.lowercase()
                expandedTerms.any { term -> lLow.contains(term) || pLow.contains(term) }
            }
        }
        val capped = filtered.take(limit.coerceIn(1, 80))
        val payload = buildJsonObject {
            put("total_matched", filtered.size)
            put("returned", capped.size)
            put(
                "apps",
                buildJsonArray {
                    capped.forEach { (label, pkg) ->
                        add(
                            buildJsonObject {
                                put("app_name", label)
                                put("package_name", pkg)
                            },
                        )
                    }
                },
            )
        }
        json.encodeToString(payload)
    }

    /** Resolve the displayed request once. Never pick the first of multiple launcher matches. */
    internal fun uniquePackage(request: String, apps: List<Pair<String, String>>): String? {
        val query = request.trim().lowercase()
        if (query.isBlank()) return null
        val choices = apps.distinctBy { it.second }
        val exact = choices.filter { it.second.equals(query, ignoreCase = true) }
        if (exact.isNotEmpty()) return exact.singleOrNull()?.second
        val named = choices.filter { it.first.equals(query, ignoreCase = true) }
        if (named.isNotEmpty()) return named.singleOrNull()?.second
        val aliases = COMMON_APP_ALIASES[query].orEmpty()
        val known = choices.filter { (label, pkg) ->
            aliases.any { label.equals(it, true) || pkg.equals(it, true) }
        }
        if (known.isNotEmpty()) return known.singleOrNull()?.second
        if (query.length < 2) return null
        return choices.singleOrNull { (label, pkg) -> label.contains(query, true) || pkg.contains(query, true) }?.second
    }

    internal fun resolveLaunchPackage(context: Context, target: String): String? = runCatching {
        val clean = target.trim()
        if (clean.isEmpty()) return null
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(clean)?.component?.packageName == clean) return clean
        uniquePackage(clean, queryLauncherApps(context))
    }.getOrNull()

    internal fun appLabel(context: Context, pkg: String): String {
        val pm = context.packageManager
        return runCatching {
            reviewLine(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString())
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
    }

    /** Labels and model-supplied targets must not introduce extra rows or change the text direction. */
    internal fun reviewLine(value: String, limit: Int = 64): String {
        val line = value.replace(Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]+"), " ").trim()
        if (line.length <= limit) return line
        var end = limit - 1
        if (end > 0 && line[end - 1].isHighSurrogate()) end--
        return line.take(end).trimEnd() + "…"
    }

    internal fun launchApp(context: Context, pkg: String, authorized: () -> Boolean): Result<String> = runCatching {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(pkg)
        check(intent != null && intent.component?.packageName == pkg) { context.taskResources.getString(R.string.launch_unresolved) }
        val label = appLabel(context, pkg)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        check(authorized()) { context.taskResources.getString(R.string.task_blocked) }
        context.startActivity(intent)
        context.taskResources.getString(R.string.launch_requested, label, pkg)
    }

    fun openConnectivityPanel(context: Context, panel: String): Result<String> = runCatching {
        val key = panel.trim().lowercase()
        val (primaryAction, fallbackAction, label) = when (key) {
            "wifi", "wlan" -> Triple(
                Settings.Panel.ACTION_WIFI,
                Settings.ACTION_WIFI_SETTINGS,
                "Wi-Fi 快捷面板",
            )
            "volume", "sound", "audio" -> Triple(
                Settings.Panel.ACTION_VOLUME,
                Settings.ACTION_SOUND_SETTINGS,
                "音量快捷面板",
            )
            "bluetooth", "bt" -> Triple(
                Settings.ACTION_BLUETOOTH_SETTINGS,
                Settings.ACTION_SETTINGS,
                "蓝牙设置页面",
            )
            "nfc" -> Triple(
                Settings.Panel.ACTION_NFC,
                Settings.ACTION_NFC_SETTINGS,
                "NFC 快捷面板",
            )
            "display", "brightness" -> Triple(
                Settings.ACTION_DISPLAY_SETTINGS,
                Settings.ACTION_SETTINGS,
                "显示与亮度设置",
            )
            else -> Triple(
                Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
                Settings.ACTION_WIRELESS_SETTINGS,
                "网络与 Wi-Fi 快捷面板",
            )
        }

        val launched = runCatching {
            context.startActivity(Intent(primaryAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrElse {
            context.startActivity(Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }
        check(launched) { "无法调起系统面板" }
        "已调起 Android 系统「$label」（Android 10–15 禁止第三方静默修改无线开关，请直接在浮窗中切换）。"
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    private fun findFlashCameraId(camMgr: CameraManager): String? {
        var fallback: String? = null
        for (id in camMgr.cameraIdList) {
            val chars = runCatching { camMgr.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            if (!hasFlash) continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_BACK) return id
            if (fallback == null) fallback = id
        }
        return fallback
    }

    private fun queryLauncherApps(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val dedup = LinkedHashMap<String, String>()
        resolved.forEach { info ->
            val pkg = info.activityInfo?.packageName ?: return@forEach
            if (pkg == context.packageName) return@forEach
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
            if (pkg !in dedup) {
                dedup[pkg] = label
            }
        }
        return dedup.entries
            .map { (pkg, label) -> label to pkg }
            .sortedBy { it.first.lowercase() }
    }
}
