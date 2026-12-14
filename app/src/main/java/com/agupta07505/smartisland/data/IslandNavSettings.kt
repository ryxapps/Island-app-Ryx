/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import com.agupta07505.smartisland.model.GlassLevel
import com.agupta07505.smartisland.model.GuideMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * The island's navigation and reminder settings, in their own store.
 *
 * They used to travel packed inside the design id; that made them fragile (picking another design rebuilt the id and
 * dropped them, and a backup restore replaced the whole class without them). They have their own DataStore keys and
 * their own flow now, and they are saved and restored with the backup as [toJson] / [fromJson].
 *
 * They cannot be fields of [SmartIslandSettings]: that class already sits at ART's register limit for a constructor
 * call, and one more parameter makes the device reject the whole class with a VerifyError.
 */
data class IslandNavSettings(
    /** Island navigation of the guide: side swipes change activity, up contracts, down opens the floating window. */
    val guideGestures: Boolean = true,
    /** Apps whose open card never closes by itself: the island stays expanded while one of their cards is open. */
    val keepExpandedPackages: Set<String> = emptySet(),
    /** Apps whose cards remind again (sound + the card re-opens) while they are still unread. */
    val reminderPackages: Set<String> = emptySet(),
    /** Conversations (the priority list's keys) that remind again while their card is still unread. */
    val reminderConversations: Set<String> = emptySet(),
    /** How long a reminder waits before it repeats the alert (1-30 minutes). */
    val reminderMinutes: Int = 2,
    /** The guide's gesture table to follow: [GuideMode.HyperOs] or [GuideMode.Ios] (model/GuideNavigation.kt). */
    val guideMode: String = GuideMode.HyperOs.id,
    /** The engine's effect level for the island's glass (model/GlassLevel.kt). */
    val glassLevel: String = GlassLevel.Default.id,
    /** Expanded capsule width used while HyperOS styling is off: hyperos, ryx, or custom. */
    val expansionCapsuleSize: String = "hyperos",
    /** User-selected width for a custom expanded capsule, in dp. */
    val expansionCapsuleCustomWidthDp: Int = 360
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("guideGestures", guideGestures)
        put("guideMode", guideMode)
        put("glassLevel", glassLevel)
        put("expansionCapsuleSize", expansionCapsuleSize)
        put("expansionCapsuleCustomWidthDp", expansionCapsuleCustomWidthDp)
        put("keepExpanded", JSONArray(keepExpandedPackages.toList()))
        put("reminderPackages", JSONArray(reminderPackages.toList()))
        put("reminderConversations", JSONArray(reminderConversations.toList()))
        put("reminderMinutes", reminderMinutes)
    }

    companion object {
        val Default = IslandNavSettings()

        /** Reads a backup's own block; a backup that has none keeps the defaults (nothing was stored for it). */
        fun fromJson(json: JSONObject?): IslandNavSettings {
            if (json == null) return Default
            fun values(key: String): Set<String> = json.optJSONArray(key)?.let { array ->
                (0 until array.length())
                    .mapNotNull { index -> array.optString(index).takeIf { it.isNotBlank() } }
                    .toSet()
            } ?: emptySet()
            return IslandNavSettings(
                guideGestures = json.optBoolean("guideGestures", Default.guideGestures),
                keepExpandedPackages = values("keepExpanded"),
                reminderPackages = values("reminderPackages"),
                reminderConversations = values("reminderConversations"),
                reminderMinutes = json.optInt("reminderMinutes", Default.reminderMinutes).coerceIn(1, 30),
                // A backup with no mode (or one this build does not know) follows the HyperOS column.
                guideMode = GuideMode.fromId(json.optString("guideMode").takeIf { it.isNotBlank() }).id,
                // A backup with no level follows the look the island had before the levels existed.
                glassLevel = GlassLevel.fromId(json.optString("glassLevel").takeIf { it.isNotBlank() }).id,
                expansionCapsuleSize = json.optString("expansionCapsuleSize", Default.expansionCapsuleSize)
                    .takeIf { it in setOf("hyperos", "ryx", "custom") } ?: Default.expansionCapsuleSize,
                expansionCapsuleCustomWidthDp = json.optInt("expansionCapsuleCustomWidthDp", Default.expansionCapsuleCustomWidthDp)
                    .coerceIn(112, 360)
            )
        }
    }
}
