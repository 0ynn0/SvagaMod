package com.github.andreyasadchy.xtra.ui.player

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.andreyasadchy.xtra.R
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Shows only the rows that fit between the control bars and hides itself when none fit or the
 * player is minimized or in PiP. Only its close button takes touches.
 */
internal class PlayerVideoStats(
    private val host: FrameLayout,
    private val player: () -> Player?,
    private val canShow: () -> Boolean,
    private val onClosed: () -> Unit,
) {
    private val context: Context = host.context
    private val density = context.resources.displayMetrics.density
    private val card = LinearLayout(context)
    private val rows = mutableListOf<TextView>()
    private var lastHostSize = 0 to 0

    private val refresh = object : Runnable {
        override fun run() {
            render()
            card.postDelayed(this, REFRESH_MS)
        }
    }

    private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
        val size = (right - left) to (bottom - top)
        if (size != lastHostSize) {
            lastHostSize = size
            card.post { render() }
        }
    }

    fun show() {
        buildCard()
        host.addView(card, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START,
        ).apply {
            marginStart = dp(MARGIN_DP)
            topMargin = dp(TOP_RESERVE_DP)
        })
        host.addOnLayoutChangeListener(layoutListener)
        card.post(refresh)
    }

    fun dismiss() {
        card.removeCallbacks(refresh)
        host.removeOnLayoutChangeListener(layoutListener)
        host.removeView(card)
    }

    private fun buildCard() {
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(8), dp(4), dp(4), dp(6))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(4).toFloat()
            setColor(Color.argb(200, 0, 0, 0))
        }
        card.isClickable = false
        card.visibility = View.GONE
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label(context.getString(R.string.video_stats), bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.hide_video_stats)
            setOnClickListener {
                dismiss()
                onClosed()
            }
        }, LinearLayout.LayoutParams(dp(HEADER_DP), dp(HEADER_DP)))
        card.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(HEADER_DP)))
    }

    private fun render() {
        val player = player()
        val hostWidth = host.width
        val hostHeight = host.height
        val fit = rowsThatFit(hostHeight, density)
        val values = player?.let(::statRows).orEmpty()
        if (!canShow() || player == null || values.isEmpty() || fit < 1 || hostWidth <= 0) {
            card.visibility = View.GONE
            return
        }
        val shown = values.take(fit)
        while (rows.size < shown.size) {
            rows += label("").also { card.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_DP))) }
        }
        rows.forEachIndexed { index, row ->
            val stat = shown.getOrNull(index)
            row.visibility = if (stat != null) View.VISIBLE else View.GONE
            if (stat != null) {
                row.text = SpannableStringBuilder(stat.first).apply {
                    setSpan(ForegroundColorSpan(LABEL_COLOR), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    append("  ").append(stat.second)
                }
            }
        }
        val width = (hostWidth - 2 * dp(MARGIN_DP)).coerceAtMost(dp(MAX_WIDTH_DP))
        (card.layoutParams as? FrameLayout.LayoutParams)?.let {
            if (it.width != width) {
                it.width = width
                card.layoutParams = it
            }
        }
        card.visibility = View.VISIBLE
    }

    private fun statRows(player: Player): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        if (player.isCurrentMediaItemLive) {
            val offset = player.currentLiveOffset
            rows += context.getString(R.string.video_stats_latency) to
                if (offset != C.TIME_UNSET && offset >= 0) seconds(offset) else "—"
        }
        val format = selectedVideoFormat(player)
        val size = player.videoSize
        val width = format?.width?.takeIf { it > 0 } ?: size.width
        val height = format?.height?.takeIf { it > 0 } ?: size.height
        if (width > 0 && height > 0) rows += context.getString(R.string.video_stats_resolution) to "${width}×$height"
        format?.frameRate?.takeIf { it > 0 }?.let {
            rows += context.getString(R.string.video_stats_fps) to it.roundToInt().toString()
        }
        format?.let { bitrate(it) }?.let { rows += context.getString(R.string.video_stats_bitrate) to it }
        format?.codecs?.takeIf { it.isNotBlank() }?.let { rows += context.getString(R.string.video_stats_codecs) to it }
        rows += context.getString(R.string.video_stats_buffer) to seconds(player.totalBufferedDuration)
        return rows
    }

    private fun selectedVideoFormat(player: Player): Format? {
        if (!player.isCommandAvailable(Player.COMMAND_GET_TRACKS)) return null
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO || !group.isSelected) continue
            for (index in 0 until group.length) {
                if (group.isTrackSelected(index)) return group.getTrackFormat(index)
            }
        }
        return null
    }

    @OptIn(UnstableApi::class)
    private fun bitrate(format: Format): String? {
        val bps = listOf(format.averageBitrate, format.bitrate, format.peakBitrate).firstOrNull { it > 0 } ?: return null
        return context.getString(R.string.video_stats_kbps, (bps / 1000f).roundToInt())
    }

    private fun seconds(ms: Long) = context.getString(R.string.video_stats_seconds, String.format(Locale.getDefault(), "%.1f", ms / 1000f))

    private fun label(text: String, bold: Boolean = false) = TextView(context).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun dp(value: Int) = (value * density).roundToInt()

    companion object {
        private const val REFRESH_MS = 1000L
        private const val MARGIN_DP = 8
        private const val MAX_WIDTH_DP = 240
        private const val TEXT_SP = 11f
        private const val ROW_DP = 15
        private const val HEADER_DP = 22
        private const val PADDING_DP = 10

        /** Room above the card for the top control bar and below it for the bottom one. */
        const val TOP_RESERVE_DP = 44
        const val BOTTOM_RESERVE_DP = 48

        private const val LABEL_COLOR = 0xB2FFFFFF.toInt()

        fun rowsThatFit(heightPx: Int, density: Float): Int {
            val free = heightPx - (TOP_RESERVE_DP + BOTTOM_RESERVE_DP + HEADER_DP + PADDING_DP) * density
            if (free <= 0f) return 0
            return (free / (ROW_DP * density)).toInt()
        }
    }
}
