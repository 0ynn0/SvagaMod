package com.github.andreyasadchy.xtra.ui.svaga

import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.TextView
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.model.chat.NamePaint
import com.github.andreyasadchy.xtra.svagaplus.SvagaCssStyleParser
import com.github.andreyasadchy.xtra.svagaplus.SvagaFontManager
import com.github.andreyasadchy.xtra.ui.view.NamePaintSpan
import com.github.andreyasadchy.xtra.ui.view.SvagaImageNameSpan
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.prefs

/** Renders nicknames with the same spans as `ChatAdapterUtils`; image presets need [bind] to load. */
object SvagaNamePreview {

    const val NEUTRAL_COLOR = 0xFFEFEFF1.toInt()

    private class PendingImagePaint(val name: String, val paint: NamePaint, val placeholder: NamePaintSpan?)

    fun render(
        name: String,
        css: String?,
        fontPresetId: Int?,
        fontManager: SvagaFontManager,
        fallbackColor: Int = NEUTRAL_COLOR,
        bold: Boolean = true,
    ): SpannableStringBuilder {
        val out = SpannableStringBuilder(name)
        if (name.isEmpty()) return out
        val end = name.length
        val style = SvagaCssStyleParser.parseViewerStyle(name.lowercase(), null, null, css?.takeIf { it.isNotBlank() })
        val solid = style.solidColor ?: fallbackColor
        out.setSpan(ForegroundColorSpan(solid), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (bold) out.setSpan(StyleSpan(Typeface.BOLD), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        fontManager.createSpanIfAvailable(fontPresetId?.toString())?.let {
            out.setSpan(it, 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val paint = style.paint
        if (paint?.type == SvagaCssStyleParser.TYPE_IMAGE && !paint.imageUrl.isNullOrBlank()) {
            // Until the image loads: the glow colour with the preset's glow and outline.
            val placeholder = paint.shadows?.let { NamePaintSpan(name, "LINEAR_GRADIENT", intArrayOf(solid, solid), floatArrayOf(0f, 1f), 90, false, it) }
            placeholder?.let { out.setSpan(it, 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            out.setSpan(PendingImagePaint(name, paint, placeholder), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else if (paint?.type != null && paint.colors != null && paint.colorPositions != null) {
            out.setSpan(
                NamePaintSpan(name, paint.type, paint.colors, paint.colorPositions, paint.angle, paint.repeat, paint.shadows),
                0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        return out
    }

    fun chatLine(
        name: String,
        css: String?,
        fontPresetId: Int?,
        fontManager: SvagaFontManager,
        message: String,
        messageColor: Int,
    ): SpannableStringBuilder {
        val out = render(name, css, fontPresetId, fontManager)
        val start = out.length
        out.append(": ").append(message)
        out.setSpan(ForegroundColorSpan(messageColor), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return out
    }

    /** A newer text set through here wins over a late image of an older one. */
    fun bind(view: TextView, text: SpannableStringBuilder) {
        view.setTag(R.id.svagaNamePreviewText, text)
        // Drawables keep their callback weakly; the view keeps the ones of its current text.
        val callbacks = mutableListOf<Drawable.Callback>()
        view.setTag(R.id.svagaNamePreviewCallbacks, callbacks)
        view.text = text
        val pending = text.getSpans(0, text.length, PendingImagePaint::class.java)
        if (pending.isEmpty()) return
        val context = view.context
        val animate = context.prefs().getBoolean(C.ANIMATED_EMOTES, true)
        pending.forEach { marker ->
            context.imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(marker.paint.imageUrl)
                    .target(onSuccess = { image ->
                        if (view.getTag(R.id.svagaNamePreviewText) !== text) return@target
                        val start = text.getSpanStart(marker)
                        val end = text.getSpanEnd(marker)
                        if (start < 0 || end <= start) return@target
                        val drawable = image.asDrawable(view.resources)
                        marker.placeholder?.let(text::removeSpan)
                        text.removeSpan(marker)
                        text.setSpan(SvagaImageNameSpan(marker.name, marker.paint.shadows, drawable), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (animate && drawable is Animatable) {
                            drawable.callback = object : Drawable.Callback {
                                override fun invalidateDrawable(who: Drawable) = view.invalidate()
                                override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                                    view.postDelayed(what, (`when` - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0))
                                }
                                override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                                    view.removeCallbacks(what)
                                }
                            }.also(callbacks::add)
                            drawable.start()
                        }
                        view.text = text
                    })
                    .build()
            )
        }
    }
}
