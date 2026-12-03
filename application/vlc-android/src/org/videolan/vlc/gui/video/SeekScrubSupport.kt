/*
 * ************************************************************************
 *  SeekScrubSupport.kt
 * *************************************************************************
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * *************************************************************************
 */

package org.videolan.vlc.gui.video

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sign

/** How a preview seek issued while scrubbing is performed. */
enum class ScrubSeekMode {
    /** Keyframe seek: cheap and quick, the decoder shows the closest keyframe. */
    FAST,

    /** Frame-accurate seek: more expensive, kept for media that can afford it. */
    PRECISE
}

/**
 * Pacing of the live seeks issued during a swipe.
 *
 * @property mode how each preview seek is applied.
 * @property intervalMs minimum time between two preview seeks.
 * @property minDeltaMs minimum distance from the last preview position before seeking again.
 */
data class ScrubProfile(
    val mode: ScrubSeekMode,
    val intervalMs: Long,
    val minDeltaMs: Long
) {
    init {
        require(intervalMs > 0L) { "intervalMs must be positive" }
        require(minDeltaMs >= 0L) { "minDeltaMs must not be negative" }
    }
}

/** What the scrub tuning needs to know about the media being played. */
data class ScrubMediaInfo(
    val lengthMs: Long,
    val isNetwork: Boolean = false,
    val isLocalFile: Boolean = true,
    val videoHeight: Int = 0,
    val estimatedBitrateKbps: Long = 0L
)

/**
 * Picks the seek mode and pacing for a media.
 *
 * Network streams and 4K videos are previewed with keyframe seeks: a precise seek there would
 * refill a large decoder queue for nothing. Local, low-bitrate videos are cheap to decode, so
 * their preview can be frame-accurate. Everything else uses fast seeks paced to stay responsive.
 */
object SeekScrubTuning {
    /** Height from which a video is considered 4K (2160p and above). */
    const val UHD_HEIGHT = 2000

    /** Bitrate below which a local video is cheap enough for frame-accurate preview seeks. */
    const val LOW_BITRATE_KBPS = 3500L

    private const val NETWORK_INTERVAL_MS = 180L
    private const val NETWORK_MIN_DELTA_MS = 400L
    private const val PRECISE_INTERVAL_MS = 55L
    private const val PRECISE_MIN_DELTA_MS = 90L
    private const val BALANCED_INTERVAL_MS = 90L
    private const val BALANCED_MIN_DELTA_MS = 200L

    private val networkProfile = ScrubProfile(ScrubSeekMode.FAST, NETWORK_INTERVAL_MS, NETWORK_MIN_DELTA_MS)
    private val preciseProfile = ScrubProfile(ScrubSeekMode.PRECISE, PRECISE_INTERVAL_MS, PRECISE_MIN_DELTA_MS)
    private val balancedProfile = ScrubProfile(ScrubSeekMode.FAST, BALANCED_INTERVAL_MS, BALANCED_MIN_DELTA_MS)

    fun profileFor(media: ScrubMediaInfo): ScrubProfile = when {
        media.isNetwork || media.videoHeight >= UHD_HEIGHT -> networkProfile
        media.isLocalFile && media.videoHeight in 1 until UHD_HEIGHT &&
                media.estimatedBitrateKbps in 1..LOW_BITRATE_KBPS -> preciseProfile
        else -> balancedProfile
    }

    /**
     * Delay before the next preview seek. When the last seek was expensive (a long refill), the
     * next one waits twice as long so seeks never pile up and the decoder can catch its breath.
     */
    fun nextDelayMs(profile: ScrubProfile, lastSeekCostMs: Long): Long =
            maxOf(profile.intervalMs, lastSeekCostMs.coerceAtLeast(0L) * 2L)
}

/**
 * Turns a horizontal swipe into a time jump.
 *
 * The jump follows a bi-cubic progression, so small drags move by seconds and larger ones by
 * minutes. Past half of the reference gesture an extra edge acceleration ramps in quadratically:
 * the farther the finger goes, the more every additional centimeter adds, which lets the ends of
 * a long movie be reached without repeated swipes. The result is always clamped so the target
 * stays inside the media.
 */
