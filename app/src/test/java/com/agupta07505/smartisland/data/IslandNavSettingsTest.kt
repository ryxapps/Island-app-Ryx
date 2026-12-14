/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import com.agupta07505.smartisland.model.GlassLevel
import com.agupta07505.smartisland.model.GuideMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The navigation / reminder settings have their own store, their own backup block and a one-time legacy migration. */
class IslandNavSettingsTest {

    @Test
    fun backupCarriesEveryNavigationAndReminderValue() {
        val nav = IslandNavSettings(
            guideGestures = false,
            keepExpandedPackages = setOf("com.whatsapp"),
            reminderPackages = setOf("com.whatsapp", "com.google.android.dialer"),
            reminderConversations = setOf("com.whatsapp|chat:42"),
            reminderMinutes = 5
        )

        val restored = IslandNavSettings.fromJson(JSONObject(nav.toJson().toString()))

        assertEquals(nav, restored)
    }

    @Test
    fun theGestureModeTravelsInTheBackupAndOlderBackupsFollowHyperOs() {
        val ios = IslandNavSettings(guideGestures = true, guideMode = GuideMode.Ios.id)
        assertEquals(GuideMode.Ios.id, IslandNavSettings.fromJson(JSONObject(ios.toJson().toString())).guideMode)

        // No mode stored (a backup from before the two modes): HyperOS, which is what the island did.
        assertEquals(GuideMode.HyperOs.id, IslandNavSettings.fromJson(JSONObject().put("guideGestures", true)).guideMode)
        // A mode this build does not know is not carried into the settings.
        assertEquals(GuideMode.HyperOs.id, IslandNavSettings.fromJson(JSONObject().put("guideMode", "windows")).guideMode)
    }

    @Test
    fun theGlassLevelTravelsInTheBackupAndOlderBackupsStayOnMedium() {
        val high = IslandNavSettings(glassLevel = GlassLevel.High.id)
        assertEquals(GlassLevel.High.id, IslandNavSettings.fromJson(JSONObject(high.toJson().toString())).glassLevel)

        // No level stored (a backup from before the levels): the blur the island always drew.
        assertEquals(GlassLevel.Default.id, IslandNavSettings.fromJson(JSONObject().put("guideGestures", true)).glassLevel)
        // A level this build does not know is not carried into the settings.
        assertEquals(GlassLevel.Default.id, IslandNavSettings.fromJson(JSONObject().put("glassLevel", "ultra")).glassLevel)
    }

    @Test
    fun oldBackupWithoutTheBlockKeepsTheDefaults() {
        assertEquals(IslandNavSettings.Default, IslandNavSettings.fromJson(null))
        assertEquals(IslandNavSettings.Default, IslandNavSettings.fromJson(JSONObject("{}")))
    }

    @Test
    fun reminderMinutesStayInsideTheirRange() {
        val json = JSONObject().put("reminderMinutes", 99)
        assertEquals(30, IslandNavSettings.fromJson(json).reminderMinutes)
        assertEquals(1, IslandNavSettings.fromJson(JSONObject().put("reminderMinutes", -4)).reminderMinutes)
    }

    /** The design id used to carry the packed settings in an `n:` segment; the migration reads it and strips it. */
    @Test
    fun legacyDesignSegmentIsReadAndRemovedWithoutTouchingTheLook() {
        val legacy = "dark|ice|35|n:" +
            navBagWith(
                navBagWith(
                    navBagWith("", NAV_TAG_GUIDE, "0"),
                    NAV_TAG_KEEP, navBagListValue(setOf("com.whatsapp"))
                ),
                NAV_TAG_REMIND_MIN, "7"
            )

        val bag = hyperOsNavBag(legacy)
        assertFalse(navBagFlag(bag, NAV_TAG_GUIDE, true))
        assertEquals(setOf("com.whatsapp"), navBagSet(bag, NAV_TAG_KEEP))
        assertEquals(7, navBagInt(bag, NAV_TAG_REMIND_MIN, 2))

        val clean = hyperOsDesignWithNavBag(legacy, "")
        assertFalse(clean.split('|').any { it.startsWith("n:") })
        assertTrue(isValidHyperOsDesign(clean))
        assertEquals("dark", hyperOsDesignBase(clean))
        assertEquals(GLASS_STYLE_ICE, hyperOsGlassStyleOf(clean))
        assertEquals(35, hyperOsGlassPercentOf(clean))
    }

    @Test
    fun designWithALegacySegmentIsStillACcepted() {
        assertTrue(isValidHyperOsDesign("light|soft|60|n:gg=1"))
        assertFalse(isValidHyperOsDesign("nope|soft|60"))
    }
}
