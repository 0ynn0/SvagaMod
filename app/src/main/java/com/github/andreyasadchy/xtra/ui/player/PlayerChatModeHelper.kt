package com.github.andreyasadchy.xtra.ui.player

object PlayerChatModeHelper {
    fun shouldShowSidebarChat(isChatOpen: Boolean, isFloatingChatEnabled: Boolean): Boolean {
        return isChatOpen && !isFloatingChatEnabled
    }

    /** A chat larger than the safe area [start, end] keeps its start edge visible. */
    fun clampToSafeArea(position: Float, size: Int, start: Int, end: Int): Float =
        position.coerceIn(start.toFloat(), (end - size).coerceAtLeast(start).toFloat())
}
