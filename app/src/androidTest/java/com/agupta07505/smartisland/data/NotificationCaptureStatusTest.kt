/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationCaptureStatusTest {
    @Test
    fun connectionStateCanRecoverAndLastObservedEventSurvivesDisconnect() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("notification_capture_status", 0)
        val hadPreviousEvent = preferences.contains("last_event_at_ms")
        val previousEvent = preferences.getLong("last_event_at_ms", 0L)
        val timestamp = System.currentTimeMillis()

        try {
            NotificationCaptureStatus.onListenerConnected(context)
            assertTrue(NotificationCaptureStatus.status.value.listenerConnected)

            NotificationCaptureStatus.onNotificationObserved(context, timestamp)
            NotificationCaptureStatus.onListenerDisconnected()
            assertFalse(NotificationCaptureStatus.status.value.listenerConnected)
            assertEquals(timestamp, NotificationCaptureStatus.status.value.lastEventAtMillis)

            NotificationCaptureStatus.onListenerConnected(context)
            assertTrue(NotificationCaptureStatus.status.value.listenerConnected)
            assertEquals(timestamp, NotificationCaptureStatus.status.value.lastEventAtMillis)
        } finally {
            NotificationCaptureStatus.onListenerDisconnected()
            preferences.edit().apply {
                if (hadPreviousEvent) putLong("last_event_at_ms", previousEvent)
                else remove("last_event_at_ms")
            }.commit()
        }
    }
}
