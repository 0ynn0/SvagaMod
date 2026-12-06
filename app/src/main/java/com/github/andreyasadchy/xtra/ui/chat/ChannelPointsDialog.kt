package com.github.andreyasadchy.xtra.ui.chat

import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.DialogChannelPointRewardsBinding
import com.github.andreyasadchy.xtra.model.gql.chat.ChannelPointRewardRedemptionResponse
import com.github.andreyasadchy.xtra.model.ui.ChannelPointRewardCatalog
import com.github.andreyasadchy.xtra.model.ui.ChannelPointRewardOption
import com.github.andreyasadchy.xtra.ui.common.IntegrityDialog
import com.github.andreyasadchy.xtra.ui.login.LoginActivity
import com.github.andreyasadchy.xtra.ui.main.MainActivity
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.github.andreyasadchy.xtra.ui.svaga.SvagaNamePreview
import com.github.andreyasadchy.xtra.svagaplus.SvagaFontManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.NumberFormat
import javax.inject.Inject

/** Spending logic in [ChannelPointRewardsViewModel] is adapted from thiscallnet/Xtra fbffe56. */
@AndroidEntryPoint
class ChannelPointsDialog : BottomSheetDialogFragment(), IntegrityDialog.CallbackListener {
    @Inject lateinit var sessions: ChannelPointRewardsSessionProvider
    @Inject lateinit var fontManager: SvagaFontManager
    private val viewModel: ChannelPointRewardsViewModel by viewModels({ requireParentFragment() })
    private var binding: DialogChannelPointRewardsBinding? = null
    private var renderedCatalog: ChannelPointRewardCatalog? = null
    private var renderedBlockedIds: Set<String> = emptySet()
    private var renderedBusy: Boolean? = null
    private var hasSelf = false
    private var prediction: com.github.andreyasadchy.xtra.model.chat.Prediction? = null
    private var poll: com.github.andreyasadchy.xtra.model.chat.Poll? = null
    private var eventPointsIcon: android.graphics.drawable.Drawable? = null
    /** Opens the integrity check once per refusal. */
    private var integrityShownFor: ChannelPointRewardsState? = null

