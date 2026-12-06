package com.github.andreyasadchy.xtra.model.chat

class ChatMessage(
    val id: String? = null,
    val userId: String? = null,
    val userLogin: String? = null,
    val userName: String? = null,
    val message: String? = null,
    val color: String? = null,
    val emotes: List<TwitchEmote>? = null,
    val badges: List<Badge>? = null,
    val isAction: Boolean = false,
    val isFirst: Boolean = false,
    val bits: Int? = null,
    val systemMsg: String? = null,
    val msgId: String? = null,
    val reward: ChannelPointReward? = null,
    val reply: Reply? = null,
    val isReply: Boolean = false,
    val replyParent: ChatMessage? = null,
    val timestamp: Long? = null,
    val fullMsg: String? = null,
    /** Announcement colour from IRC (`msg-param-color`: PRIMARY, BLUE, GREEN, ORANGE, PURPLE). */
    val noticeColor: String? = null,
    /** USERNOTICE `msg-param-*` and `source-msg-id` tags, for localizing the notice. */
    val noticeParams: Map<String, String>? = null,
    /** Shared chat: the channel this line was sent in, when it is not this channel. */
    val sourceChannelId: String? = null,
    var sourceChannelImage: String? = null,
    var sourceChannelName: String? = null,
    /** `RRGGBB`, no `#`. */
    var accentColor: String? = null,
    val stvEvent: StvEmoteEvent? = null,
    var translatedMessage: String? = null,
    var translationFailed: Boolean = false,
    var messageLanguage: String? = null,
    var isDeleted: Boolean = false,
)