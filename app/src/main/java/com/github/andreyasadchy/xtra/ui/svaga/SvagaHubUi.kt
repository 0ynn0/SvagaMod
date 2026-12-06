package com.github.andreyasadchy.xtra.ui.svaga

import android.content.Context
import android.graphics.drawable.Animatable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.ImageView
import android.widget.TextView
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import coil3.request.transformations
import coil3.transform.CircleCropTransformation
import com.github.andreyasadchy.xtra.svagaplus.SvagaIsoTime
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object SvagaHubUi {

    data class Rarity(val label: String, val color: Int)

    /** Website colours and labels (`RewardBanner.tsx`, `CollectibleBadgeRarityTag.tsx`). */
    fun rarity(value: String?): Rarity = when (value?.lowercase()) {
        "rare" -> Rarity("Редкий", 0xFF38BDF8.toInt())
        "epic" -> Rarity("Эпический", 0xFFD946EF.toInt())
        "mythic" -> Rarity("Мифический", 0xFFFBBF24.toInt())
        "service" -> Rarity("Служебный", 0xFF81E6D9.toInt())
        else -> Rarity("Обычный", 0xFFA1A1AA.toInt())
    }

    fun tag(context: Context, text: String, color: Int): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextColor(color)
        val pad = dp(context, 8)
        setPadding(pad, dp(context, 2), pad, dp(context, 2))
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 4).toFloat()
            setColor((color and 0x00FFFFFF) or 0x26000000)
            setStroke(dp(context, 1), (color and 0x00FFFFFF) or 0x66000000)
        }
    }

    fun loadImage(view: ImageView, url: String?, circle: Boolean = false) {
        view.setImageDrawable(null)
        if (url.isNullOrBlank()) return
        val context = view.context
        val animate = context.prefs().getBoolean(C.ANIMATED_EMOTES, true)
        context.imageLoader.enqueue(
            ImageRequest.Builder(context)
                .data(url)
                .apply { if (circle) transformations(CircleCropTransformation()) }
                .target(onSuccess = { image ->
                    val drawable = image.asDrawable(context.resources)
                    view.setImageDrawable(drawable)
                    if (animate) (drawable as? Animatable)?.start()
                })
                .build()
        )
    }

    fun monthYear(iso: String?): String? = format(iso, "LLLL yyyy")

    fun dayMonth(iso: String?): String? = format(iso, "d MMMM")

    private fun format(iso: String?, pattern: String): String? {
        val millis = iso?.let(SvagaIsoTime::parseMillis) ?: return null
        return SimpleDateFormat(pattern, Locale.forLanguageTag("ru")).format(Date(millis))
    }

    fun months(count: Int): String {
        val mod10 = count % 10
        val mod100 = count % 100
        val word = when {
            mod10 == 1 && mod100 != 11 -> "месяц"
            mod10 in 2..4 && mod100 !in 12..14 -> "месяца"
            else -> "месяцев"
        }
        return "$count $word"
    }

    /** Rectangle with 6dp corners instead of Material 3's stadium shape. */
    fun rect(button: com.google.android.material.button.MaterialButton): com.google.android.material.button.MaterialButton = button.apply {
        shapeAppearanceModel = com.google.android.material.shape.ShapeAppearanceModel.builder()
            .setAllCornerSizes(dp(context, 6).toFloat()).build()
    }

    fun rect(chip: com.google.android.material.chip.Chip): com.google.android.material.chip.Chip = chip.apply {
        chipCornerRadius = dp(context, 4).toFloat()
    }

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
