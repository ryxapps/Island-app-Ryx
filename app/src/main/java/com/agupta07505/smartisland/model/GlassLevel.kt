/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.model

/**
 * The engine's effect levels, as the graphics guide orders them.
 *
 * A floating island (an overlay window over other apps) cannot blur or refract the pixels behind it through the public
 * APIs, so the levels work on what the island draws itself, which is what the guide means by "contenido de la propia
 * app": [Basic] is the pane's tint, border and gloss; [Medium] adds the blur of the card's own picture; [High] adds
 * AGSL refraction over that picture (Android 13 and newer).
 */
enum class GlassLevel(val id: String) {
    Basic("basic"),
    Medium("medium"),
    High("high");

    companion object {
        /** The island's look before the levels existed: the blur of the card's picture, no shader. */
        val Default = Medium

        fun fromId(id: String?): GlassLevel = entries.firstOrNull { it.id == id } ?: Default
    }
}
