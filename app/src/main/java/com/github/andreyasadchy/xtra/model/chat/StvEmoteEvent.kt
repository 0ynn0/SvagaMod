package com.github.andreyasadchy.xtra.model.chat

class StvEmoteEvent(
    val kind: Kind,
    val before: String,
    val emote: Emote,
    val after: String,
) {
    enum class Kind { ADDED, REMOVED, RENAMED }
}
