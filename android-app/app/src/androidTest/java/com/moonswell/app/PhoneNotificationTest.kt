package com.moonswell.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Notification
import android.view.accessibility.AccessibilityManager
import android.app.NotificationManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moonswell.app.system.AppNotificationManager
import com.moonswell.app.system.taskResources
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneNotificationTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun installedServiceCapabilitiesMatchThePhoneUseMode() {
        val service = app.getSystemService(AccessibilityManager::class.java)
            .installedAccessibilityServiceList.single { it.resolveInfo.serviceInfo.packageName == app.packageName }
        val automatic = Build.VERSION.SDK_INT >= 34
        fun has(capability: Int) = service.capabilities and capability != 0
        // The active package and window ID are still required to return control to the correct app.
        assertTrue(has(AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT))
        assertEquals(automatic, has(AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES))
        assertEquals(automatic, has(AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT))
        assertEquals(automatic, service.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS != 0)
        if (Build.VERSION.SDK_INT >= 31) assertFalse(service.isAccessibilityTool)
    }

    @Test fun userSupervisedPhoneOnlyWithSystemFallbackAndStop() {
        fun ongoing(id: String?, phone: Boolean = false) =
            AppNotificationManager.buildBackgroundProgressNotification(app, "Running", id, phone)
        val chat = ongoing("turn")
        val phone = ongoing("turn", phone = true)
        val inactive = ongoing(null)
        for (event in listOf(chat, phone)) {
            assertTrue(event.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertEquals(Notification.VISIBILITY_PRIVATE, event.visibility)
            assertEquals(app.taskResources.getString(R.string.chat_stop), event.actions.single().title.toString())
            val title = if (event === phone) R.string.phone_live_title else R.string.notif_bg_running_title
            assertEquals(app.taskResources.getString(title), event.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertNotNull(event.contentIntent)
        }
        assertTrue(inactive.actions.isNullOrEmpty())
        assertNotEquals(chat.actions.single().actionIntent, ongoing("other").actions.single().actionIntent)
        if (Build.VERSION.SDK_INT >= 36) {
            assertFalse(chat.extras.getBoolean(AppNotificationManager.REQUEST_PROMOTION))
            assertFalse(inactive.extras.getBoolean(AppNotificationManager.REQUEST_PROMOTION))
            val candidate = AppNotificationManager.requestPhoneUpdate(app, chat)
            assertTrue(candidate.extras.getBoolean(AppNotificationManager.REQUEST_PROMOTION))
            assertTrue(candidate.hasPromotableCharacteristics())
            assertFalse(chat.extras.getBoolean(AppNotificationManager.REQUEST_PROMOTION))
            val manager = app.getSystemService(NotificationManager::class.java)
            val eligible = manager.canPostPromotedNotifications() &&
                AppNotificationManager.hasNotificationPermission(app) &&
                manager.getNotificationChannel(phone.channelId).importance >= NotificationManager.IMPORTANCE_LOW
            assertEquals(eligible, phone.extras.getBoolean(AppNotificationManager.REQUEST_PROMOTION))
        }
    }
}