object SeekJumpCalculator {
    /** Distance of the reference gesture, in centimeters. */
    const val MAX_GESTURE_CM = 8f

    /** Jump at [MAX_GESTURE_CM], in milliseconds. */
    const val BASE_JUMP_MS = 600_000.0

    /** Jump already given for a still finger, in milliseconds. */
    const val MIN_JUMP_MS = 3_000.0

    /** Fraction of the reference gesture after which the edge acceleration ramps in. */
    const val EDGE_START = 0.5

    /** Strength of the edge acceleration (1 = doubles the jump at the reference distance). */
    const val EDGE_ACCELERATION = 0.6f

    fun jumpMs(
        gestureCm: Float,
        verticalCoef: Int,
        startMs: Long,
        lengthMs: Long,
        edgeAcceleration: Float = EDGE_ACCELERATION
    ): Long {
        if (gestureCm == 0f || lengthMs <= 0L) return 0L
        val coef = verticalCoef.coerceAtLeast(1)
        val normalized = abs(gestureCm).toDouble() / MAX_GESTURE_CM
        var base = BASE_JUMP_MS * normalized.pow(4.0) + MIN_JUMP_MS
        if (normalized > EDGE_START && edgeAcceleration > 0f) {
            val edge = (normalized - EDGE_START) / (1.0 - EDGE_START)
            base *= 1.0 + edgeAcceleration * edge * edge
        }
        val jump = (sign(gestureCm) * base / coef).roundToLong()
        return when {
            jump > 0L -> minOf(jump, lengthMs - startMs).coerceAtLeast(0L)
            jump < 0L -> maxOf(jump, -startMs).coerceAtMost(0L)
            else -> 0L
        }
    }
}

/**
 * Follows the chapter a scrub position belongs to, and reports the chapter starts a move crossed.
 *
 * Starts are sorted and de-duplicated once, so every query is a binary search and the result is
 * stable even when the player lists chapters out of order. A boundary belongs to the move that
 * reaches it: moving exactly onto a chapter start crosses it, moving off it does not.
 */
class ChapterBoundaryTracker(chapterStartsMs: List<Long>) {
    private val starts: LongArray = chapterStartsMs
            .filter { it >= 0L }
            .distinct()
            .sorted()
            .toLongArray()

    val chapterCount: Int get() = starts.size

    /** Index of the chapter containing [timeMs], or -1 before the first chapter. */
    fun indexAt(timeMs: Long): Int {
        var low = 0
        var high = starts.size - 1
        var index = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (starts[middle] <= timeMs) {
                index = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return index
    }

    /**
     * Chapter starts crossed when the scrub position moves from [fromMs] to [toMs], in the
     * direction of the move (descending when seeking backwards).
     */
    fun crossings(fromMs: Long, toMs: Long): List<Long> {
        if (fromMs == toMs) return emptyList()
        return if (toMs > fromMs) {
            starts.filter { it > fromMs && it <= toMs }
        } else {
            starts.filter { it >= toMs && it < fromMs }.reversed()
        }
    }

    fun hasCrossed(fromMs: Long, toMs: Long): Boolean = crossings(fromMs, toMs).isNotEmpty()
}

/** What a progress bar marker stands for. */
enum class SeekMarkerKind { CHAPTER, SUBTITLE }

/**
 * A marker of the progress bar.
 *
 * @property timeMs position in the media timeline.
 * @property fraction position on the bar, from 0 to 1.
 * @property kind chapter or subtitle cue.
 */
data class SeekMarker(val timeMs: Long, val fraction: Float, val kind: SeekMarkerKind)

/**
 * Builds the chapter and subtitle cue markers drawn on the progress bar.
 *
 * Chapter markers win over subtitle cues drawn at the same place, and points closer than
 * [MIN_GAP_FRACTION] are merged so a densely subtitled movie does not turn the bar into a solid
 * block. When more cues than [MAX_MARKERS] remain, they are sampled evenly over the timeline so
 * the whole movie stays represented.
 */
object SeekMarkers {
    /** Maximum number of markers drawn on the bar, kept low so the bar stays legible. */
    const val MAX_MARKERS = 72

