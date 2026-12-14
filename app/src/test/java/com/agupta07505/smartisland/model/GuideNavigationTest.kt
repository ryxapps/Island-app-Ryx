/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** The guide's gesture table, row by row, in both modes. */
class GuideNavigationTest {

    @Test
    fun tapOnTheCapsuleOpensTheCardInHyperOsAndChangesActivityInIos() {
        assertEquals(GuideGestureAction.ToggleCard, GuideNavigation.capsuleTap(GuideMode.HyperOs, hasActivity = true))
        assertEquals(GuideGestureAction.NextActivity, GuideNavigation.capsuleTap(GuideMode.Ios, hasActivity = true))
        assertEquals(GuideGestureAction.None, GuideNavigation.capsuleTap(GuideMode.Ios, hasActivity = false))
    }

    @Test
    fun aHoldHasNoActionOfItsOwnInHyperOsAndOpensTheCardInIos() {
        assertEquals(GuideGestureAction.None, GuideNavigation.capsuleHold(GuideMode.HyperOs))
        assertEquals(GuideGestureAction.ToggleCard, GuideNavigation.capsuleHold(GuideMode.Ios))
    }

    @Test
    fun tapOnTheCardContractsItInHyperOsAndOpensTheFloatingWindowInIos() {
        assertEquals(GuideGestureAction.Collapse, GuideNavigation.cardTap(GuideMode.HyperOs))
        assertEquals(GuideGestureAction.FloatingWindow, GuideNavigation.cardTap(GuideMode.Ios))
    }

    @Test
    fun swipeUpContractsTheCardInBothModes() {
        assertEquals(GuideGestureAction.Collapse, GuideNavigation.cardSwipeUp())
    }

    @Test
    fun swipeDownOpensTheFloatingWindowInHyperOsAndOnlyGivesNoticeInIos() {
        assertEquals(GuideGestureAction.FloatingWindow, GuideNavigation.cardSwipeDown(GuideMode.HyperOs))
        assertEquals(GuideGestureAction.Notice, GuideNavigation.cardSwipeDown(GuideMode.Ios))
    }

    @Test
    fun sidewaysSwipesChangeActivityInBothModes() {
        assertEquals(GuideGestureAction.NextActivity, GuideNavigation.sideSwipe(towardsLeft = true))
        assertEquals(GuideGestureAction.PreviousActivity, GuideNavigation.sideSwipe(towardsLeft = false))
    }

    @Test
    fun theAuxiliaryCircleMovesToTheNextActivity() {
        assertEquals(GuideGestureAction.NextActivity, GuideNavigation.auxiliaryTap())
    }

    @Test
    fun anUnknownStoredModeFallsBackToHyperOs() {
        assertEquals(GuideMode.HyperOs, GuideMode.fromId(null))
        assertEquals(GuideMode.HyperOs, GuideMode.fromId(""))
        assertEquals(GuideMode.HyperOs, GuideMode.fromId("windows"))
        assertEquals(GuideMode.Ios, GuideMode.fromId(GuideMode.Ios.id))
    }
}
