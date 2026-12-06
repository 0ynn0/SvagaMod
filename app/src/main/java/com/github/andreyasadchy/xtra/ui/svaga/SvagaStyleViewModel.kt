package com.github.andreyasadchy.xtra.ui.svaga

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaColorSlot
import com.github.andreyasadchy.xtra.svagaplus.SvagaFontManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaHubState
import com.github.andreyasadchy.xtra.svagaplus.SvagaRepository
import com.github.andreyasadchy.xtra.svagaplus.SvagaResult
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleDraft
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleUnlocks
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerChannel
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SvagaStyleViewModel @Inject constructor(
    val repository: SvagaViewerRepository,
    val auth: SvagaAuthManager,
    val fontManager: SvagaFontManager,
    val chatRepository: SvagaRepository,
) : ViewModel() {

    private val _selected = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = _selected

    private val _drafts = MutableStateFlow<Map<String, SvagaStyleDraft>>(emptyMap())
    val drafts: StateFlow<Map<String, SvagaStyleDraft>> = _drafts

    val activeStop = MutableStateFlow(0)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun channel(state: SvagaHubState): SvagaViewerChannel? =
        state.channels.firstOrNull { it.channelName == _selected.value } ?: state.channels.firstOrNull()

    fun select(channelName: String) {
        _selected.value = channelName
        activeStop.value = 0
    }

    fun draft(channel: SvagaViewerChannel): SvagaStyleDraft =
        _drafts.value[channel.channelName] ?: SvagaStyleDraft.from(channel.current)

    fun isDirty(channel: SvagaViewerChannel): Boolean {
        val draft = _drafts.value[channel.channelName] ?: return false
        return draft != SvagaStyleDraft.from(channel.current)
    }

    fun edit(channel: SvagaViewerChannel, change: (SvagaStyleDraft) -> SvagaStyleDraft) {
        _drafts.update { it + (channel.channelName to change(draft(channel))) }
    }

    fun discard(channel: SvagaViewerChannel) {
        _drafts.update { it - channel.channelName }
        activeStop.value = 0
    }

    fun save(channel: SvagaViewerChannel) {
        if (_saving.value) return
        val draft = draft(channel)
        _saving.value = true
        viewModelScope.launch {
            when (val result = repository.saveStyle(channel.channelName, draft)) {
                is SvagaResult.Ok -> {
                    _drafts.update { it - channel.channelName }
                    _messages.tryEmit(SAVED)
                }
                else -> _messages.tryEmit(describe(result))
            }
            _saving.value = false
        }
    }

    fun clearSaved(channel: SvagaViewerChannel) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            when (val result = repository.resetStyle(channel.channelName)) {
                is SvagaResult.Ok -> {
                    _drafts.update { it - channel.channelName }
                    _messages.tryEmit(CLEARED)
                }
                else -> _messages.tryEmit(describe(result))
            }
            _saving.value = false
        }
    }

    fun saveSlot(index: Int, draft: SvagaStyleDraft) {
        val (kind, value) = when (draft.mode) {
            SvagaStyleDraft.Mode.COLOR -> SvagaColorSlot.KIND_COLOR to draft.color
            SvagaStyleDraft.Mode.GRADIENT -> SvagaColorSlot.KIND_GRADIENT to draft.gradientCss
            else -> {
                _messages.tryEmit(SLOT_NEEDS_COLOR)
                return
            }
        }
        viewModelScope.launch {
            val result = repository.saveSlot(index, kind, value, draft.savedEffects)
            _messages.tryEmit(if (result is SvagaResult.Ok) "Сохранено в слот $index" else describe(result))
        }
    }

    fun deleteSlot(index: Int) {
        viewModelScope.launch {
            val result = repository.deleteSlot(index)
            if (result !is SvagaResult.Ok) _messages.tryEmit(describe(result))
        }
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh(force = true) }
    }

    companion object {
        const val SAVED = "Стиль сохранён. В чате обновится в течение минуты"
        const val CLEARED = "Стиль сброшен: в чате снова цвет Twitch"
        const val SLOT_NEEDS_COLOR = "В слот можно сохранить цвет или градиент"

        private val PART_NAMES = mapOf(
            SvagaStyleUnlocks.CATEGORY_PRESET to "пресет",
            SvagaStyleUnlocks.CATEGORY_COLOR to "цвет",
            SvagaStyleUnlocks.CATEGORY_GRADIENT to "градиент",
            SvagaStyleUnlocks.CATEGORY_FONT to "шрифт",
            SvagaStyleUnlocks.CATEGORY_STROKE to "контур",
            SvagaStyleUnlocks.CATEGORY_GLOW to "свечение",
        )

        fun partName(part: String): String = PART_NAMES[part] ?: part

        fun describe(result: SvagaResult<*>): String = when (result) {
            is SvagaResult.Ok -> "Готово"
            SvagaResult.NoAccount -> "Подключите Свагу+"
            SvagaResult.Rejected -> "Сессия Сваги+ истекла, переподключитесь"
            is SvagaResult.Failed -> when {
                result.status == 0 -> "Нет связи с сервером Сваги+"
                result.status == 429 -> "Слишком часто: стиль можно сохранять до 20 раз в час"
                result.code == "style_locked" && result.locked.isNotEmpty() ->
                    "Пока недоступно: " + result.locked.joinToString(", ") { partName(it) }
                result.code == "preset_effects_forbidden" -> "С пресетом нельзя использовать контур и свечение"
                else -> result.message ?: "Ошибка сервера (${result.status})"
            }
        }
    }
}
