/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IslandGestureConsumptionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun expandedCardConsumesTapButParentClosesSequenceAndProcessesNextTap() {
        val childActions = AtomicInteger()
        val parentActions = AtomicInteger()
        val parentSequencesClosed = AtomicInteger()

        compose.setContent {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                when (
                                    mainGestureUpDisposition(
                                        isUp = change.changedToUpIgnoreConsumed(),
                                        isConsumed = change.isConsumed,
                                        pickerTouchAtStart = false
                                    )
                                ) {
                                    MainGestureUpDisposition.NotUp -> Unit
                                    MainGestureUpDisposition.ChildConsumed -> {
                                        parentSequencesClosed.incrementAndGet()
                                        break
                                    }
                                    MainGestureUpDisposition.ParentHandles -> {
                                        change.consume()
                                        parentActions.incrementAndGet()
                                        parentSequencesClosed.incrementAndGet()
                                        break
                                    }
                                }
                            }
                        }
                    }
                    .testTag("gesture-parent")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { childActions.incrementAndGet() }
                        .testTag("expanded-card")
                )
            }
        }

        compose.onNodeWithTag("expanded-card").performTouchInput {
            click()
            click()
        }
        compose.waitForIdle()

        assertEquals("Each card tap belongs to the child exactly once", 2, childActions.get())
        assertEquals("A consumed child tap must not also run the parent action", 0, parentActions.get())
        assertEquals("The parent must close both consumed-up sequences", 2, parentSequencesClosed.get())
    }
}
