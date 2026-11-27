/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreeformBubbleCommandTest {
    @Test
    fun commandStartsANewAndroidFreeformTask() {
        assertEquals(
            "am start --windowingMode 5 -f 0x18000000 -n 'com.chat/.MainActivity'",
            FreeformBubbleCommand.forFlattenedComponent("com.chat/.MainActivity")
        )
    }

    @Test
    fun malformedComponentsAreRejectedBeforeShellExecution() {
        assertNull(FreeformBubbleCommand.forFlattenedComponent("com.chat/.MainActivity;reboot"))
    }
}
