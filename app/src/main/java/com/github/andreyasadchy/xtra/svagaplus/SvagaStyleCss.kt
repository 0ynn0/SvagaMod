package com.github.andreyasadchy.xtra.svagaplus

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Mirrors the server's `_build_name_css` and `build_name_effect_css`, so the hub preview goes
 * through the same parser and spans as chat. Fonts are applied separately.
 */
object SvagaStyleCss {

    fun build(
        color: String? = null,
        gradient: String? = null,
        presetCss: String? = null,
        effects: SvagaNameEffects? = null,
    ): String = buildString {
        when {
            !presetCss.isNullOrBlank() -> append(presetCss.trim()).append(if (presetCss.trim().endsWith(";")) "" else ";")
            !gradient.isNullOrBlank() -> append("background: ").append(gradient.trim())
                .append("; -webkit-background-clip: text; -webkit-text-fill-color: transparent;")
            !color.isNullOrBlank() -> append("color: ").append(color.trim()).append(";")
        }
        // Official presets drop effects on the server; the editor locks them too.
        if (presetCss.isNullOrBlank()) {
            val filter = effectFilters(effects)
            if (filter.isNotEmpty()) append(" filter: ").append(filter).append(";")
        }
    }.trim()

    fun effectFilters(effects: SvagaNameEffects?): String {
        if (effects == null) return ""
        val parts = mutableListOf<String>()
        if (effects.hasStroke) {
            val w = number(effects.strokeWidth!!) + "px"
            val c = effects.strokeColor!!
            parts += "drop-shadow($w 0 0 $c)"
            parts += "drop-shadow(-$w 0 0 $c)"
            parts += "drop-shadow(0 $w 0 $c)"
            parts += "drop-shadow(0 -$w 0 $c)"
        }
        if (effects.hasGlow) {
            parts += "drop-shadow(0 0 ${number(effects.glowBlur!!)}px ${effects.glowColor})"
        }
        return parts.joinToString(" ")
    }

    /** Like Python's `{:g}` for the small values used here: 1.0 -> "1", 0.25 -> "0.25". */
    fun number(value: Float): String {
        val rounded = (value * 100f).roundToInt() / 100f
        return if (rounded == rounded.toInt().toFloat()) rounded.toInt().toString()
        else String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }

    private val HEX6 = Regex("^#[0-9a-fA-F]{6}$")

    fun isHexColor(value: String?): Boolean = value != null && HEX6.matches(value)

    /** `#rrggbb` (lower case) from an opaque ARGB int; alpha is dropped as the server wants. */
    fun hex(argb: Int): String = String.format(Locale.US, "#%06x", argb and 0xFFFFFF)

    /** Kept free of android.graphics so plain unit tests can run it. */
    fun parseHex(value: String?): Int? {
        val v = value?.trim()?.removePrefix("#") ?: return null
        val full = when (v.length) {
            3 -> v.map { "$it$it" }.joinToString("")
            6 -> v
            else -> return null
        }
        return full.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
    }
}

data class SvagaGradientSpec(
    val radial: Boolean = false,
    val angle: Int = 90,
    val stops: List<Stop> = listOf(Stop("#9146ff", 0f), Stop("#00c8ff", 100f)),
) {
    data class Stop(val color: String, val position: Float)

    /** Sorted because CSS clamps out-of-order stops; the editor keeps its own order. */
    fun toCss(): String {
        val body = stops.sortedBy { it.position }.joinToString(", ") { "${it.color} ${SvagaStyleCss.number(it.position)}%" }
        return if (radial) "radial-gradient(circle, $body)" else "linear-gradient(${angle}deg, $body)"
    }

    /** Inserts a stop mid-way in the widest gap without moving existing stops; returns its index. */
    fun withAddedStop(): Pair<SvagaGradientSpec, Int> {
        if (stops.size >= MAX_STOPS) return this to stops.lastIndex
        val sorted = stops.sortedBy { it.position }
        val edges = listOf(0f) + sorted.map { it.position } + listOf(100f)
        var bestIndex = 0
        var bestGap = -1f
        for (i in 0 until edges.size - 1) {
            val gap = edges[i + 1] - edges[i]
            if (gap > bestGap) {
                bestGap = gap
                bestIndex = i
            }
        }
        val position = ((edges[bestIndex] + edges[bestIndex + 1]) / 2f).let { Math.round(it).toFloat() }
        val color = (sorted.getOrNull(bestIndex - 1) ?: sorted.first()).color
        val newStops = stops + Stop(color, position)
        return copy(stops = newStops) to newStops.lastIndex
    }

    companion object {
        const val MAX_STOPS = 4
        const val MIN_STOPS = 2

        private val STOP = Regex("""^\s*(#[0-9a-fA-F]{6}|#[0-9a-fA-F]{3})\s*(-?\d+(?:\.\d+)?)?%?\s*$""")
        private val ANGLE = Regex("""^\s*(-?\d+(?:\.\d+)?)deg\s*$""")

        /**
         * Reads only what the editor writes (hex stops, `Ndeg`, radial); anything richer returns
         * null so the editor never silently rewrites it.
         */
        fun parse(css: String?): SvagaGradientSpec? {
            val value = css?.trim() ?: return null
            val radial = when {
                value.startsWith("linear-gradient(", ignoreCase = true) -> false
                value.startsWith("radial-gradient(", ignoreCase = true) -> true
                else -> return null
            }
            if (!value.endsWith(")")) return null
            val inner = value.substring(value.indexOf('(') + 1, value.length - 1)
            val parts = inner.split(',').map { it.trim() }.toMutableList()
            if (parts.isEmpty()) return null
            var angle = 180
            if (radial) {
                if (!parts.first().startsWith("#")) parts.removeAt(0)
            } else {
                ANGLE.matchEntire(parts.first())?.let {
                    angle = it.groupValues[1].toFloat().roundToInt()
                    parts.removeAt(0)
                }
            }
            if (parts.size !in MIN_STOPS..MAX_STOPS) return null
            val raw = parts.map { STOP.matchEntire(it) ?: return null }
            val stops = raw.mapIndexed { index, match ->
                val color = SvagaStyleCss.parseHex(match.groupValues[1])?.let(SvagaStyleCss::hex) ?: return null
                val position = match.groupValues[2].toFloatOrNull()
                    ?: (index * 100f / (raw.size - 1))
                Stop(color, position.coerceIn(0f, 100f))
            }
            return SvagaGradientSpec(radial = radial, angle = ((angle % 360) + 360) % 360, stops = stops)
        }
    }
}
