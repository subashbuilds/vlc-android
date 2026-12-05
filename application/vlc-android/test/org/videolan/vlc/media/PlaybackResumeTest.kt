package org.videolan.vlc.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackResumeTest {

    private fun video(lengthMs: Long, timeMs: Long, present: Boolean = true) =
            WatchState(isVideo = true, isPresent = present, lengthMs = lengthMs, timeMs = timeMs)

    @Test
    fun aHalfWatchedVideoIsResumable() {
        assertTrue(PlaybackResume.canResume(video(3_600_000L, 1_800_000L)))
    }

    @Test
    fun aVideoWatchedAlmostToTheEndIsFinished() {
        assertTrue(PlaybackResume.isFinished(3_600_000L, 3_500_000L))
        assertTrue(PlaybackResume.isFinished(3_600_000L, 3_590_000L))
        assertFalse(PlaybackResume.isFinished(3_600_000L, 3_400_000L))
    }

    @Test
    fun aVideoWatchedNearTheEndIsFinished() {
        assertTrue(PlaybackResume.canResume(video(3_600_000L, 3_000_000L)))
        assertFalse(PlaybackResume.canResume(video(3_600_000L, 3_595_000L)))
    }

    @Test
    fun aShortClipIsNotFinishedWhenItJustStarted() {
        assertFalse(PlaybackResume.isFinished(5_000L, 1_000L))
        assertTrue(PlaybackResume.isFinished(5_000L, 4_800L))
    }

    @Test
    fun aMediaWithoutAKnownLengthIsNeverFinished() {
        assertFalse(PlaybackResume.isFinished(0L, 600_000L))
        assertTrue(PlaybackResume.canResume(video(0L, 600_000L)))
    }

    @Test
    fun anUnstartedVideoIsNotResumed() {
        assertFalse(PlaybackResume.canResume(video(3_600_000L, 0L)))
    }

    @Test
    fun onlyPresentVideosAreResumed() {
        assertFalse(PlaybackResume.canResume(video(3_600_000L, 600_000L, present = false)))
        assertFalse(PlaybackResume.canResume(WatchState(isVideo = true, isPresent = true,
                lengthMs = 0L, timeMs = 0L)))
    }

    @Test
    fun audioIsNeverTheResumedVideo() {
        assertFalse(PlaybackResume.canResume(WatchState(isVideo = false, isPresent = true,
                lengthMs = 240_000L, timeMs = 60_000L)))
    }

    @Test
    fun theNewestResumableVideoOfTheHistoryWins() {
        val states = listOf(
                video(3_600_000L, 3_595_000L),
                video(0L, 600_000L, present = false),
                video(3_600_000L, 900_000L),
                video(3_600_000L, 1_200_000L))
        assertEquals(2, PlaybackResume.firstResumable(states))
    }

    @Test
    fun aHistoryOfFinishedVideosHasNothingToResume() {
        val states = listOf(video(3_600_000L, 3_590_000L), video(0L, 0L))
        assertEquals(-1, PlaybackResume.firstResumable(states))
    }

    @Test
    fun anEmptyHistoryHasNothingToResume() {
        assertEquals(-1, PlaybackResume.firstResumable(emptyList()))
    }
}
