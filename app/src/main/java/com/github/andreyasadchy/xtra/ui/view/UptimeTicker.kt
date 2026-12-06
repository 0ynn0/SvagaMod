package com.github.andreyasadchy.xtra.ui.view

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import com.github.andreyasadchy.xtra.R

/**
 * One shared tick for every stream timer on screen, after Frosty's shared timer service
 * (tommyxchow/frosty, AGPL-3.0, services/shared_timer_service.dart). Runs only while a timer is attached.
 */
object UptimeTicker {

    private val handler = Handler(Looper.getMainLooper())
    private val views = LinkedHashSet<TextView>()
    private val tick = object : Runnable {
        override fun run() {
            views.toList().forEach(::render)
            if (views.isNotEmpty()) {
                // Align to whole seconds so every timer flips at the same moment.
                handler.postAtTime(this, SystemClock.uptimeMillis() + 1000 - System.currentTimeMillis() % 1000)
            }
        }
    }

    /** [startedAtMillis] is epoch ms; null stops the timer and clears the text. */
    fun bind(view: TextView, startedAtMillis: Long?) {
        view.setTag(R.id.uptimeStartedAt, startedAtMillis)
        if (view.getTag(R.id.uptimeAttachListener) == null) {
            val listener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = track(view)
                override fun onViewDetachedFromWindow(v: View) = untrack(view)
            }
            view.setTag(R.id.uptimeAttachListener, listener)
            view.addOnAttachStateChangeListener(listener)
        }
        if (startedAtMillis == null) {
            untrack(view)
            view.text = null
            return
        }
        render(view)
        if (view.isAttachedToWindow) track(view)
    }

    private fun track(view: TextView) {
        if (view.getTag(R.id.uptimeStartedAt) == null) return
        val wasEmpty = views.isEmpty()
        views.add(view)
        if (wasEmpty) {
            handler.removeCallbacks(tick)
            handler.postAtTime(tick, SystemClock.uptimeMillis() + 1000 - System.currentTimeMillis() % 1000)
        }
    }

    private fun untrack(view: TextView) {
        views.remove(view)
        if (views.isEmpty()) handler.removeCallbacks(tick)
    }

    private fun render(view: TextView) {
        val startedAt = view.getTag(R.id.uptimeStartedAt) as? Long ?: return
        view.text = format(System.currentTimeMillis() - startedAt)
    }

    /** `H:MM:SS`; hours are not padded and not capped at a day. */
    fun format(elapsedMillis: Long): String {
        val total = (elapsedMillis / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    }
}
