/*
 * ************************************************************************
 *  AboutSignalView.kt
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
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import org.videolan.tools.dp

/**
 * A quiet audio-meter band under the About hero.
 *
 * The bars are a fixed pattern rather than random data: it is a graphic signature, not a
 * measurement, and a deterministic drawing keeps it identical on every launch.
 */
class AboutSignalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
    }

    private val barWidth = 2.dp.toFloat()
    private val gap = 4.dp.toFloat()
    private val radius = 1.dp.toFloat()

    private val pattern = floatArrayOf(
            0.16f, 0.32f, 0.58f, 0.84f, 0.48f, 0.24f, 0.42f, 0.70f,
            1f, 0.62f, 0.36f, 0.20f, 0.46f, 0.66f, 0.38f, 0.22f
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = paddingLeft.toFloat()
        val right = width - paddingRight.toFloat()
        val bottom = height - paddingBottom.toFloat()
        val usable = right - left
        if (usable <= 0f) return
        val count = ((usable + gap) / (barWidth + gap)).toInt()
        if (count <= 0) return
        var x = left
        for (index in 0 until count) {
            val fraction = pattern[index % pattern.size]
            val barHeight = (bottom - paddingTop) * fraction
            paint.alpha = (24 + 96 * fraction).toInt()
            canvas.drawRoundRect(
                    x, bottom - barHeight, x + barWidth, bottom,
                    radius, radius, paint)
            x += barWidth + gap
        }
    }
}
