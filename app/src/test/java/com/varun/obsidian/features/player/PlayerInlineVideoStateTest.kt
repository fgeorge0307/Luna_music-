package com.varun.obsidian.features.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerInlineVideoStateTest {

    @Test
    fun shouldRestartOnPrevious_restartsOnlyAboveThreeSeconds() {
        assertFalse(InlineVideoPolicy.shouldRestartOnPrevious(0L))
        assertFalse(InlineVideoPolicy.shouldRestartOnPrevious(3_000L))
        assertTrue(InlineVideoPolicy.shouldRestartOnPrevious(3_001L))
        assertTrue(InlineVideoPolicy.shouldRestartOnPrevious(45_000L))
    }

    @Test
    fun shouldLoopOnEnded_respectsRepeatOneOnly() {
        assertTrue(InlineVideoPolicy.shouldLoopOnEnded(Player.REPEAT_MODE_ONE))
        assertFalse(InlineVideoPolicy.shouldLoopOnEnded(Player.REPEAT_MODE_OFF))
        assertFalse(InlineVideoPolicy.shouldLoopOnEnded(Player.REPEAT_MODE_ALL))
    }

    @Test
    fun computeAudioHandoff_preservesZeroSeekWhenScrubbedToStart() {
        val handoff = InlineVideoPolicy.computeAudioHandoff(
            resumeAudioRequested = true,
            videoWantsPlayback = true,
            isResolvingVideo = false,
            isSameYouTubeTrack = true,
            hasResolvedTrack = true,
            videoPositionMs = 0L,
            pendingStartMs = 42_000L,
        )
        assertEquals(0L, handoff.seekPositionMs)
        assertTrue(handoff.shouldResume)
    }

    @Test
    fun computeAudioHandoff_resumesNonYouTubeTrackWithoutApplyingStaleVideoTimestamp() {
        val handoff = InlineVideoPolicy.computeAudioHandoff(
            resumeAudioRequested = true,
            videoWantsPlayback = true,
            isResolvingVideo = false,
            isSameYouTubeTrack = false,
            hasResolvedTrack = true,
            videoPositionMs = 95_000L,
            pendingStartMs = 10_000L,
        )
        assertNull(handoff.seekPositionMs)
        assertTrue(handoff.shouldResume)
    }

    @Test
    fun computeAudioHandoff_usesPendingStartPositionWhenExitingWhileResolving() {
        val handoff = InlineVideoPolicy.computeAudioHandoff(
            resumeAudioRequested = true,
            videoWantsPlayback = false,
            isResolvingVideo = true,
            isSameYouTubeTrack = true,
            hasResolvedTrack = false,
            videoPositionMs = 0L,
            pendingStartMs = 67_500L,
        )
        assertEquals(67_500L, handoff.seekPositionMs)
        assertTrue(handoff.shouldResume)
    }

    @Test
    fun computeAudioHandoff_staysPausedWhenVideoPausedAndNotResolving() {
        val handoff = InlineVideoPolicy.computeAudioHandoff(
            resumeAudioRequested = true,
            videoWantsPlayback = false,
            isResolvingVideo = false,
            isSameYouTubeTrack = true,
            hasResolvedTrack = true,
            videoPositionMs = 12_000L,
            pendingStartMs = 0L,
        )
        assertEquals(12_000L, handoff.seekPositionMs)
        assertFalse(handoff.shouldResume)
    }
}
