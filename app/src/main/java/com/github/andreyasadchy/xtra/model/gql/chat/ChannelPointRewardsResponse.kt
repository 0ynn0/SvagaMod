package com.github.andreyasadchy.xtra.model.gql.chat

import com.github.andreyasadchy.xtra.model.gql.Error
import com.github.andreyasadchy.xtra.model.ui.ChannelPointRewardCatalog
import com.github.andreyasadchy.xtra.model.ui.ChannelPointRewardOption
import com.github.andreyasadchy.xtra.svagaplus.SvagaIsoTime
import kotlinx.serialization.Serializable

/** Narrow adaptation of thiscallnet/Xtra fbffe56's ChannelPointsContext model. */
@Serializable
class ChannelPointRewardsResponse(val errors: List<Error>? = null, val data: Data? = null) {
    @Serializable class Data(val community: Community? = null)
    @Serializable class Community(val channel: Channel? = null)
    @Serializable class Channel(val self: Self? = null, val communityPointsSettings: Settings? = null)
    @Serializable class Self(val communityPoints: Points? = null)
    /** `canRedeemRewardsForFree`: the broadcaster (and Twitch staff cases) spend nothing. */
    @Serializable class Points(val balance: Int? = null, val canRedeemRewardsForFree: Boolean? = null)
    @Serializable class Settings(val customRewards: List<Reward?>? = null, val automaticRewards: List<AutomaticReward?>? = null, val image: Image? = null, val name: String? = null)
    @Serializable class AutomaticReward(
        val id: String? = null,
        val type: String? = null,
        val cost: Int? = null,
        val defaultCost: Int? = null,
        val pricingType: String? = null,
        val isEnabled: Boolean? = null,
        val isInStock: Boolean? = null,
        val cooldownExpiresAt: String? = null,
        val backgroundColor: String? = null,
        val defaultBackgroundColor: String? = null,
        val image: Image? = null,
        val defaultImage: Image? = null,
    )
    @Serializable class Reward(
        val id: String? = null,
        val title: String? = null,
        val cost: Int? = null,
        val prompt: String? = null,
        val pricingType: String? = null,
        val isUserInputRequired: Boolean? = null,
        val isEnabled: Boolean? = null,
        val isPaused: Boolean? = null,
        val isInStock: Boolean? = null,
        val isSubOnly: Boolean? = null,
        val cooldownExpiresAt: String? = null,
        val backgroundColor: String? = null,
        val image: Image? = null,
        val defaultImage: Image? = null,
    )
    @Serializable class Image(val url: String? = null, val url2x: String? = null, val url4x: String? = null)

    /** Only "Highlight my message": it has its own mutation (SendHighlightedChatMessage). */
    private fun automaticOptions(rewards: List<AutomaticReward?>?, now: Long): List<ChannelPointRewardOption> =
        rewards.orEmpty().filterNotNull().mapNotNull { reward ->
            if (reward.type != ChannelPointRewardOption.AUTO_HIGHLIGHT) return@mapNotNull null
            if (reward.isEnabled != true) return@mapNotNull null
            if (!reward.pricingType.isNullOrBlank() && !reward.pricingType.equals("POINTS", true)) return@mapNotNull null
            val id = reward.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cost = (reward.cost ?: reward.defaultCost)?.takeIf { it > 0 } ?: return@mapNotNull null
            val cooldownUntil = reward.cooldownExpiresAt?.let(SvagaIsoTime::parseMillis)?.takeIf { it > now }
            val image = reward.image ?: reward.defaultImage
            ChannelPointRewardOption(
                id = id,
                title = "",
                cost = cost,
                prompt = null,
                requiresInput = true,
                available = reward.isInStock != false && cooldownUntil == null,
                imageUrl = image?.let { it.url4x ?: it.url2x ?: it.url },
                backgroundColor = reward.backgroundColor ?: reward.defaultBackgroundColor,
                outOfStock = reward.isInStock == false,
                cooldownUntil = cooldownUntil,
                automaticType = reward.type,
            )
        }

    /** Needs no sign-in, unlike [catalog]. */
    fun chatInfo(): com.github.andreyasadchy.xtra.model.chat.ChannelRewardChatInfo? {
        val settings = data?.community?.channel?.communityPointsSettings ?: return null
        val entries = settings.customRewards.orEmpty().filterNotNull().mapNotNull { reward ->
            val id = reward.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val image = reward.image ?: reward.defaultImage
            id to com.github.andreyasadchy.xtra.model.chat.ChannelRewardChatInfo.Entry(
                title = reward.title,
                cost = reward.cost,
                url1x = image?.url,
                url2x = image?.url2x,
                url4x = image?.url4x,
                backgroundColor = reward.backgroundColor,
            )
        }.toMap()
        val highlight = settings.automaticRewards.orEmpty().filterNotNull()
            .firstOrNull { it.type == ChannelPointRewardOption.AUTO_HIGHLIGHT }
        return com.github.andreyasadchy.xtra.model.chat.ChannelRewardChatInfo(
            entries,
            settings.image?.let { it.url2x ?: it.url4x ?: it.url },
            highlightCost = highlight?.let { it.cost ?: it.defaultCost },
        )
    }

