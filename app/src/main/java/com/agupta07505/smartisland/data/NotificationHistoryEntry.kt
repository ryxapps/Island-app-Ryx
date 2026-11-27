/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import org.json.JSONArray
import org.json.JSONObject

data class NotificationHistoryEntry(
    val id: Long = 0L,
    val notificationKey: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val subText: String? = null,
    val postTimeMillis: Long,
    val category: String? = null,
    val channelId: String? = null,
    val mode: String = "Notification",
    val actionTitles: List<String> = emptyList(),
    val wasOpened: Boolean = false,
    val wasDismissed: Boolean = false,
    val wasSilent: Boolean = false,
    val hasVibration: Boolean = false,
    /** Small JPEG captured from notification picture/message metadata; stored as a bounded SQLite BLOB. */
    val imageThumbnail: ByteArray? = null,
    /** Explicit audio/video attachment delivered in notification MessagingStyle metadata. */
    val mediaAttachment: ByteArray? = null,
    val mediaMimeType: String? = null,
    val mediaKind: String? = null
) {
    fun toBackupJson(includeImageThumbnail: Boolean = true): JSONObject = JSONObject().apply {
        put("notificationKey", notificationKey)
        put("packageName", packageName)
        put("appName", appName)
        put("title", title)
        put("text", text)
        subText?.let { put("subText", it) }
        put("postTimeMillis", postTimeMillis)
        category?.let { put("category", it) }
        channelId?.let { put("channelId", it) }
        put("mode", mode)
        put("actionTitles", JSONArray(actionTitles))
        put("wasOpened", wasOpened)
        put("wasDismissed", wasDismissed)
        put("wasSilent", wasSilent)
        put("hasVibration", hasVibration)
        if (includeImageThumbnail) imageThumbnail?.let {
            put("imageThumbnailBase64", android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP))
        }
        // Large audio/video payloads are intentionally SQLite-backup-only; JSON remains a light text export.
    }

    companion object {
        fun fromBackupJson(json: JSONObject): NotificationHistoryEntry? {
            val key = json.optString("notificationKey").takeIf { it.isNotBlank() } ?: return null
            val packageName = json.optString("packageName").takeIf { it.isNotBlank() } ?: return null
            val timestamp = json.optLong("postTimeMillis", 0L).takeIf { it > 0L } ?: return null
            val actions = json.optJSONArray("actionTitles")?.let { array ->
                List(minOf(array.length(), 20)) { index -> array.optString(index) }
                    .filter { it.isNotBlank() }
            }.orEmpty()
            val thumbnail = json.optString("imageThumbnailBase64")
                .takeIf { it.isNotBlank() && it.length <= MAX_THUMBNAIL_BASE64_CHARS }
                ?.let { encoded ->
                    runCatching { android.util.Base64.decode(encoded, android.util.Base64.DEFAULT) }
                        .getOrNull()
                        ?.takeIf { it.isNotEmpty() && it.size <= MAX_THUMBNAIL_BYTES }
                }
            return NotificationHistoryEntry(
                notificationKey = key.take(512),
                packageName = packageName.take(255),
                appName = json.optString("appName", packageName).take(512),
                title = json.optString("title").take(8_192),
                text = json.optString("text").take(32_768),
                subText = json.optString("subText").takeIf { it.isNotBlank() }?.take(8_192),
                postTimeMillis = timestamp,
                category = json.optString("category").takeIf { it.isNotBlank() }?.take(256),
                channelId = json.optString("channelId").takeIf { it.isNotBlank() }?.take(512),
                mode = json.optString("mode", "Notification").take(128),
                actionTitles = actions,
                wasOpened = json.optBoolean("wasOpened", false),
                wasDismissed = json.optBoolean("wasDismissed", false),
                wasSilent = json.optBoolean("wasSilent", false),
                hasVibration = json.optBoolean("hasVibration", false),
                imageThumbnail = thumbnail
            )
        }

        private const val MAX_THUMBNAIL_BYTES = 48 * 1024
        private const val MAX_THUMBNAIL_BASE64_CHARS = 4 * MAX_THUMBNAIL_BYTES / 3 + 16
    }
}

data class NotificationHistoryAppSummary(
    val packageName: String,
    val appName: String,
    val count: Int
)

data class NotificationHistoryAttachment(
    val bytes: ByteArray,
    val mimeType: String,
    val kind: String
)

data class NotificationHistoryAttachmentInfo(
    val mimeType: String,
    val kind: String,
    val sizeBytes: Long
)
