package com.varun.obsidian.theme

import androidx.compose.ui.graphics.Color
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

    @Test
    fun glassVeilKeepsNavigationReadableOverWorstCaseArtwork() {
        for (dark in listOf(true, false)) {
            ObsidianPalette.isDark = dark
            // Haze draws opaque source content under the veil; worst case is the opposite extreme.
            val blurredSource = if (dark) Color.White else Color.Black
            val glass = composite(ObsidianPalette.glassVeil, blurredSource)
            val selectedGlass = composite(ObsidianPalette.ground.copy(alpha = 0.20f), glass)

            val inactive = composite(ObsidianPalette.ink.copy(alpha = 0.68f), glass)
            assertTrue(
                "inactive nav icon contrast too low (dark=$dark): ${contrast(inactive, glass)}",
                contrast(inactive, glass) >= 3f,
            )
            val active = composite(ObsidianPalette.ink, selectedGlass)
            assertTrue(
                "active nav icon contrast too low (dark=$dark): ${contrast(active, selectedGlass)}",
                contrast(active, selectedGlass) >= 4.5f,
            )
        }
    }

    private fun composite(src: Color, dst: Color): Color {
        val a = src.alpha
        return Color(
            red = src.red * a + dst.red * (1f - a),
            green = src.green * a + dst.green * (1f - a),
            blue = src.blue * a + dst.blue * (1f - a),
            alpha = 1f,
        )
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun luminance(c: Color): Float {
        fun channel(v: Float) = if (v <= 0.04045f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        return 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)
    }
}
