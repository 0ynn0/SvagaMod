package com.github.andreyasadchy.xtra.ui.svaga

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.PaintDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import coil3.request.transformations
import coil3.transform.CircleCropTransformation
import coil3.asDrawable
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.FragmentSvagaStyleBinding
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthDialog
import com.github.andreyasadchy.xtra.svagaplus.SvagaColorSlot
import com.github.andreyasadchy.xtra.svagaplus.SvagaGradientSpec
import com.github.andreyasadchy.xtra.svagaplus.SvagaHubState
import com.github.andreyasadchy.xtra.svagaplus.SvagaNameEffects
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleCss
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleDraft
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleDraft.Mode
import com.github.andreyasadchy.xtra.svagaplus.SvagaStyleUnlocks
import com.github.andreyasadchy.xtra.svagaplus.SvagaUnlock
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerChannel
import com.github.andreyasadchy.xtra.util.getAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.slider.Slider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SvagaStyleFragment : Fragment() {

    private var _binding: FragmentSvagaStyleBinding? = null
    private val binding get() = _binding!!
    private val viewModel: SvagaStyleViewModel by viewModels()

    /** Set while views are updated from state, so their listeners do not echo back. */
    private var rendering = false
    private var lastState = SvagaHubState()
    private var renderedChannels: List<String> = emptyList()
    private var renderedPresetsKey: String? = null
    private var renderedFontsKey: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSvagaStyleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupStaticListeners()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(
                        viewModel.repository.state,
                        viewModel.selected,
                        viewModel.drafts,
                        viewModel.saving,
                        viewModel.activeStop,
                    ) { state, _, _, _, _ -> state }.collect { render(it) }
                }
                launch { viewModel.auth.account.collect { render(lastState) } }
                // Fonts download in the background; re-render previews when one is ready.
                launch {
                    viewModel.chatRepository.visualUpdates.collect {
                        renderedFontsKey = null
                        renderedPresetsKey = null
                        render(lastState)
                    }
                }
                launch {
                    viewModel.messages.collect { Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    private fun setupStaticListeners() = with(binding) {
        modeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (rendering || !isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.modeColor -> Mode.COLOR
                R.id.modeGradient -> Mode.GRADIENT
                R.id.modePreset -> Mode.PRESET
                else -> Mode.NONE
            }
            editDraft { d ->
                if (mode == Mode.PRESET && d.presetId == null) {
                    d.copy(mode = mode, presetId = lastState.presets.firstOrNull { unlocks()?.colorPreset(it.id)?.unlocked != false }?.id)
                } else {
                    d.copy(mode = mode)
                }
            }
        }
        colorPicker.onColorChanged = { argb -> editDraft { it.copy(color = SvagaStyleCss.hex(argb)) } }
        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (rendering) return
                val text = s?.toString().orEmpty().let { if (it.startsWith("#")) it else "#$it" }
                if (SvagaStyleCss.isHexColor(text)) editDraft { it.copy(color = text.lowercase()) }
            }
        })
        buildPalette()

        gradientTypeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (rendering || !isChecked) return@addOnButtonCheckedListener
            editDraft { d -> d.copy(rawGradient = null, gradient = d.gradient.copy(radial = checkedId == R.id.gradientRadial)) }
        }
        angleSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !rendering) editDraft { d -> d.copy(rawGradient = null, gradient = d.gradient.copy(angle = value.toInt())) }
        }
        addStop.setOnClickListener {
            editDraft { d ->
                val (spec, index) = d.gradient.withAddedStop()
                viewModel.activeStop.value = index
                d.copy(rawGradient = null, gradient = spec)
            }
        }
        gradientPicker.onColorChanged = { argb ->
            editDraft { d ->
                val index = viewModel.activeStop.value.coerceIn(0, d.gradient.stops.lastIndex)
                val stops = d.gradient.stops.toMutableList()
                stops[index] = stops[index].copy(color = SvagaStyleCss.hex(argb))
                d.copy(rawGradient = null, gradient = d.gradient.copy(stops = stops))
            }
        }

        strokeSwitch.setOnCheckedChangeListener { _, checked ->
            if (rendering) return@setOnCheckedChangeListener
            editDraft { d ->
                val e = d.effects ?: SvagaNameEffects()
                d.copy(effects = if (checked) {
                    e.copy(strokeColor = e.strokeColor ?: SvagaStyleDraft.DEFAULT_STROKE_COLOR, strokeWidth = e.strokeWidth?.takeIf { it > 0 } ?: SvagaStyleDraft.DEFAULT_STROKE_WIDTH)
                } else {
                    e.copy(strokeColor = null, strokeWidth = null)
                })
            }
        }
        glowSwitch.setOnCheckedChangeListener { _, checked ->
            if (rendering) return@setOnCheckedChangeListener
            editDraft { d ->
                val e = d.effects ?: SvagaNameEffects()
                d.copy(effects = if (checked) {
                    e.copy(glowColor = e.glowColor ?: SvagaStyleDraft.DEFAULT_GLOW_COLOR, glowBlur = e.glowBlur?.takeIf { it > 0 } ?: SvagaStyleDraft.DEFAULT_GLOW_BLUR)
                } else {
                    e.copy(glowColor = null, glowBlur = null)
                })
            }
        }
        strokeWidth.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !rendering) editDraft { d -> d.copy(effects = (d.effects ?: SvagaNameEffects()).copy(strokeWidth = value)) }
        }
        glowBlur.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !rendering) editDraft { d -> d.copy(effects = (d.effects ?: SvagaNameEffects()).copy(glowBlur = value)) }
        }
        strokeColor.setOnClickListener {
            val current = currentDraft()?.effects?.strokeColor ?: SvagaStyleDraft.DEFAULT_STROKE_COLOR
            pickColor(getString(R.string.svaga_style_stroke), current) { hex ->
                editDraft { d -> d.copy(effects = (d.effects ?: SvagaNameEffects()).copy(strokeColor = hex, strokeWidth = d.effects?.strokeWidth ?: SvagaStyleDraft.DEFAULT_STROKE_WIDTH)) }
            }
        }
        glowColor.setOnClickListener {
            val current = currentDraft()?.effects?.glowColor ?: SvagaStyleDraft.DEFAULT_GLOW_COLOR
            pickColor(getString(R.string.svaga_style_glow), current) { hex ->
                editDraft { d -> d.copy(effects = (d.effects ?: SvagaNameEffects()).copy(glowColor = hex, glowBlur = d.effects?.glowBlur ?: SvagaStyleDraft.DEFAULT_GLOW_BLUR)) }
            }
        }

        saveButton.setOnClickListener { currentChannel()?.let(viewModel::save) }
        resetButton.setOnClickListener {
            val channel = currentChannel() ?: return@setOnClickListener
            if (viewModel.isDirty(channel)) {
                viewModel.discard(channel)
            } else if (channel.current != null) {
                requireContext().getAlertDialogBuilder()
                    .setTitle(R.string.svaga_style_clear_title)
                    .setMessage(getString(R.string.svaga_style_clear_message, channel.channelName))
                    .setPositiveButton(R.string.svaga_style_clear_confirm) { _, _ -> viewModel.clearSaved(channel) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun render(state: SvagaHubState) {
        val b = _binding ?: return
        lastState = state
        rendering = true
        try {
            val account = viewModel.auth.account.value
            val channel = viewModel.channel(state)
            renderChannels(state)
            val empty = when {
                account == null -> null
                !account.telegramLinked -> Empty.NO_TELEGRAM
                state.channels.isEmpty() && state.loading -> Empty.LOADING
                state.channels.isEmpty() -> Empty.NO_CHANNELS
                else -> null
            }
            b.emptyState.isVisible = empty != null
            b.editor.isVisible = empty == null && channel != null
            b.saveBar.isVisible = empty == null && channel != null
            b.channelsScroll.isVisible = empty == null && state.channels.size > 1
            b.channelHeader.isVisible = empty == null && channel != null
            if (empty != null) {
                renderEmpty(empty)
                return
            }
            if (channel == null) return
            val draft = viewModel.draft(channel)
            val unlocks = channel.unlocks
            renderChannelHeader(channel)
            val banned = account?.colorBanned == true
            val disabled = !channel.viewerColorsEnabled
            renderNotice(channel, banned, disabled, account?.colorBanReason)
            setEditorEnabled(!banned && !disabled)
            renderPreview(account?.twitchLogin ?: "viewer", draft, state)
            renderModes(draft, unlocks)
            renderColor(draft)
            renderGradient(draft)
            renderPresets(draft, unlocks, state, account?.twitchLogin ?: "viewer")
            renderEffects(draft, unlocks)
            renderFonts(draft, unlocks, state)
            renderSlots(state)
            renderSaveBar(channel, draft)
        } finally {
            rendering = false
        }
    }

    private enum class Empty { NO_TELEGRAM, NO_CHANNELS, LOADING }

    private fun renderEmpty(empty: Empty) = with(binding) {
        when (empty) {
            Empty.NO_TELEGRAM -> {
                emptyTitle.setText(R.string.svaga_style_empty_tg_title)
                emptyText.setText(R.string.svaga_style_empty_tg_text)
                emptyAction.isVisible = true
                emptyAction.setText(R.string.svaga_tg_link_action)
                emptyAction.setOnClickListener { SvagaAuthDialog.showOnce(childFragmentManager, SvagaAuthDialog.linkTelegram()) }
            }
            Empty.NO_CHANNELS -> {
                emptyTitle.setText(R.string.svaga_style_empty_channels_title)
                emptyText.setText(R.string.svaga_style_empty_channels_text)
                emptyAction.isVisible = true
                emptyAction.setText(R.string.svaga_hub_refresh)
                emptyAction.setOnClickListener { viewModel.refresh() }
            }
            Empty.LOADING -> {
                emptyTitle.setText(R.string.svaga_hub_loading)
                emptyText.text = null
                emptyAction.isVisible = false
            }
        }
    }

    private fun renderChannels(state: SvagaHubState) {
        val names = state.channels.map { it.channelName }
        val selected = viewModel.channel(state)?.channelName
        if (names != renderedChannels) {
            renderedChannels = names
            binding.channelChips.removeAllViews()
            state.channels.forEach { channel ->
                val chip = SvagaHubUi.rect(Chip(requireContext())).apply {
                    id = View.generateViewId()
                    text = channel.channelName
                    isCheckable = true
                    isCheckedIconVisible = false
                    tag = channel.channelName
                    setOnClickListener { viewModel.select(channel.channelName) }
                }
                binding.channelChips.addView(chip)
                channel.avatarUrl?.let { url ->
                    requireContext().imageLoader.enqueue(
                        ImageRequest.Builder(requireContext()).data(url)
                            .transformations(CircleCropTransformation())
                            .target(onSuccess = { image -> chip.chipIcon = image.asDrawable(resources) })
                            .build()
                    )
                }
            }
        }
        for (i in 0 until binding.channelChips.childCount) {
            val chip = binding.channelChips.getChildAt(i) as Chip
            val isSelected = chip.tag == selected
            if (chip.isChecked != isSelected) chip.isChecked = isSelected
            val channel = state.channels.firstOrNull { it.channelName == chip.tag }
            chip.text = if (channel != null && viewModel.isDirty(channel)) "${channel.channelName} •" else chip.tag as String
        }
    }

    private fun renderChannelHeader(channel: SvagaViewerChannel) = with(binding) {
        channelName.text = channel.channelName
        channelMeta.text = if (channel.unlocks.isOwner) {
            getString(R.string.svaga_style_channel_meta_owner)
        } else {
            getString(R.string.svaga_style_channel_meta, SvagaHubUi.months(channel.unlocks.months))
        }
        previewChatLabel.text = getString(R.string.svaga_style_preview_chat_on, channel.channelName)
        if (channelAvatar.tag != channel.avatarUrl) {
            channelAvatar.tag = channel.avatarUrl
            SvagaHubUi.loadImage(channelAvatar, channel.avatarUrl, circle = true)
        }
    }

    private fun renderNotice(channel: SvagaViewerChannel, banned: Boolean, disabled: Boolean, reason: String?) = with(binding) {
        val lockedSaved = lockedSavedParts(channel)
        val text = when {
            banned -> getString(R.string.svaga_style_banned) + (reason?.let { "\n$it" } ?: "")
            disabled -> getString(R.string.svaga_style_disabled, channel.channelName)
            lockedSaved.isNotEmpty() -> getString(R.string.svaga_style_locked_saved, lockedSaved.joinToString(", ") { SvagaStyleViewModel.partName(it) })
            else -> null
        }
        channelNotice.isVisible = text != null
        channelNoticeText.text = text
    }

    private fun lockedSavedParts(channel: SvagaViewerChannel): List<String> {
        val saved = channel.current ?: return emptyList()
        val u = channel.unlocks
        val parts = mutableListOf<String>()
        if (saved.presetId != null && !u.colorPreset(saved.presetId).unlocked) parts += SvagaStyleUnlocks.CATEGORY_PRESET
        if (saved.presetId == null && saved.nameGradient != null && !u.category(SvagaStyleUnlocks.CATEGORY_GRADIENT).unlocked) parts += SvagaStyleUnlocks.CATEGORY_GRADIENT
        if (saved.presetId == null && saved.nameGradient == null && saved.nameColor != null && !u.category(SvagaStyleUnlocks.CATEGORY_COLOR).unlocked) parts += SvagaStyleUnlocks.CATEGORY_COLOR
        if (saved.fontPresetId != null && !u.fontPreset(saved.fontPresetId).unlocked) parts += SvagaStyleUnlocks.CATEGORY_FONT
        if (saved.effects?.hasStroke == true && !u.category(SvagaStyleUnlocks.CATEGORY_STROKE).unlocked) parts += SvagaStyleUnlocks.CATEGORY_STROKE
        if (saved.effects?.hasGlow == true && !u.category(SvagaStyleUnlocks.CATEGORY_GLOW).unlocked) parts += SvagaStyleUnlocks.CATEGORY_GLOW
        return parts
    }

    private fun setEditorEnabled(enabled: Boolean) = with(binding) {
        listOf(modeGroup, colorPanel, gradientPanel, presetPanel, strokeSwitch, glowSwitch, strokeWidth, glowBlur, strokeColor, glowColor, fontChips, slots)
            .forEach { it.alpha = if (enabled) 1f else 0.45f }
        listOf(modeNone, modeColor, modeGradient, modePreset, saveButton, resetButton).forEach { it.isEnabled = enabled }
        colorPicker.isEnabled = enabled
        gradientPicker.isEnabled = enabled
    }

    private fun renderPreview(login: String, draft: SvagaStyleDraft, state: SvagaHubState) = with(binding) {
        val presetCss = draft.presetId?.let { state.presetsById[it]?.cssValue }
        val css = draft.css(presetCss)
        SvagaNamePreview.bind(previewChat, SvagaNamePreview.chatLine(login, css, draft.fontPresetId, viewModel.fontManager, getString(R.string.svaga_style_preview_message), 0xFFEFEFF1.toInt()))
        SvagaNamePreview.bind(previewOverlay, SvagaNamePreview.chatLine(login, css, draft.fontPresetId, viewModel.fontManager, getString(R.string.svaga_style_preview_message), Color.WHITE))
        if (previewOverlayBg.background == null) {
            previewOverlayBg.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF2B1B4E.toInt(), 0xFF5B2A86.toInt(), 0xFF0F5E66.toInt(), 0xFF1D2B3A.toInt()),
            )
        }
    }

    private fun renderModes(draft: SvagaStyleDraft, unlocks: SvagaStyleUnlocks) = with(binding) {
        val checked = when (draft.mode) {
            Mode.NONE -> R.id.modeNone
            Mode.COLOR -> R.id.modeColor
            Mode.GRADIENT -> R.id.modeGradient
            Mode.PRESET -> R.id.modePreset
        }
        if (modeGroup.checkedButtonId != checked) modeGroup.check(checked)
        val colorLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_COLOR)
        val gradientLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_GRADIENT)
        val presetLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_PRESET)
        val anyPresetOpen = lastState.presets.any { unlocks.colorPreset(it.id).unlocked }
        modeColor.isEnabled = modeColor.isEnabled && (colorLock.unlocked || draft.mode == Mode.COLOR)
        modeGradient.isEnabled = modeGradient.isEnabled && (gradientLock.unlocked || draft.mode == Mode.GRADIENT)
        modePreset.isEnabled = modePreset.isEnabled && (anyPresetOpen || draft.mode == Mode.PRESET) && lastState.presets.isNotEmpty()
        val hints = buildList {
            if (!colorLock.unlocked) add(getString(R.string.svaga_style_mode_color) + ": " + lockText(colorLock, unlocks.months))
            if (!gradientLock.unlocked) add(getString(R.string.svaga_style_mode_gradient) + ": " + lockText(gradientLock, unlocks.months))
            if (!presetLock.unlocked && !anyPresetOpen) add(getString(R.string.svaga_style_mode_preset) + ": " + lockText(presetLock, unlocks.months))
        }
        modeHint.isVisible = hints.isNotEmpty()
        modeHint.text = hints.joinToString("\n")
        colorPanel.isVisible = draft.mode == Mode.COLOR
        gradientPanel.isVisible = draft.mode == Mode.GRADIENT
        presetPanel.isVisible = draft.mode == Mode.PRESET
    }

    private fun renderColor(draft: SvagaStyleDraft) = with(binding) {
        if (draft.mode != Mode.COLOR) return@with
        val argb = SvagaStyleCss.parseHex(draft.color) ?: return@with
        if (colorPicker.color != argb) colorPicker.setColor(argb)
        colorSwatch.background = swatch(argb)
        // Never rewrite the field while the viewer is typing in it.
        if (!hexInput.hasFocus() && hexInput.text?.toString()?.lowercase() != draft.color) hexInput.setText(draft.color)
    }

    private fun renderGradient(draft: SvagaStyleDraft) = with(binding) {
        if (draft.mode != Mode.GRADIENT) return@with
        rawGradientNote.isVisible = draft.rawGradient != null
        val spec = draft.gradient
        gradientBar.background = gradientDrawable(spec, radiusDp = 6f)
        val typeId = if (spec.radial) R.id.gradientRadial else R.id.gradientLinear
        if (gradientTypeGroup.checkedButtonId != typeId) gradientTypeGroup.check(typeId)
        angleRow.isVisible = !spec.radial
        if (angleSlider.value.toInt() != spec.angle) angleSlider.value = spec.angle.toFloat().coerceIn(0f, 359f)
        angleLabel.text = getString(R.string.svaga_style_angle, spec.angle)
        addStop.isVisible = spec.stops.size < SvagaGradientSpec.MAX_STOPS
        val active = viewModel.activeStop.value.coerceIn(0, spec.stops.lastIndex)
        renderStops(spec, active)
        SvagaStyleCss.parseHex(spec.stops[active].color)?.let { if (gradientPicker.color != it) gradientPicker.setColor(it) }
    }

    private fun renderStops(spec: SvagaGradientSpec, active: Int) {
        val container = binding.stops
        if (container.childCount == spec.stops.size) {
            // Same rows: update in place so a slider being dragged keeps its gesture.
            spec.stops.forEachIndexed { index, stop ->
                val row = container.getChildAt(index) as LinearLayout
                row.getChildAt(0).background = swatch(SvagaStyleCss.parseHex(stop.color) ?: Color.WHITE, selected = index == active)
                val slider = row.getChildAt(1) as Slider
                val value = stop.position.coerceIn(0f, 100f).toInt().toFloat()
                if (slider.value != value) slider.value = value
            }
            return
        }
        container.removeAllViews()
        spec.stops.forEachIndexed { index, stop ->
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dot = View(requireContext()).apply {
                background = swatch(SvagaStyleCss.parseHex(stop.color) ?: Color.WHITE, selected = index == active)
                contentDescription = getString(R.string.svaga_style_stop, index + 1)
                setOnClickListener { viewModel.activeStop.value = index }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(32), dp(32)))
            val slider = Slider(requireContext()).apply {
                valueFrom = 0f
                valueTo = 100f
                stepSize = 1f
                value = stop.position.coerceIn(0f, 100f).toInt().toFloat()
                addOnChangeListener { _, value, fromUser ->
                    if (!fromUser || rendering) return@addOnChangeListener
                    viewModel.activeStop.value = index
                    editDraft { d ->
                        val stops = d.gradient.stops.toMutableList()
                        if (index in stops.indices) stops[index] = stops[index].copy(position = value)
                        d.copy(rawGradient = null, gradient = d.gradient.copy(stops = stops))
                    }
                }
            }
            row.addView(slider, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (spec.stops.size > SvagaGradientSpec.MIN_STOPS) {
                row.addView(MaterialButton(requireContext(), null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                    text = "✕"
                    contentDescription = getString(R.string.svaga_style_remove_stop)
                    setOnClickListener {
                        viewModel.activeStop.value = 0
                        editDraft { d -> d.copy(rawGradient = null, gradient = d.gradient.copy(stops = d.gradient.stops.filterIndexed { i, _ -> i != index })) }
                    }
                })
            }
            container.addView(row)
        }
    }

    private fun renderPresets(draft: SvagaStyleDraft, unlocks: SvagaStyleUnlocks, state: SvagaHubState, login: String) {
        if (draft.mode != Mode.PRESET) return
        val key = state.presets.joinToString { "${it.id}:${unlocks.colorPreset(it.id)}" } + "|" + draft.presetId + "|" + draft.fontPresetId
        if (key == renderedPresetsKey) return
        renderedPresetsKey = key
        val container = binding.presetPanel
        container.removeAllViews()
        if (state.presets.isEmpty()) {
            container.addView(TextView(requireContext()).apply { setText(R.string.svaga_style_no_presets) })
            return
        }
        state.presets.forEach { preset ->
            val lock = unlocks.colorPreset(preset.id)
            val selected = draft.presetId == preset.id
            val card = MaterialCardView(requireContext()).apply {
                radius = dp(6).toFloat()
                cardElevation = 0f
                setCardBackgroundColor(0xFF18181B.toInt())
                strokeWidth = if (selected) dp(2) else dp(1)
                strokeColor = if (selected) MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary) else 0x33FFFFFF
                alpha = if (lock.unlocked) 1f else 0.5f
                isClickable = lock.unlocked
                setOnClickListener { editDraft { it.copy(mode = Mode.PRESET, presetId = preset.id, effects = it.effects) } }
            }
            val column = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(12))
            }
            column.addView(TextView(requireContext()).apply {
                text = if (lock.unlocked) preset.name else "${preset.name} · ${lockText(lock, unlocks.months)}"
                setTextColor(0xFFADADB8.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
            column.addView(TextView(requireContext()).apply {
                SvagaNamePreview.bind(this, SvagaNamePreview.render(login, preset.cssValue, draft.fontPresetId, viewModel.fontManager))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(0, dp(4), 0, 0)
            })
            card.addView(column)
            container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun renderEffects(draft: SvagaStyleDraft, unlocks: SvagaStyleUnlocks) = with(binding) {
        val isPreset = draft.mode == Mode.PRESET
        val strokeLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_STROKE)
        val glowLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_GLOW)
        val effects = draft.effects
        strokeSwitch.isChecked = effects?.hasStroke == true && !isPreset
        glowSwitch.isChecked = effects?.hasGlow == true && !isPreset
        strokeSwitch.isEnabled = modeNone.isEnabled && !isPreset && (strokeLock.unlocked || effects?.hasStroke == true)
        glowSwitch.isEnabled = modeNone.isEnabled && !isPreset && (glowLock.unlocked || effects?.hasGlow == true)
        strokeWidth.isVisible = strokeSwitch.isChecked
        strokeColor.isVisible = strokeSwitch.isChecked
        glowBlur.isVisible = glowSwitch.isChecked
        glowColor.isVisible = glowSwitch.isChecked
        effects?.strokeWidth?.let { strokeWidth.value = (Math.round(it * 4) / 4f).coerceIn(0.25f, SvagaStyleDraft.MAX_STROKE_WIDTH) }
        effects?.glowBlur?.let { glowBlur.value = it.toInt().toFloat().coerceIn(1f, SvagaStyleDraft.MAX_GLOW_BLUR) }
        strokeColor.background = swatch(SvagaStyleCss.parseHex(effects?.strokeColor) ?: 0xFF111111.toInt())
        glowColor.background = swatch(SvagaStyleCss.parseHex(effects?.glowColor) ?: 0xFF9146FF.toInt())
        val hints = buildList {
            if (isPreset) add(getString(R.string.svaga_style_effects_preset))
            if (!strokeLock.unlocked) add(getString(R.string.svaga_style_stroke) + ": " + lockText(strokeLock, unlocks.months))
            if (!glowLock.unlocked) add(getString(R.string.svaga_style_glow) + ": " + lockText(glowLock, unlocks.months))
        }
        effectsHint.isVisible = hints.isNotEmpty()
        effectsHint.text = hints.joinToString("\n")
    }

    private fun renderFonts(draft: SvagaStyleDraft, unlocks: SvagaStyleUnlocks, state: SvagaHubState) {
        val chips = binding.fontChips
        val key = state.fonts.joinToString { "${it.id}:${unlocks.fontPreset(it.id).unlocked}" }
        if (key != renderedFontsKey) {
            renderedFontsKey = key
            chips.removeAllViews()
            chips.addView(fontChip(null, getString(R.string.svaga_style_font_default), true))
            state.fonts.forEach { font ->
                val lock = unlocks.fontPreset(font.id)
                val label = SvagaNamePreview.render(font.name, null, font.id, viewModel.fontManager, fallbackColor = MaterialColors.getColor(chips, com.google.android.material.R.attr.colorOnSurface), bold = false)
                chips.addView(fontChip(font.id, label, lock.unlocked || draft.fontPresetId == font.id))
            }
        }
        for (i in 0 until chips.childCount) {
            val chip = chips.getChildAt(i) as Chip
            val checked = chip.tag == (draft.fontPresetId ?: NO_FONT)
            if (chip.isChecked != checked) chip.isChecked = checked
        }
        val fontLock = unlocks.category(SvagaStyleUnlocks.CATEGORY_FONT)
        binding.fontHint.isVisible = !fontLock.unlocked
        binding.fontHint.text = if (!fontLock.unlocked) lockText(fontLock, unlocks.months) else null
    }

    private fun fontChip(id: Int?, label: CharSequence, enabled: Boolean) = SvagaHubUi.rect(Chip(requireContext())).apply {
        this.id = View.generateViewId()
        text = label
        tag = id ?: NO_FONT
        isCheckable = true
        isCheckedIconVisible = false
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.5f
        setOnClickListener { editDraft { it.copy(fontPresetId = id) } }
    }

    private fun renderSlots(state: SvagaHubState) {
        val row = binding.slots
        row.removeAllViews()
        val slots = state.slots.ifEmpty { (1..SvagaColorSlot.COUNT).map { SvagaColorSlot(it, null, null, null, null) } }
        slots.forEach { slot ->
            val view = TextView(requireContext()).apply {
                gravity = Gravity.CENTER
                contentDescription = getString(R.string.svaga_style_slot, slot.index)
                if (slot.isEmpty) {
                    text = "+"
                    setTextColor(MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnSurfaceVariant))
                    val outline = MaterialColors.getColor(row, com.google.android.material.R.attr.colorOutline)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setStroke(dp(2), outline, dp(4).toFloat(), dp(3).toFloat())
                    }
                } else {
                    background = slotDrawable(slot)
                }
                setOnClickListener { onSlotClicked(slot) }
                setOnLongClickListener {
                    if (!slot.isEmpty) showSlotMenu(this, slot)
                    true
                }
            }
            row.addView(view, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) })
        }
    }

    private fun onSlotClicked(slot: SvagaColorSlot) {
        val draft = currentDraft() ?: return
        if (slot.isEmpty) {
            viewModel.saveSlot(slot.index, draft)
            return
        }
        editDraft { d ->
            val base = d.copy(effects = slot.effects ?: d.effects)
            when (slot.kind) {
                SvagaColorSlot.KIND_COLOR -> base.copy(mode = Mode.COLOR, color = slot.value!!.lowercase())
                else -> SvagaGradientSpec.parse(slot.value)?.let { base.copy(mode = Mode.GRADIENT, gradient = it, rawGradient = null) }
                    ?: base.copy(mode = Mode.GRADIENT, rawGradient = slot.value)
            }
        }
    }

    private fun showSlotMenu(anchor: View, slot: SvagaColorSlot) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, 1, 0, R.string.svaga_style_slot_overwrite)
            menu.add(0, 2, 1, R.string.svaga_style_slot_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> currentDraft()?.let { viewModel.saveSlot(slot.index, it) }
                    2 -> viewModel.deleteSlot(slot.index)
                }
                true
            }
        }.show()
    }

    private fun renderSaveBar(channel: SvagaViewerChannel, draft: SvagaStyleDraft) = with(binding) {
        val dirty = viewModel.isDirty(channel)
        val saving = viewModel.saving.value
        saveButton.isEnabled = saveButton.isEnabled && dirty && !saving
        resetButton.isEnabled = resetButton.isEnabled && !saving && (dirty || channel.current != null)
        resetButton.setText(if (dirty) R.string.svaga_style_discard else R.string.svaga_style_reset)
        saveState.text = when {
            saving -> getString(R.string.svaga_style_saving)
            dirty -> getString(R.string.svaga_style_unsaved_on, channel.channelName)
            channel.current == null -> getString(R.string.svaga_style_not_set_on, channel.channelName)
            else -> getString(R.string.svaga_style_saved_on, channel.channelName)
        }
    }

    private fun unlocks(): SvagaStyleUnlocks? = currentChannel()?.unlocks

    private fun currentChannel(): SvagaViewerChannel? = viewModel.channel(lastState)

    private fun currentDraft(): SvagaStyleDraft? = currentChannel()?.let(viewModel::draft)

    private fun editDraft(change: (SvagaStyleDraft) -> SvagaStyleDraft) {
        val channel = currentChannel() ?: return
        viewModel.edit(channel, change)
    }

    private fun lockText(lock: SvagaUnlock, months: Int): String = when {
        lock.unlocked -> ""
        lock.closed -> getString(R.string.svaga_style_lock_closed)
        lock.requiredMonths != null -> getString(R.string.svaga_style_lock_months, lock.requiredMonths, months)
        else -> getString(R.string.svaga_style_lock_closed)
    }

    private fun buildPalette() {
        PALETTE.forEach { hex ->
            val argb = SvagaStyleCss.parseHex(hex) ?: return@forEach
            binding.palette.addView(View(requireContext()).apply {
                background = swatch(argb)
                contentDescription = hex
                setOnClickListener { editDraft { it.copy(mode = Mode.COLOR, color = hex) } }
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) })
        }
    }

    private fun pickColor(title: String, initial: String, onPicked: (String) -> Unit) {
        val picker = SvagaColorPickerView(requireContext()).apply {
            setPadding(dp(20), dp(8), dp(20), dp(8))
            SvagaStyleCss.parseHex(initial)?.let { setColor(it) }
        }
        val frame = FrameLayout(requireContext()).apply { addView(picker) }
        requireContext().getAlertDialogBuilder()
            .setTitle(title)
            .setView(frame)
            .setPositiveButton(android.R.string.ok) { _, _ -> onPicked(SvagaStyleCss.hex(picker.color)) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun swatch(argb: Int, selected: Boolean = false) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(argb)
        if (selected) {
            setStroke(dp(3), MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorOnSurface))
        } else {
            setStroke(dp(1), 0x40FFFFFF)
        }
    }

    private fun slotDrawable(slot: SvagaColorSlot) = when (slot.kind) {
        SvagaColorSlot.KIND_COLOR -> swatch(SvagaStyleCss.parseHex(slot.value) ?: Color.GRAY)
        else -> SvagaGradientSpec.parse(slot.value)?.let { spec ->
            ShapeDrawable(OvalShape()).apply {
                shaderFactory = gradientShader(spec)
            }
        } ?: swatch(Color.GRAY)
    }

    private fun gradientDrawable(spec: SvagaGradientSpec, radiusDp: Float) = PaintDrawable().apply {
        setCornerRadius(dp(radiusDp.toInt()).toFloat())
        shaderFactory = gradientShader(spec)
    }

    private fun gradientShader(spec: SvagaGradientSpec) = object : ShapeDrawable.ShaderFactory() {
        override fun resize(width: Int, height: Int): Shader {
            val sorted = spec.stops.sortedBy { it.position }
            val colors = sorted.map { SvagaStyleCss.parseHex(it.color) ?: Color.WHITE }.toIntArray()
            val positions = sorted.map { it.position / 100f }.toFloatArray()
            return LinearGradient(0f, 0f, width.toFloat(), 0f, colors, positions, Shader.TileMode.CLAMP)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        _binding = null
        renderedChannels = emptyList()
        renderedPresetsKey = null
        renderedFontsKey = null
        super.onDestroyView()
    }

    private companion object {
        const val NO_FONT = -1
        val PALETTE = listOf(
            "#ff4d4d", "#ff8a3d", "#ffd23f", "#9be15d", "#2ecc71", "#00c8ff", "#3d7bff", "#9146ff",
            "#c86bff", "#ff5fb4", "#ffffff", "#b0b0b8", "#ff0055", "#00ffa3", "#ffb3c7", "#7ae7ff",
        )
    }
}
