package com.github.andreyasadchy.xtra.svagaplus

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

object SvagaViewerParsers {

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.float(key: String): Float? = (this[key] as? JsonPrimitive)?.floatOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    /** `data` when the server wraps the payload, else the object itself. */
    fun unwrap(obj: JsonObject): JsonObject = obj.obj("data") ?: obj

    fun effects(element: JsonElement?): SvagaNameEffects? {
        val obj = element as? JsonObject ?: return null
        val effects = SvagaNameEffects(
            strokeColor = obj.str("stroke_color"),
            strokeWidth = obj.float("stroke_width"),
            glowColor = obj.str("glow_color"),
            glowBlur = obj.float("glow_blur"),
        )
        return effects.takeUnless { it.strokeColor == null && it.glowColor == null }
    }

    fun savedStyle(element: JsonElement?): SvagaSavedStyle? {
        val obj = element as? JsonObject ?: return null
        return SvagaSavedStyle(
            nameColor = obj.str("name_color"),
            nameGradient = obj.str("name_gradient"),
            presetId = obj.int("preset_id"),
            fontPresetId = obj.int("font_preset_id"),
            effects = effects(obj["name_effects"]),
            nameCss = obj.str("name_css"),
            styleSource = obj.str("style_source"),
        )
    }

    private fun unlock(element: JsonElement?): SvagaUnlock? {
        val obj = element as? JsonObject ?: return null
        val required = obj["required"] as? JsonPrimitive
        val closed = required?.contentOrNull == "closed"
        return SvagaUnlock(
            unlocked = obj.bool("unlocked") ?: true,
            requiredMonths = if (closed) null else required?.intOrNull,
            closed = closed,
        )
    }

    private fun unlockMap(obj: JsonObject?): Map<Int, SvagaUnlock> =
        obj?.entries?.mapNotNull { (k, v) -> k.toIntOrNull()?.let { id -> unlock(v)?.let { id to it } } }?.toMap().orEmpty()

    fun unlocks(element: JsonElement?): SvagaStyleUnlocks {
        val obj = element as? JsonObject ?: return SvagaStyleUnlocks()
        return SvagaStyleUnlocks(
            months = obj.int("months") ?: 0,
            isOwner = obj.bool("is_owner") == true,
            categories = obj.obj("categories")?.entries?.mapNotNull { (k, v) -> unlock(v)?.let { k to it } }?.toMap().orEmpty(),
            colorPresets = unlockMap(obj.obj("color_presets")),
            fontPresets = unlockMap(obj.obj("font_presets")),
        )
    }

