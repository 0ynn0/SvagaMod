package com.github.andreyasadchy.xtra.devtools

import android.app.Activity
import androidx.core.graphics.toColorInt
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.andreyasadchy.xtra.BuildConfig
import com.github.andreyasadchy.xtra.svagaplus.SvagaBackend
import com.github.andreyasadchy.xtra.svagaplus.SvagaPlusApi
import com.github.andreyasadchy.xtra.util.prefs

internal object EnvironmentChip {

    const val PREF_SHOW = "devtools_show_env_chip"
    private const val TAG = "devtools_env_chip"

    fun show(activity: Activity) {
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        val existing = content.findViewWithTag<TextView>(TAG)
        val pip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInPictureInPictureMode
        if (!activity.prefs().getBoolean(PREF_SHOW, true) || pip) {
            existing?.visibility = View.GONE
            return
        }
        val chip = existing ?: create(activity).also { content.addView(it) }
        chip.visibility = View.VISIBLE
        chip.text = text(activity)
        val topInset = ViewCompat.getRootWindowInsets(content)
            ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        (chip.layoutParams as FrameLayout.LayoutParams).topMargin = topInset + dp(activity, 2f)
        chip.requestLayout()
        chip.bringToFront()
    }

    private fun text(activity: Activity): String {
        val backend = activity.prefs().getString(SvagaPlusApi.PREF_SVAGA_BACKEND_URL, SvagaPlusApi.DEFAULT_BACKEND_URL)
        return "DEV · " + SvagaBackend.label(backend, BuildConfig.SVAGA_STAGING_URL)
    }

    private fun create(activity: Activity): TextView = TextView(activity).apply {
        tag = TAG
        setTextColor("#2A1D00".toColorInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        setPadding(dp(activity, 8f), dp(activity, 2f), dp(activity, 8f), dp(activity, 2f))
        background = GradientDrawable().apply {
            cornerRadius = dp(activity, 10f).toFloat()
            setColor("#E7B955".toColorInt())
        }
        alpha = 0.85f
        elevation = dp(activity, 6f).toFloat()
        contentDescription = "Developer build environment"
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        )
        setOnClickListener { DebugDevTools.openMenu(activity) }
        setOnLongClickListener {
            visibility = View.GONE
            true
        }
    }

    private fun dp(activity: Activity, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics).toInt()
}
