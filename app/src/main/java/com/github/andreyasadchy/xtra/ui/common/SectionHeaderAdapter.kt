package com.github.andreyasadchy.xtra.ui.common

import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.github.andreyasadchy.xtra.R

/**
 * After Frosty's section headers (tommyxchow/frosty, AGPL-3.0, widgets/section_header.dart,
 * expandable_section_header.dart). No row while [shown] is false.
 */
class SectionHeaderAdapter(
    private val title: String,
    private val expandable: Boolean = false,
    private val onToggle: ((expanded: Boolean) -> Unit)? = null,
) : RecyclerView.Adapter<SectionHeaderAdapter.Holder>() {

    var shown = false
        set(value) {
            if (field == value) return
            field = value
            if (value) notifyItemInserted(0) else notifyItemRemoved(0)
        }

    var expanded = false
        private set

    override fun getItemCount() = if (shown) 1 else 0

    override fun getItemViewType(position: Int) = VIEW_TYPE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val context = parent.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val secondary = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary)).let { a ->
            a.getColorStateList(0).also { a.recycle() }
        }
        val text = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            letterSpacing = 0.08f
            isAllCaps = true
            setTextColor(secondary)
        }
        val chevron = ImageView(context).apply {
            setImageResource(R.drawable.ic_section_chevron)
            imageTintList = secondary
            importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(dp(16), dp(14), dp(12), dp(8))
            addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (expandable) {
                addView(chevron, LinearLayout.LayoutParams(dp(20), dp(20)))
                minimumHeight = dp(44)
                background = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
            }
        }
        return Holder(row, text, chevron)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.text.text = title
        holder.chevron.rotation = if (expanded) 180f else 0f
        if (expandable) {
            holder.itemView.contentDescription = title
            holder.itemView.setOnClickListener {
                expanded = !expanded
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                holder.chevron.animate().rotation(if (expanded) 180f else 0f).setDuration(200).start()
                onToggle?.invoke(expanded)
            }
        }
    }

    class Holder(view: LinearLayout, val text: TextView, val chevron: ImageView) : RecyclerView.ViewHolder(view)

    companion object {
        /** Section headers take the whole row in a grid. */
        const val VIEW_TYPE = 0x5EC7
    }
}