    /** Minimum horizontal distance between two markers, as a fraction of the bar. */
    const val MIN_GAP_FRACTION = 0.006f

    fun build(
        lengthMs: Long,
        chapterStartsMs: List<Long>,
        cueStartsMs: List<Long>,
        maxMarkers: Int = MAX_MARKERS,
        minGapFraction: Float = MIN_GAP_FRACTION
    ): List<SeekMarker> {
        if (lengthMs <= 0L || maxMarkers <= 0) return emptyList()
        val gap = minGapFraction.coerceAtLeast(0f)
        val chapters = cluster(
                chapterStartsMs.asSequence()
                        .filter { it > 0L && it < lengthMs }
                        .map { it to it.toFloat() / lengthMs }
                        .sortedBy { it.first }
                        .toList(),
                gap
        ).take(maxMarkers)
        val chapterMarkers = chapters.map { SeekMarker(it.first, it.second, SeekMarkerKind.CHAPTER) }
        val cueBudget = maxMarkers - chapterMarkers.size
        if (cueBudget <= 0) return chapterMarkers
        val cues = dropNearChapters(
                cluster(
                        cueStartsMs.asSequence()
                                .filter { it > 0L && it < lengthMs }
                                .map { it to it.toFloat() / lengthMs }
                                .sortedBy { it.first }
                                .toList(),
                        gap
                ),
                chapters,
                gap
        )
        val selectedCues = subsample(cues, cueBudget)
                .map { SeekMarker(it.first, it.second, SeekMarkerKind.SUBTITLE) }
        return (chapterMarkers + selectedCues).sortedBy { it.fraction }
    }

    /** Keeps the first point of every group closer than [minGap] to the previous kept one. */
    private fun cluster(points: List<Pair<Long, Float>>, minGap: Float): List<Pair<Long, Float>> {
        if (points.isEmpty()) return emptyList()
        val kept = ArrayList<Pair<Long, Float>>(points.size)
        for (point in points) {
            if (kept.isEmpty() || point.second - kept[kept.size - 1].second >= minGap) kept.add(point)
        }
        return kept
    }

    /** Removes the cues drawn at the same place as a chapter marker. */
    private fun dropNearChapters(
        cues: List<Pair<Long, Float>>,
        chapters: List<Pair<Long, Float>>,
        minGap: Float
    ): List<Pair<Long, Float>> {
        if (chapters.isEmpty() || cues.isEmpty()) return cues
        val kept = ArrayList<Pair<Long, Float>>(cues.size)
        var chapterIndex = 0
        for (cue in cues) {
            while (chapterIndex < chapters.size && chapters[chapterIndex].second < cue.second - minGap) chapterIndex++
            val nearChapter = chapterIndex < chapters.size &&
                    abs(chapters[chapterIndex].second - cue.second) < minGap
            if (!nearChapter) kept.add(cue)
        }
        return kept
    }

    private fun subsample(points: List<Pair<Long, Float>>, budget: Int): List<Pair<Long, Float>> {
        if (budget <= 0 || points.isEmpty()) return emptyList()
        if (points.size <= budget) return points
        val selected = ArrayList<Pair<Long, Float>>(budget)
        for (index in 0 until budget) {
            val position = ((index.toLong() * points.size) / budget).toInt().coerceIn(0, points.size - 1)
            val point = points[position]
            if (selected.lastOrNull() != point) selected.add(point)
        }
        return selected
    }
}

/**
 * Makes a scrub position land on a chapter start or a subtitle line.
 *
 * Chapter starts are stronger magnets than subtitle cues, and their tolerance is wider, so a whole
 * chapter can be reached without fighting the finger. A zero tolerance disables snapping for that
 * kind of marker.
 */
object SeekSnap {
    /** Wide enough that a chapter pulls a swipe in before it reaches the exact millisecond. */
    const val CHAPTER_TOLERANCE_MS = 4_000L
    const val CUE_TOLERANCE_MS = 900L

