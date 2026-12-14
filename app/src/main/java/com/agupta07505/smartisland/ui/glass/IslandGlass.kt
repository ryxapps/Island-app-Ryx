/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.agupta07505.smartisland.model.GlassLevel

/**
 * Which effect level the island draws with (model/GlassLevel.kt). The overlay provides the saved one; anything drawn
 * outside it (a preview inside the app) keeps [GlassLevel.Default].
 */
val LocalIslandGlassLevel = staticCompositionLocalOf { GlassLevel.Default }

/** 0 keeps the device-adaptive expanded width; positive values select a fixed dp width. */
val LocalExpansionCapsuleWidthDp = staticCompositionLocalOf { 0f }

/** High needs Android 13 for AGSL: on anything older the island draws the level below. */
fun GlassLevel.withSupport(): GlassLevel =
    if (this == GlassLevel.High && android.os.Build.VERSION.SDK_INT < 33) GlassLevel.Medium else this

/**
 * The island's Liquid Glass looks, with the values of the guide: Suave (violet tint) and Hielo (ice-blue tint).
 *
 * The glass is built from the layers the guide lists: the tint, a diagonal gloss, a specular rim and a soft shade
 * under the bottom edge. The overlay window is transparent, so the real content behind the island is what the tint
 * sits on: there is no backdrop copy to blur (the public APIs do not offer a reliable blur clipped to a floating
 * island), which is exactly the fallback the guide recommends for a floating island.
 */
enum class IslandGlassStyle(val id: String) {
    Soft("soft"),
    Ice("ice");

    companion object {
        fun fromId(id: String?): IslandGlassStyle = if (id == Ice.id) Ice else Soft
    }
}

internal fun islandGlassStyle(id: String?): IslandGlassStyle = IslandGlassStyle.fromId(id)

/** Guide tints: rgb(60 35 80) for Suave, rgb(130 165 205) for Hielo. */
private val SoftGlassTint = Color(0xFF3C2350)
private val IceGlassTint = Color(0xFF82A5CD)

/**
 * The tint a pane of [style] is filled with. Dark design uses the guide's own tint; the light design keeps the hue
 * but lifts it toward white so the dark text of the pale HyperOS look keeps its contrast.
 */
internal fun islandGlassTint(style: IslandGlassStyle, dark: Boolean): Color {
    val base = if (style == IslandGlassStyle.Ice) IceGlassTint else SoftGlassTint
    return if (dark) base else lerp(Color.White, base, 0.26f)
}

/**
 * The tint's opacity: `0.6 x k` collapsed, `0.12 + 0.6 x k` on an expanded island (the guide gives the expanded
 * pane a little more tint so its text stays readable).
 */
internal fun islandGlassTintAlpha(amount: Float, expandedFraction: Float): Float {
    val k = amount.coerceIn(0f, 1f)
    return (0.6f * k + 0.12f * expandedFraction.coerceIn(0f, 1f)).coerceIn(0f, 0.95f)
}

/** The guide's blur in dp: 6 + 24 x k for Suave, 16 + 40 x k for Hielo. */
internal fun islandGlassBlurDp(style: IslandGlassStyle, amount: Float): Float {
    val k = amount.coerceIn(0f, 1f)
    return if (style == IslandGlassStyle.Ice) 16f + 40f * k else 6f + 24f * k
}

/** The guide's saturation (210 % for Suave, 120 % for Hielo) as a multiplier. */
internal fun islandGlassSaturation(style: IslandGlassStyle): Float =
    if (style == IslandGlassStyle.Ice) 1.2f else 2.1f
