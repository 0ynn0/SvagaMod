package com.github.andreyasadchy.xtra.ui.view

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import com.github.andreyasadchy.xtra.model.chat.NamePaint
import kotlin.math.ceil
import kotlin.math.max

/**
 * Svaga+ image preset (`background: url(...) center center / cover text`). Unlike
 * [NamePaintImageSpan] it clips through a layer instead of painting the row background
 * around the letters, so it also works over gradients and video (hub preview, floating chat).
 */
class SvagaImageNameSpan(
    private val name: String,
    private val shadows: List<NamePaint.Shadow>?,
    drawable: Drawable,
) : NamePaintImageSpan(name, shadows, null, 0, drawable) {

    private val srcIn = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }

    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val baseline = y.toFloat()
        val width = paint.measureText(name)
        // Glyphs can overhang their advance a little (bold, italic fonts).
        val overhang = ceil(paint.textSize * 0.15f)
        val left = x - overhang
        val right = x + width + overhang
        val boxTop = top.toFloat()
        val boxBottom = bottom.toFloat()

        shadows?.forEach {
            paint.setShadowLayer(it.radius.coerceIn(0.5f, 24f), it.xOffset, it.yOffset, it.color)
            canvas.drawText(name, x, baseline, paint)
        }
        paint.clearShadowLayer()

        val textLayer = canvas.saveLayer(left, boxTop, right, boxBottom, null)
        canvas.drawText(name, x, baseline, paint)
        val imageLayer = canvas.saveLayer(left, boxTop, right, boxBottom, srcIn)
        val drawableWidth = max(1, drawable.intrinsicWidth).toFloat()
        val drawableHeight = max(1, drawable.intrinsicHeight).toFloat()
        val boxWidth = right - left
        val boxHeight = max(1f, boxBottom - boxTop)
        val scale = max(boxWidth / drawableWidth, boxHeight / drawableHeight)
        val scaledWidth = drawableWidth * scale
        val scaledHeight = drawableHeight * scale
        val imageLeft = left + (boxWidth - scaledWidth) / 2f
        val imageTop = boxTop + (boxHeight - scaledHeight) / 2f
        drawable.setBounds(imageLeft.toInt(), imageTop.toInt(), ceil(imageLeft + scaledWidth).toInt(), ceil(imageTop + scaledHeight).toInt())
        drawable.draw(canvas)
        canvas.restoreToCount(imageLayer)
        canvas.restoreToCount(textLayer)
    }
}