    fun snap(
        targetMs: Long,
        lengthMs: Long,
        chapterStartsMs: List<Long>,
        cueStartsMs: List<Long>,
        chapterToleranceMs: Long = CHAPTER_TOLERANCE_MS,
        cueToleranceMs: Long = CUE_TOLERANCE_MS
    ): Long {
        if (lengthMs <= 0L) return 0L
        val target = targetMs.coerceIn(0L, lengthMs)
        val chapter = nearestWithin(target, chapterStartsMs, chapterToleranceMs)
        if (chapter != null) return chapter.coerceIn(0L, lengthMs)
        val cue = nearestWithin(target, cueStartsMs, cueToleranceMs)
        return cue?.coerceIn(0L, lengthMs) ?: target
    }

    private fun nearestWithin(target: Long, candidates: List<Long>, toleranceMs: Long): Long? {
        if (toleranceMs <= 0L) return null
        var nearest: Long? = null
        var nearestDistance = Long.MAX_VALUE
        for (candidate in candidates) {
            if (candidate < 0L) continue
            val distance = abs(candidate - target)
            if (distance <= toleranceMs && distance < nearestDistance) {
                nearest = candidate
                nearestDistance = distance
            }
        }
        return nearest
    }
}

/**
 * Decides when a live preview seek may be issued.
 *
 * Seeks are coalesced: the newest target always wins, a seek is never issued more often than the
 * profile allows, and a move smaller than the profile's minimum delta is ignored. That is what
 * keeps the frames following the finger smoothly instead of starving the decoder with a seek per
 * touch event.
 */
class ScrubSeekScheduler(private val profile: ScrubProfile) {
    private var lastTargetMs = NO_TARGET
    private var lastIssuedAtMs = NO_TARGET

    val hasIssuedSeek: Boolean get() = lastTargetMs != NO_TARGET

    fun shouldIssue(targetMs: Long, nowMs: Long): Boolean {
        if (lastTargetMs == NO_TARGET) return true
        if (targetMs == lastTargetMs) return false
        if (nowMs - lastIssuedAtMs < profile.intervalMs) return false
        if (abs(targetMs - lastTargetMs) < profile.minDeltaMs) return false
        return true
    }

    fun record(targetMs: Long, nowMs: Long) {
        lastTargetMs = targetMs
        lastIssuedAtMs = nowMs
    }

    fun reset() {
        lastTargetMs = NO_TARGET
        lastIssuedAtMs = NO_TARGET
    }

    private companion object {
        const val NO_TARGET = Long.MIN_VALUE
    }
}

/**
 * Geometry and snapping of the HUD progress bar.
 *
 * The bar maps a touch to time the same way the SeekBar maps a drag, so a tap lands where the
 * thumb would. On a tap the tolerances are widened to a few dp of the bar: a finger aims at a
 * tick in pixels, and a fixed millisecond tolerance would be unreachable on a long movie. A drag
 * keeps the precise scrub tolerances, so the thumb only sticks when it is really on a marker.
 */
object SeekBarSnap {
    /** A touch shorter than this is a tap rather than a drag. */
    const val TAP_TIMEOUT_MS = 300L

    /** Radius, in dp of the bar, around a chapter marker that attracts a tap. */
    const val CHAPTER_TAP_RADIUS_DP = 4f

    /** Radius, in dp of the bar, around a subtitle cue that attracts a tap. */
    const val CUE_TAP_RADIUS_DP = 2f

    /**
     * Radius, in dp of the bar, around a chapter marker that attracts a drag. A millisecond
     * tolerance is under a pixel on a feature film, so the magnet is measured in points of the
     * bar instead, which is what the thumb actually feels.
     */
    const val CHAPTER_DRAG_RADIUS_DP = 2f

