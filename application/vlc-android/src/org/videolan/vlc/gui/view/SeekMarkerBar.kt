/*
 * ************************************************************************
 *  SeekMarkerBar.kt
 * ************************************************************************
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 * ************************************************************************
 */

package org.videolan.vlc.gui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import org.videolan.tools.dp
import org.videolan.vlc.R
import org.videolan.vlc.gui.video.SeekMarker

/**
 * Discreet tick layer drawn over the player progress bar.
 *
 * Every marker uses the same small tick: a progress bar already carries the position and the
 * buffered range, so chapters and subtitle cues only need to whisper where they are.
 */
class SeekMarkerBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
        alpha = 150
    }

    private val markerWidth = 2.dp.toFloat()
    private val markerHeight = 3.dp.toFloat()

    private var markers: List<SeekMarker> = emptyList()
    private val tick = RectF()

    fun setMarkers(markers: List<SeekMarker>) {
        if (this.markers == markers) return
        this.markers = markers
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (markers.isEmpty()) return
        val left = paddingLeft.toFloat()
        val usableWidth = width - paddingRight - left
        if (usableWidth <= 0f) return
        val centerY = height / 2f
        val halfWidth = markerWidth / 2f
        val halfHeight = markerHeight / 2f
        for (marker in markers) {
            val x = left + usableWidth * marker.fraction.coerceIn(0f, 1f)
            tick.set(x - halfWidth, centerY - halfHeight, x + halfWidth, centerY + halfHeight)
            canvas.drawRoundRect(tick, halfWidth, halfWidth, markerPaint)
        }
    }
}
