package com.github.andreyasadchy.xtra.model.chat

/** IRC and EventSub give only the id; PubSub or [ChannelRewardChatInfo] fill in the rest. */
class ChannelPointReward(
    val id: String? = null,
    var title: String? = null,
    var cost: Int? = null,
    var url1x: String? = null,
    var url2x: String? = null,
    var url4x: String? = null,
    /** `#RRGGBB`. */
    var backgroundColor: String? = null,
    var pointsIconUrl: String? = null,
)