    /** Time under a touch at [x], following the SeekBar's own progress mapping. */
    fun progressAt(
        x: Float,
        width: Int,
        paddingStart: Int,
        paddingEnd: Int,
        max: Int
    ): Int {
        if (max <= 0 || width <= 0) return 0
        val available = width - paddingStart - paddingEnd
        if (available <= 0) return 0
        val fraction = ((x - paddingStart) / available.toFloat()).coerceIn(0f, 1f)
        return (fraction * max).roundToInt()
    }

    /**
     * Time a marker can be from a tap, at [radiusDp] of the bar, never less than [minimumMs].
     */
    fun toleranceMs(
        lengthMs: Long,
        barWidthPx: Int,
        radiusDp: Float,
        density: Float,
        minimumMs: Long
    ): Long {
        if (lengthMs <= 0L || barWidthPx <= 0 || density <= 0f) return minimumMs.coerceAtLeast(0L)
        val radiusPx = radiusDp * density
        val distanceMs = (lengthMs.toDouble() * radiusPx / barWidthPx).roundToLong()
        return maxOf(minimumMs, distanceMs)
    }

    /** Snaps a progress value in the [0, max] range to the nearest magnet within tolerance. */
    fun snapProgress(
        progress: Int,
        max: Int,
        chapterStartsMs: List<Long>,
        cueStartsMs: List<Long>,
        chapterToleranceMs: Long = SeekSnap.CHAPTER_TOLERANCE_MS,
        cueToleranceMs: Long = SeekSnap.CUE_TOLERANCE_MS
    ): Int {
        if (max <= 0) return 0
        val clamped = progress.coerceIn(0, max)
        return SeekSnap.snap(
                clamped.toLong(),
                max.toLong(),
                chapterStartsMs,
                cueStartsMs,
                chapterToleranceMs,
                cueToleranceMs
        ).toInt().coerceIn(0, max)
    }

    /** True when a still, short touch is a tap rather than a drag. */
    fun isTap(
        downX: Float,
        downTimeMs: Long,
        upX: Float,
        upTimeMs: Long,
        touchSlopPx: Float,
        timeoutMs: Long = TAP_TIMEOUT_MS
    ): Boolean = upTimeMs >= downTimeMs &&
            upTimeMs - downTimeMs <= timeoutMs &&
            abs(upX - downX) <= touchSlopPx
}

/**
 * Volume handling of the audio while the finger scrubs.
 *
 * The playback volume is lowered instead of the device stream, so a scrub never changes what the
 * user set with the volume keys. The restore is ramped in small steps: jumping straight back from
 * a duck is audible on quiet dialogue.
 */
object AudioDuckRamp {
    /** Playback volume kept while scrubbing, as a percentage of the volume before the gesture. */
    const val DUCK_PERCENT = 25

    /** Duration of the volume ramp back to the pre-scrub level. */
    const val RESTORE_DURATION_MS = 240L

    /** Interval between two steps of the restore ramp. */
    const val RESTORE_STEP_MS = 60L

    data class Step(val delayMs: Long, val volume: Int)

    fun duckedVolume(originalVolume: Int, percent: Int = DUCK_PERCENT): Int {
        if (originalVolume <= 0) return 0
        val target = originalVolume.toLong() * percent.coerceIn(0, 100) / 100L
        return target.toInt().coerceIn(0, originalVolume)
    }

    /**
     * Steps restoring [fromVolume] to [toVolume], each with its delay from the start of the ramp.
     * The last step always reaches [toVolume].
     */
    fun restoreSteps(
        fromVolume: Int,
        toVolume: Int,
        durationMs: Long = RESTORE_DURATION_MS,
        stepMs: Long = RESTORE_STEP_MS
    ): List<Step> {
        if (fromVolume == toVolume || durationMs <= 0L || stepMs <= 0L) {
            return listOf(Step(0L, toVolume))
        }
        val count = maxOf(1, (durationMs / stepMs).toInt())
        val low = minOf(fromVolume, toVolume)
        val high = maxOf(fromVolume, toVolume)
        return (1..count).map { step ->
            val volume = fromVolume + (toVolume - fromVolume) * step / count
            Step(stepMs * step, volume.coerceIn(low, high))
        }
    }
}
