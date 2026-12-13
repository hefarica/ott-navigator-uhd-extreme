package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.*
import org.junit.Test

class HomePreferencesTest {
    @Test fun absentSettingsPreserveTheClassicHome() {
        val result = HomePreferences.decode(false, emptySet(), null)
        assertFalse(result.enabled)
        assertEquals(setOf(HomeTheme.FOOTBALL), result.themes)
        assertEquals(HomeQuality.AUTO, result.quality)
    }

    @Test fun storedNamesAreStableAcrossReorderingAndUnknownValues() {
        val result = HomePreferences.decode(true, setOf("MUSIC", "UNKNOWN", "NEWS"), "FHD")
        assertTrue(result.enabled)
        assertEquals(setOf(HomeTheme.MUSIC, HomeTheme.NEWS), result.themes)
        assertEquals(HomeQuality.FHD, result.quality)
        assertEquals(HomePreferences(), HomePreferences.decode(false, setOf("RETIRED"), "BROKEN"))
    }

    @Test fun aThemeActivatesHomeWithoutEverLeavingAnEmptySelection() {
        val initial = HomePreferences()
        val both = initial.toggle(HomeTheme.KIDS)
        val kids = both.toggle(HomeTheme.FOOTBALL)
        assertTrue(both.enabled)
        assertEquals(setOf(HomeTheme.FOOTBALL, HomeTheme.KIDS), both.themes)
        assertEquals(setOf(HomeTheme.KIDS), kids.themes)
        assertEquals(kids, kids.toggle(HomeTheme.KIDS))
        assertEquals(setOf(HomeTheme.FOOTBALL), initial.themes)
        assertFalse(initial.enabled)
    }

    @Test fun switchingBackToClassicRetainsCustomChoices() {
        val custom = HomePreferences(true, setOf(HomeTheme.SERIES, HomeTheme.CULTURE), HomeQuality.UHD)
        val off = custom.copy(enabled = false)
        assertEquals(custom, off.toggle(HomeTheme.CULTURE))
        assertEquals(custom, off.copy(enabled = true))
    }
}
