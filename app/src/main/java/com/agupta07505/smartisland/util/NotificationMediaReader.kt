/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import com.agupta07505.smartisland.model.NotificationMedia
import com.agupta07505.smartisland.model.NotificationMediaKind
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * Reads the pictures a notification shows in the shade: the image of a chat message (MessagingStyle data URI, which
 * is how WhatsApp sends photos, stickers and animated stickers) and the big picture of picture-style notifications.
 */
class NotificationMediaReader(private val context: Context) {
    private val cache = LruCache<String, NotificationMedia>(24)
    private val attachmentCache = File(context.cacheDir, "notification-attachments")

    init {
        runCatching {
            attachmentCache.listFiles().orEmpty().filter { System.currentTimeMillis() - it.lastModified() > CACHE_MAX_AGE_MS }
                .forEach { it.delete() }
        }
    }

    /**
     * [allowFallbacks] false is the fast read for building the card: the normal open of the picture link only, no
     * Shizuku shell and no folder search (those take seconds).
     */
    fun read(
        key: String, notification: Notification, shadeText: String, packageName: String = "",
        allowFallbacks: Boolean = true
    ): List<NotificationMedia> {
        val extras = notification.extras ?: return emptyList()
        val fromMessages = readMessages(key, extras, shadeText, packageName, notification.`when`, allowFallbacks)
        if (fromMessages.isNotEmpty()) return fromMessages
        return listOfNotNull(readBigPicture(key, extras, shadeText, packageName, notification.`when`, allowFallbacks))
    }

    /** Reads only explicit image payloads for history; it never substitutes app or sender icons. */
    fun readHistoryImage(
        key: String,
        notification: Notification,
        shadeText: String,
        packageName: String,
        notificationUserId: Int = android.os.Process.myUid() / 100_000,
        notificationPostedAtMs: Long = notification.`when`
    ): HistoryImageReadResult {
        val isWhatsApp = packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b"
        val extras = notification.extras
            ?: return HistoryImageReadResult(null, "no_image_attachment_metadata")
        val messageBundles = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }
            .getOrNull()?.filterIsInstance<Bundle>().orEmpty().takeLast(MAX_MESSAGES_LOOKED_AT)
        val hasMessageImageUri = messageBundles.any { bundle ->
            val mime = runCatching { bundle.getString(MESSAGE_TYPE) }.getOrNull()
            messageUri(bundle) != null && (mime == null || mime.startsWith("image/", ignoreCase = true))
        }
        val candidates = imageUriCandidates(notification, packageName, notificationPostedAtMs)
        val hasCurrentMessageImage = candidates.any { it.isMessageAttachment }
        val hasCurrentBigPicture = candidates.any { !it.isMessageAttachment }

        // WhatsApp keeps older messages in EXTRA_MESSAGES. If their image URI is all Android gave
        // us, do not let it masquerade as the image for this new notification.
        if (isWhatsApp && hasMessageImageUri && !hasCurrentMessageImage) {
            return HistoryImageReadResult(null, "stale_or_ambiguous_image_message")
        }

