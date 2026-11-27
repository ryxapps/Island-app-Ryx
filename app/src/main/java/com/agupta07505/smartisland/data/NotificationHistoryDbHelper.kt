/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.storage.StorageManager
import com.agupta07505.smartisland.util.runCatchingLogged
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class NotificationHistoryDbHelper(context: Context, databaseName: String = DATABASE_NAME) : SQLiteOpenHelper(
    context,
    databaseName,
    null,
    DATABASE_VERSION
) {
    private val appContext = context.applicationContext

    companion object {
        private const val TAG = "NotificationHistoryDb"
        private const val DATABASE_NAME = "smart_island_notification_history.db"
        private const val DATABASE_VERSION = 5
        private const val BACKUP_TABLE = "ryx_backup_metadata"
        private const val BACKUP_FORMAT = "ryx-isla-notification-history-sqlite"
        private const val BACKUP_VERSION = 4

        const val TABLE_HISTORY = "notification_history"
        const val COL_ID = "_id"
        const val COL_NOTIF_KEY = "notification_key"
        const val COL_PACKAGE = "package_name"
        const val COL_APP_NAME = "app_name"
        const val COL_TITLE = "title"
        const val COL_TEXT = "text"
        const val COL_SUB_TEXT = "sub_text"
        const val COL_POST_TIME = "post_time"
        const val COL_CATEGORY = "category"
        const val COL_CHANNEL_ID = "channel_id"
        const val COL_MODE = "mode"
        const val COL_ACTIONS_JSON = "actions_json"
        const val COL_WAS_OPENED = "was_opened"
        const val COL_WAS_DISMISSED = "was_dismissed"
        const val COL_WAS_SILENT = "was_silent"
        const val COL_HAS_VIBRATION = "has_vibration"
        const val COL_IMAGE_THUMBNAIL = "image_thumbnail"
        const val COL_MEDIA_ATTACHMENT = "media_attachment"
        const val COL_MEDIA_MIME_TYPE = "media_mime_type"
        const val COL_MEDIA_KIND = "media_kind"
        private const val MAX_MEDIA_ATTACHMENT_BYTES = 16 * 1024 * 1024L
        private const val MAX_SQLITE_BACKUP_BYTES = 2L * 1024 * 1024 * 1024
        private const val SQLITE_BACKUP_FREE_SPACE_RESERVE_BYTES = 64L * 1024 * 1024
        private const val MAX_IMAGE_THUMBNAIL_BYTES = 48 * 1024L
        private const val MEDIA_BLOB_READ_CHUNK_BYTES = 512 * 1024
        private val HISTORY_LIST_COLUMNS = arrayOf(
            COL_ID, COL_NOTIF_KEY, COL_PACKAGE, COL_APP_NAME, COL_TITLE, COL_TEXT, COL_SUB_TEXT,
            COL_POST_TIME, COL_CATEGORY, COL_CHANNEL_ID, COL_MODE, COL_ACTIONS_JSON, COL_WAS_OPENED,
            COL_WAS_DISMISSED, COL_WAS_SILENT, COL_HAS_VIBRATION, COL_IMAGE_THUMBNAIL,
            COL_MEDIA_MIME_TYPE, COL_MEDIA_KIND
        )
    }

    override fun onCreate(db: SQLiteDatabase) {
        createHistorySchema(db)
    }

    private fun createHistorySchema(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_HISTORY (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_NOTIF_KEY TEXT NOT NULL,
                $COL_PACKAGE TEXT NOT NULL,
                $COL_APP_NAME TEXT NOT NULL,
                $COL_TITLE TEXT,
                $COL_TEXT TEXT,
                $COL_SUB_TEXT TEXT,
                $COL_POST_TIME INTEGER NOT NULL,
                $COL_CATEGORY TEXT,
                $COL_CHANNEL_ID TEXT,
                $COL_MODE TEXT NOT NULL,
                $COL_ACTIONS_JSON TEXT,
                $COL_WAS_OPENED INTEGER DEFAULT 0,
                $COL_WAS_DISMISSED INTEGER DEFAULT 0,
                $COL_WAS_SILENT INTEGER DEFAULT 0,
                $COL_HAS_VIBRATION INTEGER DEFAULT 0,
                $COL_IMAGE_THUMBNAIL BLOB,
                $COL_MEDIA_ATTACHMENT BLOB,
                $COL_MEDIA_MIME_TYPE TEXT,
                $COL_MEDIA_KIND TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_notif_post_time ON $TABLE_HISTORY ($COL_POST_TIME DESC)")
        db.execSQL("CREATE INDEX idx_notif_pkg ON $TABLE_HISTORY ($COL_PACKAGE)")
        db.execSQL("CREATE UNIQUE INDEX idx_notif_key_post_time ON $TABLE_HISTORY ($COL_NOTIF_KEY, $COL_POST_TIME)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_WAS_SILENT INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_HAS_VIBRATION INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            // The listener may receive the same active notification through both callbacks.
            // Keep the newest saved copy before enforcing one history row per posted instance.
            db.execSQL("DELETE FROM $TABLE_HISTORY WHERE $COL_ID NOT IN (SELECT MAX($COL_ID) FROM $TABLE_HISTORY GROUP BY $COL_NOTIF_KEY, $COL_POST_TIME)")
            db.execSQL("CREATE UNIQUE INDEX idx_notif_key_post_time ON $TABLE_HISTORY ($COL_NOTIF_KEY, $COL_POST_TIME)")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_IMAGE_THUMBNAIL BLOB")
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_ATTACHMENT BLOB")
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_MIME_TYPE TEXT")
            db.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_KIND TEXT")
        }
    }

    fun insertEntry(entry: NotificationHistoryEntry): Long {
        return runCatchingLogged(TAG, "Failed to insert notification history entry") {
            val db = writableDatabase
            val insertedId = db.insertWithOnConflict(
                TABLE_HISTORY,
                null,
                contentValues(entry),
                SQLiteDatabase.CONFLICT_IGNORE
            )
            if (insertedId > 0L) return@runCatchingLogged insertedId

            // The same callback can arrive twice. Reuse its row and enrich it if an image was
            // available on this delivery, without replacing good text or creating a duplicate.
            val existingId = db.query(
                TABLE_HISTORY,
                arrayOf(COL_ID),
                "$COL_NOTIF_KEY = ? AND $COL_POST_TIME = ?",
                arrayOf(entry.notificationKey, entry.postTimeMillis.toString()),
                null,
                null,
                null,
                "1"
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else -1L }
            if (existingId > 0L) enrichMissingMedia(db, "$COL_ID = ?", arrayOf(existingId.toString()), entry)
            existingId
        } ?: -1L
    }

    fun exportSqliteBackup(output: OutputStream, limit: Int): Int {
        val file = File.createTempFile("ryx-history-", ".db", appContext.cacheDir)
        try {
            val backup = SQLiteDatabase.openOrCreateDatabase(file, null)
            val count: Int
            try {
                createHistorySchema(backup)
                backup.execSQL("CREATE TABLE $BACKUP_TABLE (name TEXT PRIMARY KEY, value TEXT NOT NULL)")
                backup.execSQL("INSERT INTO $BACKUP_TABLE (name, value) VALUES ('format', ?)", arrayOf(BACKUP_FORMAT))
                backup.execSQL("INSERT INTO $BACKUP_TABLE (name, value) VALUES ('version', ?)", arrayOf(BACKUP_VERSION.toString()))
                val sourcePath = readableDatabase.path ?: error("History database path is unavailable")
                backup.execSQL("ATTACH DATABASE ? AS history_source", arrayOf(sourcePath))
                backup.beginTransaction()
                try {
                    // SQL-to-SQL copying avoids materializing large BLOB columns in CursorWindow.
                    backup.execSQL(
                        """INSERT INTO main.$TABLE_HISTORY (
                            $COL_ID, $COL_NOTIF_KEY, $COL_PACKAGE, $COL_APP_NAME, $COL_TITLE, $COL_TEXT,
                            $COL_SUB_TEXT, $COL_POST_TIME, $COL_CATEGORY, $COL_CHANNEL_ID, $COL_MODE,
                            $COL_ACTIONS_JSON, $COL_WAS_OPENED, $COL_WAS_DISMISSED, $COL_WAS_SILENT,
                            $COL_HAS_VIBRATION, $COL_IMAGE_THUMBNAIL, $COL_MEDIA_ATTACHMENT, $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND
                        ) SELECT $COL_ID, $COL_NOTIF_KEY, $COL_PACKAGE, $COL_APP_NAME, $COL_TITLE, $COL_TEXT,
                            $COL_SUB_TEXT, $COL_POST_TIME, $COL_CATEGORY, $COL_CHANNEL_ID, $COL_MODE,
                            $COL_ACTIONS_JSON, $COL_WAS_OPENED, $COL_WAS_DISMISSED, $COL_WAS_SILENT,
                            $COL_HAS_VIBRATION, $COL_IMAGE_THUMBNAIL, $COL_MEDIA_ATTACHMENT, $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND
                        FROM history_source.$TABLE_HISTORY
                        ORDER BY $COL_POST_TIME DESC, $COL_ID DESC LIMIT ?""".trimIndent(),
                        arrayOf(limit.coerceIn(0, INotificationHistoryRepository.MAX_SQLITE_BACKUP_ENTRIES).toString())
                    )
                    backup.setTransactionSuccessful()
                } finally {
                    backup.endTransaction()
                    backup.execSQL("DETACH DATABASE history_source")
                }
                count = backup.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                    if (it.moveToFirst()) it.getInt(0) else 0
                }
                backup.execSQL("INSERT INTO $BACKUP_TABLE (name, value) VALUES ('count', ?)", arrayOf(count.toString()))
            } finally {
                backup.close()
            }
            check(file.length() <= MAX_SQLITE_BACKUP_BYTES) {
                "SQLite history backup exceeds the 2 GiB restore limit"
            }
            file.inputStream().buffered().use { it.copyTo(output) }
            return count
        } finally {
            file.delete()
        }
    }

    fun inspectSqliteBackup(input: InputStream): Int? = withValidatedBackup(input) { _, count -> count }

    fun mergeSqliteBackup(input: InputStream): NotificationHistoryRestoreResult? =
        withValidatedBackup(input) { file, count -> applySqliteBackup(file, count, replaceCurrent = false) }

    fun replaceSqliteBackup(input: InputStream): NotificationHistoryRestoreResult? =
        withValidatedBackup(input) { file, count -> applySqliteBackup(file, count, replaceCurrent = true) }

    private fun <T> withValidatedBackup(input: InputStream, action: (File, Int) -> T?): T? {
        val file = File.createTempFile("ryx-history-import-", ".db", appContext.cacheDir)
        try {
            val allocatableBytes = runCatching {
                val storageManager = appContext.getSystemService(StorageManager::class.java)
                storageManager.getAllocatableBytes(storageManager.getUuidForPath(file))
            }.getOrElse { return null }
            file.outputStream().buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > MAX_SQLITE_BACKUP_BYTES ||
                        copied > (allocatableBytes - SQLITE_BACKUP_FREE_SPACE_RESERVE_BYTES).coerceAtLeast(0L)
                    ) return null
                    output.write(buffer, 0, read)
                }
            }
            val validated = validateSqliteBackup(file) ?: return null
            if (validated.version < BACKUP_VERSION && !upgradeSqliteBackup(file)) return null
            return action(file, validated.count)
        } finally {
            file.delete()
        }
    }

    private data class ValidatedBackup(val count: Int, val version: Int)

    private fun validateSqliteBackup(file: File): ValidatedBackup? {
        val backup = try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        } catch (_: Exception) {
            return null
        }
        return try {
            val integrity = backup.rawQuery("PRAGMA integrity_check", null).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            val format = backup.rawQuery("SELECT value FROM $BACKUP_TABLE WHERE name='format'", null).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            val version = backup.rawQuery("SELECT value FROM $BACKUP_TABLE WHERE name='version'", null).use {
                if (it.moveToFirst()) it.getString(0)?.toIntOrNull() else null
            }
            val declaredCount = backup.rawQuery("SELECT value FROM $BACKUP_TABLE WHERE name='count'", null).use {
                if (it.moveToFirst()) it.getString(0)?.toLongOrNull() else null
            }
            // Confirm the core columns exist before attaching the file for a write operation.
            backup.rawQuery(
                "SELECT $COL_NOTIF_KEY, $COL_PACKAGE, $COL_POST_TIME FROM $TABLE_HISTORY LIMIT 0",
                null
            ).use { }
            if (version != null && version >= 3) {
                backup.rawQuery("SELECT $COL_IMAGE_THUMBNAIL FROM $TABLE_HISTORY LIMIT 0", null).use { }
            }
            if (version != null && version >= 4) {
                backup.rawQuery(
                    "SELECT $COL_MEDIA_ATTACHMENT, $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND FROM $TABLE_HISTORY LIMIT 0",
                    null
                ).use { }
            }
            val rows = backup.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                if (it.moveToFirst()) it.getLong(0) else -1L
            }
            val invalidRows = backup.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_HISTORY WHERE $COL_NOTIF_KEY IS NULL OR TRIM($COL_NOTIF_KEY) = '' OR $COL_PACKAGE IS NULL OR TRIM($COL_PACKAGE) = '' OR $COL_APP_NAME IS NULL OR $COL_MODE IS NULL OR $COL_POST_TIME <= 0",
                null
            ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
            val invalidThumbnails = if (version != null && version >= 3) {
                backup.rawQuery(
                    "SELECT COUNT(*) FROM $TABLE_HISTORY WHERE length($COL_IMAGE_THUMBNAIL) > $MAX_IMAGE_THUMBNAIL_BYTES",
                    null
                ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
            } else 0L
            val invalidMedia = if (version != null && version >= 4) {
                backup.rawQuery(
                    """SELECT COUNT(*) FROM $TABLE_HISTORY WHERE
                        ($COL_MEDIA_ATTACHMENT IS NULL AND ($COL_MEDIA_MIME_TYPE IS NOT NULL OR $COL_MEDIA_KIND IS NOT NULL)) OR
                        ($COL_MEDIA_ATTACHMENT IS NOT NULL AND (
                            length($COL_MEDIA_ATTACHMENT) <= 0 OR length($COL_MEDIA_ATTACHMENT) > $MAX_MEDIA_ATTACHMENT_BYTES OR
                            $COL_MEDIA_KIND IS NULL OR $COL_MEDIA_KIND NOT IN ('audio', 'video') OR $COL_MEDIA_MIME_TYPE IS NULL OR
                            ($COL_MEDIA_KIND = 'audio' AND $COL_MEDIA_MIME_TYPE NOT LIKE 'audio/%') OR
                            ($COL_MEDIA_KIND = 'video' AND $COL_MEDIA_MIME_TYPE NOT LIKE 'video/%')
                        ))""".trimIndent(),
                    null
                ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
            } else 0L
            val duplicateRows = if (version != null && version >= 4) {
                backup.rawQuery(
                    "SELECT COUNT(*) FROM (SELECT 1 FROM $TABLE_HISTORY GROUP BY $COL_NOTIF_KEY, $COL_POST_TIME HAVING COUNT(*) > 1)",
                    null
                ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
            } else 0L
            if (integrity != "ok" || format != BACKUP_FORMAT || version == null || version !in 2..BACKUP_VERSION ||
                rows !in 0..INotificationHistoryRepository.MAX_SQLITE_BACKUP_ENTRIES.toLong() ||
                declaredCount != rows || invalidRows != 0L || invalidThumbnails != 0L || invalidMedia != 0L || duplicateRows != 0L
            ) return null
            ValidatedBackup(rows.toInt(), version)
        } catch (_: Exception) {
            null
        } finally {
            backup.close()
        }
    }

    /** Older Ryx SQLite backups are upgraded in their temporary file before merge/replace. */
    private fun upgradeSqliteBackup(file: File): Boolean = runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { backup ->
            val hasThumbnailColumn = backup.rawQuery("PRAGMA table_info($TABLE_HISTORY)", null).use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                var found = false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameColumn) == COL_IMAGE_THUMBNAIL) found = true
                }
                found
            }
            if (!hasThumbnailColumn) {
                backup.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_IMAGE_THUMBNAIL BLOB")
            }
            val presentColumns = backup.rawQuery("PRAGMA table_info($TABLE_HISTORY)", null).use { cursor ->
                val index = cursor.getColumnIndexOrThrow("name")
                buildSet { while (cursor.moveToNext()) add(cursor.getString(index)) }
            }
            if (COL_MEDIA_ATTACHMENT !in presentColumns) backup.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_ATTACHMENT BLOB")
            if (COL_MEDIA_MIME_TYPE !in presentColumns) backup.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_MIME_TYPE TEXT")
            if (COL_MEDIA_KIND !in presentColumns) backup.execSQL("ALTER TABLE $TABLE_HISTORY ADD COLUMN $COL_MEDIA_KIND TEXT")
            backup.execSQL("UPDATE $BACKUP_TABLE SET value = ? WHERE name = 'version'", arrayOf(BACKUP_VERSION.toString()))
        }
        true
    }.getOrDefault(false)

    private fun applySqliteBackup(
        file: File,
        sourceCount: Int,
        replaceCurrent: Boolean
    ): NotificationHistoryRestoreResult? = runCatchingLogged(
        TAG,
        if (replaceCurrent) "Failed to replace notification history from SQLite backup"
        else "Failed to merge notification history from SQLite backup"
    ) {
        val db = writableDatabase
        db.execSQL("ATTACH DATABASE ? AS history_backup", arrayOf(file.absolutePath))
        try {
            db.beginTransaction()
            try {
                if (replaceCurrent) db.delete(TABLE_HISTORY, null, null)
                val countBeforeImport = db.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                    if (it.moveToFirst()) it.getLong(0) else 0L
                }
                db.execSQL(
                    """INSERT OR IGNORE INTO $TABLE_HISTORY (
                        $COL_NOTIF_KEY, $COL_PACKAGE, $COL_APP_NAME, $COL_TITLE, $COL_TEXT,
                        $COL_SUB_TEXT, $COL_POST_TIME, $COL_CATEGORY, $COL_CHANNEL_ID, $COL_MODE,
                        $COL_ACTIONS_JSON, $COL_WAS_OPENED, $COL_WAS_DISMISSED, $COL_WAS_SILENT,
                        $COL_HAS_VIBRATION, $COL_IMAGE_THUMBNAIL, $COL_MEDIA_ATTACHMENT, $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND
                    ) SELECT $COL_NOTIF_KEY, $COL_PACKAGE, $COL_APP_NAME, $COL_TITLE, $COL_TEXT,
                        $COL_SUB_TEXT, $COL_POST_TIME, $COL_CATEGORY, $COL_CHANNEL_ID, $COL_MODE,
                        $COL_ACTIONS_JSON, $COL_WAS_OPENED, $COL_WAS_DISMISSED, $COL_WAS_SILENT,
                        $COL_HAS_VIBRATION, $COL_IMAGE_THUMBNAIL, $COL_MEDIA_ATTACHMENT, $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND
                    FROM history_backup.$TABLE_HISTORY ORDER BY $COL_POST_TIME ASC, $COL_ID ASC""".trimIndent()
                )
                // A duplicate notification may already exist locally without its media payload.
                // Enrich only missing media fields; never replace an attachment already saved.
                db.execSQL(
                    """UPDATE $TABLE_HISTORY SET
                        $COL_IMAGE_THUMBNAIL = COALESCE($COL_IMAGE_THUMBNAIL, (
                            SELECT b.$COL_IMAGE_THUMBNAIL FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME LIMIT 1)),
                        $COL_MEDIA_ATTACHMENT = COALESCE($COL_MEDIA_ATTACHMENT, (
                            SELECT b.$COL_MEDIA_ATTACHMENT FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME LIMIT 1)),
                        $COL_MEDIA_MIME_TYPE = COALESCE($COL_MEDIA_MIME_TYPE, (
                            SELECT b.$COL_MEDIA_MIME_TYPE FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME LIMIT 1)),
                        $COL_MEDIA_KIND = COALESCE($COL_MEDIA_KIND, (
                            SELECT b.$COL_MEDIA_KIND FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME LIMIT 1))
                    WHERE EXISTS (
                        SELECT 1 FROM history_backup.$TABLE_HISTORY b
                        WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME
                    ) AND (
                        ($COL_IMAGE_THUMBNAIL IS NULL AND EXISTS (
                            SELECT 1 FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME
                                AND b.$COL_IMAGE_THUMBNAIL IS NOT NULL)) OR
                        ($COL_MEDIA_ATTACHMENT IS NULL AND EXISTS (
                            SELECT 1 FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME
                                AND b.$COL_MEDIA_ATTACHMENT IS NOT NULL)) OR
                        ($COL_MEDIA_MIME_TYPE IS NULL AND EXISTS (
                            SELECT 1 FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME
                                AND b.$COL_MEDIA_MIME_TYPE IS NOT NULL)) OR
                        ($COL_MEDIA_KIND IS NULL AND EXISTS (
                            SELECT 1 FROM history_backup.$TABLE_HISTORY b
                            WHERE b.$COL_NOTIF_KEY = $TABLE_HISTORY.$COL_NOTIF_KEY AND b.$COL_POST_TIME = $TABLE_HISTORY.$COL_POST_TIME
                                AND b.$COL_MEDIA_KIND IS NOT NULL))
                    )""".trimIndent()
                )
                val countAfterImport = db.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                    if (it.moveToFirst()) it.getLong(0) else countBeforeImport
                }
                db.setTransactionSuccessful()
                val imported = (countAfterImport - countBeforeImport).toInt()
                NotificationHistoryRestoreResult(
                    importedCount = imported,
                    duplicatesSkipped = (sourceCount - imported).coerceAtLeast(0),
                    totalCount = countAfterImport.toInt()
                )
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("DETACH DATABASE history_backup")
        }
    }

    fun mergeEntries(entries: List<NotificationHistoryEntry>): NotificationHistoryRestoreResult? = runCatchingLogged(
        TAG,
        "Failed to merge notification history entries"
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val before = db.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                if (it.moveToFirst()) it.getLong(0) else 0L
            }
            entries.forEach { entry ->
                val inserted = db.insertWithOnConflict(TABLE_HISTORY, null, contentValues(entry), SQLiteDatabase.CONFLICT_IGNORE)
                if (inserted == -1L) enrichMissingMedia(
                    db,
                    "$COL_NOTIF_KEY = ? AND $COL_POST_TIME = ?",
                    arrayOf(entry.notificationKey, entry.postTimeMillis.toString()),
                    entry
                )
            }
            val after = db.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use {
                if (it.moveToFirst()) it.getLong(0) else before
            }
            db.setTransactionSuccessful()
            val imported = (after - before).toInt()
            NotificationHistoryRestoreResult(
                importedCount = imported,
                duplicatesSkipped = (entries.size - imported).coerceAtLeast(0),
                totalCount = after.toInt()
            )
        } finally {
            db.endTransaction()
        }
    }

    fun replaceAll(entries: List<NotificationHistoryEntry>): Boolean = runCatchingLogged(
        TAG, "Failed to replace notification history from backup"
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_HISTORY, null, null)
            entries.take(INotificationHistoryRepository.MAX_BACKUP_ENTRIES).forEach { entry ->
                db.insertOrThrow(TABLE_HISTORY, null, contentValues(entry))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        true
    } ?: false

    private fun contentValues(entry: NotificationHistoryEntry): ContentValues = ContentValues().apply {
        put(COL_NOTIF_KEY, entry.notificationKey)
        put(COL_PACKAGE, entry.packageName)
        put(COL_APP_NAME, entry.appName)
        put(COL_TITLE, entry.title)
        put(COL_TEXT, entry.text)
        put(COL_SUB_TEXT, entry.subText)
        put(COL_POST_TIME, entry.postTimeMillis)
        put(COL_CATEGORY, entry.category)
        put(COL_CHANNEL_ID, entry.channelId)
        put(COL_MODE, entry.mode)
        put(COL_ACTIONS_JSON, JSONArray(entry.actionTitles).toString())
        put(COL_WAS_OPENED, if (entry.wasOpened) 1 else 0)
        put(COL_WAS_DISMISSED, if (entry.wasDismissed) 1 else 0)
        put(COL_WAS_SILENT, if (entry.wasSilent) 1 else 0)
        put(COL_HAS_VIBRATION, if (entry.hasVibration) 1 else 0)
        entry.imageThumbnail?.let { put(COL_IMAGE_THUMBNAIL, it) }
        entry.mediaAttachment?.let { put(COL_MEDIA_ATTACHMENT, it) }
        entry.mediaMimeType?.let { put(COL_MEDIA_MIME_TYPE, it) }
        entry.mediaKind?.let { put(COL_MEDIA_KIND, it) }
    }

    private fun enrichMissingMedia(
        db: SQLiteDatabase,
        selection: String,
        selectionArgs: Array<String>,
        entry: NotificationHistoryEntry
    ) {
        if (entry.imageThumbnail == null && entry.mediaAttachment == null) return
        val incoming = listOf(entry.imageThumbnail, entry.mediaAttachment, entry.mediaMimeType, entry.mediaKind)
        val args = buildList<Any?> {
            addAll(incoming)
            addAll(selectionArgs)
            addAll(incoming)
        }.toTypedArray()
        db.execSQL(
            """UPDATE $TABLE_HISTORY SET
                $COL_IMAGE_THUMBNAIL = COALESCE($COL_IMAGE_THUMBNAIL, ?),
                $COL_MEDIA_ATTACHMENT = COALESCE($COL_MEDIA_ATTACHMENT, ?),
                $COL_MEDIA_MIME_TYPE = COALESCE($COL_MEDIA_MIME_TYPE, ?),
                $COL_MEDIA_KIND = COALESCE($COL_MEDIA_KIND, ?)
                WHERE $selection AND (
                    ($COL_IMAGE_THUMBNAIL IS NULL AND ? IS NOT NULL) OR
                    ($COL_MEDIA_ATTACHMENT IS NULL AND ? IS NOT NULL) OR
                    ($COL_MEDIA_MIME_TYPE IS NULL AND ? IS NOT NULL) OR
                    ($COL_MEDIA_KIND IS NULL AND ? IS NOT NULL)
                )""".trimIndent(),
            args
        )
    }

    fun getAllEntries(limit: Int = INotificationHistoryRepository.MAX_VISIBLE_ENTRIES): List<NotificationHistoryEntry> {
        return runCatchingLogged(TAG, "Failed to fetch notification history") {
            val list = mutableListOf<NotificationHistoryEntry>()
            val cursor = readableDatabase.query(
                TABLE_HISTORY,
                HISTORY_LIST_COLUMNS,
                null,
                null,
                null,
                null,
                "$COL_POST_TIME DESC",
                limit.toString()
            )
            cursor.use { c ->
                while (c.moveToNext()) {
                    list.add(cursorToEntry(c))
                }
            }
            list
        } ?: emptyList()
    }

    fun getPage(
        query: String,
        packageName: String?,
        beforePostTimeMillis: Long?,
        beforeId: Long?,
        limit: Int
    ): List<NotificationHistoryEntry> {
        return runCatchingLogged(TAG, "Failed to fetch a notification history page") {
            val (selection, selectionArgs) = historySelection(query, packageName, beforePostTimeMillis, beforeId)
            val list = mutableListOf<NotificationHistoryEntry>()
            readableDatabase.query(
                TABLE_HISTORY,
                HISTORY_LIST_COLUMNS,
                selection,
                selectionArgs,
                null,
                null,
                "$COL_POST_TIME DESC, $COL_ID DESC",
                limit.coerceAtLeast(1).toString()
            ).use { cursor ->
                while (cursor.moveToNext()) list.add(cursorToEntry(cursor))
            }
            list
        } ?: emptyList()
    }

    fun countEntries(query: String = "", packageName: String? = null): Int {
        return runCatchingLogged(TAG, "Failed to count notification history entries") {
            val (selection, selectionArgs) = historySelection(query, packageName)
            val sql = buildString {
                append("SELECT COUNT(*) FROM $TABLE_HISTORY")
                if (selection != null) append(" WHERE $selection")
            }
            readableDatabase.rawQuery(sql, selectionArgs).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        } ?: 0
    }

    fun countEntriesSince(postTimeMillis: Long): Int {
        return runCatchingLogged(TAG, "Failed to count today's notification history") {
            readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_HISTORY WHERE $COL_POST_TIME >= ?",
                arrayOf(postTimeMillis.toString())
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        } ?: 0
    }

    fun getAppSummaries(): List<NotificationHistoryAppSummary> {
        return runCatchingLogged(TAG, "Failed to load notification history app totals") {
            val summaries = mutableListOf<NotificationHistoryAppSummary>()
            readableDatabase.rawQuery(
                "SELECT $COL_PACKAGE, MAX($COL_APP_NAME), COUNT(*) FROM $TABLE_HISTORY GROUP BY $COL_PACKAGE ORDER BY COUNT(*) DESC, MAX($COL_APP_NAME) COLLATE NOCASE ASC",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    summaries += NotificationHistoryAppSummary(
                        packageName = cursor.getString(0),
                        appName = cursor.getString(1) ?: cursor.getString(0),
                        count = cursor.getInt(2)
                    )
                }
            }
            summaries
        } ?: emptyList()
    }

    /** Includes SQLite's live WAL/SHM sidecars so the UI reports space currently occupied by the history. */
    fun storageSizeBytes(): Long = runCatchingLogged(TAG, "Failed to measure notification history database") {
        val database = writableDatabase
        val path = database.path ?: return@runCatchingLogged 0L
        listOf(File(path), File("$path-wal"), File("$path-shm"))
            .sumOf { file -> if (file.isFile) file.length() else 0L }
    } ?: 0L

    fun copyMediaAttachmentTo(id: Long, output: OutputStream): NotificationHistoryAttachmentInfo? = runCatchingLogged(
        TAG, "Failed to stream a notification media attachment"
    ) {
        val db = readableDatabase
        val metadata = db.rawQuery(
            "SELECT $COL_MEDIA_MIME_TYPE, $COL_MEDIA_KIND, length($COL_MEDIA_ATTACHMENT) FROM $TABLE_HISTORY WHERE $COL_ID = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@runCatchingLogged null
            val mime = cursor.getString(0) ?: return@runCatchingLogged null
            val kind = cursor.getString(1) ?: return@runCatchingLogged null
            val size = cursor.getLong(2)
            if (size <= 0L || size > MAX_MEDIA_ATTACHMENT_BYTES) return@runCatchingLogged null
            NotificationHistoryAttachmentInfo(mime, kind, size)
        }
        var offset = 1L
        while (offset <= metadata.sizeBytes) {
            val length = minOf(MEDIA_BLOB_READ_CHUNK_BYTES.toLong(), metadata.sizeBytes - offset + 1).toInt()
            val chunk = db.rawQuery(
                "SELECT substr($COL_MEDIA_ATTACHMENT, ?, ?) FROM $TABLE_HISTORY WHERE $COL_ID = ?",
                arrayOf(offset.toString(), length.toString(), id.toString())
            ).use { cursor ->
                if (!cursor.moveToFirst()) return@runCatchingLogged null
                cursor.getBlob(0) ?: return@runCatchingLogged null
            }
            if (chunk.isEmpty()) return@runCatchingLogged null
            output.write(chunk)
            offset += chunk.size.toLong()
        }
        metadata
    }

    fun getMediaAttachment(id: Long): NotificationHistoryAttachment? = runCatchingLogged(
        TAG, "Failed to materialize a notification media attachment"
    ) {
        val bytes = java.io.ByteArrayOutputStream()
        val info = copyMediaAttachmentTo(id, bytes) ?: return@runCatchingLogged null
        NotificationHistoryAttachment(bytes.toByteArray(), info.mimeType, info.kind)
    }

    private fun historySelection(
        query: String,
        packageName: String?,
        beforePostTimeMillis: Long? = null,
        beforeId: Long? = null
    ): Pair<String?, Array<String>?> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!packageName.isNullOrBlank()) {
            clauses += "$COL_PACKAGE = ?"
            args += packageName
        }
        if (beforePostTimeMillis != null && beforeId != null) {
            clauses += "($COL_POST_TIME < ? OR ($COL_POST_TIME = ? AND $COL_ID < ?))"
            args += beforePostTimeMillis.toString()
            args += beforePostTimeMillis.toString()
            args += beforeId.toString()
        }
        if (query.isNotBlank()) {
            val pattern = "%${query.trim()}%"
            clauses += "($COL_APP_NAME LIKE ? OR $COL_TITLE LIKE ? OR $COL_TEXT LIKE ? OR $COL_PACKAGE LIKE ?)"
            repeat(4) { args += pattern }
        }
        return clauses.takeIf { it.isNotEmpty() }?.joinToString(" AND ") to args.takeIf { it.isNotEmpty() }?.toTypedArray()
    }

    fun searchEntries(query: String, limit: Int = 200): List<NotificationHistoryEntry> {
        return runCatchingLogged(TAG, "Failed to search notification history") {
            val list = mutableListOf<NotificationHistoryEntry>()
            val searchPattern = "%$query%"
            val cursor = readableDatabase.query(
                TABLE_HISTORY,
                HISTORY_LIST_COLUMNS,
                "$COL_APP_NAME LIKE ? OR $COL_TITLE LIKE ? OR $COL_TEXT LIKE ? OR $COL_PACKAGE LIKE ?",
                arrayOf(searchPattern, searchPattern, searchPattern, searchPattern),
                null,
                null,
                "$COL_POST_TIME DESC",
                limit.toString()
            )
            cursor.use { c ->
                while (c.moveToNext()) {
                    list.add(cursorToEntry(c))
                }
            }
            list
        } ?: emptyList()
    }

    fun deleteById(id: Long): Int {
        return runCatchingLogged(TAG, "Failed to delete entry $id") {
            writableDatabase.delete(TABLE_HISTORY, "$COL_ID = ?", arrayOf(id.toString()))
        } ?: 0
    }

    fun deleteByPackage(packageName: String): Int {
        return runCatchingLogged(TAG, "Failed to delete entries for package $packageName") {
            writableDatabase.delete(TABLE_HISTORY, "$COL_PACKAGE = ?", arrayOf(packageName))
        } ?: 0
    }

    fun deleteAll(): Int {
        return runCatchingLogged(TAG, "Failed to clear all history") {
            writableDatabase.delete(TABLE_HISTORY, null, null)
        } ?: 0
    }

    fun deleteOlderThan(cutoffMillis: Long): Int {
        return runCatchingLogged(TAG, "Failed to purge old notification history") {
            writableDatabase.delete(TABLE_HISTORY, "$COL_POST_TIME < ?", arrayOf(cutoffMillis.toString()))
        } ?: 0
    }

    fun markAsOpened(notificationKey: String): Int {
        return runCatchingLogged(TAG, "Failed to mark notification as opened") {
            val values = ContentValues().apply {
                put(COL_WAS_OPENED, 1)
            }
            writableDatabase.update(TABLE_HISTORY, values, "$COL_NOTIF_KEY = ?", arrayOf(notificationKey))
        } ?: 0
    }

    private fun cursorToEntry(cursor: Cursor): NotificationHistoryEntry {
        val actionsJson = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACTIONS_JSON))
        val actionsList = runCatching {
            if (!actionsJson.isNullOrBlank()) {
                val jsonArr = JSONArray(actionsJson)
                List(jsonArr.length()) { jsonArr.getString(it) }
            } else emptyList()
        }.getOrElse { emptyList() }

        return NotificationHistoryEntry(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
            notificationKey = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOTIF_KEY)),
            packageName = cursor.getString(cursor.getColumnIndexOrThrow(COL_PACKAGE)),
            appName = cursor.getString(cursor.getColumnIndexOrThrow(COL_APP_NAME)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)) ?: "",
            text = cursor.getString(cursor.getColumnIndexOrThrow(COL_TEXT)) ?: "",
            subText = cursor.getString(cursor.getColumnIndexOrThrow(COL_SUB_TEXT)),
            postTimeMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_POST_TIME)),
            category = cursor.getString(cursor.getColumnIndexOrThrow(COL_CATEGORY)),
            channelId = cursor.getString(cursor.getColumnIndexOrThrow(COL_CHANNEL_ID)),
            mode = cursor.getString(cursor.getColumnIndexOrThrow(COL_MODE)) ?: "Notification",
            actionTitles = actionsList,
            wasOpened = cursor.getInt(cursor.getColumnIndexOrThrow(COL_WAS_OPENED)) == 1,
            wasDismissed = cursor.getInt(cursor.getColumnIndexOrThrow(COL_WAS_DISMISSED)) == 1,
            wasSilent = cursor.getInt(cursor.getColumnIndexOrThrow(COL_WAS_SILENT)) == 1,
            hasVibration = cursor.getInt(cursor.getColumnIndexOrThrow(COL_HAS_VIBRATION)) == 1,
            imageThumbnail = cursor.getBlob(cursor.getColumnIndexOrThrow(COL_IMAGE_THUMBNAIL)),
            mediaAttachment = cursor.getColumnIndex(COL_MEDIA_ATTACHMENT).takeIf { it >= 0 }?.let(cursor::getBlob),
            mediaMimeType = cursor.getColumnIndex(COL_MEDIA_MIME_TYPE).takeIf { it >= 0 }?.let(cursor::getString),
            mediaKind = cursor.getColumnIndex(COL_MEDIA_KIND).takeIf { it >= 0 }?.let(cursor::getString)
        )
    }
}
