package com.github.andreyasadchy.xtra.ui.following.streams

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.filter
import com.github.andreyasadchy.xtra.model.ui.Stream
import com.github.andreyasadchy.xtra.repository.BookmarksRepository
import com.github.andreyasadchy.xtra.repository.GraphQLRepository
import com.github.andreyasadchy.xtra.repository.HelixRepository
import com.github.andreyasadchy.xtra.repository.LocalFollowChannelRepository
import com.github.andreyasadchy.xtra.repository.OfflineRepository
import com.github.andreyasadchy.xtra.repository.datasource.FollowedChannelsDataSource
import com.github.andreyasadchy.xtra.repository.datasource.FollowedStreamsDataSource
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.TwitchApiHelper
import com.github.andreyasadchy.xtra.util.prefs
import com.github.andreyasadchy.xtra.util.tokenPrefs
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/** Sections ported from Frosty's home (tommyxchow/frosty, AGPL-3.0). */
@HiltViewModel
class FollowedStreamsViewModel @Inject constructor(
    @param:ApplicationContext private val applicationContext: Context,
    private val localFollowsChannel: LocalFollowChannelRepository,
    private val graphQLRepository: GraphQLRepository,
    private val helixRepository: HelixRepository,
    private val offlineRepository: OfflineRepository,
    private val bookmarksRepository: BookmarksRepository,
) : ViewModel() {

    private val live = MutableStateFlow<List<Stream>>(emptyList())

    /** Epoch ms of the last full reload; 0 before the first load. */
    @Volatile
    var loadedAt = 0L
        private set

    val liveStreams: StateFlow<List<Stream>> = live.asStateFlow()

    val pinnedIds: StateFlow<Set<String>> = PinnedChannels.ids(applicationContext)

    val pinnedLive = combine(live, pinnedIds) { streams, ids -> streams.filter { it.channelId in ids } }

    private val pager = Pager(
        if (applicationContext.prefs().getString(C.COMPACT_STREAMS, "disabled") != "disabled") {
            PagingConfig(pageSize = 30, prefetchDistance = 10, initialLoadSize = 30)
        } else {
            PagingConfig(pageSize = 30, prefetchDistance = 3, initialLoadSize = 30)
        }
    ) {
        FollowedStreamsDataSource(
            userId = applicationContext.tokenPrefs().getString(C.USER_ID, null),
            localFollowsChannel = localFollowsChannel,
            gqlHeaders = TwitchApiHelper.getGQLHeaders(applicationContext, true),
            graphQLRepository = graphQLRepository,
            helixHeaders = TwitchApiHelper.getHelixHeaders(applicationContext),
            helixRepository = helixRepository,
            enableIntegrity = applicationContext.prefs().getBoolean(C.ENABLE_INTEGRITY, false),
            apiPref = (applicationContext.prefs().getString(C.API_PREFS_FOLLOWED_STREAMS, null) ?: C.DEFAULT_API_PREFS_FOLLOWED_STREAMS).split(',').mapNotNull {
                val split = it.split(':')
                val key = split[0]
                val enabled = split[1] != "0"
                if (enabled) key else null
            },
            networkLibrary = applicationContext.prefs().getString(C.NETWORK_LIBRARY, "OkHttp"),
            onPage = { first, streams ->
                live.value = if (first) streams else live.value + streams
                if (first) loadedAt = System.currentTimeMillis()
            },
        )
    }.flow.cachedIn(viewModelScope)

    val flow = combine(pager, pinnedIds) { data, ids -> data.filter { it.channelId !in ids } }

    val offlineFlow = combine(
        Pager(PagingConfig(pageSize = 20, prefetchDistance = 5, initialLoadSize = 20)) {
            FollowedChannelsDataSource(
                userId = applicationContext.tokenPrefs().getString(C.USER_ID, null),
                sort = "last_broadcast",
                order = "desc",
                localFollowsChannel = localFollowsChannel,
                offlineRepository = offlineRepository,
                bookmarksRepository = bookmarksRepository,
                gqlHeaders = TwitchApiHelper.getGQLHeaders(applicationContext, true),
                graphQLRepository = graphQLRepository,
                helixHeaders = TwitchApiHelper.getHelixHeaders(applicationContext),
                helixRepository = helixRepository,
                enableIntegrity = applicationContext.prefs().getBoolean(C.ENABLE_INTEGRITY, false),
                apiPref = (applicationContext.prefs().getString(C.API_PREFS_FOLLOWED_CHANNELS, null) ?: C.DEFAULT_API_PREFS_FOLLOWED_CHANNELS).split(',').mapNotNull {
                    val split = it.split(':')
                    val key = split[0]
                    val enabled = split[1] != "0"
                    if (enabled) key else null
                },
                networkLibrary = applicationContext.prefs().getString(C.NETWORK_LIBRARY, "OkHttp"),
            )
        }.flow.cachedIn(viewModelScope),
        live,
    ) { data, streams ->
        val liveIds = streams.mapNotNull { it.channelId }.toSet()
        data.filter { it.id !in liveIds }
    }

    fun togglePin(channelId: String) = PinnedChannels.toggle(applicationContext, channelId)

    val isLoggedIn: Boolean
        get() = !applicationContext.tokenPrefs().getString(C.USER_ID, null).isNullOrBlank()
}
