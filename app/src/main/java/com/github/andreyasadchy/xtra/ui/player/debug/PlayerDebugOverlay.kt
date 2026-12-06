package com.github.andreyasadchy.xtra.ui.player.debug

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Lives inside the video frame (which also carries zoom) so the outline and grid track the picture. */
internal class PlayerDebugOverlay(context: Context) : View(context) {

    var showOutline = false
        set(value) {
            field = value
            invalidate()
        }

    var showGrid = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.rgb(255, 214, 0)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(150, 255, 255, 255)
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.rgb(255, 64, 160)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 214, 0)
        textSize = 11f * density
    }
    private val labelBackground = Paint().apply { color = Color.argb(170, 0, 0, 0) }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (showGrid) {
            for (i in 1..2) {
                canvas.drawLine(w * i / 3f, 0f, w * i / 3f, h, gridPaint)
                canvas.drawLine(0f, h * i / 3f, w, h * i / 3f, gridPaint)
            }
            val arm = 14f * density
            canvas.drawLine(w / 2f - arm, h / 2f, w / 2f + arm, h / 2f, crossPaint)
            canvas.drawLine(w / 2f, h / 2f - arm, w / 2f, h / 2f + arm, crossPaint)
        }
        if (showOutline) {
            val inset = outlinePaint.strokeWidth / 2f
            canvas.drawRect(inset, inset, w - inset, h - inset, outlinePaint)
            val label = "кадр ${width}×${height} px · ×%.2f".format(scaleXOf())
            val pad = 4f * density
            val textWidth = labelPaint.measureText(label)
            canvas.drawRect(pad, pad, pad * 3 + textWidth, pad * 2 + labelPaint.textSize + pad, labelBackground)
            canvas.drawText(label, pad * 2, pad * 2 + labelPaint.textSize, labelPaint)
        }
    }

    /** Zoom applied to the frame layout this view sits in. */
    private fun scaleXOf(): Float = (parent as? View)?.scaleX ?: 1f
}
