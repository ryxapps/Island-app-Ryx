/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationHistoryReliabilityTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun silentAndVibratingEntriesPersist_andRepeatedCallbackDoesNotDuplicate() {
        val databaseName = "history-reliability-${System.nanoTime()}.db"
        var db = NotificationHistoryDbHelper(context, databaseName)
        try {
            val silent = entry(
                key = "qa-silent",
                postTime = BASE_TIME_MILLIS,
                wasSilent = true,
                hasVibration = false
            )
            val vibrating = entry(
                key = "qa-vibrating",
                postTime = BASE_TIME_MILLIS + 1,
                wasSilent = false,
                hasVibration = true
            )

            val silentId = db.insertEntry(silent)
            assertTrue("Initial silent row should insert", silentId > 0L)
            assertEquals("Duplicate listener delivery should reuse the row", silentId, db.insertEntry(silent))
            assertTrue("Vibrating row should insert", db.insertEntry(vibrating) > 0L)
            assertEquals(2, db.countEntries())

            db.close()
            db = NotificationHistoryDbHelper(context, databaseName)

            val entries = db.getPage("", null, null, null, 10).associateBy { it.notificationKey }
            assertEquals(setOf("qa-silent", "qa-vibrating"), entries.keys)
            assertTrue(entries.getValue("qa-silent").wasSilent)
            assertEquals(false, entries.getValue("qa-silent").hasVibration)
            assertEquals(false, entries.getValue("qa-vibrating").wasSilent)
            assertTrue(entries.getValue("qa-vibrating").hasVibration)
            assertEquals("Database reopen must not prune history", 2, db.countEntries())
        } finally {
            db.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun entry(
        key: String,
        postTime: Long,
        wasSilent: Boolean,
        hasVibration: Boolean
    ) = NotificationHistoryEntry(
        notificationKey = key,
        packageName = "example.qa.notifier",
        appName = "QA Notifier",
        title = key,
        text = "synthetic test notification",
        postTimeMillis = postTime,
        wasSilent = wasSilent,
        hasVibration = hasVibration
    )

    private companion object {
        const val BASE_TIME_MILLIS = 1_800_000_000_000L
    }
}
