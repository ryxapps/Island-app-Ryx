/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationListenerCaptureIntegrationTest {
    @Test
    fun realSystemListenerStoresSilentAndVibratingTestNotifications() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val testContext = instrumentation.context
        val automation = instrumentation.uiAutomation
        val db = NotificationHistoryDbHelper(target)
        val marker = "RYX_QA_${System.currentTimeMillis()}"
        val listener = ComponentName(
            target,
            "com.agupta07505.smartisland.service.SmartIslandNotificationListenerService"
        )
        val listenerWasEnabled = Settings.Secure.getString(
            target.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty().split(':').contains(listener.flattenToString())
        val postPermissionWasGranted = testContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        try {
            if (!listenerWasEnabled) {
                runShellCommand(automation, "cmd notification allow_listener ${listener.flattenToString()}")
            }
            if (!postPermissionWasGranted) {
                automation.grantRuntimePermission(testContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
            }

            sendToTestReceiver(automation, NotificationListenerCaptureIntegrationTest.ACTION_POST, marker)

            val silent = awaitHistoryEntry(db, "$marker silent")
            val vibrating = awaitHistoryEntry(db, "$marker vibrating")
            assertNotNull("The listener should record a notification with a silent channel", silent)
            assertNotNull("The listener should record a notification with a vibrating channel", vibrating)
            assertTrue("The silent channel should be recorded as silent", silent!!.wasSilent)
            assertFalse("The silent channel should not be recorded as vibrating", silent.hasVibration)
            assertFalse("The default-importance vibrating channel should not be silent", vibrating!!.wasSilent)
            assertTrue("The vibrating channel should be recorded as vibrating", vibrating.hasVibration)
        } finally {
            sendToTestReceiver(automation, NotificationListenerCaptureIntegrationTest.ACTION_CANCEL, marker)
            if (!postPermissionWasGranted) {
                automation.revokeRuntimePermission(testContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
            }
            if (!listenerWasEnabled) {
                runShellCommand(automation, "cmd notification disallow_listener ${listener.flattenToString()}")
            }
            db.close()
        }
    }

    private fun awaitHistoryEntry(db: NotificationHistoryDbHelper, title: String): NotificationHistoryEntry? {
        val deadline = System.currentTimeMillis() + 15_000L
        while (System.currentTimeMillis() < deadline) {
            db.getPage(title, null, null, null, 10).firstOrNull { it.title == title }?.let { return it }
            Thread.sleep(250L)
        }
        return null
    }

    private fun runShellCommand(
        automation: android.app.UiAutomation,
        command: String
    ) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { input ->
            input.readBytes()
        }
    }

    private fun sendToTestReceiver(
        automation: android.app.UiAutomation,
        action: String,
        marker: String
    ) {
        val command = "am broadcast -n " +
            "com.dav.isla.test/com.agupta07505.smartisland.data.QaNotificationReceiver " +
            "-a $action --es ${QaNotificationReceiver.EXTRA_MARKER} $marker"
        runShellCommand(automation, command)
    }

    private companion object {
        const val ACTION_POST = "com.dav.isla.test.action.POST_QA_NOTIFICATIONS"
        const val ACTION_CANCEL = "com.dav.isla.test.action.CANCEL_QA_NOTIFICATIONS"
    }
}
