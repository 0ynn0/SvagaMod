package com.github.andreyasadchy.xtra.ui.account

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Avatar with a Svaga+ badge: green check when Twitch and Svaga+ are both signed in, red cross otherwise. */
class AccountAvatarDrawable(
    private val avatar: Drawable,
    private val connected: Boolean,
    private val sizePx: Int,
) : Drawable() {

    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }
    private val clearStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (connected) GREEN else RED
    }
    private val glyph = Path()
    private val layerBounds = RectF()

    override fun getIntrinsicWidth() = sizePx
    override fun getIntrinsicHeight() = sizePx

    override fun draw(canvas: Canvas) {
        val b = bounds
        val size = b.width().coerceAtMost(b.height()).toFloat()
        if (size <= 0f) return
        layerBounds.set(b)
        val layer = canvas.saveLayer(layerBounds, null)
        avatar.setBounds(b)
        avatar.draw(canvas)

        // Geometry in a 32-unit box, scaled to the actual size: badge "S" = 0.30 of the avatar.
        val unit = size / 32f
        val r = 32f * BADGE_FRACTION / 2f * unit
        val cx = b.left + size - r - 0.2f * unit
        val cy = b.top + size - r - 0.2f * unit
        canvas.drawCircle(cx, cy, r + GAP_UNITS * unit, clear)
        canvas.drawCircle(cx, cy, r, fill)

        clearStroke.strokeWidth = (r * 0.42f).coerceAtLeast(1.6f * unit)
        glyph.reset()
        if (connected) {
            glyph.moveTo(cx - r * 0.45f, cy + r * 0.02f)
            glyph.lineTo(cx - r * 0.10f, cy + r * 0.36f)
            glyph.lineTo(cx + r * 0.48f, cy - r * 0.32f)
        } else {
            glyph.moveTo(cx - r * 0.36f, cy - r * 0.36f)
            glyph.lineTo(cx + r * 0.36f, cy + r * 0.36f)
            glyph.moveTo(cx + r * 0.36f, cy - r * 0.36f)
            glyph.lineTo(cx - r * 0.36f, cy + r * 0.36f)
        }
        canvas.drawPath(glyph, clearStroke)
        canvas.restoreToCount(layer)
    }

    override fun setAlpha(alpha: Int) {
        avatar.alpha = alpha
        fill.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        avatar.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val BADGE_FRACTION = 0.30f
        const val GAP_UNITS = 1.5f
        const val GREEN = 0xFF22C55E.toInt()
        const val RED = 0xFFEF4444.toInt()
    }
}
