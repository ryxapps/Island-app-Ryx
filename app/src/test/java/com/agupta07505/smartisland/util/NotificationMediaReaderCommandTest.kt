package com.agupta07505.smartisland.util

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationMediaReaderCommandTest {
    @Test
    fun contentReadUsesTheNotificationAndroidUser() {
        assertEquals(
            "content read --user 10 --uri 'content://com.whatsapp.provider.media/item/42'",
            buildContentUriReadCommand("content://com.whatsapp.provider.media/item/42", 10)
        )
    }

    @Test
    fun contentReadQuotesUriAndClampsInvalidUserIds() {
        assertEquals(
            "content read --user 0 --uri 'content://provider/item/it'\\''s/42'",
            buildContentUriReadCommand("content://provider/item/it's/42", -1)
        )
    }
}
