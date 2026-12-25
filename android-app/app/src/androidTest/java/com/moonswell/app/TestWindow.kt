package com.moonswell.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/** ActivityScenario changes windows several times in one process. On API 32 the
 * active accessibility window can lag behind the window with input focus. */
internal fun Instrumentation.testWindowRoot(): AccessibilityNodeInfo? {
    if (Build.VERSION.SDK_INT >= 33) return uiAutomation.rootInActiveWindow
    val automation = uiAutomation
    val info = automation.serviceInfo
    val flag = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
    // Re-apply the instrumentation service flags to drop stale virtual children
    // between consecutive observations on the legacy accessibility client.
    info.flags = info.flags or flag
    automation.serviceInfo = info
    return automation.windows.firstOrNull {
        it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused
    }?.root?.takeIf { it.packageName == targetContext.packageName }
}
