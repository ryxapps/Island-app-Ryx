/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperOsMessagingExpansionTest {
    @Test
    fun capsuleModeExpandsOnlyWhenAnotherNotificationIsWaiting() {
        assertFalse(shouldExpand(mode = "capsule", pending = false))
        assertTrue(shouldExpand(mode = "capsule", pending = true))
        assertTrue(shouldExpand(mode = "regular", pending = false))
    }

    @Test
    fun syncRepostsUnchangedContentAndDisabledAppRulesNeverExpand() {
        assertFalse(shouldExpand(isInitial = true))
        assertFalse(shouldExpand(isRepost = true))
        assertFalse(shouldExpand(changed = false))
        assertFalse(shouldExpand(appAllowed = false))
        assertFalse(shouldExpand(enabled = false))
        assertFalse(shouldExpand(notification = false))
    }

    private fun shouldExpand(
        mode: String = "capsule",
        pending: Boolean = false,
        isInitial: Boolean = false,
        isRepost: Boolean = false,
        changed: Boolean = true,
        appAllowed: Boolean = true,
        enabled: Boolean = true,
        notification: Boolean = true
    ) = shouldHyperOsMessagingNotificationExpand(
        hyperOsEnabled = enabled,
        isNotification = notification,
        isMessaging = true,
        isInitialSync = isInitial,
        isRepost = isRepost,
        contentChanged = changed,
        expansionMode = mode,
        hasOtherPendingNotification = pending,
        appMayExpand = appAllowed
    )
}
