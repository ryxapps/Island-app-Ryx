/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class NotificationHistoryMediaPersistenceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun migrationV4ToV5_preservesExistingRowsAndAddsMediaStorage() {
        val name = dbName("migration-v4")
        val image = byteArrayOf(1, 3, 5, 7)
        createVersion4Database(name, image)
        val db = NotificationHistoryDbHelper(context, name)
        try {
            val page = db.getPage("", null, null, null, 10)
            assertEquals(1, page.size)
            assertEquals("legacy-v4", page.single().notificationKey)
            assertArrayEquals(image, page.single().imageThumbnail)
            assertNull(page.single().mediaAttachment)

            val row = page.single()
            val payload = byteArrayOf(9, 8, 7, 6)
            assertTrue(db.insertEntry(row.copy(mediaAttachment = payload, mediaMimeType = "video/mp4", mediaKind = "video")) > 0)
            assertArrayEquals(payload, db.getMediaAttachment(row.id)?.bytes)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun sqliteV4ExportAndRestore_preservesFullAudioVideoAttachments() {
        val sourceName = dbName("media-export-source")
        val targetName = dbName("media-export-target")
        val source = NotificationHistoryDbHelper(context, sourceName)
        val target = NotificationHistoryDbHelper(context, targetName)
        try {
            val payload = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }
            val entry = mediaEntry("media-row", payload, "video/mp4", "video")
            assertTrue(source.insertEntry(entry) > 0)
            val output = ByteArrayOutputStream()
            assertEquals(1, source.exportSqliteBackup(output, 10))
            val backup = output.toByteArray()
            assertEquals(1, source.inspectSqliteBackup(ByteArrayInputStream(backup)))
            assertEquals("4", readBackupVersion(backup))

            val restored = target.replaceSqliteBackup(ByteArrayInputStream(backup))
            assertNotNull(restored)
            assertEquals(1, restored?.importedCount)
            val restoredRow = target.getPage("", null, null, null, 1).single()
            assertEquals("video", restoredRow.mediaKind)
            assertEquals("video/mp4", restoredRow.mediaMimeType)
            assertArrayEquals(payload, target.getMediaAttachment(restoredRow.id)?.bytes)
        } finally {
            source.close()
            target.close()
            context.deleteDatabase(sourceName)
            context.deleteDatabase(targetName)
        }
    }

    @Test
    fun mergingDuplicateRow_enrichesMissingAttachmentWithoutAddingAnotherRow() {
        val sourceName = dbName("media-merge-source")
        val targetName = dbName("media-merge-target")
        val source = NotificationHistoryDbHelper(context, sourceName)
        val target = NotificationHistoryDbHelper(context, targetName)
        try {
            val key = "same-notification"
            val packageName = "example.chat"
            val timestamp = 1_800_000_000_007L
            val payload = "audio attachment bytes".toByteArray()
            val common = NotificationHistoryEntry(
                notificationKey = key,
                packageName = packageName,
                appName = "Chat",
                title = "Message",
                text = "Audio",
                postTimeMillis = timestamp
            )
            assertTrue(target.insertEntry(common) > 0)
            assertTrue(source.insertEntry(common.copy(mediaAttachment = payload, mediaMimeType = "audio/ogg", mediaKind = "audio")) > 0)
            val output = ByteArrayOutputStream()
            source.exportSqliteBackup(output, 10)

            val result = target.mergeSqliteBackup(ByteArrayInputStream(output.toByteArray()))
            assertNotNull(result)
            assertEquals(0, result?.importedCount)
            assertEquals(1, result?.duplicatesSkipped)
            assertEquals(1, target.countEntries())
            val row = target.getPage("", null, null, null, 10).single()
            assertArrayEquals(payload, target.getMediaAttachment(row.id)?.bytes)
            assertEquals("audio/ogg", target.getMediaAttachment(row.id)?.mimeType)

            // A later backup must not overwrite an already-present local attachment for the same event.
            val alternatePayload = "different audio attachment".toByteArray()
            assertTrue(source.insertEntry(common.copy(mediaAttachment = alternatePayload, mediaMimeType = "audio/ogg", mediaKind = "audio")) > 0)
            val secondOutput = ByteArrayOutputStream()
            source.exportSqliteBackup(secondOutput, 10)
            assertNotNull(target.mergeSqliteBackup(ByteArrayInputStream(secondOutput.toByteArray())))
            assertArrayEquals(payload, target.getMediaAttachment(row.id)?.bytes)

            val thumbnail = byteArrayOf(2, 4, 6)
            assertNotNull(target.mergeEntries(listOf(common.copy(imageThumbnail = thumbnail))))
            assertArrayEquals(thumbnail, target.getPage("", null, null, null, 10).single().imageThumbnail)
            assertArrayEquals(payload, target.getMediaAttachment(row.id)?.bytes)
        } finally {
            source.close()
            target.close()
            context.deleteDatabase(sourceName)
            context.deleteDatabase(targetName)
        }
    }

    @Test
    fun paginatedRowsDoNotLoadLargeMediaBlobUntilExplicitRequest() {
        val name = dbName("media-page-lazy")
        val db = NotificationHistoryDbHelper(context, name)
        try {
            val payload = ByteArray(3 * 1024 * 1024) { (it % 239).toByte() }
            assertTrue(db.insertEntry(mediaEntry("large-video", payload, "video/mp4", "video")) > 0)

            val pageRow = db.getPage("", null, null, null, 1).single()
            assertEquals("video", pageRow.mediaKind)
            assertEquals("video/mp4", pageRow.mediaMimeType)
            assertNull(pageRow.mediaAttachment)
            val streamed = ByteArrayOutputStream()
            val info = db.copyMediaAttachmentTo(pageRow.id, streamed)
            assertNotNull(info)
            assertEquals(payload.size.toLong(), info?.sizeBytes)
            assertArrayEquals(payload, streamed.toByteArray())
            val fetched = db.getMediaAttachment(pageRow.id)
            assertNotNull(fetched)
            assertArrayEquals(payload, fetched?.bytes)
            assertFalse(pageRow.mediaAttachment === payload)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun restoreRejectsOversizedAttachmentWithoutChangingCurrentHistory() {
        val sourceName = dbName("oversized-media-source")
        val targetName = dbName("oversized-media-target")
        val source = NotificationHistoryDbHelper(context, sourceName)
        val target = NotificationHistoryDbHelper(context, targetName)
        try {
            assertTrue(source.insertEntry(mediaEntry("oversized", byteArrayOf(1, 2), "video/mp4", "video")) > 0)
            val valid = ByteArrayOutputStream().also { source.exportSqliteBackup(it, 10) }.toByteArray()
            val oversized = mutateBackup(valid, "UPDATE notification_history SET media_attachment = zeroblob(16777217)")

            assertNull(target.inspectSqliteBackup(ByteArrayInputStream(oversized)))
            assertNull(target.mergeSqliteBackup(ByteArrayInputStream(oversized)))
            assertEquals(0, target.countEntries())
        } finally {
            source.close()
            target.close()
            context.deleteDatabase(sourceName)
            context.deleteDatabase(targetName)
        }
    }

    private fun mediaEntry(key: String, bytes: ByteArray, mime: String, kind: String) = NotificationHistoryEntry(
        notificationKey = key,
        packageName = "example.chat",
        appName = "Chat",
        title = key,
        text = "attachment",
        postTimeMillis = 1_800_000_000_000L,
        mediaAttachment = bytes,
        mediaMimeType = mime,
        mediaKind = kind
    )

    private fun createVersion4Database(name: String, image: ByteArray) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """CREATE TABLE notification_history (
                    _id INTEGER PRIMARY KEY AUTOINCREMENT,
                    notification_key TEXT NOT NULL, package_name TEXT NOT NULL, app_name TEXT NOT NULL,
                    title TEXT, text TEXT, sub_text TEXT, post_time INTEGER NOT NULL, category TEXT,
                    channel_id TEXT, mode TEXT NOT NULL, actions_json TEXT, was_opened INTEGER DEFAULT 0,
                    was_dismissed INTEGER DEFAULT 0, was_silent INTEGER DEFAULT 0, has_vibration INTEGER DEFAULT 0,
                    image_thumbnail BLOB
                )""".trimIndent()
            )
            db.execSQL("CREATE INDEX idx_notif_post_time ON notification_history (post_time DESC)")
            db.execSQL("CREATE INDEX idx_notif_pkg ON notification_history (package_name)")
            db.execSQL("CREATE UNIQUE INDEX idx_notif_key_post_time ON notification_history (notification_key, post_time)")
            db.insertOrThrow(
                "notification_history",
                null,
                ContentValues().apply {
                    put("notification_key", "legacy-v4")
                    put("package_name", "example.legacy")
                    put("app_name", "Legacy")
                    put("title", "Old row")
                    put("text", "kept")
                    put("post_time", 1_800_000_000_009L)
                    put("mode", "Notification")
                    put("image_thumbnail", image)
                }
            )
            db.version = 4
        }
    }

    private fun readBackupVersion(bytes: ByteArray): String {
        val file = File.createTempFile("history-v4-", ".db", context.cacheDir)
        return try {
            file.writeBytes(bytes)
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT value FROM ryx_backup_metadata WHERE name = 'version'", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun mutateBackup(bytes: ByteArray, sql: String): ByteArray {
        val file = File.createTempFile("history-mutated-", ".db", context.cacheDir)
        return try {
            file.writeBytes(bytes)
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL(sql) }
            file.readBytes()
        } finally {
            file.delete()
        }
    }

    private fun dbName(prefix: String) = "$prefix-${System.nanoTime()}.db"
}
