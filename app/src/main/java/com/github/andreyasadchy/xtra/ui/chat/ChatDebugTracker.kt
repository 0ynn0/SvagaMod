package com.github.andreyasadchy.xtra.ui.chat

import com.github.andreyasadchy.xtra.devtools.DebugSection
import com.github.andreyasadchy.xtra.model.chat.RoomState

/** Written from socket coroutines, read on the main thread. */
internal class ChatDebugTracker {

    class Link {
        @Volatile var connectedAt = 0L
        @Volatile var disconnectedAt = 0L
        @Volatile var connects = 0
        @Volatile var lastReason: String? = null

        fun connected() {
            connectedAt = System.currentTimeMillis()
            connects++
        }

        fun disconnected(reason: String?) {
            disconnectedAt = System.currentTimeMillis()
            lastReason = reason
        }

        fun describe(exists: Boolean): String = when {
            !exists && connects == 0 -> "не используется"
            connectedAt == 0L -> "подключается…"
            connectedAt >= disconnectedAt -> "подключён ${DebugSection.age(connectedAt)} (×$connects)"
            else -> "отключён ${DebugSection.age(disconnectedAt)}" + (lastReason?.let { ": $it" } ?: "")
        }
    }

    @Volatile var channelLogin: String? = null
    @Volatile var channelId: String? = null
    @Volatile var startedAt = 0L

    /** The last ROOMSTATE seen; the chat view resets [ChatViewModel.roomState] after reading it. */
    @Volatile var lastRoomState: RoomState? = null
    @Volatile var roomStateAt = 0L

    val read = Link()
    val write = Link()
    val pubSub = Link()

    fun start(channelId: String?, channelLogin: String) {
        this.channelId = channelId
        this.channelLogin = channelLogin
        startedAt = System.currentTimeMillis()
    }

    fun roomState(state: RoomState?): RoomState? {
        if (state != null) {
            lastRoomState = state
            roomStateAt = System.currentTimeMillis()
        }
        return state
    }

    companion object {
        fun describeRoomState(state: RoomState?): List<Pair<String, String>> {
            if (state == null) return listOf("ROOMSTATE" to "ещё не приходил")
            fun flag(value: String?) = when (value) {
                "1" -> "вкл (1)"
                "0" -> "выкл (0)"
                null -> "—"
                else -> value
            }
            val followers = when (val f = state.followers) {
                null -> "—"
                "-1" -> "выкл (-1)"
                "0" -> "любой фолловер (0)"
                else -> "фолловеры от $f мин"
            }
            val slow = when (val s = state.slow) {
                null -> "—"
                "0" -> "выкл (0)"
                else -> "$s с"
            }
            return listOf(
                "Только смайлы" to flag(state.emote),
                "Только фолловеры" to followers,
                "Без повторов (r9k)" to flag(state.unique),
                "Медленный режим" to slow,
                "Только подписчики" to flag(state.subs),
            )
        }
    }
}
