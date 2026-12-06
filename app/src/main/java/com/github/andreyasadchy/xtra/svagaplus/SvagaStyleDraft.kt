package com.github.andreyasadchy.xtra.svagaplus

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class SvagaStyleDraft(
    val mode: Mode = Mode.NONE,
    val color: String = DEFAULT_COLOR,
    val gradient: SvagaGradientSpec = SvagaGradientSpec(),
    /** A saved gradient the editor cannot represent (conic, rgba...): kept verbatim until edited. */
    val rawGradient: String? = null,
    val presetId: Int? = null,
    val fontPresetId: Int? = null,
    val effects: SvagaNameEffects? = null,
) {
    enum class Mode { NONE, COLOR, GRADIENT, PRESET }

    val gradientCss: String get() = rawGradient ?: gradient.toCss()

    /** Effects that will actually be saved: none with a preset (the server rejects them). */
    val savedEffects: SvagaNameEffects? get() = if (mode == Mode.PRESET) null else effects?.takeUnless { it.isEmpty }

    fun css(presetCss: String?): String = SvagaStyleCss.build(
        color = color.takeIf { mode == Mode.COLOR },
        gradient = gradientCss.takeIf { mode == Mode.GRADIENT },
        presetCss = presetCss.takeIf { mode == Mode.PRESET },
        effects = savedEffects,
    )

    /** The website's body: one colour field, plus font and effects always sent. */
    fun toRequestJson(): JsonObject = buildJsonObject {
        when (mode) {
            Mode.NONE -> put("clear_color", true)
            Mode.COLOR -> put("name_color", color.lowercase())
            Mode.GRADIENT -> put("name_gradient", gradientCss)
            Mode.PRESET -> presetId?.let { put("preset_id", it) } ?: put("clear_color", true)
        }
        put("font_preset_id", fontPresetId?.let { JsonPrimitive(it) } ?: JsonNull)
        put("name_effects", effectsJson(savedEffects))
    }

    /** What the channel will hold after a successful save; the PUT does not echo colours. */
    fun toSavedStyle(serverCss: String?): SvagaSavedStyle = SvagaSavedStyle(
        nameColor = color.takeIf { mode == Mode.COLOR },
        nameGradient = gradientCss.takeIf { mode == Mode.GRADIENT },
        presetId = presetId.takeIf { mode == Mode.PRESET },
        fontPresetId = fontPresetId,
        effects = savedEffects,
        nameCss = serverCss,
        styleSource = if (mode == Mode.PRESET) "official_preset" else "custom",
    )

    companion object {
        const val DEFAULT_COLOR = "#9146ff"
        const val DEFAULT_STROKE_COLOR = "#111111"
        const val DEFAULT_STROKE_WIDTH = 1f
        const val MAX_STROKE_WIDTH = 2f
        const val DEFAULT_GLOW_COLOR = "#9146ff"
        const val DEFAULT_GLOW_BLUR = 6f
        const val MAX_GLOW_BLUR = 6f

        fun from(saved: SvagaSavedStyle?): SvagaStyleDraft {
            if (saved == null) return SvagaStyleDraft()
            val base = SvagaStyleDraft(fontPresetId = saved.fontPresetId, effects = saved.effects)
            return when {
                saved.presetId != null -> base.copy(mode = Mode.PRESET, presetId = saved.presetId)
                saved.nameGradient != null -> {
                    val spec = SvagaGradientSpec.parse(saved.nameGradient)
                    if (spec != null) base.copy(mode = Mode.GRADIENT, gradient = spec)
                    else base.copy(mode = Mode.GRADIENT, rawGradient = saved.nameGradient)
                }
                SvagaStyleCss.isHexColor(saved.nameColor) -> base.copy(mode = Mode.COLOR, color = saved.nameColor!!.lowercase())
                else -> base
            }
        }

        fun effectsJson(effects: SvagaNameEffects?): JsonElement {
            if (effects == null || effects.isEmpty) return JsonNull
            return buildJsonObject {
                if (effects.hasStroke) {
                    put("stroke_color", effects.strokeColor)
                    put("stroke_width", effects.strokeWidth)
                }
                if (effects.hasGlow) {
                    put("glow_color", effects.glowColor)
                    put("glow_blur", effects.glowBlur)
                }
            }
        }
    }
}
