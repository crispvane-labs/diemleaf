package com.crispvanelabs.diemleaf.core.scheduling

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationActionPolicyTest {

    @Test
    fun stopAlarm_keepsVisualNotificationVisible() {
        assertFalse(
            NotificationActionReceiver.shouldCancelVisualNotification(
                NotificationActionReceiver.ACTION_STOP_ALARM,
            ),
        )
    }

    @Test
    fun completeAndSwipeDismiss_cancelVisualNotification() {
        assertTrue(
            NotificationActionReceiver.shouldCancelVisualNotification(
                NotificationActionReceiver.ACTION_COMPLETE,
            ),
        )
        assertTrue(
            NotificationActionReceiver.shouldCancelVisualNotification(
                NotificationActionReceiver.ACTION_DISMISS_ALARM,
            ),
        )
        assertTrue(
            NotificationActionReceiver.shouldCancelVisualNotification(
                NotificationActionReceiver.ACTION_SNOOZE_15M,
            ),
        )
        assertTrue(
            NotificationActionReceiver.shouldCancelVisualNotification(
                NotificationActionReceiver.ACTION_SNOOZE_1H,
            ),
        )
    }
}