    fun catalog(): ChannelPointRewardCatalog? {
        if (!errors.isNullOrEmpty()) return null
        val channel = data?.community?.channel ?: return null
        val points = channel.self?.communityPoints ?: return null
        val free = points.canRedeemRewardsForFree == true
        val balance = if (free) Int.MAX_VALUE else points.balance?.takeIf { it >= 0 } ?: return null
        val rewards = channel.communityPointsSettings?.customRewards ?: return null
        val now = System.currentTimeMillis()
        val custom = rewards.mapNotNull { reward ->
            reward ?: return@mapNotNull null
            // Twitch lists rewards the streamer switched off too; viewers never see those.
            if (reward.isEnabled == false) return@mapNotNull null
            val id = reward.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = reward.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cost = reward.cost?.takeIf { it > 0 } ?: return@mapNotNull null
            if (!reward.pricingType.isNullOrBlank() && !reward.pricingType.equals("POINTS", true)) return@mapNotNull null
            val cooldownUntil = reward.cooldownExpiresAt?.let(SvagaIsoTime::parseMillis)?.takeIf { it > now }
            ChannelPointRewardOption(
                id, title, cost, reward.prompt, reward.isUserInputRequired == true,
                // Missing availability/input fields cannot authorize spending.
                reward.isEnabled == true && reward.isPaused == false && reward.isInStock == true && reward.isUserInputRequired != null &&
                    cooldownUntil == null,
                imageUrl = (reward.image ?: reward.defaultImage)?.let { it.url4x ?: it.url2x ?: it.url },
                backgroundColor = reward.backgroundColor,
                paused = reward.isPaused == true,
                outOfStock = reward.isInStock == false,
                cooldownUntil = cooldownUntil,
                subOnly = reward.isSubOnly == true,
            )
        }.groupBy { it.id }.values.map { duplicates ->
            if (duplicates.size == 1) duplicates.single() else duplicates.first().copy(available = false)
        }
        val all = (custom + automaticOptions(channel.communityPointsSettings.automaticRewards, now))
            .sortedWith(compareBy<ChannelPointRewardOption> { it.cost }.thenBy { it.title })
        return ChannelPointRewardCatalog(
            balance, all, freeRedemptions = free,
            pointsIconUrl = channel.communityPointsSettings.image?.let { it.url4x ?: it.url2x ?: it.url },
        )
    }
}

@Serializable
class ChannelPointRewardRedemptionResponse(val errors: List<Error>? = null, val data: Data? = null) {
    @Serializable class Data(val redeemCommunityPointsCustomReward: Payload? = null, val sendHighlightedChatMessage: Payload? = null)
    @Serializable class Payload(val error: RedemptionError?)
    @Serializable class RedemptionError(val code: String? = null)

    // A present error object with no code is still an error, never success.
    fun outcome(): Outcome {
        val payload = data?.redeemCommunityPointsCustomReward ?: data?.sendHighlightedChatMessage
        return when {
            // A retry of a message Twitch already took: it went through once.
            payload?.error?.code == ALREADY_COMMITTED -> Outcome.SUCCESS
            payload?.error != null -> Outcome.REJECTED
            // Twitch refuses an unverified client before running the mutation, so nothing was spent.
            errors?.any { it.message == FAILED_INTEGRITY } == true -> Outcome.REJECTED
            // An unknown persisted query is refused before anything runs.
            errors?.any { it.message == "PersistedQueryNotFound" } == true -> Outcome.REJECTED
            !errors.isNullOrEmpty() -> Outcome.UNKNOWN
            payload == null -> Outcome.UNKNOWN
            else -> Outcome.SUCCESS
        }
    }

    fun detail(): String? {
        val payload = data?.redeemCommunityPointsCustomReward ?: data?.sendHighlightedChatMessage
        return payload?.error?.code ?: errors?.firstOrNull()?.message
    }

    enum class Outcome { SUCCESS, REJECTED, UNKNOWN }

    companion object {
        /** Twitch refused the request before running the mutation. */
        fun refused(code: String) = ChannelPointRewardRedemptionResponse(data = Data(Payload(RedemptionError(code))))
        private const val ALREADY_COMMITTED = "TRANSACTION_ALREADY_COMMITTED"
        /** GraphQL error of a client without a valid Client-Integrity token. */
        const val FAILED_INTEGRITY = "failed integrity check"
    }
}
