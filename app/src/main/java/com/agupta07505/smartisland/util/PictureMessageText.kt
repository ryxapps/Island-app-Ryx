/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import java.text.Normalizer
import java.util.Locale

/** One chat message of a notification: its text and whether it carries a picture or sticker. */
internal data class MessageLine(val text: String, val hasPicture: Boolean)

private const val MAX_READER_LINES = 6
private const val MAX_READER_CHARS = 1500

/** The chat text the reader shows next to a message's pictures: only the messages that carry no picture. */
internal fun textWithoutPictureMessages(messages: List<MessageLine>): String =
    messages
        .filter { !it.hasPicture }
        .map { it.text.trim() }
        .filter { it.isNotEmpty() }
        .takeLast(MAX_READER_LINES)
        .joinToString("\n")
        .take(MAX_READER_CHARS)

private val PICTURE_WORDS = setOf(
    "photo", "image", "picture", "pic", "sticker", "animated sticker", "gif", "photo message", "image message",
    "foto", "imagen", "imagem", "immagine", "bild", "image reçue", "photo reçue", "figurinha", "autocollant", "sticker animé",
    "фото", "изображение", "стикер"
)
private val PICTURE_COUNT = Regex("^\\d+\\s+(new\\s+)?(photos|images|pictures|stickers|fotos|bilder|images)$")
private val PICTURE_EVENT_WORD = Regex("\\b(photo|photos|picture|pictures|image|images|foto|fotos|imagen|imagenes|sticker|stickers|gif)\\b")
private val PICTURE_EVENT_ACTION = Regex("\\b(sent|send|shared|received|forwarded|envio|enviaste|mand|recib|compart)\\w*\\b")

/**
 * True when [text] is only the app's label for a picture ("Photo", "📷 Photo", "Sticker", "2 photos"), not real
 * content. Used for picture notifications that are not chat messages.
 */
internal fun isPictureLabel(text: String): Boolean {
    val cleaned = text.trim()
        .trimStart { !it.isLetterOrDigit() }
        .trimEnd { !it.isLetterOrDigit() }
        .lowercase()
    if (cleaned.isEmpty()) return true
    return cleaned in PICTURE_WORDS || PICTURE_COUNT.matches(cleaned)
}

/** Recognizes short chat notifications such as "David Joel sent a photo" without retaining their text in diagnostics. */
internal fun isPictureEventLabel(text: String): Boolean {
    if (text.length > 180) return false
    val normalized = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
    return PICTURE_EVENT_WORD.containsMatchIn(normalized) && PICTURE_EVENT_ACTION.containsMatchIn(normalized)
}

internal fun lastReaderLine(text: String): String =
    text.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()
