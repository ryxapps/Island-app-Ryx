/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.content.ComponentName

/** Builds the explicit Shizuku shell launch used by the Bubble gesture action. */
internal object FreeformBubbleCommand {
    private val componentPattern = Regex("^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$")

    fun forComponent(component: ComponentName): String? {
        return forFlattenedComponent(component.flattenToShortString())
    }

    internal fun forFlattenedComponent(name: String): String? {
        if (!componentPattern.matches(name)) return null
        // Force a separate task so Android cannot reuse the app's existing fullscreen task and ignore
        // the requested freeform windowing mode. These are Intent.FLAG_ACTIVITY_NEW_TASK and MULTIPLE_TASK.
        return "am start --windowingMode 5 -f 0x18000000 -n '$name'"
    }
}
