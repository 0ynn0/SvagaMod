package com.github.andreyasadchy.xtra.svagaplus

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

class SvagaProgressBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val shineMatrix = Matrix()

    private val startColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.MAGENTA)
    private val endColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, Color.CYAN)
    private val shineColor = Color.WHITE

    private var elapsedBeforeMs = 0L
    private var runningSinceMs = -1L
    private var finishStartMs = -1L
    private var finishFrom = 0f
    private var onFinished: (() -> Unit)? = null

    /** 0..1. */
    var progress = 0f
        private set

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            if (finishStartMs >= 0L) {
                val t = ((now - finishStartMs).toFloat() / FINISH_MS).coerceIn(0f, 1f)
                progress = finishFrom + (1f - finishFrom) * t
                if (t >= 1f) {
                    finishStartMs = -1L
                    invalidate()
                    val done = onFinished
                    onFinished = null
                    if (done != null) postDelayed({ done() }, HOLD_MS)
                    return
                }
            } else if (runningSinceMs >= 0L) {
                progress = SvagaFakeProgress.at(elapsedBeforeMs + now - runningSinceMs)
            } else {
                return
            }
            invalidate()
            postOnAnimation(this)
        }
    }

    init {
        trackPaint.color = ColorUtils.setAlphaComponent(
            MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.GRAY),
            0x22,
        )
        contentDescription = null
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun start() {
        reset()
        resume()
    }

    fun resume() {
        if (runningSinceMs >= 0L || finishStartMs >= 0L) return
        runningSinceMs = SystemClock.uptimeMillis()
        schedule()
    }

    fun pause() {
        if (runningSinceMs < 0L) return
        elapsedBeforeMs += SystemClock.uptimeMillis() - runningSinceMs
        runningSinceMs = -1L
    }

    fun finish(onEnd: () -> Unit) {
        pause()
        finishFrom = progress
        finishStartMs = SystemClock.uptimeMillis()
        onFinished = onEnd
        schedule()
    }

    fun reset() {
        removeCallbacks(tick)
        elapsedBeforeMs = 0L
        runningSinceMs = -1L
        finishStartMs = -1L
        onFinished = null
        progress = 0f
        invalidate()
    }

    private fun schedule() {
        removeCallbacks(tick)
        postOnAnimation(tick)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (runningSinceMs >= 0L || finishStartMs >= 0L) schedule()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fillPaint.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, startColor, endColor, Shader.TileMode.CLAMP)
        shinePaint.shader = LinearGradient(
            0f, 0f, h * SHINE_BAND, 0f,
            intArrayOf(Color.TRANSPARENT, ColorUtils.setAlphaComponent(shineColor, 0x66), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = (3f * resources.displayMetrics.density).coerceAtMost(h / 2f)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)
        if (progress <= 0f) return

        val fillWidth = (w * progress).coerceIn(h, w)
        rect.set(0f, 0f, fillWidth, h)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        if (animationsOn() && (runningSinceMs >= 0L || finishStartMs >= 0L)) {
            val band = h * SHINE_BAND
            val phase = (SystemClock.uptimeMillis() % SHINE_PERIOD_MS).toFloat() / SHINE_PERIOD_MS
            val x = -band + phase * (fillWidth + band)
            shineMatrix.setTranslate(x, 0f)
            shinePaint.shader?.setLocalMatrix(shineMatrix)
            clip.reset()
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(x, 0f, x + band, h, shinePaint)
            canvas.restore()
        }
    }

    private fun animationsOn(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    private companion object {
        const val FINISH_MS = 320L
        const val HOLD_MS = 180L
        const val SHINE_PERIOD_MS = 1_300L
        const val SHINE_BAND = 6f
    }
}
