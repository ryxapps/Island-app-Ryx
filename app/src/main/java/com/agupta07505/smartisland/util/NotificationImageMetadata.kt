package com.agupta07505.smartisland.util

/** Prevents an image retained in a chat's MessagingStyle bundle from being mistaken for a new attachment. */
internal fun isCurrentNotificationImageMessage(
    messageTimeMs: Long?,
    newestMessageTimeMs: Long?,
    notificationPostTimeMs: Long,
    messageCount: Int
): Boolean {
    if (messageTimeMs == null || newestMessageTimeMs == null) return messageCount == 1
    if (messageTimeMs < newestMessageTimeMs - 5_000L) return false

    val referenceTime = notificationPostTimeMs.takeIf { it > 0L } ?: newestMessageTimeMs
    return messageTimeMs in (referenceTime - 10 * 60_000L)..(referenceTime + 2 * 60_000L)
}
