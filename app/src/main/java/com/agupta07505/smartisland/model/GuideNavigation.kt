/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.model

/**
 * The two gesture modes of the island guide: "Modo HyperOS" and "Modo iOS 27".
 *
 * Stored as its id in [com.agupta07505.smartisland.data.IslandNavSettings.guideMode], so a backup written by a newer
 * build that knows another mode still restores on an older one (an unknown id falls back to [HyperOs]).
 */
enum class GuideMode(val id: String) {
    HyperOs("hyperos"),
    Ios("ios");

    companion object {
        val Default = HyperOs

        fun fromId(id: String?): GuideMode = entries.firstOrNull { it.id == id } ?: Default
    }
}

/** What a touch does on the guide's island. */
enum class GuideGestureAction {
    ToggleCard,
    NextActivity,
    PreviousActivity,
    Collapse,
    FloatingWindow,

    /** The reference gives notice instead of acting (iOS 27 would open Siri search). */
    Notice,

    /** The table gives this gesture no action of its own. */
    None
}

/**
 * The guide's gesture table, as one place: every row of it, for both modes.
 *
 * | Gesture                    | HyperOS                  | iOS 27              |
 * | Tap the capsule            | opens / closes the card  | changes activity    |
 * | Hold the capsule           | no action of its own     | opens the card      |
 * | Tap the card               | contracts it             | floating window      |
 * | Swipe sideways (cap/card)  | changes activity         | changes activity    |
 * | Swipe up                   | contracts (capsule stays)| same                |
 * | Swipe down                 | floating window          | only gives notice   |
 * | Tap the auxiliary circle   | next activity            | same                |
 */
object GuideNavigation {
    /** A movement under this many px counts as a tap (both modes). */
    const val TAP_SLOP_DP = 12f

    fun capsuleTap(mode: GuideMode, hasActivity: Boolean): GuideGestureAction = when {
        !hasActivity -> GuideGestureAction.None
        mode == GuideMode.Ios -> GuideGestureAction.NextActivity
        else -> GuideGestureAction.ToggleCard
    }

    fun capsuleHold(mode: GuideMode): GuideGestureAction =
        if (mode == GuideMode.Ios) GuideGestureAction.ToggleCard else GuideGestureAction.None

    fun cardTap(mode: GuideMode): GuideGestureAction =
        if (mode == GuideMode.Ios) GuideGestureAction.FloatingWindow else GuideGestureAction.Collapse

    fun cardSwipeUp(): GuideGestureAction = GuideGestureAction.Collapse

    fun cardSwipeDown(mode: GuideMode): GuideGestureAction =
        if (mode == GuideMode.Ios) GuideGestureAction.Notice else GuideGestureAction.FloatingWindow

    /** Left = the next activity, right = the previous one (the order the guide's list advances in). */
    fun sideSwipe(towardsLeft: Boolean): GuideGestureAction =
        if (towardsLeft) GuideGestureAction.NextActivity else GuideGestureAction.PreviousActivity

    fun auxiliaryTap(): GuideGestureAction = GuideGestureAction.NextActivity
}
