package com.github.andreyasadchy.xtra.ui.chat

import com.github.andreyasadchy.xtra.model.chat.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatHistoryMergeTest {

    private fun chat(id: String, time: Long, login: String = "viewer") =
        ChatMessage(id = id, userLogin = login, message = id, timestamp = time)

    private fun cleared(time: Long, login: String?, text: String = "deleted") =
        ChatMessage(userLogin = login, systemMsg = text, timestamp = time)

    private fun replyTo(parent: ChatMessage) = ChatMessage(isReply = true, replyParent = parent)

    @Test
    fun `a deletion shown live is not added again after a reconnect`() {
        val message = chat("a", 100)
        val shown = listOf(message, cleared(150, "viewer", "Viewer(viewer): hi"))
        val history = listOf(message, cleared(150, "viewer", "viewer: hi"))

        assertEquals(emptyList<ChatMessage>(), ChatHistoryMerge.missed(history, shown, since = 100))
    }

    @Test
    fun `a ban shown live is not added again after a reconnect`() {
        val shown = listOf(chat("a", 100), cleared(150, "troll", "troll was banned"))
        val history = listOf(chat("a", 100), cleared(150, "troll", "troll was banned"))

        assertEquals(emptyList<ChatMessage>(), ChatHistoryMerge.missed(history, shown, since = 100))
    }

    @Test
    fun `a deletion made while away is added`() {
        val shown = listOf(chat("a", 100))
        val missedDeletion = cleared(150, "viewer")
        val history = listOf(chat("a", 100), missedDeletion)

        assertEquals(listOf(missedDeletion), ChatHistoryMerge.missed(history, shown, since = 100))
    }

    @Test
    fun `a moderation of another user at the same time still counts`() {
        val shown = listOf(chat("a", 100), cleared(150, "troll"))
        val other = cleared(150, "spammer")

        assertEquals(listOf(other), ChatHistoryMerge.missed(listOf(cleared(150, "troll"), other), shown, since = 100))
    }

    @Test
    fun `lines the new connection delivered while history loaded are not added twice`() {
        val gap = chat("b", 200)
        val deliveredLive = chat("c", 300)
        val shown = listOf(chat("a", 100), deliveredLive)

        assertEquals(listOf(gap), ChatHistoryMerge.missed(listOf(chat("a", 100), gap, chat("c", 300)), shown, since = 100))
    }

    @Test
    fun `replies are matched by the message they belong to`() {
        val parent = chat("b", 200)
        val shown = listOf(chat("a", 100), replyTo(parent), parent)

        assertEquals(emptyList<ChatMessage>(), ChatHistoryMerge.missed(listOf(replyTo(chat("b", 200)), chat("b", 200)), shown, since = 100))
    }

    @Test
    fun `nothing older than the reconnect point comes back`() {
        val shown = listOf(chat("z", 500))
        assertEquals(emptyList<ChatMessage>(), ChatHistoryMerge.missed(listOf(chat("a", 100), cleared(120, "x")), shown, since = 500))
    }

    @Test
    fun `history drops what the socket delivered before it arrived`() {
        val joined = ChatMessage(systemMsg = "Joined channel")
        val live = chat("c", 300)
        val liveDeletion = cleared(310, "viewer")
        val shown = listOf(joined, live, liveDeletion)
        val history = listOf(chat("a", 100), chat("b", 200), chat("c", 300), cleared(310, "viewer"))

        assertEquals(listOf("a", "b"), ChatHistoryMerge.older(history, shown).map { it.id })
    }

    @Test
    fun `history lines without a server time are kept`() {
        val notice = ChatMessage(systemMsg = "Notice")

        assertEquals(listOf(notice), ChatHistoryMerge.older(listOf(notice), listOf(ChatMessage(systemMsg = "Notice"))))
    }

    @Test
    fun `newest time counts only chat messages`() {
        assertEquals(200L, ChatHistoryMerge.newestTime(listOf(chat("a", 100), chat("b", 200), cleared(900, "x"))))
        assertEquals(0L, ChatHistoryMerge.newestTime(listOf(cleared(900, "x"))))
    }

    @Test
    fun `local notices have no key`() {
        assertNull(ChatHistoryMerge.key(ChatMessage(systemMsg = "Joined channel")))
    }
}