    fun channels(body: JsonObject, resolve: (String?) -> String?): List<SvagaViewerChannel> =
        unwrap(body).arr("channels").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj.str("channel_name")?.lowercase() ?: return@mapNotNull null
            SvagaViewerChannel(
                channelName = name,
                viewerColorsEnabled = obj.bool("viewer_colors_enabled") ?: true,
                current = savedStyle(obj["current_color"]),
                avatarUrl = resolve(obj.str("avatar_url")),
                unlocks = unlocks(obj["style_unlocks"]),
            )
        }

    fun presets(body: JsonObject): List<SvagaColorPreset> =
        unwrap(body).arr("presets").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            if (obj.bool("is_active") == false) return@mapNotNull null
            SvagaColorPreset(
                id = obj.int("id") ?: return@mapNotNull null,
                name = obj.str("name") ?: "Пресет",
                cssValue = obj.str("css_value") ?: return@mapNotNull null,
                sortOrder = obj.int("sort_order") ?: 0,
            )
        }.sortedWith(compareBy({ it.sortOrder }, { it.id }))

    fun fontPresets(body: JsonObject, resolve: (String?) -> String?): List<SvagaFontPresetInfo> =
        unwrap(body).arr("font_presets").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            if (obj.bool("is_active") == false) return@mapNotNull null
            SvagaFontPresetInfo(
                id = obj.int("id") ?: return@mapNotNull null,
                name = obj.str("name") ?: obj.str("font_family") ?: "Шрифт",
                fontFamily = obj.str("font_family"),
                source = obj.str("source"),
                googleFontsUrl = obj.str("google_fonts_url"),
                cdnPath = obj.str("cdn_path")?.let { if (it.startsWith("/")) resolve(it) else it },
                isPixelFont = obj.bool("is_pixel_font") == true,
                sizeAdjustPercent = obj.float("size_adjust"),
                sortOrder = obj.int("sort_order") ?: 0,
            )
        }.sortedWith(compareBy({ it.sortOrder }, { it.id }))

    fun slots(body: JsonObject): List<SvagaColorSlot> {
        val parsed = unwrap(body).arr("slots").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val index = obj.int("slot_index")?.takeIf { it in 1..SvagaColorSlot.COUNT } ?: return@mapNotNull null
            SvagaColorSlot(
                index = index,
                label = obj.str("label"),
                kind = obj.str("kind"),
                value = obj.str("value"),
                effects = effects(obj["name_effects"]),
            )
        }.associateBy { it.index }
        return (1..SvagaColorSlot.COUNT).map { parsed[it] ?: SvagaColorSlot(it, null, null, null, null) }
    }

    fun collectible(obj: JsonObject, resolve: (String?) -> String?): SvagaCollectible? = SvagaCollectible(
        id = obj.str("id") ?: return null,
        name = obj.str("name") ?: "Бейдж",
        description = obj.str("description"),
        imageUrl = resolve(obj.str("image_url")),
        rarity = obj.str("rarity"),
        isAnimated = obj.bool("is_animated") == true,
        grantedAt = obj.str("granted_at"),
    )

    fun collection(body: JsonObject, resolve: (String?) -> String?): SvagaCollection {
        val data = unwrap(body)
        return SvagaCollection(
            selectedId = data.str("selected_badge_id"),
            badges = data.arr("badges").orEmpty().mapNotNull { (it as? JsonObject)?.let { o -> collectible(o, resolve) } },
        )
    }

    fun unseen(body: JsonObject, resolve: (String?) -> String?): List<SvagaUnseenGrant> =
        (body["data"] as? JsonArray).orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            SvagaUnseenGrant(
                grantId = obj.str("grant_id") ?: return@mapNotNull null,
                grantedAt = obj.str("granted_at"),
                badge = obj.obj("badge")?.let { collectible(it, resolve) } ?: return@mapNotNull null,
            )
        }

    fun subscriptions(body: JsonObject, resolve: (String?) -> String?): List<SvagaSubscription> =
        unwrap(body).arr("subscriptions").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            SvagaSubscription(
                id = obj.str("subscription_id"),
                channelName = obj.str("channel_name") ?: return@mapNotNull null,
                channelAvatar = resolve(obj.str("channel_avatar")),
                streak = obj.int("subscription_streak") ?: 0,
                totalMonths = obj.int("total_subscription_months") ?: 0,
                firstDate = obj.str("first_subscription_date"),
                nextPaymentDate = obj.str("next_payment_date"),
                type = obj.str("subscription_type"),
                isActive = obj.bool("is_active") == true,
                isBanned = obj.bool("is_banned") == true,
                currentBadgeUrl = resolve(obj.str("current_badge_url")),
                currentBadgeTierMonths = obj.int("current_badge_tier_months"),
                viewerColorsEnabled = obj.bool("viewer_colors_enabled") ?: true,
                tiers = obj.arr("badge_tiers").orEmpty().mapNotNull { t ->
                    val tier = t as? JsonObject ?: return@mapNotNull null
                    SvagaBadgeTier(
                        monthsRequired = tier.int("months_required") ?: return@mapNotNull null,
                        badgeUrl = resolve(tier.str("badge_url")),
                        description = tier.str("description"),
                    )
                }.sortedBy { it.monthsRequired },
            )
        }.sortedWith(compareByDescending<SvagaSubscription> { it.isActive && !it.isBanned }.thenByDescending { it.totalMonths })

    fun credits(body: JsonObject): List<SvagaCredit> =
        unwrap(body).arr("credits").orEmpty().mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            SvagaCredit(
                id = obj.str("id"),
                subscriptionId = obj.str("subscription_id"),
                scheduledAt = obj.str("scheduled_fire_at"),
                months = obj.int("months") ?: 0,
                channelName = obj.str("channel_name"),
            )
        }

    /** `message` or `error` (collectibles use `error`), plus `code` and locked parts. */
    fun failure(status: Int, body: JsonObject?): SvagaResult.Failed = SvagaResult.Failed(
        status = status,
        message = body?.str("message") ?: body?.str("error") ?: body?.str("msg"),
        code = body?.str("code"),
        locked = body?.arr("locked").orEmpty().mapNotNull { (it as? JsonObject)?.str("part") },
    )
}
