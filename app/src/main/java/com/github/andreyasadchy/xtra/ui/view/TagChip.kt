package com.github.andreyasadchy.xtra.ui.view

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import androidx.constraintlayout.helper.widget.Flow

object TagChip {

    fun style(text: TextView) {
        val context = text.context
        val density = context.resources.displayMetrics.density
        val fill = context.obtainStyledAttributes(intArrayOf(com.google.android.material.R.attr.colorSurfaceContainerHighest)).let { a ->
            a.getColor(0, 0xFF35353B.toInt()).also { a.recycle() }
        }
        val onFill = context.obtainStyledAttributes(intArrayOf(com.google.android.material.R.attr.colorOnSurfaceVariant)).let { a ->
            a.getColor(0, 0xFFDEDEE3.toInt()).also { a.recycle() }
        }
        text.background = GradientDrawable().apply {
            cornerRadius = 4 * density
            setColor(fill)
        }
        text.setTextColor(onFill)
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.setPadding((8 * density).toInt(), (3 * density).toInt(), (8 * density).toInt(), (3 * density).toInt())
        text.foreground = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
    }

    fun spaceOut(flow: Flow) {
        val gap = (6 * flow.context.resources.displayMetrics.density).toInt()
        flow.setHorizontalGap(gap)
        flow.setVerticalGap(gap)
        flow.setHorizontalStyle(Flow.CHAIN_PACKED)
        flow.setHorizontalBias(0f)
    }
}
