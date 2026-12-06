package com.github.andreyasadchy.xtra.ui.chat

import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerProfile

class ChatSelfInfo(
    val login: String,
    val displayName: String,
    /** `#RRGGBB`; null when Twitch sent none. */
    val color: String?,
    val twitchBadges: List<Badge>,
    val svagaProfile: SvagaViewerProfile?,
    /** False until the chat's USERSTATE arrived (Twitch badges and colour unknown yet). */
    val knowsChatState: Boolean,
) {
    class Badge(val url: String?, val title: String)
}
