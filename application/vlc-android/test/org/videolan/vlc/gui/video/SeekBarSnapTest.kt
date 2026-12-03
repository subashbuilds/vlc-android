package org.videolan.vlc.gui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekBarSnapTest {

    // ---- tap geometry ----

    @Test
    fun tapMapsAcrossTheUsableBar() {
        assertEquals(1_800_000, SeekBarSnap.progressAt(500f, 1000, 0, 0, 3_600_000))
        assertEquals(900_000, SeekBarSnap.progressAt(250f, 1000, 0, 0, 3_600_000))
    }

    @Test
    fun tapOutsideTheBarIsClampedToTheMedia() {
        assertEquals(0, SeekBarSnap.progressAt(-40f, 1000, 0, 0, 3_600_000))
        assertEquals(3_600_000, SeekBarSnap.progressAt(1400f, 1000, 0, 0, 3_600_000))
    }

    @Test
    fun tapUsesThePaddedWidthOfTheBar() {
        assertEquals(0, SeekBarSnap.progressAt(100f, 1000, 100, 100, 3_600_000))
        assertEquals(1_800_000, SeekBarSnap.progressAt(500f, 1000, 100, 100, 3_600_000))
        assertEquals(3_600_000, SeekBarSnap.progressAt(900f, 1000, 100, 100, 3_600_000))
    }

    @Test
    fun anEmptyBarHasNoProgress() {
        assertEquals(0, SeekBarSnap.progressAt(100f, 0, 0, 0, 3_600_000))
        assertEquals(0, SeekBarSnap.progressAt(100f, 200, 100, 100, 3_600_000))
        assertEquals(0, SeekBarSnap.progressAt(100f, 1000, 0, 0, 0))
    }

    // ---- tap tolerance ----

    @Test
    fun toleranceGrowsWithTheDistanceTheMediaCoversInARadius() {
        assertEquals(14_400L, SeekBarSnap.toleranceMs(3_600_000L, 1000, 4f, 1f, 900L))
        assertEquals(43_200L, SeekBarSnap.toleranceMs(3_600_000L, 1000, 4f, 3f, 900L))
    }

    @Test
    fun aChapterDragIsMagnetisedInPointsOfTheBar() {
        assertEquals(7_200L, SeekBarSnap.toleranceMs(3_600_000L, 1000,
                SeekBarSnap.CHAPTER_DRAG_RADIUS_DP, 1f, SeekSnap.CHAPTER_TOLERANCE_MS))
    }

    @Test
    fun theDefaultMagnetsReachFartherThanAPixel() {
        assertEquals(1_000_000L, SeekSnap.snap(
                1_003_000L, 3_600_000L, listOf(1_000_000L), emptyList()))
        assertEquals(1_000_000L, SeekSnap.snap(
                999_500L, 3_600_000L, emptyList(), listOf(1_000_000L)))
    }

    @Test
    fun toleranceNeverGoesBelowItsMinimum() {
        assertEquals(900L, SeekBarSnap.toleranceMs(3_600_000L, 1000, 0.01f, 1f, 900L))
        assertEquals(900L, SeekBarSnap.toleranceMs(3_600_000L, 0, 4f, 3f, 900L))
        assertEquals(0L, SeekBarSnap.toleranceMs(0L, 1000, 4f, 3f, 0L))
    }

    // ---- snapping the seekbar ----

    @Test
    fun seekbarProgressSnapsToANearbyChapter() {
        assertEquals(500_000, SeekBarSnap.snapProgress(
                500_400, 1_000_000, listOf(500_000L), emptyList()))
    }

    @Test
    fun seekbarProgressSnapsToANearbySubtitleCue() {
        assertEquals(500_300, SeekBarSnap.snapProgress(
                500_000, 1_000_000, emptyList(), listOf(500_300L)))
    }

    @Test
    fun seekbarProgressBetweenMarkersIsKept() {
        assertEquals(750_000, SeekBarSnap.snapProgress(
                750_000, 1_000_000, listOf(500_000L), listOf(500_300L)))
    }

    @Test
    fun aChapterWinsOverACloserSubtitleCue() {
        assertEquals(500_000, SeekBarSnap.snapProgress(
                500_050, 1_000_000, listOf(500_000L), listOf(500_100L)))
    }

    @Test
    fun aWideTapToleranceCanLandOnAnEarlierChapter() {
        assertEquals(1_000_000, SeekBarSnap.snapProgress(
                1_030_000, 3_600_000, listOf(1_000_000L), emptyList(),
                chapterToleranceMs = 40_000L, cueToleranceMs = 20_000L))
    }

    @Test
    fun aWideTapToleranceCanLandOnAnEarlierCue() {
        assertEquals(1_000_000, SeekBarSnap.snapProgress(
                1_010_000, 3_600_000, emptyList(), listOf(1_000_000L),
                chapterToleranceMs = 40_000L, cueToleranceMs = 20_000L))
    }

    @Test
    fun aTapFarFromEveryMarkerKeepsTheTappedTime() {
        assertEquals(1_200_000, SeekBarSnap.snapProgress(
                1_200_000, 3_600_000, listOf(1_000_000L), emptyList(),
                chapterToleranceMs = 40_000L, cueToleranceMs = 20_000L))
    }

    @Test
    fun seekbarProgressIsClampedToTheMedia() {
        assertEquals(0, SeekBarSnap.snapProgress(-5_000, 1_000_000, emptyList(), emptyList()))
        assertEquals(1_000_000, SeekBarSnap.snapProgress(5_000_000, 1_000_000, emptyList(), emptyList()))
        assertEquals(0, SeekBarSnap.snapProgress(500_000, 0, listOf(500_000L), emptyList()))
    }

    // ---- tap detection ----

    @Test
    fun aStillShortTouchIsATap() {
        assertTrue(SeekBarSnap.isTap(120f, 1_000L, 122f, 1_120L, 24f))
    }

    @Test
    fun aMovedTouchIsADrag() {
        assertFalse(SeekBarSnap.isTap(120f, 1_000L, 180f, 1_120L, 24f))
    }

    @Test
    fun aLongPressIsNotATap() {
        assertFalse(SeekBarSnap.isTap(120f, 1_000L, 121f, 1_500L, 24f))
    }

    @Test
    fun anEventOutOfOrderIsNotATap() {
        assertFalse(SeekBarSnap.isTap(120f, 1_500L, 120f, 1_400L, 24f))
    }
}
