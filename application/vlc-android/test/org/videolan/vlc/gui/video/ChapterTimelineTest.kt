package org.videolan.vlc.gui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterTimelineTest {

    private val starts = listOf(0L, 300_000L, 900_000L, 1_800_000L)
    private val names = listOf("Intro", null, "The Long Night", "Credits")

    // ---- current chapter ----

    @Test
    fun theFirstChapterHoldsTheStart() {
        assertEquals(0, ChapterTimeline.indexAt(starts, 0L))
        assertEquals(0, ChapterTimeline.indexAt(starts, 299_999L))
    }

    @Test
    fun aChapterStartsOnItsOwnOffset() {
        assertEquals(1, ChapterTimeline.indexAt(starts, 300_000L))
        assertEquals(2, ChapterTimeline.indexAt(starts, 900_000L))
    }

    @Test
    fun theLastChapterHoldsTheEnd() {
        assertEquals(3, ChapterTimeline.indexAt(starts, 3_600_000L))
    }

    @Test
    fun aPositionBeforeTheFirstChapterHasNoChapter() {
        assertEquals(-1, ChapterTimeline.indexAt(listOf(60_000L, 120_000L), 0L))
    }

    @Test
    fun noChaptersMeanNoCurrentChapter() {
        assertEquals(-1, ChapterTimeline.indexAt(emptyList(), 12_000L))
    }

    // ---- start labels ----

    @Test
    fun startsUnderAnHourAreMinutesAndSeconds() {
        assertEquals("0:00", ChapterTimeline.formatStart(0L))
        assertEquals("0:32", ChapterTimeline.formatStart(32_000L))
        assertEquals("5:00", ChapterTimeline.formatStart(300_000L))
        assertEquals("59:59", ChapterTimeline.formatStart(3_599_000L))
    }

    @Test
    fun longMediaGetsHours() {
        assertEquals("1:00:00", ChapterTimeline.formatStart(3_600_000L))
        assertEquals("2:03:04", ChapterTimeline.formatStart(7_384_000L))
    }

    @Test
    fun aNegativeStartIsClampedToZero() {
        assertEquals("0:00", ChapterTimeline.formatStart(-5_000L))
    }

    // ---- picker rows ----

    @Test
    fun rowsCarryTheStartAndTheCurrentChapter() {
        val rows = ChapterTimeline.rows(names, starts, currentIndex = 2)
        assertEquals(4, rows.size)
        assertEquals(listOf(0, 1, 2, 3), rows.map { it.index })
        assertEquals(listOf("0:00", "5:00", "15:00", "30:00"), rows.map { it.startLabel })
        assertEquals(listOf(false, false, true, false), rows.map { it.isCurrent })
    }

    @Test
    fun anUnnamedChapterKeepsANullName() {
        val rows = ChapterTimeline.rows(names, starts, currentIndex = -1)
        assertNull(rows[1].name)
        assertEquals("The Long Night", rows[2].name)
        assertFalse(rows.any { it.isCurrent })
    }

    @Test
    fun rowsStopAtTheLastStartWhenNamesAreMissing() {
        val rows = ChapterTimeline.rows(listOf("Intro"), starts, currentIndex = 0)
        assertEquals(starts.size, rows.size)
        assertNull(rows.last().name)
        assertEquals(1_800_000L, rows.last().startMs)
        assertTrue(rows.first().isCurrent)
    }
}
