package com.github.andreyasadchy.xtra.ui.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.min

/**
 * After Frosty's live indicator (tommyxchow/frosty, AGPL-3.0, widgets/live_indicator.dart).
 * The view is sized for the ring at its widest so no parent can clip it.
 */
class LiveIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LIVE_RED }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = LIVE_RED
        style = Paint.Style.STROKE
        strokeWidth = RING_WIDTH_DP * density
    }
    private var progress = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = PULSE_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (boxFor(DOT_DP) * density).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        // The dot that leaves room in the view for the ring at its widest.
        val radius = (min(width, height) / 2f - ring.strokeWidth / 2f) / RING_SCALE
        if (animator.isRunning) {
            ring.alpha = ((1f - progress) * RING_ALPHA * 255).toInt()
            canvas.drawCircle(cx, cy, radius * (1f + (RING_SCALE - 1f) * progress), ring)
        }
        canvas.drawCircle(cx, cy, radius, dot)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimation(isVisible)
    }

    private fun updateAnimation(visible: Boolean = isShown) {
        if (visible && isAttachedToWindow && animatorEnabled()) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            progress = 0f
            invalidate()
        }
    }

    private fun animatorEnabled() = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    companion object {
        /** The view size (dp) that fits a [dotDp] dot and its ring. */
        fun boxFor(dotDp: Float) = dotDp * RING_SCALE + RING_WIDTH_DP

        const val LIVE_RED = 0xFFEB0400.toInt()
        private const val DOT_DP = 8f
        private const val RING_WIDTH_DP = 2.5f
        private const val RING_SCALE = 2.5f
        private const val RING_ALPHA = 0.8f
        private const val PULSE_MS = 1000L
    }
}
