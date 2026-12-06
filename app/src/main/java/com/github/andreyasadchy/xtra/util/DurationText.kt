package com.github.andreyasadchy.xtra.util

import android.content.Context
import com.github.andreyasadchy.xtra.R
import kotlin.math.abs

object DurationText {

    fun short(context: Context, totalSeconds: Long): String {
        val seconds = abs(totalSeconds)
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        return when {
            hours > 0 && minutes > 0 -> context.getString(R.string.duration_hours_minutes, hours, minutes)
            hours > 0 -> context.getString(R.string.duration_hours, hours.toString())
            else -> context.getString(R.string.duration_minutes, minutes.toString())
        }
    }

    fun axis(context: Context, seconds: Long): String = when {
        seconds < 60 -> context.getString(R.string.duration_seconds, seconds.toString())
        seconds < 3600 && seconds % 60 == 0L -> context.getString(R.string.duration_minutes, (seconds / 60).toString())
        seconds < 3600 -> context.getString(R.string.duration_minutes, String.format(java.util.Locale.getDefault(), "%.1f", seconds / 60f))
        seconds % 3600 == 0L -> context.getString(R.string.duration_hours, (seconds / 3600).toString())
        else -> context.getString(R.string.duration_hours, String.format(java.util.Locale.getDefault(), "%.1f", seconds / 3600f))
    }
}
