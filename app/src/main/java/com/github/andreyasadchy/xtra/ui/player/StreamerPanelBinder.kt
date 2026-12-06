package com.github.andreyasadchy.xtra.ui.player

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.LayoutStreamerPanelBinding
import com.github.andreyasadchy.xtra.model.ui.ChannelPanelInfo
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.google.android.material.color.MaterialColors
import java.text.NumberFormat
import kotlin.math.abs

internal class StreamerPanelBinder(
    private val binding: LayoutStreamerPanelBinding,
    onFollow: () -> Unit,
    onBell: () -> Unit,
    onOpenChannel: () -> Unit,
    private val onInteraction: () -> Unit,
) {
    private val context = binding.root.context
    private var info: ChannelPanelInfo? = null
    private var showingBits = false
    private var renderedLogin: String? = null
    private val rotate = object : Runnable {
        override fun run() {
            switchBoard()
            binding.root.postDelayed(this, ROTATE_MS)
        }
    }

    init {
        binding.panelFollow.setOnClickListener { onInteraction(); onFollow() }
        binding.panelBell.setOnClickListener { onInteraction(); onBell() }
        binding.panelAvatar.setOnClickListener { onOpenChannel() }
        binding.panelName.setOnClickListener { onOpenChannel() }
        setupSwipe()
    }

    fun render(panel: ChannelPanelInfo) {
        info = panel
        if (renderedLogin != panel.login) {
            renderedLogin = panel.login
            showingBits = panel.bitsFirst
            SvagaHubUi.loadImage(binding.panelAvatar, panel.avatarUrl, circle = true)
        }
        binding.panelName.text = panel.displayName
        binding.panelTitle.text = panel.title
        binding.panelTitle.isVisible = !panel.title.isNullOrBlank()
        binding.panelGame.text = panel.game
        binding.panelGame.isVisible = !panel.game.isNullOrBlank()
        renderTags(panel.tags)
        renderBoard()
    }

    fun renderFollow(following: Boolean?) {
        binding.panelFollow.isVisible = following != null
        binding.panelFollowIcon.setImageResource(
            if (following == true) R.drawable.baseline_favorite_black_24 else R.drawable.baseline_favorite_border_black_24,
        )
        binding.panelFollowText.setText(if (following == true) R.string.streamer_panel_following else R.string.follow)
        binding.panelFollowIcon.imageTintList = android.content.res.ColorStateList.valueOf(
            if (following == true) 0xFFBF94FF.toInt()
            else MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurface),
        )
    }

    fun renderBell(enabled: Boolean?) {
        binding.panelBell.isVisible = enabled != null
        binding.panelBellIcon.setImageResource(if (enabled == true) R.drawable.ic_ms_notifications_24 else R.drawable.ic_notifications_off_24)
        binding.panelBell.contentDescription = context.getString(
            if (enabled == true) R.string.streamer_panel_bell_on else R.string.streamer_panel_bell_off,
        )
    }

    fun setShown(shown: Boolean) {
        binding.root.removeCallbacks(rotate)
        if (shown) binding.root.postDelayed(rotate, ROTATE_MS)
    }

    private fun renderTags(tags: List<String>) {
        val row = binding.panelTags
        row.removeAllViews()
        binding.panelTagsScroll.isVisible = tags.isNotEmpty()
        val fill = MaterialColors.getColor(row, com.google.android.material.R.attr.colorSurfaceContainerHighest)
        tags.forEach { tag ->
            row.addView(TextView(context).apply {
                text = tag
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = GradientDrawable().apply {
                    cornerRadius = dp(4).toFloat()
                    setColor(fill)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            })
        }
    }

    /** [direction]: -1 left, 1 right. */
    private fun switchBoard(direction: Int = -1) {
        val panel = info ?: return
        if (panel.giftLeaders.isEmpty() || panel.bitsLeaders.isEmpty()) return
        val board = binding.panelBoard
        val shift = board.width.toFloat().coerceAtLeast(dp(120).toFloat())
        board.animate().cancel()
        board.animate()
            .translationX(direction * shift)
            .alpha(0f)
            .setDuration(SLIDE_MS)
            .withEndAction {
                showingBits = !showingBits
                renderBoard()
                board.translationX = -direction * shift
                board.animate().translationX(0f).alpha(1f).setDuration(SLIDE_MS).start()
            }
            .start()
    }

    private fun renderBoard() {
        val panel = info ?: return
        if (showingBits && panel.bitsLeaders.isEmpty()) showingBits = false
        if (!showingBits && panel.giftLeaders.isEmpty()) showingBits = panel.bitsLeaders.isNotEmpty()
        val leaders = if (showingBits) panel.bitsLeaders else panel.giftLeaders
        binding.panelBoard.isVisible = leaders.isNotEmpty()
        if (leaders.isEmpty()) return
        val row = binding.panelBoardRow
        row.removeAllViews()
        val number = NumberFormat.getIntegerInstance()
        leaders.forEach { leader ->
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val rankBadge = ImageView(context).apply { contentDescription = leader.rank.toString() }
            val rankUrl = (if (showingBits) BITS_LEADER else GIFT_LEADER).getOrNull(leader.rank - 1)
            SvagaHubUi.loadImage(rankBadge, rankUrl)
            cell.addView(rankBadge, LinearLayout.LayoutParams(dp(30), dp(30)))
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), 0, 0, 0)
            }
            texts.addView(TextView(context).apply {
                text = leader.name
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            val scoreRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val unit = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            SvagaHubUi.loadImage(unit, if (showingBits) BITS_ICON else GIFT_ICON)
            scoreRow.addView(unit, LinearLayout.LayoutParams(dp(14), dp(14)))
            scoreRow.addView(TextView(context).apply {
                text = number.format(leader.score)
                maxLines = 1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(4), 0, 0, 0)
                setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
                contentDescription = context.getString(
                    if (showingBits) R.string.streamer_panel_bits else R.string.streamer_panel_gifts,
                    number.format(leader.score),
                )
            })
            texts.addView(scoreRow)
            cell.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSwipe() {
        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null || abs(e2.x - e1.x) < dp(40) || abs(velocityX) < abs(velocityY)) return false
                onInteraction()
                switchBoard(if (e2.x < e1.x) -1 else 1)
                setShown(true)
                return true
            }
        })
        binding.panelBoard.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onInteraction()
            detector.onTouchEvent(event)
        }
        binding.root.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onInteraction()
            false
        }
    }

    private fun dp(value: Int) = SvagaHubUi.dp(context, value)

    private companion object {
        const val ROTATE_MS = 6_000L
        const val SLIDE_MS = 180L

        // Twitch global badges (stable badge image ids): sub-gift-leader 1-3, bits-leader 1-3, sub-gifter.
        val GIFT_LEADER = listOf(
            "https://static-cdn.jtvnw.net/badges/v1/21656088-7da2-4467-acd2-55220e1f45ad/3",
            "https://static-cdn.jtvnw.net/badges/v1/0d9fe96b-97b7-4215-b5f3-5328ebad271c/3",
            "https://static-cdn.jtvnw.net/badges/v1/4c6e4497-eed9-4dd3-ac64-e0599d0a63e5/3",
        )
        val BITS_LEADER = listOf(
            "https://static-cdn.jtvnw.net/badges/v1/8bedf8c3-7a6d-4df2-b62f-791b96a5dd31/3",
            "https://static-cdn.jtvnw.net/badges/v1/f04baac7-9141-4456-a0e7-6301bcc34138/3",
            "https://static-cdn.jtvnw.net/badges/v1/f1d2aab6-b647-47af-965b-84909cf303aa/3",
        )
        const val GIFT_ICON = "https://static-cdn.jtvnw.net/badges/v1/a5ef6c17-2e5b-4d8f-9b80-2779fd722414/3"
        // The red Bits gem (10000-bit Cheer), Twitch's own cheer asset.
        const val BITS_ICON = "https://d3aqoihi2n8ty8.cloudfront.net/actions/cheer/dark/static/10000/2.png"
    }
}
