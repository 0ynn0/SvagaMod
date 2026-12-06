package com.github.andreyasadchy.xtra.ui.chat

import com.github.andreyasadchy.xtra.model.chat.ChatMessage

/** Filters recent-messages history against lines the chat already received live. */
object ChatHistoryMerge {

    /** Null for the app's own notices, which history never contains. */
    fun key(message: ChatMessage): String? {
        if (message.isReply) return message.replyParent?.id?.let { "reply:$it" }
        message.id?.let { return "id:$it" }
        if (message.systemMsg == null) return null
        // CLEARMSG and CLEARCHAT have no id.
        val time = message.timestamp ?: return null
        return "event:$time:${message.userLogin.orEmpty().lowercase()}"
    }

    fun newestTime(shown: List<ChatMessage>): Long =
        shown.mapNotNull { message -> message.timestamp.takeIf { message.id != null } }.maxOrNull() ?: 0L

    fun older(history: List<ChatMessage>, shown: List<ChatMessage>): List<ChatMessage> {
        val known = shown.mapNotNullTo(HashSet(), ::key)
        return history.filter { message -> key(message)?.let { it !in known } != false }
    }

    /** [since] must be read before the reconnect, [shown] after history arrives. */
    fun missed(history: List<ChatMessage>, shown: List<ChatMessage>, since: Long): List<ChatMessage> {
        val known = shown.mapNotNullTo(HashSet(), ::key)
        return history.filter { message ->
            val time = message.timestamp ?: message.replyParent?.timestamp
            time != null && time > since && key(message)?.let { it !in known } != false
        }
    }
}
