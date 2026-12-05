/*
 * ************************************************************************
 *  PlaybackResume.kt
 * *************************************************************************
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * *************************************************************************
 */

package org.videolan.vlc.media

/**
 * Watch state of a media, without the library or the player object, so the resume rules stay pure.
 *
 * @property isVideo whether the media is a video.
 * @property isPresent whether the media still exists.
 * @property lengthMs length of the media, or 0 when the library does not know it yet.
 * @property timeMs position the media was left at.
 */
data class WatchState(
    val isVideo: Boolean,
    val isPresent: Boolean,
    val lengthMs: Long,
    val timeMs: Long
)

/**
 * Decides what the play button continues.
 *
 * A video is finished once [FINISHED_PERCENT] of it was watched, or once the position is within
 * [FINISHED_MARGIN_MS] of the end. The margin is capped at a tenth of the media, so a short clip
 * is not finished as soon as it starts. A media whose length the library has not filled in is
 * never finished: the watch position is still valid and can be continued. Only a present video
 * that was started can be resumed, and the first one of the history is the video to play.
 */
object PlaybackResume {

    /** Watched percentage from which a video counts as finished. */
    const val FINISHED_PERCENT = 95L

    /** Distance from the end from which a video counts as finished. */
    const val FINISHED_MARGIN_MS = 10_000L

    fun isFinished(lengthMs: Long, timeMs: Long): Boolean {
        if (lengthMs <= 0L) return false
        val margin = minOf(FINISHED_MARGIN_MS, lengthMs / 10L)
        return timeMs * 100L >= lengthMs * FINISHED_PERCENT || timeMs >= lengthMs - margin
    }

    fun canResume(state: WatchState): Boolean =
            state.isVideo && state.isPresent && state.timeMs > 0L &&
                    !isFinished(state.lengthMs, state.timeMs)

    /** Index of the first media of [states] that can be resumed, or -1 when there is none. */
    fun firstResumable(states: List<WatchState>): Int = states.indexOfFirst { canResume(it) }
}
