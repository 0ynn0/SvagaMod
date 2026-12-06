package com.github.andreyasadchy.xtra.ui.svaga

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/** Opaque colours only: the server stores `#rrggbb`. */
class SvagaColorPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onColorChanged: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val hsv = floatArrayOf(270f, 0.7f, 1f)

    private val squarePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = Color.WHITE
    }
    private val ringShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        color = Color.argb(110, 0, 0, 0)
    }
    private val square = RectF()
    private val hueBar = RectF()
    private val corner = 12f * density
    private val gap = 14f * density
    private val hueHeight = 22f * density
    private var dragging = Target.NONE

    private enum class Target { NONE, SQUARE, HUE }

    val color: Int get() = Color.HSVToColor(hsv)

    fun setColor(argb: Int, notify: Boolean = false) {
        Color.colorToHSV(argb or 0xFF000000.toInt(), hsv)
        rebuildSquareShader()
        invalidate()
        if (notify) onColorChanged?.invoke(color)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val squareHeight = (width * 0.55f).coerceAtMost(220f * density)
        setMeasuredDimension(width, (squareHeight + gap + hueHeight + paddingTop + paddingBottom).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val left = paddingLeft.toFloat()
        val right = (w - paddingRight).toFloat()
        val top = paddingTop.toFloat()
        val bottom = (h - paddingBottom).toFloat()
        square.set(left, top, right, bottom - gap - hueHeight)
        hueBar.set(left, bottom - hueHeight, right, bottom)
        val hues = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }
        huePaint.shader = LinearGradient(hueBar.left, 0f, hueBar.right, 0f, hues, null, Shader.TileMode.CLAMP)
        rebuildSquareShader()
    }

    private fun rebuildSquareShader() {
        if (square.width() <= 0f) return
        val pure = Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
        val saturation = LinearGradient(square.left, 0f, square.right, 0f, Color.WHITE, pure, Shader.TileMode.CLAMP)
        val value = LinearGradient(0f, square.top, 0f, square.bottom, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        squarePaint.shader = ComposeShader(saturation, value, PorterDuff.Mode.SRC_OVER)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRoundRect(square, corner, corner, squarePaint)
        canvas.drawRoundRect(hueBar, hueHeight / 2, hueHeight / 2, huePaint)

        val sx = square.left + hsv[1] * square.width()
        val sy = square.top + (1f - hsv[2]) * square.height()
        val r = 9f * density
        canvas.drawCircle(sx, sy, r, ringShadow)
        canvas.drawCircle(sx, sy, r, ringPaint)

        val hx = hueBar.left + hsv[0] / 360f * hueBar.width()
        canvas.drawCircle(hx, hueBar.centerY(), hueHeight / 2 + 2f * density, ringShadow)
        canvas.drawCircle(hx, hueBar.centerY(), hueHeight / 2 + 2f * density, ringPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = when {
                    event.y >= hueBar.top - gap / 2 -> Target.HUE
                    else -> Target.SQUARE
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                apply(event)
            }
            MotionEvent.ACTION_MOVE -> apply(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                apply(event)
                dragging = Target.NONE
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun apply(event: MotionEvent) {
        when (dragging) {
            Target.SQUARE -> {
                hsv[1] = ((event.x - square.left) / square.width()).coerceIn(0f, 1f)
                hsv[2] = 1f - ((event.y - square.top) / square.height()).coerceIn(0f, 1f)
            }
            Target.HUE -> {
                hsv[0] = ((event.x - hueBar.left) / hueBar.width()).coerceIn(0f, 1f) * 359.9f
                rebuildSquareShader()
            }
            Target.NONE -> return
        }
        invalidate()
        onColorChanged?.invoke(color)
    }
}
