package com.github.andreyasadchy.xtra.ui.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.github.andreyasadchy.xtra.R
import kotlin.math.abs

/**
 * In-chat notices instead of system toasts, after Frosty's chat notification
 * (tommyxchow/frosty, AGPL-3.0, widgets/frosty_notification.dart).
 */
class ChatToastView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val text: TextView
    private val hide = Runnable { dismiss() }
    private var downY = 0f

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        val pad = dp(12)
        setPadding(pad, dp(8), dp(4), dp(14))
        val surface = context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground)).let { a ->
            a.getColor(0, 0xFF0E0E10.toInt()).also { a.recycle() }
        }
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(surface, ColorUtils.setAlphaComponent(surface, 0xB3), ColorUtils.setAlphaComponent(surface, 0x4D), ColorUtils.setAlphaComponent(surface, 0)),
        )
        val secondary = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary)).let { a ->
            a.getColor(0, 0xFFADADB8.toInt()).also { a.recycle() }
        }
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chat_toast_info)
            imageTintList = android.content.res.ColorStateList.valueOf(secondary)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(dp(20), dp(20)))
        text = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(text, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8); marginEnd = dp(4) })
        addView(ImageView(context).apply {
            setImageResource(R.drawable.baseline_close_black_36)
            imageTintList = android.content.res.ColorStateList.valueOf(secondary)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            contentDescription = context.getString(R.string.close)
            background = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).let { a -> a.getDrawable(0).also { a.recycle() } }
            setOnClickListener { dismiss() }
        }, LayoutParams(dp(36), dp(36)))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    fun show(message: CharSequence) {
        removeCallbacks(hide)
        text.text = message
        if (visibility != VISIBLE) {
            animate().cancel()
            translationY = 0f
            alpha = 0f
            visibility = VISIBLE
            animate().alpha(1f).setDuration(FADE_MS).start()
        } else {
            animate().cancel()
            alpha = 1f
            translationY = 0f
        }
        postDelayed(hide, SHOW_MS)
    }

    fun dismiss() {
        removeCallbacks(hide)
        if (visibility != VISIBLE) return
        animate().cancel()
        animate().alpha(0f).setDuration(FADE_MS).withEndAction {
            visibility = GONE
            translationY = 0f
        }.start()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.rawY
                removeCallbacks(hide)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                translationY = (event.rawY - downY).coerceAtMost(0f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (abs(translationY) > height * 0.3f) {
                    animate().translationY(-height.toFloat()).alpha(0f).setDuration(FADE_MS).withEndAction {
                        visibility = GONE
                        translationY = 0f
                    }.start()
                } else {
                    animate().translationY(0f).setDuration(FADE_MS).start()
                    postDelayed(hide, SHOW_MS)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hide)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int) = (value * density).toInt()

    companion object {
        private const val SHOW_MS = 5_000L
        private const val FADE_MS = 200L
    }
}
