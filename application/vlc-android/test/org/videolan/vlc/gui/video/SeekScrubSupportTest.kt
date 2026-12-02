package org.videolan.vlc.gui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekScrubSupportTest {

    // ---- adaptive seek profile ----

    @Test
    fun networkUsesFastKeyframeSeeks() {
        val profile = SeekScrubTuning.profileFor(
                ScrubMediaInfo(lengthMs = 3_600_000L, isNetwork = true, isLocalFile = false,
                        videoHeight = 1080, estimatedBitrateKbps = 900L))
        assertEquals(ScrubSeekMode.FAST, profile.mode)
        assertEquals(180L, profile.intervalMs)
    }

    @Test
    fun uhdUsesFastKeyframeSeeks() {
        val profile = SeekScrubTuning.profileFor(
                ScrubMediaInfo(lengthMs = 7_200_000L, videoHeight = 2160, estimatedBitrateKbps = 50_000L))
        assertEquals(ScrubSeekMode.FAST, profile.mode)
        assertEquals(180L, profile.intervalMs)
    }

    @Test
    fun localLowBitrateUsesPreciseFrameSeeks() {
        val profile = SeekScrubTuning.profileFor(
                ScrubMediaInfo(lengthMs = 1_500_000L, videoHeight = 720, estimatedBitrateKbps = 1_200L))
        assertEquals(ScrubSeekMode.PRECISE, profile.mode)
        assertEquals(55L, profile.intervalMs)
    }

    @Test
    fun localHighBitrateStaysOnFastSeeks() {
        val profile = SeekScrubTuning.profileFor(
                ScrubMediaInfo(lengthMs = 7_200_000L, videoHeight = 1080, estimatedBitrateKbps = 12_000L))
        assertEquals(ScrubSeekMode.FAST, profile.mode)
        assertEquals(90L, profile.intervalMs)
    }

    @Test
    fun remoteLowBitrateFileIsNotTreatedAsLocal() {
        val profile = SeekScrubTuning.profileFor(
                ScrubMediaInfo(lengthMs = 1_500_000L, isLocalFile = false, videoHeight = 720,
                        estimatedBitrateKbps = 1_200L))
        assertEquals(ScrubSeekMode.FAST, profile.mode)
        assertEquals(90L, profile.intervalMs)
    }

    @Test
    fun unknownMediaUsesBalancedProfile() {
        val profile = SeekScrubTuning.profileFor(ScrubMediaInfo(lengthMs = 600_000L))
        assertEquals(ScrubSeekMode.FAST, profile.mode)
        assertEquals(90L, profile.intervalMs)
    }

    @Test
    fun nextDelayNeverGoesBelowTheProfileInterval() {
        val profile = ScrubProfile(ScrubSeekMode.FAST, 90L, 200L)
        assertEquals(90L, SeekScrubTuning.nextDelayMs(profile, 0L))
        assertEquals(90L, SeekScrubTuning.nextDelayMs(profile, 20L))
    }

    @Test
    fun nextDelayGrowsWithTheCostOfTheLastSeek() {
        val profile = ScrubProfile(ScrubSeekMode.FAST, 90L, 200L)
        assertEquals(400L, SeekScrubTuning.nextDelayMs(profile, 200L))
        assertEquals(90L, SeekScrubTuning.nextDelayMs(profile, -5L))
    }

    // ---- edge acceleration ----

    @Test
    fun jumpGrowsWithTheDistanceDragged() {
        val near = SeekJumpCalculator.jumpMs(3f, 1, 0L, 10_000_000L)
        val middle = SeekJumpCalculator.jumpMs(5f, 1, 0L, 10_000_000L)
        val far = SeekJumpCalculator.jumpMs(7f, 1, 0L, 10_000_000L)
        assertTrue(near < middle)
        assertTrue(middle < far)
    }

    @Test
    fun edgeAccelerationAddsJumpPastTheComfortZone() {
        val withoutAcceleration = SeekJumpCalculator.jumpMs(8f, 1, 0L, 10_000_000L, edgeAcceleration = 0f)
        val withAcceleration = SeekJumpCalculator.jumpMs(8f, 1, 0L, 10_000_000L)
        assertEquals(603_000L, withoutAcceleration)
        assertEquals(964_800L, withAcceleration)
        assertTrue(withAcceleration > withoutAcceleration)
    }

    @Test
    fun edgeAccelerationDoesNotChangeShortDrags() {
        val withoutAcceleration = SeekJumpCalculator.jumpMs(2f, 1, 0L, 10_000_000L, edgeAcceleration = 0f)
        val withAcceleration = SeekJumpCalculator.jumpMs(2f, 1, 0L, 10_000_000L)
        assertEquals(withoutAcceleration, withAcceleration)
    }

    @Test
    fun jumpIsClampedToTheEndOfTheMedia() {
        assertEquals(100_000L, SeekJumpCalculator.jumpMs(8f, 1, 3_500_000L, 3_600_000L))
    }

    @Test
    fun jumpIsClampedToTheStartOfTheMedia() {
        assertEquals(-50_000L, SeekJumpCalculator.jumpMs(-8f, 1, 50_000L, 3_600_000L))
    }

    @Test
    fun jumpFollowsTheGestureDirection() {
        assertEquals(-40_500L, SeekJumpCalculator.jumpMs(-4f, 1, 1_000_000L, 3_600_000L))
        assertEquals(40_500L, SeekJumpCalculator.jumpMs(4f, 1, 1_000_000L, 3_600_000L))
    }

    @Test
    fun verticalSlantReducesTheJump() {
        assertEquals(20_250L, SeekJumpCalculator.jumpMs(4f, 2, 1_000_000L, 3_600_000L))
    }

    @Test
    fun stillFingerDoesNotJump() {
        assertEquals(0L, SeekJumpCalculator.jumpMs(0f, 1, 1_000_000L, 3_600_000L))
        assertEquals(0L, SeekJumpCalculator.jumpMs(4f, 1, 0L, 0L))
    }

    // ---- chapter boundary haptics ----

    @Test
    fun chapterIndexFollowsThePlaybackPosition() {
        val tracker = ChapterBoundaryTracker(listOf(0L, 60_000L, 120_000L))
        assertEquals(0, tracker.indexAt(0L))
        assertEquals(0, tracker.indexAt(59_999L))
        assertEquals(1, tracker.indexAt(60_000L))
        assertEquals(2, tracker.indexAt(500_000L))
        assertEquals(3, tracker.chapterCount)
    }

    @Test
    fun chaptersAreSortedAndDeDuplicated() {
        val tracker = ChapterBoundaryTracker(listOf(120_000L, 0L, 60_000L, 60_000L))
        assertEquals(listOf(0L, 60_000L, 120_000L), tracker.crossings(-1L, 120_000L))
    }

    @Test
    fun forwardCrossingsAreListedInGestureOrder() {
        val tracker = ChapterBoundaryTracker(listOf(0L, 60_000L, 120_000L))
        assertEquals(listOf(60_000L, 120_000L), tracker.crossings(30_000L, 130_000L))
    }

    @Test
    fun backwardCrossingsAreListedInGestureOrder() {
        val tracker = ChapterBoundaryTracker(listOf(0L, 60_000L, 120_000L))
        assertEquals(listOf(120_000L, 60_000L), tracker.crossings(130_000L, 30_000L))
    }

    @Test
    fun landingExactlyOnAChapterCountsAsCrossingIt() {
        val tracker = ChapterBoundaryTracker(listOf(60_000L))
        assertEquals(listOf(60_000L), tracker.crossings(59_999L, 60_000L))
        assertTrue(tracker.crossings(60_000L, 60_000L).isEmpty())
        assertTrue(tracker.crossings(60_000L, 60_001L).isEmpty())
    }

    @Test
    fun noChapterMeansNoTick() {
        assertFalse(ChapterBoundaryTracker(emptyList()).hasCrossed(0L, 500_000L))
    }

    // ---- progress bar markers ----

    @Test
    fun chaptersAndSubtitleCuesBecomeMarkers() {
        val markers = SeekMarkers.build(
                1_000_000L,
                listOf(500_000L),
                listOf(250_000L, 750_000L)
        )
        assertEquals(listOf(250_000L, 500_000L, 750_000L), markers.map { it.timeMs })
        assertEquals(listOf(SeekMarkerKind.SUBTITLE, SeekMarkerKind.CHAPTER, SeekMarkerKind.SUBTITLE),
                markers.map { it.kind })
        assertEquals(0.25f, markers[0].fraction, 0.0001f)
        assertEquals(0.5f, markers[1].fraction, 0.0001f)
    }

    @Test
    fun cueUnderAChapterMarkerIsDropped() {
        val markers = SeekMarkers.build(
                1_000_000L,
                listOf(500_000L),
                listOf(500_500L, 750_000L)
        )
        assertEquals(listOf(500_000L, 750_000L), markers.map { it.timeMs })
        assertEquals(SeekMarkerKind.CHAPTER, markers.first().kind)
    }

    @Test
    fun cuesCloserThanTheMinimumGapAreMerged() {
        val markers = SeekMarkers.build(
                1_000_000L,
                emptyList(),
                listOf(500_000L, 500_500L, 700_000L)
        )
        assertEquals(listOf(500_000L, 700_000L), markers.map { it.timeMs })
    }

    @Test
    fun markersOutsideTheMediaAreIgnored() {
        val markers = SeekMarkers.build(
                1_000_000L,
                listOf(0L, 1_000_000L, 1_500_000L),
                listOf(-200L, 1_000_001L)
        )
        assertTrue(markers.isEmpty())
    }

    @Test
    fun denseSubtitleCuesAreEvenlySampled() {
        val cues = (1..2_000).map { it * 500L }
        val markers = SeekMarkers.build(1_000_000L, emptyList(), cues, maxMarkers = 20)
        assertEquals(20, markers.size)
        assertTrue(markers.all { it.kind == SeekMarkerKind.SUBTITLE })
        assertTrue(markers.first().fraction < 0.05f)
        assertTrue(markers.last().fraction > 0.9f)
        assertEquals(markers.sortedBy { it.timeMs }, markers)
    }

    @Test
    fun noLengthMeansNoMarkers() {
        assertTrue(SeekMarkers.build(0L, listOf(1_000L), listOf(2_000L)).isEmpty())
    }

    @Test
    fun theDefaultMarkerBudgetKeepsTheBarReadable() {
        val cues = (1..2_000).map { it * 400L }
        val markers = SeekMarkers.build(1_000_000L, emptyList(), cues)
        assertEquals(72, SeekMarkers.MAX_MARKERS)
        assertEquals(SeekMarkers.MAX_MARKERS, markers.size)
    }

    // ---- deliberate landing ----

    @Test
    fun targetSnapsToANearbyChapter() {
        assertEquals(500_000L, SeekSnap.snap(500_400L, 1_000_000L, listOf(500_000L), emptyList()))
    }

    @Test
    fun targetSnapsToANearbySubtitleCue() {
        assertEquals(500_300L, SeekSnap.snap(500_000L, 1_000_000L, emptyList(), listOf(500_300L)))
    }

    @Test
    fun targetFarFromEveryMarkerIsKept() {
        assertEquals(500_000L, SeekSnap.snap(500_000L, 1_000_000L, emptyList(), listOf(502_000L)))
    }

    @Test
    fun chapterWinsOverACloserSubtitleCue() {
        assertEquals(500_000L, SeekSnap.snap(500_050L, 1_000_000L, listOf(500_000L), listOf(500_100L)))
    }

    @Test
    fun snapNeverLeavesTheMedia() {
        assertEquals(0L, SeekSnap.snap(-50_000L, 1_000_000L, emptyList(), emptyList()))
        assertEquals(1_000_000L, SeekSnap.snap(1_500_000L, 1_000_000L, emptyList(), emptyList()))
    }

    // ---- audio ducking ----

    @Test
    fun scrubbingDucksThePlaybackVolume() {
        assertEquals(25, AudioDuckRamp.duckedVolume(100))
        assertEquals(80, AudioDuckRamp.duckedVolume(200, percent = 40))
    }

    @Test
    fun aSilentPlayerStaysSilent() {
        assertEquals(0, AudioDuckRamp.duckedVolume(0))
        assertEquals(0, AudioDuckRamp.duckedVolume(3))
    }

    @Test
    fun restoreRampsBackToTheOriginalVolume() {
        val steps = AudioDuckRamp.restoreSteps(25, 100, durationMs = 240L, stepMs = 60L)
        assertEquals(4, steps.size)
        assertEquals(listOf(60L, 120L, 180L, 240L), steps.map { it.delayMs })
        assertEquals(listOf(43, 62, 81, 100), steps.map { it.volume })
        assertEquals(100, steps.last().volume)
    }

    @Test
    fun restoreWithoutADuckIsASingleStep() {
        assertEquals(listOf(AudioDuckRamp.Step(0L, 100)), AudioDuckRamp.restoreSteps(100, 100))
    }

    // ---- seek throttling ----

    @Test
    fun firstPreviewSeekIsIssuedImmediately() {
        val scheduler = ScrubSeekScheduler(ScrubProfile(ScrubSeekMode.FAST, 100L, 250L))
        assertTrue(scheduler.shouldIssue(0L, 0L))
    }

    @Test
    fun seekIsNotIssuedAgainForTheSameTarget() {
        val scheduler = ScrubSeekScheduler(ScrubProfile(ScrubSeekMode.FAST, 100L, 250L))
        scheduler.record(10_000L, 0L)
        assertFalse(scheduler.shouldIssue(10_000L, 500L))
    }

    @Test
    fun seekIsThrottledByTheProfileInterval() {
        val scheduler = ScrubSeekScheduler(ScrubProfile(ScrubSeekMode.FAST, 100L, 250L))
        scheduler.record(10_000L, 0L)
        assertFalse(scheduler.shouldIssue(10_500L, 99L))
        assertTrue(scheduler.shouldIssue(10_500L, 100L))
    }

    @Test
    fun seekIgnoresMovesSmallerThanTheMinimumDelta() {
        val scheduler = ScrubSeekScheduler(ScrubProfile(ScrubSeekMode.FAST, 100L, 250L))
        scheduler.record(10_000L, 0L)
        assertFalse(scheduler.shouldIssue(10_100L, 200L))
        assertTrue(scheduler.shouldIssue(10_300L, 200L))
    }

    @Test
    fun resetAllowsTheNextGestureToSeekImmediately() {
        val scheduler = ScrubSeekScheduler(ScrubProfile(ScrubSeekMode.PRECISE, 55L, 90L))
        scheduler.record(10_000L, 0L)
        scheduler.reset()
        assertFalse(scheduler.hasIssuedSeek)
        assertTrue(scheduler.shouldIssue(10_000L, 1L))
    }
}
