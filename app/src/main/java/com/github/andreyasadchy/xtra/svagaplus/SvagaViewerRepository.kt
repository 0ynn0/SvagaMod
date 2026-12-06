package com.github.andreyasadchy.xtra.svagaplus

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

data class SvagaHubState(
    val loading: Boolean = false,
    val loadedAt: Long = 0L,
    /** A whole-hub problem (no network, session expired); per-section errors are toasts. */
    val error: String? = null,
    val channels: List<SvagaViewerChannel> = emptyList(),
    val presets: List<SvagaColorPreset> = emptyList(),
    val fonts: List<SvagaFontPresetInfo> = emptyList(),
    val slots: List<SvagaColorSlot> = emptyList(),
    val collection: SvagaCollection? = null,
    val subscriptions: List<SvagaSubscription> = emptyList(),
    val credits: List<SvagaCredit> = emptyList(),
) {
    val presetsById: Map<Int, SvagaColorPreset> get() = presets.associateBy { it.id }
}

@Singleton
class SvagaViewerRepository @Inject constructor(
    private val api: SvagaViewerApi,
    private val auth: SvagaAuthManager,
    private val fontManager: SvagaFontManager,
) {
    private val _state = MutableStateFlow(SvagaHubState())
    val state: StateFlow<SvagaHubState> = _state.asStateFlow()

    private val refreshLock = Mutex()
    private var loadedFor: String? = null

    private val token: String? get() = auth.currentToken

    /** [force] skips the "loaded less than a minute ago" shortcut. */
    suspend fun refresh(force: Boolean = false) = refreshLock.withLock {
        val current = _state.value
        val owner = auth.account.value?.let { it.twitchLogin + "@" + it.token.hashCode() }
        if (owner != loadedFor) _state.value = SvagaHubState()
        if (!force && owner == loadedFor && current.loadedAt > System.currentTimeMillis() - FRESH_MS && current.error == null) {
            return@withLock
        }
        _state.update { it.copy(loading = true, error = null) }
        val t = token
        coroutineScope {
            val presets = async { api.presets() }
            val fonts = async { api.fontPresets() }
            val channels = async { api.channels(t) }
            val slots = async { api.slots(t) }
            val collection = async { api.collection(t) }
            val subscriptions = async { api.subscriptions(t) }
            val credits = async { api.credits(t) }

            val results = listOf(presets, fonts, channels, slots, collection, subscriptions, credits).map { it.await() }
            if (results.any { it is SvagaResult.Rejected }) {
                auth.refreshAccount()
            }
            fonts.await().valueOrNull()?.let { list ->
                fontManager.registerPresets(list.associate { it.id.toString() to it.toRenderPreset() })
            }
            val anyLoaded = results.any { it is SvagaResult.Ok }
            _state.update { old ->
                old.copy(
                    loading = false,
                    loadedAt = if (anyLoaded) System.currentTimeMillis() else old.loadedAt,
                    error = when {
                        results.any { it is SvagaResult.Rejected } -> ERROR_SESSION
                        !anyLoaded -> ERROR_NETWORK
                        else -> null
                    },
                    presets = presets.await().valueOrNull() ?: old.presets,
                    fonts = fonts.await().valueOrNull() ?: old.fonts,
                    channels = channels.await().valueOrNull() ?: old.channels,
                    slots = slots.await().valueOrNull() ?: old.slots,
                    collection = collection.await().valueOrNull() ?: old.collection,
                    subscriptions = subscriptions.await().valueOrNull() ?: old.subscriptions,
                    credits = credits.await().valueOrNull() ?: old.credits,
                )
            }
        }
        loadedFor = owner
    }

    suspend fun saveStyle(channel: String, draft: SvagaStyleDraft): SvagaResult<SvagaSavedStyle> {
        val result = api.saveStyle(token, channel, draft.toRequestJson())
        if (result is SvagaResult.Ok) {
            val saved = draft.toSavedStyle(result.value?.nameCss)
            updateChannel(channel) { it.copy(current = saved) }
            return SvagaResult.Ok(saved)
        }
        handleRejected(result)
        @Suppress("UNCHECKED_CAST")
        return result as SvagaResult<SvagaSavedStyle>
    }

    suspend fun resetStyle(channel: String): SvagaResult<Unit> {
        val result = api.resetStyle(token, channel)
        if (result is SvagaResult.Ok) updateChannel(channel) { it.copy(current = null) }
        handleRejected(result)
        return result
    }

    suspend fun saveSlot(index: Int, kind: String, value: String, effects: SvagaNameEffects?): SvagaResult<Unit> {
        val result = api.saveSlot(token, index, kind, value, effects)
        if (result is SvagaResult.Ok) {
            _state.update { s ->
                s.copy(slots = s.slots.map { if (it.index == index) SvagaColorSlot(index, it.label, kind, value, effects) else it })
            }
        }
        handleRejected(result)
        return result
    }

    suspend fun deleteSlot(index: Int): SvagaResult<Unit> {
        val result = api.deleteSlot(token, index)
        if (result is SvagaResult.Ok) {
            _state.update { s -> s.copy(slots = s.slots.map { if (it.index == index) SvagaColorSlot(index, null, null, null, null) else it }) }
        }
        handleRejected(result)
        return result
    }

    suspend fun selectCollectible(badgeId: String?): SvagaResult<SvagaCollection> {
        val result = api.selectCollectible(token, badgeId)
        result.valueOrNull()?.let { collection -> _state.update { it.copy(collection = collection) } }
        handleRejected(result)
        return result
    }

    fun clear() {
        loadedFor = null
        _state.value = SvagaHubState()
    }

    private fun updateChannel(channel: String, change: (SvagaViewerChannel) -> SvagaViewerChannel) {
        _state.update { s -> s.copy(channels = s.channels.map { if (it.channelName == channel) change(it) else it }) }
    }

    private suspend fun handleRejected(result: SvagaResult<*>) {
        if (result is SvagaResult.Rejected) {
            auth.refreshAccount()
            _state.update { it.copy(error = ERROR_SESSION) }
        }
    }

    companion object {
        const val ERROR_SESSION = "session"
        const val ERROR_NETWORK = "network"
        private const val FRESH_MS = 60_000L
    }
}
