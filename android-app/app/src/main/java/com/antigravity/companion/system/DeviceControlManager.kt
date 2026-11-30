package com.antigravity.companion.system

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

    fun launchApp(context: Context, target: String): Result<String> = runCatching {
        val clean = target.trim()
        require(clean.isNotBlank()) { "请提供要打开的应用名称或包名" }
        val pm = context.packageManager

        // 1. Direct package name match
        pm.getLaunchIntentForPackage(clean)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            val appLabel = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(clean, 0)).toString()
            }.getOrDefault(clean)
            return@runCatching "已打开应用：$appLabel ($clean)"
        }

        // 2. Fuzzy match installed launcher apps (including common bilingual aliases)
        val apps = queryLauncherApps(context)
        val q = clean.lowercase()
        val aliases = COMMON_APP_ALIASES[q].orEmpty().map { it.lowercase() }
        val allTerms = listOf(q) + aliases

        val matched = apps.firstOrNull { (label, pkg) ->
            allTerms.any { t -> label.equals(t, ignoreCase = true) || pkg.equals(t, ignoreCase = true) }
        } ?: apps.firstOrNull { (label, pkg) ->
            allTerms.any { t -> label.lowercase().startsWith(t) || pkg.lowercase().contains(t) }
        } ?: apps.firstOrNull { (label, pkg) ->
            allTerms.any { t -> label.lowercase().contains(t) || pkg.lowercase().contains(t) }
        } ?: error("未在已安装应用中找到「$clean」，可先调用 device_list_apps 查看可用应用。")

        val launchIntent = pm.getLaunchIntentForPackage(matched.second)
            ?: error("应用 ${matched.first} (${matched.second}) 无法直接启动")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        "已打开应用：${matched.first} (${matched.second})"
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
