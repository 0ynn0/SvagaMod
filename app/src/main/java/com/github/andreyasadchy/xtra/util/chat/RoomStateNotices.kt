package com.github.andreyasadchy.xtra.util.chat

import android.content.Context
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.model.chat.RoomState
import com.github.andreyasadchy.xtra.util.TwitchApiHelper

/**
 * A ROOMSTATE after joining carries only the tags that changed, so [merge] keeps the full state.
 * The state on joining is not announced.
 */
object RoomStateNotices {

    fun merge(previous: RoomState?, update: RoomState): RoomState = RoomState(
        emote = update.emote ?: previous?.emote,
        followers = update.followers ?: previous?.followers,
        unique = update.unique ?: previous?.unique,
        slow = update.slow ?: previous?.slow,
        subs = update.subs ?: previous?.subs,
    )

    fun changes(context: Context, previous: RoomState?, update: RoomState): List<String> {
        if (previous == null) return emptyList()
        val out = mutableListOf<String>()
        fun on(mode: String) = context.getString(R.string.chat_mode_on, mode)
        fun off(mode: String) = context.getString(R.string.chat_mode_off, mode)
        fun flag(new: String?, old: String?, name: Int) {
            if (new == null || new == old) return
            val mode = context.getString(name)
            out += if (new == "1") on(mode) else off(mode)
        }
        flag(update.subs, previous.subs, R.string.chat_mode_subs)
        flag(update.emote, previous.emote, R.string.chat_mode_emote)
        flag(update.unique, previous.unique, R.string.chat_mode_unique)
        update.followers?.takeIf { it != previous.followers }?.let { value ->
            val minutes = value.toIntOrNull() ?: return@let
            val mode = context.getString(R.string.chat_mode_followers)
            out += when {
                minutes < 0 -> off(mode)
                minutes == 0 -> on(mode)
                else -> on(context.getString(R.string.chat_mode_followers_for, TwitchApiHelper.getDurationFromSeconds(context, (minutes * 60L).toString()) ?: value))
            }
        }
        update.slow?.takeIf { it != previous.slow }?.let { value ->
            val seconds = value.toIntOrNull() ?: return@let
            val mode = context.getString(R.string.chat_mode_slow)
            out += if (seconds <= 0) off(mode)
            else on(context.getString(R.string.chat_mode_slow_for, TwitchApiHelper.getDurationFromSeconds(context, seconds.toString()) ?: value))
        }
        return out
    }
}
