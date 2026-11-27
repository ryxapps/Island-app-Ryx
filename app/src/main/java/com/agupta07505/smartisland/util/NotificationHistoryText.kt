/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.util

import android.app.Notification
import android.os.Build
import android.os.Bundle

/**
 * Keeps the conversation lines Android actually exposes in MessagingStyle, including historic lines.
 * It does not infer or retrieve text that the posting app/system withheld from the notification.
 */
internal object NotificationHistoryText {
    private const val TEXT = "text"
    private const val SENDER = "sender"
    private const val SENDER_PERSON = "sender_person"
    private const val MAX_MESSAGES = 20
    private const val MAX_TEXT_CHARS = 32_768

    fun extract(notification: Notification, fallbackText: String): String {
        val extras = notification.extras ?: return fallbackText.take(MAX_TEXT_CHARS)
        val messages = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                addAll(readBundles(extras, Notification.EXTRA_HISTORIC_MESSAGES))
            }
            addAll(readBundles(extras, Notification.EXTRA_MESSAGES))
        }.takeLast(MAX_MESSAGES)

        val lines = messages.mapNotNull { bundle ->
            val text = runCatching { bundle.getCharSequence(TEXT)?.toString()?.trim() }.getOrNull()
                ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val sender = runCatching { bundle.getCharSequence(SENDER)?.toString()?.trim() }.getOrNull()
                ?.takeIf(String::isNotBlank)
                ?: runCatching {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@runCatching null
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        bundle.getParcelable(SENDER_PERSON, android.app.Person::class.java)?.name?.toString()
                    } else {
                        @Suppress("DEPRECATION")
                        bundle.getParcelable<android.app.Person>(SENDER_PERSON)?.name?.toString()
                    }
                }.getOrNull()?.takeIf(String::isNotBlank)
            if (sender == null) text else "$sender: $text"
        }.distinct()

        val textLines = runCatching { extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) }
            .getOrNull()?.map { it?.toString()?.trim().orEmpty() }?.filter(String::isNotBlank)?.distinct().orEmpty()
        val expandedText = when {
            lines.isNotEmpty() -> lines.joinToString("\n")
            textLines.isNotEmpty() -> textLines.joinToString("\n")
            else -> extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf(String::isNotBlank) ?: fallbackText
        }
        return expandedText
            .take(MAX_TEXT_CHARS)
    }

    private fun readBundles(extras: Bundle, key: String): List<Bundle> =
        runCatching { extras.getParcelableArray(key)?.filterIsInstance<Bundle>().orEmpty() }.getOrDefault(emptyList())
}
