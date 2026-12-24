package com.varun.obsidian.core.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianSkipButtonAnimationTest {

    private fun frame(progress: Float, isNext: Boolean, arrow: SkipArrow) =
        computeSkipArrowFrame(
            progress = progress,
            slotSpacingPx = 100f,
            bouncePx = 10f,
            dockShiftPx = 5f,
            isNext = isNext,
            arrow = arrow,
        )

    @Test
    fun nextAtRest_showsLeadingAndTravelingArrows() {
        val exit = frame(0f, isNext = true, arrow = SkipArrow.EXIT)
        val travel = frame(0f, isNext = true, arrow = SkipArrow.TRAVEL)
        val enter = frame(0f, isNext = true, arrow = SkipArrow.ENTER)

        assertEquals(100f, exit.translationX, 0.001f)
        assertEquals(1f, exit.scale, 0.001f)
        assertEquals(1f, exit.alpha, 0.001f)

        assertEquals(0f, travel.translationX, 0.001f)
        assertEquals(1f, travel.scale, 0.001f)
        assertEquals(1f, travel.alpha, 0.001f)

        assertTrue("entering arrow is faded out at rest", enter.alpha < 0.001f)
        assertTrue("entering arrow stays near zero scale at rest", enter.scale <= 0.002f)
    }

    @Test
    fun nextAtEnd_handsOverToEnteringArrowAtSlotZero() {
        val exit = frame(1f, isNext = true, arrow = SkipArrow.EXIT)
        val travel = frame(1f, isNext = true, arrow = SkipArrow.TRAVEL)
        val enter = frame(1f, isNext = true, arrow = SkipArrow.ENTER)

        assertTrue("exiting arrow is gone", exit.alpha < 0.001f)
        assertEquals(100f, travel.translationX, 0.001f)
        assertEquals(1f, travel.alpha, 0.001f)
        assertEquals(0f, enter.translationX, 0.001f)
        assertEquals(1f, enter.scale, 0.001f)
        assertEquals(1f, enter.alpha, 0.001f)
    }

    @Test
    fun previousMirrorsNextSymmetrically() {
        val exitStart = frame(0f, isNext = false, arrow = SkipArrow.EXIT)
        val travelStart = frame(0f, isNext = false, arrow = SkipArrow.TRAVEL)
        val enterEnd = frame(1f, isNext = false, arrow = SkipArrow.ENTER)

        assertEquals(0f, exitStart.translationX, 0.001f)
        assertEquals(100f, travelStart.translationX, 0.001f)
        assertEquals(100f, enterEnd.translationX, 0.001f)
        assertEquals(1f, enterEnd.alpha, 0.001f)
    }

    @Test
    fun midFlightValuesStayBoundedAndDockBounceOvershootsPast() {
        val travelBeforeDock = frame(0.32f, isNext = true, arrow = SkipArrow.TRAVEL)
        val travelPeak = frame(0.825f, isNext = true, arrow = SkipArrow.TRAVEL)
        val enterPeak = frame(0.825f, isNext = true, arrow = SkipArrow.ENTER)

        assertEquals(1f, travelBeforeDock.alpha, 0.001f)
        assertTrue(travelBeforeDock.scale in 0.94f..1f)

        // At dockP = 0.5 the bounce reaches its 10px peak, pushing the traveling arrow past slot 1.
        assertEquals(100f * 0.825f + 10f, travelPeak.translationX, 0.05f)
        assertTrue(travelPeak.scale > 1f)
        assertTrue(enterPeak.scale <= 1.05f)
    }

    @Test
    fun outOfRangeProgressIsClamped() {
        assertEquals(
            frame(0f, isNext = true, arrow = SkipArrow.TRAVEL).translationX,
            frame(-3f, isNext = true, arrow = SkipArrow.TRAVEL).translationX,
            0.001f,
        )
        assertEquals(
            frame(1f, isNext = false, arrow = SkipArrow.ENTER).translationX,
            frame(4f, isNext = false, arrow = SkipArrow.ENTER).translationX,
            0.001f,
        )
    }
}