    private val backWhileConfirming = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (!viewModel.state.value.sending) viewModel.cancelSelection()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
            onBackPressedDispatcher.addCallback(this@ChannelPointsDialog, backWhileConfirming)
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val content = DialogChannelPointRewardsBinding.inflate(inflater, container, false)
        binding = content
        content.channel.text = requireArguments().getString(CHANNEL_LOGIN)
        content.input.addTextChangedListener { viewModel.inputChanged(it?.toString().orEmpty()) }
        content.refresh.setOnClickListener { viewModel.refresh(session()) }
        content.spend.setOnClickListener { viewModel.confirm(session()) }
        content.cancel.setOnClickListener {
            if (!viewModel.state.value.sending) viewModel.cancelSelection()
        }
        return content.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
        val chat = parentFragment as? ChatFragment
        chat?.currentPrediction()?.let { flow ->
            viewLifecycleOwner.lifecycleScope.launch {
                viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    flow.collect { prediction = it; renderPrediction() }
                }
            }
        }
        chat?.currentPoll()?.let { flow ->
            viewLifecycleOwner.lifecycleScope.launch {
                viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    flow.collect { poll = it; renderPrediction() }
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            eventPointsIcon = PredictionSheet.loadPointsIcon(requireContext(), chat?.pointsIconUrl())
            renderPrediction()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    kotlinx.coroutines.delay(1000)
                    if (prediction?.status == "ACTIVE" || poll?.status == "ACTIVE") renderPrediction()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.open(session())
        renderSelf()
    }

    private fun renderSelf() {
        val binding = binding ?: return
        val self = (parentFragment as? ChatFragment)?.selfInfo()
        hasSelf = self != null
        binding.selfCard.isVisible = self != null && viewModel.state.value.selected == null
        if (self == null) return
        val profile = self.svagaProfile
        val twitchColor = self.color?.let { runCatching { it.toColorInt() }.getOrNull() }
        val selfName = if (profile?.nameCss != null || profile?.paint != null || profile?.nameColor != null) {
            SvagaNamePreview.render(self.displayName, profile.nameCss, profile.fontPresetId?.toIntOrNull(), fontManager,
                fallbackColor = profile.nameColor ?: twitchColor ?: SvagaNamePreview.NEUTRAL_COLOR)
        } else {
            SvagaNamePreview.render(self.displayName, null, null, fontManager, fallbackColor = twitchColor ?: SvagaNamePreview.NEUTRAL_COLOR)
        }
        SvagaNamePreview.bind(binding.selfName, selfName)
        binding.selfBadges.removeAllViews()
        val urls = self.twitchBadges.mapNotNull { it.url } + profile?.badges.orEmpty().map { it.url }
        urls.forEach { url ->
            val image = ImageView(requireContext()).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            SvagaHubUi.loadImage(image, url)
            binding.selfBadges.addView(image, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(4) })
        }
    }

    private fun session() = sessions.current(requireArguments().getString(CHANNEL_ID), requireArguments().getString(CHANNEL_LOGIN))

    private fun render(state: ChannelPointRewardsState) {
        val binding = binding ?: return
        if (state.notice == RewardNotice.SUCCESS) {
            viewModel.acknowledgeSuccess()
            context?.let { Toast.makeText(it, R.string.channel_rewards_success, Toast.LENGTH_SHORT).show() }
            dismissAllowingStateLoss()
            return
        }
        val number = NumberFormat.getIntegerInstance()
        val catalog = state.catalog
        val reward = state.selected
        backWhileConfirming.isEnabled = reward != null
        isCancelable = !state.sending

        catalog?.let { (parentFragment as? ChatFragment)?.updatePointsBalance(it.balance, it.freeRedemptions, it.pointsIconUrl) }
        binding.balance.isVisible = catalog != null
        binding.balance.text = catalog?.let {
            if (it.freeRedemptions) getString(R.string.channel_rewards_balance_free) else getString(R.string.channel_rewards_balance_short, number.format(it.balance))
        }
        binding.progress.isVisible = state.busy
        binding.refresh.isVisible = reward == null
        binding.refresh.isEnabled = !state.busy

        renderStatus(state)

        binding.details.isVisible = reward != null
        binding.selfCard.isVisible = hasSelf && reward == null
        binding.rewardsScroll.isVisible = reward == null
        renderPrediction()
        if (reward != null) {
            binding.detailsCard.setCardBackgroundColor(tileColor(reward))
            SvagaHubUi.loadImage(binding.detailsImage, reward.imageUrl)
            binding.detailsTitle.text = title(reward)
            binding.detailsCost.text = getString(R.string.channel_rewards_points, number.format(reward.cost))
            binding.summary.text = listOfNotNull(
                reward.prompt?.takeIf { it.isNotBlank() },
                catalog?.takeUnless { it.freeRedemptions }?.let {
                    getString(R.string.channel_rewards_after, number.format((it.balance - reward.cost).coerceAtLeast(0)))
                },
            ).joinToString("\n\n")
            binding.summary.isVisible = binding.summary.text.isNotEmpty()
            binding.inputLayout.isVisible = reward.requiresInput
            binding.input.isEnabled = !state.busy
            if (binding.input.text?.toString() != state.input) binding.input.setText(state.input)
            binding.inputLayout.error = if (state.notice == RewardNotice.INPUT_REQUIRED) getString(R.string.channel_rewards_input_required) else null
            binding.spend.text = getString(R.string.channel_rewards_spend, number.format(reward.cost))
            binding.spend.isEnabled = !state.busy && (!reward.requiresInput || state.input.isNotBlank())
            binding.cancel.isEnabled = !state.sending
        }

        if (renderedCatalog != catalog || renderedBlockedIds != state.blockedRewardIds || renderedBusy != state.busy) {
            renderedCatalog = catalog
            renderedBlockedIds = state.blockedRewardIds
            renderedBusy = state.busy
            renderGrid(binding, catalog, state)
        }
    }

    private fun renderStatus(state: ChannelPointRewardsState) {
        val binding = binding ?: return
        val status = when (state.notice) {
            RewardNotice.LOGIN -> R.string.channel_rewards_login
            RewardNotice.LOAD_FAILED -> R.string.channel_rewards_load_failed
            RewardNotice.UNAVAILABLE -> R.string.channel_rewards_unavailable
            RewardNotice.INPUT_REQUIRED -> null
            RewardNotice.INSUFFICIENT -> R.string.channel_rewards_insufficient
            RewardNotice.CHANGED -> R.string.channel_rewards_changed
            RewardNotice.REJECTED -> if (needsIntegrity(state)) R.string.channel_rewards_integrity else R.string.channel_rewards_rejected
            RewardNotice.UNKNOWN -> R.string.channel_rewards_unknown
            RewardNotice.SUCCESS -> R.string.channel_rewards_success
            null -> when {
                state.sending -> R.string.channel_rewards_sending
                state.busy && state.catalog == null -> R.string.channel_rewards_loading
                state.catalog?.rewards?.isEmpty() == true -> R.string.channel_rewards_empty
                else -> null
            }
        }
        val tone = when (state.notice) {
            RewardNotice.SUCCESS -> Tone.GOOD
            RewardNotice.LOGIN, RewardNotice.LOAD_FAILED, RewardNotice.REJECTED, RewardNotice.UNKNOWN, RewardNotice.CHANGED -> Tone.BAD
            else -> Tone.NEUTRAL
        }
        binding.statusCard.isVisible = status != null
        binding.status.text = status?.let { getString(it) + (state.detail?.let { code -> "\n" + getString(R.string.channel_rewards_twitch_code, code) } ?: "") }
        val (bg, fg) = when (tone) {
            Tone.GOOD -> 0x2668D391 to 0xFF68D391.toInt()
            Tone.BAD -> MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorErrorContainer) to
                MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorOnErrorContainer)
            Tone.NEUTRAL -> MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorSurfaceContainerHigh) to
                MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorOnSurface)
        }
        binding.statusCard.setCardBackgroundColor(bg)
        binding.status.setTextColor(fg)
        val loginAction = state.notice == RewardNotice.LOGIN && activity is MainActivity
        val integrityAction = needsIntegrity(state)
        binding.statusAction.isVisible = loginAction || integrityAction || state.notice == RewardNotice.LOAD_FAILED
        if (integrityAction && integrityShownFor !== state) {
            integrityShownFor = state
            startIntegrityCheck()
        }
        when {
            integrityAction -> {
                binding.statusAction.setText(R.string.channel_rewards_integrity_action)
                binding.statusAction.setOnClickListener { startIntegrityCheck() }
            }
            loginAction -> {
                binding.statusAction.setText(R.string.channel_rewards_login_action)
                binding.statusAction.setOnClickListener {
                    val main = activity as? MainActivity ?: return@setOnClickListener
                    main.loginResultLauncher?.launch(Intent(main, LoginActivity::class.java))
                    dismiss()
                }
            }
            state.notice == RewardNotice.LOAD_FAILED -> {
                binding.statusAction.setText(R.string.channel_rewards_refresh)
                binding.statusAction.setOnClickListener { viewModel.refresh(session()) }
            }
        }
    }

    private fun renderPrediction() {
        val binding = binding ?: return
        val container = binding.eventCards
        container.removeAllViews()
        val chat = parentFragment as? ChatFragment
        val number = NumberFormat.getIntegerInstance()
        if (viewModel.state.value.selected == null) {
            prediction?.let { current ->
                val status = when (current.status) {
                    "ACTIVE" -> current.createdAt?.let { created -> current.predictionWindowSeconds?.let { created + it * 1000L } }
                        ?.let { android.text.format.DateUtils.formatElapsedTime(((it - System.currentTimeMillis()) / 1000).coerceAtLeast(0)) }
                        ?: getString(R.string.prediction_open)
                    "RESOLVED", "RESOLVE_PENDING" -> current.outcomes?.find { it.id == current.winningOutcomeId }?.title
                        ?.let { getString(R.string.prediction_winner, it) } ?: getString(R.string.prediction_closed)
                    "LOCKED" -> getString(R.string.prediction_closed)
                    else -> getString(R.string.prediction_canceled)
                }
                val total = number.format(current.outcomes.orEmpty().sumOf { it.totalPoints?.toLong() ?: 0L })
                container.addView(eventRow(PREDICTION_BLUE, R.drawable.ic_prediction, current.title, status, withIcon(total), getString(R.string.prediction_total)) { chat?.openPrediction() })
            }
            poll?.let { current ->
                val status = if (current.status == "ACTIVE") {
                    chat?.pollEndsAt()?.let { android.text.format.DateUtils.formatElapsedTime(((it - android.os.SystemClock.elapsedRealtime()) / 1000).coerceAtLeast(0)) }
                        ?: getString(R.string.poll_label)
                } else getString(R.string.poll_ended)
                container.addView(eventRow(POLL_PURPLE, R.drawable.ic_poll, current.title, status, number.format(current.totalVotes ?: 0), getString(R.string.poll_total_votes)) { chat?.openPoll() })
            }
        }
        container.isVisible = container.childCount > 0
    }

    private fun withIcon(value: String): CharSequence {
        val icon = eventPointsIcon?.constantState?.newDrawable(resources)?.mutate()
            ?: androidx.core.content.ContextCompat.getDrawable(requireContext(), R.drawable.ic_channel_point_rewards)?.mutate()?.apply { setTint(Color.WHITE) }
            ?: return value
        icon.setBounds(0, 0, dp(16), dp(16))
        return android.text.SpannableStringBuilder("\u00A0 ").append(value).apply {
            setSpan(com.github.andreyasadchy.xtra.ui.view.CenteredImageSpan(icon), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun eventRow(color: Int, icon: Int, title: String?, status: String, total: CharSequence, totalLabel: String, onClick: () -> Unit): View {
        val context = requireContext()
        val radius = dp(4).toFloat()
        val tint = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ColorUtils.setAlphaComponent(color, 0x4D), ColorUtils.setAlphaComponent(color, 0x12)),
        ).apply { cornerRadius = radius }
        val bar = android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadii = floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
        }
        val background = android.graphics.drawable.LayerDrawable(arrayOf(tint, bar)).apply {
            setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
            setLayerWidth(1, dp(3))
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(10), dp(12), dp(10))
            this.background = background
            foreground = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
            isClickable = true
            setOnClickListener { onClick() }
            addView(ImageView(context).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                setPadding(dp(7), dp(7), dp(7), dp(7))
                this.background = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = radius }
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply {
                    text = title
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                addView(TextView(context).apply {
                    text = status
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(0xFFADADB8.toInt())
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10); marginEnd = dp(8) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                addView(TextView(context).apply {
                    text = total
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                addView(TextView(context).apply {
                    text = totalLabel
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(0xFFADADB8.toInt())
                })
            })
        }.also { row ->
            row.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (binding?.eventCards?.childCount ?: 0 > 0) topMargin = dp(6)
            }
        }
    }

    private fun needsIntegrity(state: ChannelPointRewardsState) =
        state.notice == RewardNotice.REJECTED && state.detail == ChannelPointRewardRedemptionResponse.FAILED_INTEGRITY

    private fun startIntegrityCheck() {
        if (childFragmentManager.fragments.none { it is IntegrityDialog }) {
            IntegrityDialog.show(childFragmentManager, IntegrityDialog.CALLBACK_REWARDS)
        }
    }

    /** The check stored a fresh token: reload with it. */
    override fun onIntegrityDialogCallback(callback: String?) {
        if (callback == IntegrityDialog.CALLBACK_REWARDS) viewModel.refresh(session())
    }

    private enum class Tone { GOOD, BAD, NEUTRAL }

    private fun renderGrid(binding: DialogChannelPointRewardsBinding, catalog: ChannelPointRewardCatalog?, state: ChannelPointRewardsState) {
        val container = binding.rewards
        container.removeAllViews()
        val rewards = catalog?.rewards ?: return
        val number = NumberFormat.getIntegerInstance()
        rewards.chunked(COLUMNS).forEach { rowItems ->
            val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { option ->
                val reason = when {
                    option.id in state.blockedRewardIds -> getString(R.string.channel_rewards_check_twitch)
                    option.paused -> getString(R.string.channel_rewards_paused)
                    option.outOfStock -> getString(R.string.channel_rewards_out_of_stock)
                    option.cooldownUntil != null -> getString(R.string.channel_rewards_cooldown)
                    !option.available -> getString(R.string.channel_rewards_unavailable_short)
                    option.cost > catalog.balance -> getString(R.string.channel_rewards_insufficient_short)
                    else -> null
                }
                row.addView(tile(option, reason, number, enabled = reason == null && !state.busy), tileParams())
            }
            repeat(COLUMNS - rowItems.size) { row.addView(View(requireContext()), tileParams()) }
            container.addView(row)
        }
    }

    private fun tile(option: ChannelPointRewardOption, reason: String?, number: NumberFormat, enabled: Boolean): View {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            radius = dp(6).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            setCardBackgroundColor(tileColor(option))
            alpha = if (reason == null) 1f else 0.45f
            isEnabled = enabled
            isClickable = enabled
            contentDescription = getString(R.string.channel_rewards_option, title(option), number.format(option.cost))
            setOnClickListener { viewModel.select(option) }
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(12), dp(10), dp(10))
            minimumHeight = dp(132)
        }
        val image = ImageView(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        SvagaHubUi.loadImage(image, option.imageUrl)
        column.addView(image, LinearLayout.LayoutParams(dp(40), dp(40)))
        column.addView(TextView(ctx).apply {
            text = title(option)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(8), 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(TextView(ctx).apply {
            text = reason ?: number.format(option.cost)
            setBackgroundResource(R.drawable.bg_reward_cost)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(3), dp(10), dp(3))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        card.addView(column)
        return card
    }

    /** Twitch sends built-in rewards without a title. */
    private fun title(option: ChannelPointRewardOption): String = when (option.automaticType) {
        ChannelPointRewardOption.AUTO_HIGHLIGHT -> getString(R.string.channel_rewards_highlight)
        else -> option.title
    }

    /** Twitch's reward colour, darkened enough that white text stays readable. */
    private fun tileColor(option: ChannelPointRewardOption): Int {
        val base = option.backgroundColor?.let { runCatching { it.toColorInt() }.getOrNull() } ?: DEFAULT_TILE
        val luminance = ColorUtils.calculateLuminance(base)
        return if (luminance > 0.35) ColorUtils.blendARGB(base, Color.BLACK, ((luminance - 0.35) * 1.6).toFloat().coerceIn(0f, 0.6f)) else base
    }

    private fun tileParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
        setMargins(dp(4), dp(4), dp(4), dp(4))
    }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    override fun onDismiss(dialog: DialogInterface) {
        if (activity?.isChangingConfigurations != true) viewModel.cancelSelection()
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        binding = null
        renderedCatalog = null
        renderedBlockedIds = emptySet()
        renderedBusy = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "channelPointRewards"
        private const val CHANNEL_ID = "rewardChannelId"
        private const val CHANNEL_LOGIN = "rewardChannelLogin"
        private const val COLUMNS = 3
        private val DEFAULT_TILE = 0xFF5C16C5.toInt()
        private const val PREDICTION_BLUE = 0xFF387AFF.toInt()
        private const val POLL_PURPLE = 0xFF9147FF.toInt()
        fun newInstance(channelId: String, channelLogin: String) = ChannelPointsDialog().apply {
            arguments = Bundle().apply { putString(CHANNEL_ID, channelId); putString(CHANNEL_LOGIN, channelLogin) }
        }
    }
}
