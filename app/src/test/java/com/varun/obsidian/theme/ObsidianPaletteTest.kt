package com.varun.obsidian.theme

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianPaletteTest {

    @After
    fun resetToDark() {
        ObsidianPalette.isDark = true
    }

    @Test
    fun darkModeKeepsOriginalOledPalette() {
        ObsidianPalette.isDark = true
        assertEquals(Surface0, ObsidianPalette.ground)
        assertEquals(TextPrimaryDark, ObsidianPalette.ink)
        assertEquals(TextSecondaryDark, ObsidianPalette.inkSecondary)
    }

    @Test
    fun lightModeUsesBrightGroundAndDarkInk() {
        ObsidianPalette.isDark = false
        assertEquals(SurfaceLight0, ObsidianPalette.ground)
        assertEquals(TextPrimaryLight, ObsidianPalette.ink)
        assertTrue(
            "light ground must be brighter than the ink drawn on it",
            ObsidianPalette.ground.red > ObsidianPalette.ink.red,
        )
    }
}
