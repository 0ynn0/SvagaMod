package com.github.andreyasadchy.xtra.ui.following.streams

import android.content.Context
import androidx.core.content.edit
import com.github.andreyasadchy.xtra.util.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ported from Frosty's pinned channels (tommyxchow/frosty, AGPL-3.0). */
object PinnedChannels {
    private const val PREF = "pinned_channel_ids"
    private val state = MutableStateFlow<Set<String>>(emptySet())
    @Volatile
    private var loaded = false

    fun ids(context: Context): StateFlow<Set<String>> {
        if (!loaded) {
            loaded = true
            state.value = context.prefs().getStringSet(PREF, emptySet()).orEmpty().toSet()
        }
        return state.asStateFlow()
    }

    fun isPinned(context: Context, channelId: String?) = channelId != null && channelId in ids(context).value

    fun toggle(context: Context, channelId: String) {
        val current = ids(context).value
        val next = if (channelId in current) current - channelId else current + channelId
        context.prefs().edit { putStringSet(PREF, next) }
        state.value = next
    }
}
