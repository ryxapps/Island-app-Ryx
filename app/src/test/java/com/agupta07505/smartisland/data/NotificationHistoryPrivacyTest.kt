/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHistoryPrivacyTest {
    @Test
    fun exclusionsStopFutureRowsWithoutAffectingOtherApps() {
        val excluded = setOf("com.private.mail")

        assertFalse(shouldSaveNotificationHistoryEntry("com.private.mail", "com.dav.isla", excluded))
        assertFalse(shouldSaveNotificationHistoryEntry("com.dav.isla", "com.dav.isla", excluded))
        assertFalse(shouldSaveNotificationHistoryEntry("", "com.dav.isla", excluded))
        assertTrue(shouldSaveNotificationHistoryEntry("com.chat", "com.dav.isla", excluded))
    }
}
