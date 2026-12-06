package com.github.andreyasadchy.xtra.ui.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils

/** First-load placeholder rows, after Frosty's skeleton loader (tommyxchow/frosty, AGPL-3.0, widgets/skeleton_loader.dart). */
class SkeletonListView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val base = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary)).let { a ->
            a.getColor(0, 0xFFFFFFFF.toInt()).also { a.recycle() }
        }
        color = ColorUtils.setAlphaComponent(base, 0x26)
    }
    private val rect = RectF()
    private var pulse = 0.6f
    private val animator = ValueAnimator.ofFloat(0.3f, 0.9f).apply {
        duration = 1200
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            pulse = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        paint.alpha = (pulse * 0x26 / 0.9f).toInt().coerceIn(0, 255)
        val pad = 16 * density
        val radius = 4 * density
        val thumbWidth = (width - pad * 2) * 0.38f
        val thumbHeight = thumbWidth * 9f / 16f
        val rowHeight = thumbHeight + 16 * density
        var top = 8 * density
        var row = 0
        while (top < height) {
            rect.set(pad, top, pad + thumbWidth, top + thumbHeight)
            canvas.drawRoundRect(rect, radius, radius, paint)
            val textLeft = pad + thumbWidth + 12 * density
            val textWidth = width - pad - textLeft
            val barHeight = 11 * density
            val widths = BAR_WIDTHS[row % BAR_WIDTHS.size]
            widths.forEachIndexed { index, fraction ->
                val barTop = top + 4 * density + index * (barHeight + 9 * density)
                rect.set(textLeft, barTop, textLeft + textWidth * fraction, barTop + barHeight)
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            top += rowHeight
            row++
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation(isShown)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimation(isVisible)
    }

    private fun updateAnimation(visible: Boolean) {
        val enabled = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
        if (visible && isAttachedToWindow && enabled) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    companion object {
        private val BAR_WIDTHS = listOf(
            floatArrayOf(0.55f, 0.9f, 0.4f),
            floatArrayOf(0.7f, 0.75f, 0.5f),
            floatArrayOf(0.45f, 0.95f, 0.35f),
            floatArrayOf(0.6f, 0.8f, 0.45f),
        )
    }
}
