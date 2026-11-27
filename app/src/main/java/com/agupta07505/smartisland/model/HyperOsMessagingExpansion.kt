/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.model

/** Capsule mode expands a newly arrived chat only while another notification is already waiting. */
internal fun shouldHyperOsMessagingNotificationExpand(
    hyperOsEnabled: Boolean,
    isNotification: Boolean,
    isMessaging: Boolean,
    isInitialSync: Boolean,
    isRepost: Boolean,
    contentChanged: Boolean,
    expansionMode: String,
    hasOtherPendingNotification: Boolean,
    appMayExpand: Boolean
): Boolean = hyperOsEnabled && isNotification && isMessaging && !isInitialSync && !isRepost && contentChanged &&
    (expansionMode == "regular" || hasOtherPendingNotification) && appMayExpand
