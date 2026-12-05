/*
 * ************************************************************************
 *  ChapterTimeline.kt
 * *************************************************************************
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * *************************************************************************
 */

package org.videolan.vlc.gui.video

import java.util.Locale

/**
 * A chapter as the player pill and the chapter picker show it.
 *
 * @property index position of the chapter in the title.
 * @property name name of the chapter, or null when the file gives none.
 * @property startMs position the chapter starts at.
 * @property startLabel [startMs] written for the reader.
 * @property isCurrent whether playback is inside this chapter.
 */
data class ChapterRow(
    val index: Int,
    val name: String?,
    val startMs: Long,
    val startLabel: String,
    val isCurrent: Boolean
)

/**
 * Chapter bookkeeping shared by the player pill and the chapter picker.
 *
 * The player numbers the chapters of a title, so the given order is kept even when a file lists
 * its offsets out of order. Everything here is pure: which chapter a playback position belongs to,
 * and how its start is written, are testable without a player.
 */
object ChapterTimeline {

    /**
     * Index of the chapter containing [timeMs]: the last one starting at or before it, or -1 when
     * the position is before the first chapter.
     */
    fun indexAt(startsMs: List<Long>, timeMs: Long): Int =
            startsMs.indices.lastOrNull { startsMs[it] <= timeMs } ?: -1

    /** Start of a chapter as m:ss, or h:mm:ss from one hour on. */
    fun formatStart(timeMs: Long): String {
        val seconds = timeMs.coerceAtLeast(0L) / 1000L
        val hours = seconds / 3600L
        val minutes = seconds % 3600L / 60L
        val rest = seconds % 60L
        return if (hours > 0L) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
        else String.format(Locale.US, "%d:%02d", minutes, rest)
    }

    /** Rows of the chapter picker, the chapter at [currentIndex] marked as current. */
    fun rows(names: List<String?>, startsMs: List<Long>, currentIndex: Int): List<ChapterRow> =
            startsMs.mapIndexed { index, start ->
                ChapterRow(index, names.getOrNull(index), start, formatStart(start), index == currentIndex)
            }
}
