package com.github.andreyasadchy.xtra.svagaplus

/** Colours are `#rrggbb`. */
data class SvagaNameEffects(
    val strokeColor: String? = null,
    val strokeWidth: Float? = null,
    val glowColor: String? = null,
    val glowBlur: Float? = null,
) {
    val hasStroke: Boolean get() = strokeColor != null && (strokeWidth ?: 0f) > 0f
    val hasGlow: Boolean get() = glowColor != null && (glowBlur ?: 0f) > 0f
    val isEmpty: Boolean get() = !hasStroke && !hasGlow
}

/** A saved per-channel style as the server returns it in `current_color`. */
data class SvagaSavedStyle(
    val nameColor: String? = null,
    val nameGradient: String? = null,
    val presetId: Int? = null,
    val fontPresetId: Int? = null,
    val effects: SvagaNameEffects? = null,
    val nameCss: String? = null,
    val styleSource: String? = null,
)

/** One unlock gate: unlocked now, or needing [requiredMonths] of subscription, or closed by the streamer. */
data class SvagaUnlock(
    val unlocked: Boolean,
    val requiredMonths: Int? = null,
    val closed: Boolean = false,
)

data class SvagaStyleUnlocks(
    val months: Int = 0,
    val isOwner: Boolean = false,
    val categories: Map<String, SvagaUnlock> = emptyMap(),
    val colorPresets: Map<Int, SvagaUnlock> = emptyMap(),
    val fontPresets: Map<Int, SvagaUnlock> = emptyMap(),
) {
    fun category(name: String): SvagaUnlock = categories[name] ?: SvagaUnlock(unlocked = true)
    fun colorPreset(id: Int): SvagaUnlock = colorPresets[id] ?: category(CATEGORY_PRESET)
    fun fontPreset(id: Int): SvagaUnlock = fontPresets[id] ?: category(CATEGORY_FONT)

    companion object {
        const val CATEGORY_PRESET = "official_preset"
        const val CATEGORY_COLOR = "color"
        const val CATEGORY_GRADIENT = "gradient"
        const val CATEGORY_FONT = "font"
        const val CATEGORY_STROKE = "stroke"
        const val CATEGORY_GLOW = "glow"
    }
}

/** A channel the viewer may style (an active Svaga+ subscription). */
data class SvagaViewerChannel(
    val channelName: String,
    val viewerColorsEnabled: Boolean,
    val current: SvagaSavedStyle?,
    val avatarUrl: String?,
    val unlocks: SvagaStyleUnlocks,
)

data class SvagaColorPreset(
    val id: Int,
    val name: String,
    val cssValue: String,
    val sortOrder: Int = 0,
)

data class SvagaFontPresetInfo(
    val id: Int,
    val name: String,
    val fontFamily: String?,
    val source: String?,
    val googleFontsUrl: String?,
    val cdnPath: String?,
    val isPixelFont: Boolean,
    val sizeAdjustPercent: Float?,
    val sortOrder: Int = 0,
) {
    /** The registry entry chat rendering uses, keyed like snapshot font ids. */
    fun toRenderPreset(): SvagaFontPreset = SvagaFontPreset(
        id = id.toString(),
        source = source,
        googleFontsUrl = googleFontsUrl,
        cdnPath = cdnPath,
        fontFamily = fontFamily,
        sizeAdjustPercent = sizeAdjustPercent,
        isPixelFont = isPixelFont,
    )
}

/** One of the ten saved colours/gradients; global for the viewer, not per channel. */
data class SvagaColorSlot(
    val index: Int,
    val label: String?,
    val kind: String?,
    val value: String?,
    val effects: SvagaNameEffects?,
) {
    val isEmpty: Boolean get() = kind == null || value.isNullOrBlank()

    companion object {
        const val KIND_COLOR = "color"
        const val KIND_GRADIENT = "gradient"
        const val COUNT = 10
    }
}

data class SvagaCollectible(
    val id: String,
    val name: String,
    val description: String?,
    val imageUrl: String?,
    val rarity: String?,
    val isAnimated: Boolean,
    val grantedAt: String?,
)

data class SvagaCollection(
    val selectedId: String?,
    val badges: List<SvagaCollectible>,
)

data class SvagaUnseenGrant(
    val grantId: String,
    val grantedAt: String?,
    val badge: SvagaCollectible,
)

data class SvagaBadgeTier(
    val monthsRequired: Int,
    val badgeUrl: String?,
    val description: String?,
)

data class SvagaSubscription(
    val id: String?,
    val channelName: String,
    val channelAvatar: String?,
    val streak: Int,
    val totalMonths: Int,
    val firstDate: String?,
    val nextPaymentDate: String?,
    val type: String?,
    val isActive: Boolean,
    val isBanned: Boolean,
    val currentBadgeUrl: String?,
    val currentBadgeTierMonths: Int?,
    val viewerColorsEnabled: Boolean,
    val tiers: List<SvagaBadgeTier>,
)

data class SvagaCredit(
    val id: String?,
    val subscriptionId: String?,
    val scheduledAt: String?,
    val months: Int,
    val channelName: String?,
)

/** Outcome of a viewer API call; [Rejected] means the stored token is dead (401/422). */
sealed class SvagaResult<out T> {
    data class Ok<T>(val value: T) : SvagaResult<T>()
    data class Failed(
        val status: Int,
        val message: String?,
        val code: String? = null,
        val locked: List<String> = emptyList(),
    ) : SvagaResult<Nothing>()
    data object Rejected : SvagaResult<Nothing>()
    data object NoAccount : SvagaResult<Nothing>()

    fun valueOrNull(): T? = (this as? Ok<T>)?.value
}
