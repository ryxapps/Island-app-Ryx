package com.agupta07505.smartisland.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationImageMetadataTest {
    @Test
    fun acceptsTheImageAttachedToTheNewestNearbyMessage() {
        val postedAt = 1_000_000_000_000L
        assertTrue(isCurrentNotificationImageMessage(postedAt - 1_000L, postedAt, postedAt + 2_000L, 3))
    }

    @Test
    fun rejectsAnOlderImageStillPresentInTheChatBundle() {
        val postedAt = 1_000_000_000_000L
        assertFalse(isCurrentNotificationImageMessage(postedAt - 60_000L, postedAt, postedAt + 2_000L, 3))
    }

    @Test
    fun doesNotGuessWhenSeveralMessagesHaveNoTimestamps() {
        assertFalse(isCurrentNotificationImageMessage(null, null, 1_000_000L, 4))
        assertTrue(isCurrentNotificationImageMessage(null, null, 1_000_000L, 1))
    }
}
