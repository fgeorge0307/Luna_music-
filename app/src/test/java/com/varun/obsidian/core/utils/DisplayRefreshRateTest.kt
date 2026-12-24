package com.varun.obsidian.core.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayRefreshRateTest {

    @Test
    fun `selects 165Hz mode matching current physical resolution`() {
        val modes = listOf(
            DisplayRefreshRate.ModeSpec(1, 1080, 2400, 60f),
            DisplayRefreshRate.ModeSpec(2, 1080, 2400, 120f),
            DisplayRefreshRate.ModeSpec(3, 1080, 2400, 144f),
            DisplayRefreshRate.ModeSpec(4, 1080, 2400, 165.00002f),
            DisplayRefreshRate.ModeSpec(5, 720, 1600, 165f),
        )
        val best = DisplayRefreshRate.selectBestMode(modes, 1080, 2400)
        assertEquals(4, best?.modeId)
    }

    @Test
    fun `selects highest available mode up to 165Hz on 120Hz displays`() {
        val modes = listOf(
            DisplayRefreshRate.ModeSpec(1, 1272, 2772, 120.00001f),
            DisplayRefreshRate.ModeSpec(2, 1272, 2772, 90f),
            DisplayRefreshRate.ModeSpec(3, 1272, 2772, 60f),
            DisplayRefreshRate.ModeSpec(4, 1080, 2354, 144f),
        )
        val best = DisplayRefreshRate.selectBestMode(modes, 1272, 2772)
        assertEquals(1, best?.modeId)
    }

    @Test
    fun `caps refresh rate selection at 165Hz when higher modes exist`() {
        val modes = listOf(
            DisplayRefreshRate.ModeSpec(1, 1080, 2400, 120f),
            DisplayRefreshRate.ModeSpec(2, 1080, 2400, 165f),
            DisplayRefreshRate.ModeSpec(3, 1080, 2400, 240f),
        )
        val best = DisplayRefreshRate.selectBestMode(modes, 1080, 2400)
        assertEquals(2, best?.modeId)
        assertNull(DisplayRefreshRate.selectBestMode(emptyList(), 1080, 2400))
    }
}