        var failureReason = "image_uri_unreadable"
        if (candidates.isEmpty()) {
            val hasPicturePayload = extras.containsKey(Notification.EXTRA_PICTURE) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && extras.containsKey(Notification.EXTRA_PICTURE_ICON))
            failureReason = if (hasPicturePayload) "explicit_picture_unreadable" else "no_image_attachment_metadata"
            if (!isWhatsApp) {
                return HistoryImageReadResult(media = null, reason = failureReason)
            }
        }

        if (!ShizukuManager.hasPermission()) {
            val reason = if (ShizukuManager.isInstalled(context)) {
                "uri_access_shizuku_permission_missing"
            } else {
                "uri_access_shizuku_not_installed"
            }
            return HistoryImageReadResult(media = null, reason = reason)
        }

        for (candidate in candidates) {
            val direct = loadUri(candidate.uri, candidate.mimeType, shadeText, candidate.isSticker)
            if (direct != null && direct.kind == NotificationMediaKind.IMAGE) {
                return HistoryImageReadResult(direct, reason = null)
            }
            val attempt = loadHistoryImageViaShell(candidate, shadeText, notificationUserId)
            val loaded = attempt.media
            if (loaded != null && loaded.kind == NotificationMediaKind.IMAGE) {
                return HistoryImageReadResult(loaded, reason = null)
            }
            failureReason = attempt.reason
        }

        // An inline BigPicture bitmap is an explicit payload too; it has no URI candidate to read.
        if (candidates.none { it.isMessageAttachment } && !hasCurrentBigPicture) {
            val bigPicture = readBigPicture(
                "$key|history|$notificationPostedAtMs",
                extras,
                shadeText,
                packageName,
                notification.`when`,
                allowFallbacks = false
            )
            if (bigPicture?.kind == NotificationMediaKind.IMAGE) {
                return HistoryImageReadResult(bigPicture, reason = null)
            }
        }

        if (isWhatsApp && !hasCurrentBigPicture && (hasCurrentMessageImage || !hasMessageImageUri)) {
            val sticker = candidates.any { it.isSticker }
            val directory = whatsappImageDirectory(packageName, notificationUserId, sticker)
            val referenceTime = candidates.lastOrNull { it.isMessageAttachment }?.messageTimeMs
                ?: notificationPostedAtMs
            val folderAttempt = loadWhatsAppHistoryImageFromFolder(directory, referenceTime, sticker)
            if (folderAttempt.media != null) return folderAttempt
            failureReason = folderAttempt.reason ?: failureReason
        }
        return HistoryImageReadResult(media = null, reason = failureReason)
    }

    private fun whatsappImageDirectory(packageName: String, userId: Int, sticker: Boolean): String {
        val whatsappRoot = if (packageName == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp"
        val folder = when {
            sticker && packageName == "com.whatsapp.w4b" -> "WhatsApp Business Stickers"
            sticker -> "WhatsApp Stickers"
            packageName == "com.whatsapp.w4b" -> "WhatsApp Business Images"
            else -> "WhatsApp Images"
        }
        return "/storage/emulated/${userId.coerceAtLeast(0)}/Android/media/$packageName/$whatsappRoot/Media/$folder"
    }

    private fun loadWhatsAppHistoryImageFromFolder(
        directory: String,
        postedAtMs: Long,
        sticker: Boolean
    ): HistoryImageReadResult {
        val ageMinutes = ((System.currentTimeMillis() - postedAtMs) / 60_000L).coerceIn(0L, 120L) + 3L
        val listingCommand = "find ${shellQuote(directory)} -type f -mmin -$ageMinutes -size +0 " +
            "-exec stat -c '%Y|%X|%Z|%n' {} + 2>/dev/null"
        val listing = ShizukuManager.runShellForBytes(listingCommand, 256 * 1024)?.toString(Charsets.UTF_8).orEmpty()
        val candidate = PictureFolderPick.pickWhatsAppImage(listing, directory, postedAtMs, sticker)
            ?: return HistoryImageReadResult(null, "whatsapp_media_not_downloaded")
        val bytes = ShizukuManager.runShellForBytes("cat ${shellQuote(candidate.path)}", MAX_BYTES)
            ?.takeIf { it.isNotEmpty() }
            ?: return HistoryImageReadResult(null, "whatsapp_media_file_unreadable")
        val media = decode(bytes, sticker)
            ?: return HistoryImageReadResult(null, "whatsapp_media_file_not_decodable")
        return HistoryImageReadResult(media, reason = null)
    }

    private fun loadHistoryImageViaShell(
        candidate: ImageUriCandidate,
        shadeText: String,
        androidUserId: Int
    ): ShellImageReadResult {
        val command = when (candidate.uri.scheme) {
            "content" -> buildContentUriReadCommand(candidate.uri.toString(), androidUserId)
            "file" -> candidate.uri.path?.let { "cat ${shellQuote(it)}" }
            else -> null
        } ?: return ShellImageReadResult(null, "unsupported_image_uri_scheme")

        // Merge stderr only for classification; never persist or print the provider's error text or URI.
        val bytes = ShizukuManager.runShellForBytes("$command 2>&1", MAX_BYTES)
            ?: return ShellImageReadResult(null, "shizuku_shell_unavailable_or_image_too_large")
        if (bytes.isEmpty()) return ShellImageReadResult(null, "image_uri_returned_no_data")

        val sticker = candidate.isSticker || shadeText.contains("sticker", ignoreCase = true) ||
            candidate.mimeType == "image/webp"
        val media = decode(bytes, sticker)
        if (media != null) return ShellImageReadResult(media, "")

        val providerError = bytes.toString(Charsets.UTF_8)
        val reason = when {
            "SecurityException" in providerError || "Permission Denial" in providerError -> "image_uri_permission_denied"
            "FileNotFoundException" in providerError || "No such file" in providerError -> "image_uri_target_missing"
            "Unknown URI" in providerError || "No content provider" in providerError -> "image_uri_provider_unavailable"
            else -> "image_uri_response_not_decodable"
        }
        return ShellImageReadResult(null, reason)
    }

    /** Copies an audio/video URI explicitly attached to the current MessagingStyle notification. */
    fun readHistoryAttachment(
        notification: Notification,
        notificationUserId: Int,
        notificationPostedAtMs: Long
    ): HistoryAttachmentReadResult {
        val extras = notification.extras ?: return HistoryAttachmentReadResult(null, null, "no_attachment_metadata")
        val messageBundles = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }
            .getOrNull()?.filterIsInstance<Bundle>().orEmpty().takeLast(MAX_MESSAGES_LOOKED_AT)
        val candidates = messageBundles.mapNotNull { bundle ->
            val mime = runCatching { bundle.getString(MESSAGE_TYPE) }.getOrNull()?.lowercase() ?: return@mapNotNull null
            val kind = when {
                mime.startsWith("audio/") -> "audio"
                mime.startsWith("video/") -> "video"
                else -> return@mapNotNull null
            }
            val uri = messageUri(bundle) ?: return@mapNotNull null
            Triple(bundle, mime, kind) to uri
        }
        if (candidates.isEmpty()) return HistoryAttachmentReadResult(null, null, "no_audio_video_attachment")

        val newestTimestamp = messageBundles.mapNotNull(::messageTimestampMs).maxOrNull()
        val current = candidates.filter { (item, _) ->
            val timestamp = messageTimestampMs(item.first)
            if (timestamp == null) candidates.size == 1 else {
                val reference = newestTimestamp ?: notificationPostedAtMs
                timestamp >= reference - ATTACHMENT_MESSAGE_WINDOW_MS &&
                    timestamp <= reference + ATTACHMENT_FUTURE_WINDOW_MS &&
                    timestamp >= notificationPostedAtMs - ATTACHMENT_MESSAGE_WINDOW_MS
            }
        }
        if (current.size != 1) {
            return HistoryAttachmentReadResult(null, null, "stale_or_ambiguous_media_message")
        }
        val selected = current.single()
        val mime = selected.first.second
        val kind = selected.first.third
        val uri = selected.second
        val direct = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_ATTACHMENT_BYTES.toInt()) }
        }.getOrNull()?.takeIf(ByteArray::isNotEmpty)
        val bytes = direct ?: if (ShizukuManager.hasPermission()) {
            val command = when (uri.scheme) {
                "content" -> buildContentUriReadCommand(uri.toString(), notificationUserId)
                "file" -> uri.path?.let { "cat ${shellQuote(it)}" }
                else -> null
            }
            command?.let { ShizukuManager.runShellForBytes(it, MAX_ATTACHMENT_BYTES.toInt()) }
        } else null
        if (bytes == null || bytes.isEmpty()) {
            val reason = if (!ShizukuManager.hasPermission()) "media_uri_permission_denied" else "media_attachment_unreadable"
            return HistoryAttachmentReadResult(null, null, reason)
        }
        return HistoryAttachmentReadResult(bytes, mime, null, kind)
    }

    fun expectsHistoryAttachment(notification: Notification): Boolean =
        runCatching { notification.extras?.getParcelableArray(Notification.EXTRA_MESSAGES) }
            .getOrNull()?.filterIsInstance<Bundle>()?.takeLast(MAX_MESSAGES_LOOKED_AT)
            ?.any { bundle ->
                val mime = runCatching { bundle.getString(MESSAGE_TYPE) }.getOrNull().orEmpty()
                (mime.startsWith("audio/", true) || mime.startsWith("video/", true)) && messageUri(bundle) != null
            } == true

    /** True when the notification carries a picture link, big picture, or image-only caption. */
    fun expectsHistoryImage(notification: Notification, shadeText: String): Boolean {
        val extras = notification.extras ?: return false
        val hasLink = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
            ?.filterIsInstance<Bundle>()?.takeLast(MAX_MESSAGES_LOOKED_AT)
            ?.any { b ->
                val mime = runCatching { b.getString(MESSAGE_TYPE) }.getOrNull()
                messageUri(b) != null && (mime == null || mime.startsWith("image/", true))
            } == true
        val hasBig = runCatching {
            extras.containsKey(Notification.EXTRA_PICTURE) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && extras.containsKey(Notification.EXTRA_PICTURE_ICON))
        }.getOrDefault(false)
        val textSuggestsImage = shadeText.isNotBlank() &&
            (isPictureLabel(shadeText) || isPictureEventLabel(shadeText))
        return PictureRetryPlan.expectsPicture(hasLink, hasBig, textSuggestsImage)
    }

    fun expectsMedia(notification: Notification, shadeText: String): Boolean =
        expectsHistoryAttachment(notification) || expectsHistoryImage(notification, shadeText)

    private fun imageUriCandidates(
        notification: Notification,
        packageName: String,
        notificationPostedAtMs: Long
    ): List<ImageUriCandidate> {
        val extras = notification.extras ?: return emptyList()
        val candidates = mutableListOf<ImageUriCandidate>()
        val isWhatsApp = packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b"
        val messages = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }
            .getOrNull()?.filterIsInstance<Bundle>().orEmpty()
            .takeLast(MAX_MESSAGES_LOOKED_AT)
        val newestMessageTime = messages.mapNotNull(::messageTimestampMs).maxOrNull()
        for (bundle in messages) {
            val uri = messageUri(bundle) ?: continue
            val mime = runCatching { bundle.getString(MESSAGE_TYPE) }.getOrNull()
            if (mime != null && !mime.startsWith("image/", ignoreCase = true)) continue
            val messageTime = messageTimestampMs(bundle)
            if (isWhatsApp && !isCurrentNotificationImageMessage(
                    messageTime,
                    newestMessageTime,
                    notificationPostedAtMs,
                    messages.size
                )
            ) continue
            candidates += ImageUriCandidate(
                uri = uri,
                mimeType = mime,
                isSticker = isStickerMessage(bundle, mime, ""),
                isMessageAttachment = true,
                messageTimeMs = messageTime
            )
        }

        // On WhatsApp prefer the timestamped MessagingStyle payload. An extra picture icon can be
        // retained from an earlier chat state, so only use it when no message URI exists.
        if (isWhatsApp && messages.any { messageUri(it) != null }) {
            return candidates.distinctBy { it.uri.toString() }
        }

        fun addPictureIcon(icon: Icon?) {
            if (icon == null) return
            val uri = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    (icon.type == Icon.TYPE_URI || icon.type == Icon.TYPE_URI_ADAPTIVE_BITMAP)
                ) icon.uri else null
            }.getOrNull() ?: return
            candidates += ImageUriCandidate(uri, mimeType = null, isSticker = false, isMessageAttachment = false)
        }

        when (val rawPicture = runCatching { extras.get(Notification.EXTRA_PICTURE) }.getOrNull()) {
            is Icon -> addPictureIcon(rawPicture)
            is Uri -> candidates += ImageUriCandidate(rawPicture, mimeType = null, isSticker = false, isMessageAttachment = false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val pictureIcon = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(Notification.EXTRA_PICTURE_ICON, Icon::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable<Icon>(Notification.EXTRA_PICTURE_ICON)
                }
            }.getOrNull()
            addPictureIcon(pictureIcon)
        }
        return candidates.distinctBy { it.uri.toString() }
    }

    private fun messageTimestampMs(bundle: Bundle): Long? =
        runCatching { bundle.getLong(MESSAGE_TIMESTAMP) }.getOrNull()?.takeIf { it > 0L }

    private fun readMessages(
        key: String, extras: Bundle, shadeText: String, packageName: String, postedAtMs: Long, allowFallbacks: Boolean
    ): List<NotificationMedia> {
        val bundles = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
            ?.filterIsInstance<Bundle>()
            ?: return emptyList()
        val result = mutableListOf<NotificationMedia>()
        for (bundle in bundles.takeLast(MAX_MESSAGES_LOOKED_AT)) {
            val uri = messageUri(bundle) ?: continue
            val mime = runCatching { bundle.getString(MESSAGE_TYPE) }.getOrNull()
            val kind = when {
                mime == null || mime.startsWith("image/", ignoreCase = true) -> NotificationMediaKind.IMAGE
                mime.startsWith("audio/", ignoreCase = true) -> NotificationMediaKind.AUDIO
                mime.startsWith("video/", ignoreCase = true) -> NotificationMediaKind.VIDEO
                else -> continue
            }
            val cacheKey = "$key|$uri"
            val sticker = isStickerMessage(bundle, mime, shadeText)
            val media = cache.get(cacheKey)
                ?: (if (kind == NotificationMediaKind.IMAGE) {
                    loadWithFallbacks(uri, mime, shadeText, packageName, postedAtMs, sticker, allowFallbacks)
                } else {
                    loadAttachment(cacheKey, uri, mime ?: continue, kind)
                })?.also { cache.put(cacheKey, it) }
            if (media != null) result.add(media)
        }
        return result.takeLast(MAX_MEDIA)
    }

    private fun messageUri(bundle: Bundle): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(MESSAGE_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            bundle.getParcelable<Uri>(MESSAGE_URI)
        }
    }.getOrNull()

    data class HistoryImageReadResult(val media: NotificationMedia?, val reason: String?)
    data class HistoryAttachmentReadResult(
        val bytes: ByteArray?,
        val mimeType: String?,
        val reason: String?,
        val kind: String? = null
    )

    private data class ImageUriCandidate(
        val uri: Uri,
        val mimeType: String?,
        val isSticker: Boolean,
        val isMessageAttachment: Boolean,
        val messageTimeMs: Long? = null
    )
    private data class ShellImageReadResult(val media: NotificationMedia?, val reason: String)

    private fun loadAttachment(cacheKey: String, uri: Uri, mime: String, kind: NotificationMediaKind): NotificationMedia? {
        var temporary: File? = null
        return runCatching {
            if (!attachmentCache.exists() && !attachmentCache.mkdirs()) return null
            val safeKey = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val target = File(attachmentCache, "$safeKey.media")
            if (!target.isFile || target.length() == 0L) {
                temporary = File(attachmentCache, "$safeKey.part")
                var copied = 0L
                val input = context.contentResolver.openInputStream(uri) ?: run {
                    temporary?.delete()
                    return null
                }
                input.use {
                    FileOutputStream(temporary!!).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val count = it.read(buffer)
                            if (count < 0) break
                            copied += count
                            if (copied > MAX_ATTACHMENT_BYTES) throw AttachmentTooLargeException()
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: return null
                if (copied == 0L || !temporary!!.renameTo(target)) {
                    temporary!!.delete()
                    return null
                }
                temporary = null
            }
            target.setLastModified(System.currentTimeMillis())
            trimAttachmentCache()
            val placeholder = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
            val kind = if (mime.startsWith("audio/", true)) NotificationMediaKind.AUDIO else NotificationMediaKind.VIDEO
            NotificationMedia(placeholder, kind = kind, file = target, mimeType = mime)
        }.onFailure {
            temporary?.delete()
            AppLogRecorder.w(TAG, "${kind.name.lowercase()} attachment ${uri.scheme}://${uri.authority} could not be saved: ${it.javaClass.simpleName}")
        }.getOrNull()
    }

    private fun trimAttachmentCache() {
        runCatching {
            val files = attachmentCache.listFiles().orEmpty().filter { it.isFile }.sortedBy { it.lastModified() }
            var total = files.sumOf { it.length() }
            for (file in files) {
                if (total <= MAX_ATTACHMENT_CACHE_BYTES) break
                val length = file.length()
                if (file.delete()) total -= length
            }
        }
    }

    private fun isSupportedMime(mime: String): Boolean =
        mime.startsWith("image/", true) || mime.startsWith("audio/", true) || mime.startsWith("video/", true)

    private fun isStickerMessage(bundle: Bundle, mime: String?, shadeText: String): Boolean {
        val own = runCatching { bundle.getCharSequence(MESSAGE_TEXT)?.toString() }.getOrNull().orEmpty()
        return own.contains("sticker", ignoreCase = true) ||
            (own.isBlank() && shadeText.contains("sticker", ignoreCase = true)) ||
            mime == "image/webp"
    }

    private fun loadUri(uri: Uri, mime: String?, shadeText: String, stickerHint: Boolean = false): NotificationMedia? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
        }.onFailure {
            // Some apps do not let a notification listener open their picture links.
            AppLogRecorder.w(TAG, "Picture ${uri.scheme}://${uri.authority} could not be opened: ${it.javaClass.simpleName}")
        }.getOrNull() ?: run {
            AppLogRecorder.w(TAG, "Picture ${uri.scheme}://${uri.authority} gave no data (empty, or over ${MAX_BYTES / 1024 / 1024} MB)")
            return null
        }
        val sticker = stickerHint || shadeText.contains("sticker", ignoreCase = true) || mime == "image/webp"
        return decode(bytes, sticker) ?: run {
            AppLogRecorder.w(TAG, "Picture ${uri.scheme}://${uri.authority} opened (${bytes.size} bytes) but could not be decoded")
            null
        }
    }

    private fun loadWithFallbacks(
        uri: Uri, mime: String?, shadeText: String, packageName: String, postedAtMs: Long, stickerHint: Boolean = false,
        allowFallbacks: Boolean = true
    ): NotificationMedia? {
        loadUri(uri, mime, shadeText, stickerHint)?.let { return it }
        // The fast read for the card stops here; the late-picture job comes back with the fallbacks.
        if (!allowFallbacks) return null
        if (!ShizukuManager.hasPermission()) {
            AppLogRecorder.w(TAG, "Picture fallbacks skipped for $packageName: Shizuku is not available")
            return null
        }
        loadViaShell(uri, mime, shadeText, stickerHint)?.let { return it }
        return loadFromAppFolder(packageName, postedAtMs, shadeText, stickerHint)
    }

    private fun loadViaShell(
        uri: Uri,
        mime: String?,
        shadeText: String,
        stickerHint: Boolean = false,
        androidUserId: Int = android.os.Process.myUid() / 100_000
    ): NotificationMedia? {
        val command = when (uri.scheme) {
            // A notification can belong to a cloned/work profile. Resolve the provider in the
            // notification's Android user, not Island's user, or the URI may look unreadable.
            "content" -> buildContentUriReadCommand(uri.toString(), androidUserId)
            "file" -> uri.path?.let { "cat ${shellQuote(it)}" }
            else -> null
        } ?: return null
        val bytes = ShizukuManager.runShellForBytes(command, MAX_BYTES)
        if (bytes == null || bytes.isEmpty()) {
            AppLogRecorder.w(TAG, "Picture ${uri.scheme}://${uri.authority} not readable through the shell either")
            return null
        }
        val sticker = stickerHint || shadeText.contains("sticker", ignoreCase = true) || mime == "image/webp"
        return decode(bytes, sticker)
            ?.also { AppLogRecorder.i(TAG, "Picture ${uri.authority} read through Shizuku (${bytes.size} bytes)") }
    }

    private fun loadFromAppFolder(packageName: String, postedAtMs: Long, shadeText: String, stickerHint: Boolean = false): NotificationMedia? {
        if (packageName.isBlank()) return null
        val sticker = stickerHint || shadeText.contains("sticker", ignoreCase = true)
        val roots = buildList {
            add("/storage/emulated/0/Android/media/$packageName")
            add("/storage/emulated/0/Android/data/$packageName/files")
            add("/storage/emulated/0/Android/data/$packageName/cache")
            if (packageName == "com.whatsapp") add("/storage/emulated/0/WhatsApp")
            if (packageName == "com.whatsapp.w4b") add("/storage/emulated/0/WhatsApp Business")
        }.joinToString(" ") { shellQuote(it) }
        val ageMinutes = ((System.currentTimeMillis() - postedAtMs) / 60_000L).coerceIn(0L, 120L) + 3L
        // Stickers: WhatsApp reuses the file when the same sticker arrives again, so it can be old.
        val listCommand = if (sticker) {
            "for r in $roots; do [ -d \"\$r\" ] && find \"\$r\" -type f -ipath '*sticker*' -size +0 " +
                "-exec stat -c '%Y|%X|%Z|%n' {} + 2>/dev/null; done"
        } else {
            "for r in $roots; do [ -d \"\$r\" ] && find \"\$r\" -type f " +
                "\\( -iname '*.jpg' -o -iname '*.jpeg' -o -iname '*.png' -o -iname '*.webp' -o -iname '*.gif' \\) " +
                "-mmin -$ageMinutes -size +2k -exec stat -c '%Y|%X|%Z|%n' {} + 2>/dev/null; done"
        }
        val listing = ShizukuManager.runShellForBytes(listCommand, 256 * 1024)?.toString(Charsets.UTF_8).orEmpty()
        val newest = PictureFolderPick.pick(listing, postedAtMs, sticker)
        if (newest == null) {
            val seen = PictureFolderPick.parse(listing, sticker).size
            AppLogRecorder.w(TAG, "Picture folder fallback found no recent ${if (sticker) "sticker" else "picture"} for $packageName ($seen files listed)")
            return null
        }
        val path = newest.path
        val bytes = ShizukuManager.runShellForBytes("cat ${shellQuote(path)}", MAX_BYTES)
        if (bytes == null || bytes.isEmpty()) {
            AppLogRecorder.w(TAG, "Picture folder fallback could not read the file")
            return null
        }
        return decode(bytes, sticker || path.contains("sticker", ignoreCase = true))
            ?.also { AppLogRecorder.i(TAG, "Picture for $packageName read from its media folder (${bytes.size} bytes, sticker=$sticker)") }
            ?: run {
                AppLogRecorder.w(TAG, "Picture folder fallback opened ${bytes.size} bytes but could not decode them")
                null
            }
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun readLimited(input: java.io.InputStream, maxBytes: Int = MAX_BYTES): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > maxBytes) return null
        }
        return out.toByteArray()
    }

    private fun readBigPicture(
        key: String, extras: Bundle, shadeText: String, packageName: String, postedAtMs: Long, allowFallbacks: Boolean
    ): NotificationMedia? {
        val cacheKey = "$key|big"
        cache.get(cacheKey)?.let { return it }
        val icons = mutableListOf<Icon>()
        val picture: Bitmap? = runCatching {
            when (val raw = extras.get(Notification.EXTRA_PICTURE)) {
                is Bitmap -> raw
                is Icon -> { icons += raw; raw.loadDrawable(context)?.toBitmap() }
                else -> null
            }
        }.getOrNull() ?: runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val icon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(Notification.EXTRA_PICTURE_ICON, Icon::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable<Icon>(Notification.EXTRA_PICTURE_ICON)
                }
                if (icon != null) icons += icon
                icon?.loadDrawable(context)?.toBitmap()
            } else null
        }.getOrNull()
        if (picture != null) return NotificationMedia(picture).also { cache.put(cacheKey, it) }
        // The picture is a link the app refuses to the listener: same fallbacks as a chat picture.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            for (icon in icons) {
                val uri = runCatching { if (icon.type == Icon.TYPE_URI || icon.type == Icon.TYPE_URI_ADAPTIVE_BITMAP) icon.uri else null }.getOrNull() ?: continue
                loadWithFallbacks(uri, null, shadeText, packageName, postedAtMs, false, allowFallbacks)?.let {
                    cache.put(cacheKey, it)
                    return it
                }
            }
        }
        return null
    }

    private fun decode(bytes: ByteArray, sticker: Boolean): NotificationMedia? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
            val animated = drawable is AnimatedImageDrawable
            val still = (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap()
            NotificationMedia(still, if (animated) bytes else null, sticker)
        } else {
            val options = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let { NotificationMedia(it, null, sticker) }
        }
    }.getOrNull()

    private companion object {
        const val TAG = "NotificationMediaReader"
        // Keys of Notification.MessagingStyle.Message.toBundle().
        const val MESSAGE_URI = "uri"
        const val MESSAGE_TYPE = "type"
        const val MESSAGE_TEXT = "text"
        const val MESSAGE_TIMESTAMP = "time"
        const val MAX_MESSAGES_LOOKED_AT = 6
        const val MAX_MEDIA = 4
        const val MAX_BYTES = 4 * 1024 * 1024
        const val MAX_ATTACHMENT_BYTES = 16L * 1024L * 1024L
        const val ATTACHMENT_MESSAGE_WINDOW_MS = 10 * 60 * 1000L
        const val ATTACHMENT_FUTURE_WINDOW_MS = 2 * 60 * 1000L
        const val MAX_ATTACHMENT_CACHE_BYTES = 128L * 1024L * 1024L
        const val CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
        const val MAX_SIDE = 1024
    }

    private class AttachmentTooLargeException : IllegalArgumentException("Notification attachment exceeds the cache limit")
}

/** Builds the ADB content command for the Android profile that owns a notification attachment. */
internal fun buildContentUriReadCommand(uri: String, androidUserId: Int): String =
    "content read --user ${androidUserId.coerceAtLeast(0)} --uri ${shellQuoteContentUri(uri)}"

private fun shellQuoteContentUri(value: String): String = "'" + value.replace("'", "'\\''") + "'"
