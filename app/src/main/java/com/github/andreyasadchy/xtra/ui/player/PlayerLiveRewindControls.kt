package com.github.andreyasadchy.xtra.ui.player

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.PlayerLayoutBinding
import kotlin.math.min

/** Keep the portrait live action row clear of uptime and viewer counts. */
internal fun PlayerLayoutBinding.bindLiveRewindButton(
    show: Boolean,
    isPortrait: Boolean,
    twitchLayout: Boolean = false,
    onClick: () -> Unit,
) {
    liveRewind.isVisible = show
    liveRewind.setOnClickListener(if (show) View.OnClickListener { onClick() } else null)
    applyTwitchPortraitLayout(twitchLayout)
    playPause.translationY = 0f
    if (twitchLayout) return
    val separateInfoRow = show && isPortrait
    val anchor = if (separateInfoRow) streamInfoLayout.id else bottomLayout.id
    for (row in listOf(bottomLeftLayout, bottomRightLayout)) {
        if ((row.layoutParams as RelativeLayout.LayoutParams).getRule(RelativeLayout.ABOVE) != anchor) {
            row.updateLayoutParams<RelativeLayout.LayoutParams> { addRule(RelativeLayout.ABOVE, anchor) }
        }
    }
    if (separateInfoRow) {
        root.doOnLayout {
            // A newer orientation update can supersede this deferred layout.
            if ((bottomLeftLayout.layoutParams as RelativeLayout.LayoutParams).getRule(RelativeLayout.ABOVE) == streamInfoLayout.id) {
                val gap = 8 * root.resources.displayMetrics.density
                playPause.translationY = min(0f, bottomLeftLayout.top - gap - playPause.bottom)
            }
        }
    }
}

/** XML placement of the moved rows, kept to restore it exactly. */
private class ControlsDefaults(
    val params: Map<View, RelativeLayout.LayoutParams>,
    val clipIndex: Int,
)

internal fun PlayerLayoutBinding.isTwitchPortraitLayout(): Boolean =
    createClipButton.parent === topRightLayout

private fun PlayerLayoutBinding.applyTwitchPortraitLayout(enabled: Boolean) {
    if (enabled == isTwitchPortraitLayout()) return
    val rows = listOf(streamInfoLayout, bottomLeftLayout, bottomRightLayout)
    val defaults = root.getTag(R.id.playerControlsDefaults) as? ControlsDefaults
        ?: ControlsDefaults(
            params = rows.associateWith { RelativeLayout.LayoutParams(it.layoutParams as RelativeLayout.LayoutParams) },
            clipIndex = bottomLeftLayout.indexOfChild(createClipButton),
        ).also { root.setTag(R.id.playerControlsDefaults, it) }
    if (!enabled) {
        rows.forEach { it.layoutParams = RelativeLayout.LayoutParams(defaults.params.getValue(it)) }
        // The XML rows set no gravity; LinearLayout's default (getGravity needs API 24).
        streamInfoLayout.gravity = Gravity.START or Gravity.TOP
        bottomLeftLayout.gravity = Gravity.START or Gravity.TOP
        moveClip(bottomLeftLayout, defaults.clipIndex)
        return
    }
    val density = root.resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()
    val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    val bottomMargin = dp(4)
    bottomRightLayout.layoutParams = RelativeLayout.LayoutParams(wrap, wrap).apply {
        addRule(RelativeLayout.ALIGN_PARENT_END)
        addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
        marginEnd = dp(6)
        this.bottomMargin = bottomMargin
    }
    // Same height as the button rows, so the counts sit on the buttons' centre line.
    streamInfoLayout.layoutParams = RelativeLayout.LayoutParams(wrap, wrap).apply {
        addRule(RelativeLayout.ALIGN_PARENT_START)
        addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
        addRule(RelativeLayout.ALIGN_TOP, bottomRightLayout.id)
        marginStart = dp(12)
        this.bottomMargin = bottomMargin
    }
    streamInfoLayout.gravity = Gravity.CENTER_VERTICAL
    bottomLeftLayout.layoutParams = RelativeLayout.LayoutParams(wrap, wrap).apply {
        addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
        addRule(RelativeLayout.START_OF, bottomRightLayout.id)
        addRule(RelativeLayout.END_OF, streamInfoLayout.id)
        marginStart = dp(8)
        this.bottomMargin = bottomMargin
    }
    bottomLeftLayout.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    moveClip(topRightLayout, topRightLayout.indexOfChild(sleepTimer).coerceAtLeast(0))
}

private fun PlayerLayoutBinding.moveClip(target: LinearLayout, index: Int) {
    val clip = createClipButton
    if (clip.parent === target) return
    (clip.parent as? ViewGroup)?.removeView(clip)
    target.addView(clip, index.coerceIn(0, target.childCount))
}
