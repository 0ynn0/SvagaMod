package com.github.andreyasadchy.xtra.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.os.Build
import android.util.AttributeSet
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.TimeBar
import com.github.andreyasadchy.xtra.model.VodMutedRange
import kotlin.math.max

/**
 * The player seek bar with Twitch's muted VoD ranges drawn over the bar: red where the sound stays
 * muted, green where the player restores it. The ranges stop short of the scrubber so it stays on top.
 * Expects [DefaultTimeBar]'s default sizes and centre gravity, which the player layout uses.
 */
@OptIn(UnstableApi::class)
class MutedRangesTimeBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : DefaultTimeBar(context, attrs, defStyleAttr) {

    var mutedRanges: List<VodMutedRange> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val mutedPaint = Paint().apply { color = MUTED_COLOR }
    private val restoredPaint = Paint().apply { color = RESTORED_COLOR }
    private val barHeight = dp(DEFAULT_BAR_HEIGHT_DP)
    private val scrubberPadding = (max(dp(DEFAULT_SCRUBBER_ENABLED_SIZE_DP), dp(DEFAULT_SCRUBBER_DRAGGED_SIZE_DP)) + 1) / 2
    private val scrubberRadius = dp(DEFAULT_SCRUBBER_ENABLED_SIZE_DP) / 2f
    private val draggedScrubberRadius = dp(DEFAULT_SCRUBBER_DRAGGED_SIZE_DP) / 2f
    private val rect = RectF()
    private val scrubberHole = Path()
    private var durationMs = 0L
    private var positionMs = 0L
    private var scrubPositionMs: Long? = null

    init {
        addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(timeBar: TimeBar, position: Long) = scrub(position)
            override fun onScrubMove(timeBar: TimeBar, position: Long) = scrub(position)
            override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                scrubPositionMs = null
                invalidate()
            }
        })
    }

    private fun scrub(position: Long) {
        scrubPositionMs = position
        invalidate()
    }

    override fun setDuration(duration: Long) {
        super.setDuration(duration)
        if (durationMs != duration) {
            durationMs = duration
            invalidate()
        }
    }

    override fun setPosition(position: Long) {
        super.setPosition(position)
        if (positionMs != position) {
            positionMs = position
            if (mutedRanges.isNotEmpty()) invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mutedRanges.isEmpty() || durationMs <= 0) return
        val left = paddingLeft + scrubberPadding.toFloat()
        val right = width - paddingRight - scrubberPadding.toFloat()
        if (right <= left) return
        val top = ((height - barHeight) / 2).toFloat()
        val scale = (right - left) / durationMs
        val playhead = (scrubPositionMs ?: positionMs).coerceIn(0L, durationMs)
        val playheadX = left + playhead * scale
        val radius = if (scrubPositionMs != null) draggedScrubberRadius else scrubberRadius
        canvas.save()
        if (isEnabled) {
            scrubberHole.rewind()
            scrubberHole.addCircle(playheadX, top + barHeight / 2f, radius, Path.Direction.CW)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canvas.clipOutPath(scrubberHole)
            } else {
                @Suppress("DEPRECATION")
                canvas.clipPath(scrubberHole, Region.Op.DIFFERENCE)
            }
        }
        for (range in mutedRanges) {
            val start = left + range.startMs.coerceIn(0L, durationMs) * scale
            val end = left + range.endMs.coerceIn(0L, durationMs) * scale
            if (end <= start) continue
            rect.set(start, top, end, top + barHeight)
            canvas.drawRect(rect, if (range.restored) restoredPaint else mutedPaint)
        }
        canvas.restore()
    }

    /** Rounded as [DefaultTimeBar] rounds its own sizes. */
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        /** Twitch's own colour for muted ranges on its seek bar. */
        const val MUTED_COLOR = 0xCCD44949.toInt()
        const val RESTORED_COLOR = 0xE62ECC71.toInt()
    }
}
