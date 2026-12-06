package com.github.andreyasadchy.xtra.ui.chat

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.MultiAutoCompleteTextView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.content.res.use
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.target
import coil3.request.transformations
import coil3.transform.CircleCropTransformation
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.github.andreyasadchy.xtra.devtools.DebugSection
import com.github.andreyasadchy.xtra.databinding.FragmentChatBinding
import com.github.andreyasadchy.xtra.model.chat.ChatMessage
import com.github.andreyasadchy.xtra.model.chat.Emote
import com.github.andreyasadchy.xtra.model.ui.Stream
import com.github.andreyasadchy.xtra.svagaplus.SvagaRepository
import com.github.andreyasadchy.xtra.ui.channel.ChannelPagerFragmentDirections
import com.github.andreyasadchy.xtra.ui.common.BaseNetworkFragment
import com.github.andreyasadchy.xtra.ui.common.IntegrityDialog
import com.github.andreyasadchy.xtra.ui.main.MainActivity
import com.github.andreyasadchy.xtra.ui.player.PlayerFragment
import com.github.andreyasadchy.xtra.ui.view.AutoCompleteAdapter
import com.github.andreyasadchy.xtra.ui.view.GridAutofitLayoutManager
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.TwitchApiHelper
import com.github.andreyasadchy.xtra.util.getAlertDialogBuilder
import com.github.andreyasadchy.xtra.util.prefs
import com.github.andreyasadchy.xtra.util.reduceDragSensitivity
import com.github.andreyasadchy.xtra.util.tokenPrefs
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayoutMediator
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

@AndroidEntryPoint
class ChatFragment : BaseNetworkFragment(), MessageClickedDialog.OnButtonClickListener, ReplyClickedDialog.OnButtonClickListener {

    @Inject lateinit var rewardSessions: ChannelPointRewardsSessionProvider
    @Inject lateinit var svagaRepository: SvagaRepository
    @Inject lateinit var favoriteEmotesManager: FavoriteEmotesManager
    private var _binding: FragmentChatBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ChatViewModel by viewModels()
    private var adapter: ChatAdapter? = null
    private var pipMode = false

    private var isChatTouched = false
    /** A finger resting (not scrolling): new lines must not move what it is on. */
    private var fingerResting = false
    private var unseenMessages = 0
    private var showChatStatus = false
    /** One instance, so showing the banner again restarts its timeout instead of adding another. */
    private val hideChatStatus = Runnable { _binding?.chatStatus?.visibility = View.GONE }
    private var hasRecentEmotes = false
    private var messagingEnabled = false

    private var autoCompleteAdapter: AutoCompleteAdapter<Any>? = null

    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            toggleEmoteMenu(false)
        }
    }

    private val messageDialog: MessageClickedDialog?
        get() = childFragmentManager.findFragmentByTag("messageDialog") as? MessageClickedDialog

    private val replyDialog: ReplyClickedDialog?
        get() = childFragmentManager.findFragmentByTag("replyDialog") as? ReplyClickedDialog

    private var languageIdentifier: LanguageIdentifier? = null
    private val translators = mutableMapOf<String, Translator>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentChatBinding.inflate(inflater, container, false)
        return binding.root
    }

    private fun showChatStatusBriefly() {
        val chatStatus = _binding?.chatStatus ?: return
        chatStatus.visibility = View.VISIBLE
        chatStatus.removeCallbacks(hideChatStatus)
        chatStatus.postDelayed(hideChatStatus, 5000)
    }

    /** Kept across updates so new totals do not restart the ticker. */
    private var predictionTickerLine = 0

    /** Runs until the card changes (collectLatest cancels it). */
    private suspend fun renderPredictionBanner(prediction: com.github.andreyasadchy.xtra.model.chat.Prediction) {
        val binding = _binding ?: return
        val outcomes = prediction.outcomes.orEmpty()
        val number = NumberFormat.getIntegerInstance()
        binding.predictionLabel.text = when (prediction.status) {
            "ACTIVE" -> getString(R.string.prediction_label)
            "RESOLVED", "RESOLVE_PENDING" -> outcomes.find { it.id == prediction.winningOutcomeId }?.title
                ?.let { getString(R.string.prediction_winner, it) } ?: getString(R.string.prediction_closed)
            "LOCKED" -> getString(R.string.prediction_closed)
            else -> getString(R.string.prediction_canceled)
        }
        val iconSize = (binding.predictionLabel.textSize * 1.25f).toInt()
        val icon = PredictionSheet.loadPointsIcon(requireContext(), viewModel.pointsPill.value?.iconUrl)
        fun pointsIcon(tint: Int) = (icon?.constantState?.newDrawable(resources)?.mutate()
            ?: androidx.core.content.ContextCompat.getDrawable(requireContext(), R.drawable.ic_channel_point_rewards)?.mutate()?.apply { setTint(tint) })
            ?.apply { setBounds(0, 0, iconSize, iconSize) }
        fun amount(value: Long, color: Int) = android.text.SpannableStringBuilder().apply {
            pointsIcon(color)?.let {
                append("\u00A0")
                setSpan(com.github.andreyasadchy.xtra.ui.view.CenteredImageSpan(it), 0, 1, 0)
                append(" ")
            }
            val start = length
            append(number.format(value))
            setSpan(android.text.style.ForegroundColorSpan(color), start, length, 0)
        }
        val points: CharSequence = if (outcomes.size == 2) {
            val separator = getString(R.string.prediction_points_pair, "\u0000", "\u0001")
            android.text.SpannableStringBuilder(separator).apply {
                val b = indexOf("\u0001")
                replace(b, b + 1, amount(outcomes[1].totalPoints?.toLong() ?: 0L, PredictionSheet.outcomeColor(1, 2)))
                val a = indexOf("\u0000")
                replace(a, a + 1, amount(outcomes[0].totalPoints?.toLong() ?: 0L, PredictionSheet.outcomeColor(0, 2)))
            }
        } else {
            android.text.SpannableStringBuilder(getString(R.string.prediction_total)).append(": ")
                .append(amount(outcomes.sumOf { it.totalPoints?.toLong() ?: 0L }, android.graphics.Color.WHITE))
        }
        val lines = listOf<CharSequence>(prediction.title.orEmpty(), points)
        val window = prediction.predictionWindowSeconds?.takeIf { it > 0 }?.let { it * 1000L }
        val endsAt = prediction.createdAt?.let { created -> window?.let { created + it } }
        binding.predictionProgress.isVisible = prediction.status == "ACTIVE" && endsAt != null
        val current = (binding.predictionTicker.currentView as? TextView)?.text
        if (current.isNullOrEmpty()) binding.predictionTicker.setCurrentText(lines[predictionTickerLine % lines.size])
        else if (current.toString() != lines[predictionTickerLine % lines.size].toString()) binding.predictionTicker.setCurrentText(lines[predictionTickerLine % lines.size])
        var sinceFlip = 0L
        while (true) {
            if (endsAt != null && window != null && prediction.status == "ACTIVE") {
                val left = (endsAt - System.currentTimeMillis()).coerceIn(0L, window)
                binding.predictionProgress.setProgressCompat((left * 1000 / window).toInt(), true)
            }
            delay(PREDICTION_TICK_MS)
            sinceFlip += PREDICTION_TICK_MS
            if (sinceFlip >= PREDICTION_FLIP_MS) {
                sinceFlip = 0
                predictionTickerLine = (predictionTickerLine + 1) % lines.size
                binding.predictionTicker.setText(lines[predictionTickerLine])
            }
        }
    }

    private fun bannerLine() = TextView(requireContext()).apply {
        setTextColor(android.graphics.Color.WHITE)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private var pollTickerLine = 0

    private suspend fun renderPollBanner(card: ChatCard<com.github.andreyasadchy.xtra.model.chat.Poll>) {
        val binding = _binding ?: return
        val poll = card.item
        val open = poll.status == "ACTIVE"
        binding.pollLabel.text = getString(if (open) R.string.poll_label else R.string.poll_ended)
        binding.pollButton.setText(if (open && poll.id?.let { viewModel.pollVotes.value[it] } == null) R.string.poll_vote else R.string.poll_results)
        val total = max(poll.totalVotes ?: 0, 1)
        val leader = poll.choices?.maxByOrNull { it.totalVotes ?: 0 }?.takeIf { (it.totalVotes ?: 0) > 0 }
        val lines = listOfNotNull<CharSequence>(
            poll.title.orEmpty(),
            leader?.let { getString(R.string.poll_leading, it.title.orEmpty(), ((it.totalVotes ?: 0) * 100.0 / total).roundToInt()) },
        )
        val window = poll.durationSeconds?.takeIf { it > 0 }?.let { it * 1000L }
        binding.pollProgress.isVisible = open && card.endsAt != null && window != null
        binding.pollTicker.setCurrentText(lines[pollTickerLine % lines.size])
        var sinceFlip = 0L
        while (true) {
            if (open && card.endsAt != null && window != null) {
                val left = (card.endsAt - SystemClock.elapsedRealtime()).coerceIn(0L, window)
                binding.pollProgress.setProgressCompat((left * 1000 / window).toInt(), true)
            }
            delay(PREDICTION_TICK_MS)
            sinceFlip += PREDICTION_TICK_MS
            if (sinceFlip >= PREDICTION_FLIP_MS && lines.size > 1) {
                sinceFlip = 0
                pollTickerLine = (pollTickerLine + 1) % lines.size
                binding.pollTicker.setText(lines[pollTickerLine])
            }
        }
    }

    fun openPoll() {
        if (!isAdded) return
        val channelId = requireArguments().getString(KEY_CHANNEL_ID)
        val channelLogin = requireArguments().getString(KEY_CHANNEL_LOGIN)
        if (channelId.isNullOrBlank() || channelLogin.isNullOrBlank() || viewModel.currentPoll.value == null) return
        if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag(PollSheet.TAG) == null) {
            PollSheet.newInstance(channelId, channelLogin).show(childFragmentManager, PollSheet.TAG)
        }
    }

    fun openPrediction() {
        if (!isAdded) return
        val channelId = requireArguments().getString(KEY_CHANNEL_ID)
        val channelLogin = requireArguments().getString(KEY_CHANNEL_LOGIN)
        if (channelId.isNullOrBlank() || channelLogin.isNullOrBlank() || viewModel.currentPrediction.value == null) return
        if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag(PredictionSheet.TAG) == null) {
            PredictionSheet.newInstance(channelId, channelLogin).show(childFragmentManager, PredictionSheet.TAG)
        }
    }

    fun currentPrediction() = if (isAdded) viewModel.currentPrediction else null

    fun currentPoll() = if (isAdded) viewModel.currentPoll else null

    fun pollEndsAt(): Long? = if (isAdded) viewModel.poll.card.value?.takeIf { it.item.id == viewModel.currentPoll.value?.id }?.endsAt else null

    fun pointsIconUrl(): String? = if (isAdded) viewModel.pointsPill.value?.iconUrl else null

    fun refreshPoints() {
        if (isAdded) viewModel.refreshPoints()
    }

    private suspend fun showTimeLeft(view: TextView, endsAt: Long) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            view.text = getString(R.string.remaining_time, DateUtils.formatElapsedTime(secondsUntil(endsAt, now)))
            delay(nextTickIn(endsAt, now) ?: return)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applyPipChrome()
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.notices.collect { showNotice(it) }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.integrity.collectLatest {
                    if (it != null &&
                        it != "done" &&
                        requireContext().prefs().getBoolean(C.ENABLE_INTEGRITY, false) &&
                        requireContext().prefs().getBoolean(C.USE_WEBVIEW_INTEGRITY, true)
                    ) {
                        IntegrityDialog.show(childFragmentManager, it)
                        viewModel.integrity.value = "done"
                    }
                }
            }
        }
        with(binding) {
            if (!requireContext().prefs().getBoolean(C.CHAT_DISABLE, false)) {
                val args = requireArguments()
                val channelId = args.getString(KEY_CHANNEL_ID)
                val channelLogin = args.getString(KEY_CHANNEL_LOGIN)
                val isLive = args.getBoolean(KEY_IS_LIVE)
                val accountLogin = requireContext().tokenPrefs().getString(C.USERNAME, null)
                val isLoggedIn = !accountLogin.isNullOrBlank() &&
                        (!TwitchApiHelper.getGQLHeaders(requireContext(), true)[C.HEADER_TOKEN].isNullOrBlank() ||
                                !TwitchApiHelper.getHelixHeaders(requireContext())[C.HEADER_TOKEN].isNullOrBlank())
                val chatUrl = args.getString(KEY_CHAT_URL)
                if (isLive || (args.getString(KEY_VIDEO_ID) != null && args.getInt(KEY_START_TIME) != -1) || chatUrl != null) {
                    val isFloatingMode = args.getBoolean("isFloatingMode", false)
                    val useHighVisibility = isFloatingMode && requireContext().prefs().getBoolean(C.FLOATING_CHAT_HIGH_VISIBILITY, true)
                    val enableMessaging = isLive && isLoggedIn
                    val sizeModifier = (requireContext().prefs().getInt(C.CHAT_SIZE_MODIFIER, 100).toFloat() / 100f)
                    adapter = ChatAdapter(
                        messages = viewModel.chatMessages,
                        localTwitchEmotes = viewModel.localTwitchEmotes,
                        thirdPartyEmotes = viewModel.thirdPartyEmoteIndex,
                        globalBadges = viewModel.globalBadges,
                        channelBadges = viewModel.channelBadges,
                        cheerEmotes = viewModel.cheerEmotes,
                        namePaints = viewModel.namePaints,
                        stvBadges = viewModel.stvBadges,
                        personalEmoteSets = viewModel.personalEmoteSets,
                        stvUsers = viewModel.stvUsers,
                        enableTimestamps = requireContext().prefs().getBoolean(C.CHAT_TIMESTAMPS, false),
                        timestampFormat = requireContext().prefs().getString(C.CHAT_TIMESTAMP_FORMAT, "0"),
                        firstMsgVisibility = requireContext().prefs().getString(C.CHAT_FIRSTMSG_VISIBILITY, "0")?.toIntOrNull() ?: 0,
                        firstChatMsg = getString(R.string.chat_first),
                        redeemedChatMsg = getString(R.string.redeemed),
                        redeemedNoMsg = getString(R.string.user_redeemed),
                        rewardChatMsg = getString(R.string.chat_reward),
                        replyMessage = getString(R.string.replying_to_message),
                        useRandomColors = requireContext().prefs().getBoolean(C.CHAT_RANDOMCOLOR, true),
                        useReadableColors = requireContext().prefs().getBoolean(C.CHAT_THEME_ADAPTED_USERNAME_COLOR, true),
                        isLightTheme = requireContext().obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.isLightTheme)).use {
                            it.getBoolean(0, false)
                        },
                        nameDisplay = requireContext().prefs().getString(C.UI_NAME_DISPLAY, "0"),
                        useBoldNames = requireContext().prefs().getBoolean(C.CHAT_BOLDNAMES, false),
                        showNamePaints = requireContext().prefs().getBoolean(C.CHAT_SHOW_PAINTS, true),
                        showStvBadges = requireContext().prefs().getBoolean(C.CHAT_SHOW_STV_BADGES, true),
                        showPersonalEmotes = requireContext().prefs().getBoolean(C.CHAT_SHOW_PERSONAL_EMOTES, true),
                        showSystemMessageEmotes = requireContext().prefs().getBoolean(C.CHAT_SYSTEM_MESSAGE_EMOTES, true),
                        chatUrl = chatUrl,
                        getEmoteBytes = viewModel::getEmoteBytes,
                        backgroundColor = MaterialColors.getColor(requireView(), com.google.android.material.R.attr.colorSurface),
                        dialogBackgroundColor = MaterialColors.getColor(
                            requireView(),
                            if (requireContext().prefs().getBoolean(C.UI_THEME_MATERIAL3, true)) {
                                com.google.android.material.R.attr.colorSurfaceContainerLow
                            } else {
                                com.google.android.material.R.attr.colorSurface
                            }
                        ),
                        messageTextSize = (requireContext().prefs().getString(C.CHAT_TEXT_SIZE, "14")?.toFloatOrNull() ?: 14f) * sizeModifier,
                        emoteSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, (requireContext().prefs().getString(C.CHAT_EMOTE_SIZE, "29.5")?.toFloatOrNull() ?: 29.5f) * sizeModifier, resources.displayMetrics).toInt(),
                        badgeSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, (requireContext().prefs().getString(C.CHAT_BADGE_SIZE, "18.5")?.toFloatOrNull() ?: 18.5f) * sizeModifier, resources.displayMetrics).toInt(),
                        emoteQuality = requireContext().prefs().getString(C.CHAT_IMAGE_QUALITY, "4") ?: "4",
                        animateGifs = requireContext().prefs().getBoolean(C.ANIMATED_EMOTES, true),
                        enableOverlayEmotes = requireContext().prefs().getBoolean(C.CHAT_ZEROWIDTH, true),
                        translateMessage = this@ChatFragment::onTranslateMessageClicked,
                        showLanguageDownloadDialog = this@ChatFragment::showLanguageDownloadDialog,
                        channelId = channelId,
                        useHighVisibility = useHighVisibility,
                        loggedInUser = if (enableMessaging) accountLogin else null,
                        messageClickListener = { channelId ->
                            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editText.windowToken, 0)
                            editText.clearFocus()
                            MessageClickedDialog.newInstance(enableMessaging, channelId, channelLogin).show(this@ChatFragment.childFragmentManager, "messageDialog")
                        },
                        replyClickListener = {
                            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editText.windowToken, 0)
                            editText.clearFocus()
                            ReplyClickedDialog.newInstance(enableMessaging).show(this@ChatFragment.childFragmentManager, "replyDialog")
                        },
                        imageClickListener = { url, name, format, isAnimated, source, thirdParty, emoteId ->
                            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editText.windowToken, 0)
                            editText.clearFocus()
                            ImageClickedDialog.newInstance(url, name, format, isAnimated, source, thirdParty, emoteId).show(this@ChatFragment.childFragmentManager, "imageDialog")
                        },
                        channelLogin = channelLogin,
                        svagaRepository = svagaRepository,
                        svagaBadgeClickListener = { badge ->
                            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editText.windowToken, 0)
                            editText.clearFocus()
                            if (!childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag(SvagaBadgeCardDialog.TAG) == null) {
                                SvagaBadgeCardDialog.newInstance(badge.page, badge.title, badge.url, badge.rarity)
                                    .show(this@ChatFragment.childFragmentManager, SvagaBadgeCardDialog.TAG)
                            }
                        },
                        enableZebraStripes = requireContext().prefs().getBoolean(C.CHAT_ZEBRA_STRIPES, false),
                    ).apply {
                        useDarkOverlay = isFloatingMode
                    }
                    recyclerView.let {
                        it.adapter = adapter
                        it.itemAnimator = null
                        it.layoutManager = LinearLayoutManager(context).apply { stackFromEnd = true }
                        it.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                                super.onScrollStateChanged(recyclerView, newState)
                                isChatTouched = newState == RecyclerView.SCROLL_STATE_DRAGGING
                                val offset = recyclerView.computeVerticalScrollOffset()
                                if (offset < 0) {
                                    btnDown.isVisible = false
                                } else {
                                    val extent = recyclerView.computeVerticalScrollExtent()
                                    val range = recyclerView.computeVerticalScrollRange()
                                    val percentage = (100f * offset / (range - extent).toFloat())
                                    btnDown.isVisible = percentage < 100f
                                }
                                if (btnDown.isGone) setUnseen(0)
                                if (showChatStatus && chatStatus.isGone) {
                                    showChatStatusBriefly()
                                }
                            }
                        })
                    }
                    // Holding a line freezes the chat so a long press lands on it.
                    recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
                        private var downY = 0f
                        private val slop = android.view.ViewConfiguration.get(requireContext()).scaledTouchSlop
                        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                            when (e.actionMasked) {
                                MotionEvent.ACTION_DOWN -> { downY = e.y; fingerResting = true }
                                MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(e.y - downY) > slop) fingerResting = false
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    val wasResting = fingerResting
                                    fingerResting = false
                                    if (wasResting && btnDown.isGone) rv.post { scrollToNewest() }
                                }
                            }
                            return false
                        }
                    })
                    btnDown.setOnClickListener {
                        setUnseen(0)
                        view.post {
                            val lastIndex = synchronized(viewModel.chatMessages) {
                                viewModel.chatMessages.lastIndex
                            }
                            recyclerView.scrollToPosition(lastIndex)
                            it.visibility = View.GONE
                        }
                    }
                    val rewardAccess = isLive && rewardSessions.current(channelId, channelLogin).canRedeem
                    channelRewards.isVisible = isLive && (enableMessaging || rewardAccess) && !channelId.isNullOrBlank() && !channelLogin.isNullOrBlank()
                    // A web-only account can redeem even when the existing TV/Helix chat composer cannot send.
                    if (!enableMessaging && rewardAccess) {
                        editText.isVisible = false
                        emotes.isVisible = false
                        inputBox.isVisible = false
                        messageView.isVisible = !isFloatingMode &&
                                ((view.parent?.parent?.parent?.parent as? View)?.id != R.id.slidingLayout || requireContext().prefs().getBoolean(C.KEY_CHAT_BAR_VISIBLE, true))
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.pointsPill.collectLatest { pill -> renderPointsPill(pill) }
                        }
                    }
                    channelRewards.setOnClickListener {
                        if (!channelId.isNullOrBlank() && !channelLogin.isNullOrBlank() &&
                            !childFragmentManager.isStateSaved && childFragmentManager.findFragmentByTag(ChannelPointsDialog.TAG) == null) {
                            ChannelPointsDialog.newInstance(channelId, channelLogin).showNow(childFragmentManager, ChannelPointsDialog.TAG)
                        }
                    }
                    if (enableMessaging) {
                        viewModel.loadRecentEmotes()
                        viewLifecycleOwner.lifecycleScope.launch {
                            repeatOnLifecycle(Lifecycle.State.STARTED) {
                                viewModel.hasRecentEmotes.collectLatest {
                                    if (it) {
                                        hasRecentEmotes = true
                                    }
                                }
                            }
                        }
                        autoCompleteAdapter = AutoCompleteAdapter(
                            requireContext(),
                            R.layout.auto_complete_emotes_list_item,
                            R.id.name,
                            viewModel.autoCompleteList,
                            favoritesProvider = { favoriteEmotesManager.favorites.value },
                            aliasLookup = { login -> svagaRepository.aliasManager.getAlias(login) },
                        ).apply {
                            setNotifyOnChange(false)
                            editText.setAdapter(this)

                            var previousSize = 0
                            editText.setOnFocusChangeListener { _, hasFocus ->
                                if (hasFocus && count != previousSize) {
                                    previousSize = count
                                    notifyDataSetChanged()
                                }
                                setNotifyOnChange(hasFocus)
                            }
                        }
                        editText.addTextChangedListener(onTextChanged = { text, _, _, _ ->
                            if (text?.isNotBlank() == true) {
                                send.visibility = View.VISIBLE
                                clear.visibility = View.VISIBLE
                            } else {
                                send.visibility = View.GONE
                                clear.visibility = View.GONE
                            }
                        })
                        editText.setTokenizer(SpaceTokenizer())
                        editText.setOnKeyListener { _, keyCode, event ->
                            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                                sendMessage()
                            } else {
                                false
                            }
                        }
                        clear.setOnClickListener {
                            val text = editText.text.toString().trimEnd()
                            editText.setText(text.substring(0, max(text.lastIndexOf(' '), 0)))
                            editText.setSelection(editText.length())
                        }
                        clear.setOnLongClickListener {
                            editText.text.clear()
                            true
                        }
                        replyView.visibility = View.GONE
                        send.setOnClickListener { sendMessage() }
                        if (isFloatingMode ||
                            ((view.parent?.parent?.parent?.parent as? View)?.id == R.id.slidingLayout && !requireContext().prefs().getBoolean(C.KEY_CHAT_BAR_VISIBLE, true))) {
                            messageView.visibility = View.GONE
                        } else {
                            messageView.visibility = View.VISIBLE
                        }
                        if (requireContext().prefs().getBoolean(C.CHAT_SWIPE_TO_REPLY, true)) {
                            attachSwipeToReply(recyclerView)
                        }
                        viewPager.adapter = object : FragmentStateAdapter(this@ChatFragment) {
                            override fun getItemCount(): Int = EmotesFragment.TAB_COUNT

                            override fun createFragment(position: Int): Fragment {
                                return EmotesFragment.newInstance(position)
                            }
                        }
                        viewPager.offscreenPageLimit = 2
                        viewPager.reduceDragSensitivity()
                        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
                            tab.text = when (position) {
                                EmotesFragment.TAB_RECENT -> getString(R.string.recent_emotes)
                                EmotesFragment.TAB_FAVORITES -> "★ ${getString(R.string.favorite_emotes)}"
                                EmotesFragment.TAB_CHANNEL_STV -> "7TV"
                                EmotesFragment.TAB_CHANNEL_BTTV_FFZ -> "BTTV/FFZ"
                                EmotesFragment.TAB_TWITCH -> "Twitch"
                                else -> getString(R.string.global_emotes)
                            }
                        }.attach()
                        setupEmotePickerSearch()
                        emotes.setOnClickListener {
                            if (emoteMenu.isGone) {
                                if (!hasRecentEmotes && favoriteEmotesManager.favorites.value.isEmpty() && viewPager.currentItem == EmotesFragment.TAB_RECENT) {
                                    viewPager.setCurrentItem(EmotesFragment.TAB_CHANNEL_STV, false)
                                }
                                toggleEmoteMenu(true)
                            } else {
                                toggleEmoteMenu(false)
                            }
                        }
                        messagingEnabled = true
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.roomState.collectLatest { roomState ->
                                if (roomState != null) {
                                    when (roomState.emote) {
                                        "0" -> textEmote.visibility = View.GONE
                                        "1" -> textEmote.visibility = View.VISIBLE
                                    }
                                    if (roomState.followers != null) {
                                        when (roomState.followers) {
                                            "-1" -> textFollowers.visibility = View.GONE
                                            "0" -> {
                                                textFollowers.text = getString(R.string.room_followers)
                                                textFollowers.visibility = View.VISIBLE
                                            }
                                            else -> {
                                                textFollowers.text = getString(
                                                    R.string.room_followers_min,
                                                    TwitchApiHelper.getDurationFromSeconds(requireContext(), (roomState.followers.toInt() * 60).toString())
                                                )
                                                textFollowers.visibility = View.VISIBLE
                                            }
                                        }
                                    }
                                    when (roomState.unique) {
                                        "0" -> textUnique.visibility = View.GONE
                                        "1" -> textUnique.visibility = View.VISIBLE
                                    }
                                    if (roomState.slow != null) {
                                        when (roomState.slow) {
                                            "0" -> textSlow.visibility = View.GONE
                                            else -> {
                                                textSlow.text = getString(
                                                    R.string.room_slow,
                                                    TwitchApiHelper.getDurationFromSeconds(requireContext(), roomState.slow)
                                                )
                                                textSlow.visibility = View.VISIBLE
                                            }
                                        }
                                    }
                                    when (roomState.subs) {
                                        "0" -> textSubs.visibility = View.GONE
                                        "1" -> textSubs.visibility = View.VISIBLE
                                    }
                                    if (textEmote.isGone && textFollowers.isGone && textUnique.isGone && textSlow.isGone && textSubs.isGone) {
                                        showChatStatus = false
                                        chatStatus.removeCallbacks(hideChatStatus)
                                        chatStatus.visibility = View.GONE
                                    } else {
                                        showChatStatus = true
                                        showChatStatusBriefly()
                                    }
                                    viewModel.roomState.value = null
                                }
                            }
                        }
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.reloadMessages.collectLatest {
                                if (it) {
                                    adapter?.let { adapter ->
                                        val size = synchronized(viewModel.chatMessages) {
                                            viewModel.chatMessages.size
                                        }
                                        adapter.notifyItemRangeChanged(0, size)
                                    }
                                    messageDialog?.adapter?.let { adapter ->
                                        val size = synchronized(adapter.messages) {
                                            adapter.messages.size
                                        }
                                        adapter.notifyItemRangeChanged(0, size)
                                    }
                                    replyDialog?.adapter?.let { adapter ->
                                        val size = synchronized(adapter.messages) {
                                            adapter.messages.size
                                        }
                                        adapter.notifyItemRangeChanged(0, size)
                                    }
                                    viewModel.reloadMessages.value = false
                                }
                            }
                        }
                    }
                    // Cards render from their state; the view model owns every transition.
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.raid.card.collectLatest { card ->
                                val raid = card?.item
                                if (raid == null) {
                                    raidLayout.visibility = View.GONE
                                } else if (raid.openStream) {
                                    if (requireContext().prefs().getBoolean(C.CHAT_RAIDS_AUTO_SWITCH, true) && parentFragment is PlayerFragment) {
                                        (requireActivity() as? MainActivity)?.startStream(
                                            Stream(
                                                channelId = raid.targetId,
                                                channelLogin = raid.targetLogin,
                                                channelName = raid.targetName,
                                                channelImageURL = raid.targetImageURL,
                                            )
                                        )
                                    }
                                    raidLayout.visibility = View.GONE
                                    viewModel.raid.close()
                                } else {
                                    raidLayout.visibility = View.VISIBLE
                                    raidLayout.setOnClickListener { viewModel.raidClicked.value = raid }
                                    requireContext().imageLoader.enqueue(
                                        ImageRequest.Builder(requireContext()).apply {
                                            data(raid.targetImage)
                                            if (requireContext().prefs().getBoolean(C.UI_ROUNDUSERIMAGE, true)) {
                                                transformations(CircleCropTransformation())
                                            }
                                            crossfade(true)
                                            target(raidImage)
                                        }.build()
                                    )
                                    raidClose.setOnClickListener { viewModel.raid.close() }
                                    raidText.text = getString(
                                        R.string.raid_text,
                                        if (raid.targetLogin != null && !raid.targetLogin.equals(raid.targetName, true)) {
                                            when (requireContext().prefs().getString(C.UI_NAME_DISPLAY, "0")) {
                                                "0" -> "${raid.targetName}(${raid.targetLogin})"
                                                "1" -> raid.targetName
                                                else -> raid.targetLogin
                                            }
                                        } else {
                                            raid.targetName
                                        },
                                        raid.viewerCount
                                    )
                                }
                            }
                        }
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.raidClicked.collectLatest {
                                if (it != null) {
                                    (requireActivity() as? MainActivity)?.startStream(
                                        Stream(
                                            channelId = it.targetId,
                                            channelLogin = it.targetLogin,
                                            channelName = it.targetName,
                                            channelImageURL = it.targetImageURL,
                                        )
                                    )
                                    viewModel.raidClicked.value = null
                                }
                            }
                        }
                    }
                    pollClose.setOnClickListener { viewModel.poll.close() }
                    pollButton.setOnClickListener { openPoll() }
                    pollLayout.setOnClickListener { openPoll() }
                    pollTicker.setFactory { bannerLine() }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.poll.card.collectLatest { card ->
                                pollLayout.isVisible = card != null
                                if (card != null) renderPollBanner(card)
                            }
                        }
                    }
                    predictionClose.setOnClickListener { viewModel.prediction.close() }
                    predictionButton.setOnClickListener { openPrediction() }
                    predictionLayout.setOnClickListener { openPrediction() }
                    predictionTicker.setFactory { bannerLine() }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.prediction.card.collectLatest { card ->
                                predictionLayout.isVisible = card != null
                                if (card != null) renderPredictionBanner(card.item)
                            }
                        }
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.playbackMessage.collectLatest {
                                if (it != null) {
                                    if (it.live != null) {
                                        (parentFragment as? PlayerFragment)?.updateLiveStatus(it.live, it.serverTime, channelLogin)
                                    }
                                    (parentFragment as? PlayerFragment)?.updateViewerCount(it.viewers)
                                }
                            }
                        }
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.streamInfo.collectLatest {
                                if (it != null) {
                                    (parentFragment as? PlayerFragment)?.updateStreamInfo(it.title, it.gameId, null, it.gameName)
                                }
                            }
                        }
                    }
                    // Set until onDestroyView, so the adapter also hears about changes made while stopped.
                    viewModel.messageListener = ::onChatMessagesChanged
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.updateUserMessages.collectLatest { userId ->
                                adapter?.let { adapter ->
                                    synchronized(viewModel.chatMessages) {
                                        viewModel.chatMessages.mapIndexedNotNull { index, message ->
                                            if (message.userId != null && message.userId == userId) {
                                                index
                                            } else null
                                        }
                                    }.forEach {
                                        adapter.notifyItemChanged(it)
                                    }
                                }
                                messageDialog?.updateUserMessages(userId)
                                replyDialog?.updateUserMessages(userId)
                            }
                        }
                    }
                    viewLifecycleOwner.lifecycleScope.launch {
                        repeatOnLifecycle(Lifecycle.State.STARTED) {
                            viewModel.updateLoginMessages.collectLatest { targetLogin ->
                                adapter?.let { chatAdapter ->
                                    synchronized(viewModel.chatMessages) {
                                        viewModel.chatMessages.mapIndexedNotNull { index, message ->
                                            if (message.userLogin?.equals(targetLogin, ignoreCase = true) == true ||
                                                message.reply?.userLogin?.equals(targetLogin, ignoreCase = true) == true
                                            ) {
                                                index
                                            } else null
                                        }
                                    }.forEach {
                                        chatAdapter.notifyItemChanged(it)
                                    }
                                }
                            }
                        }
                    }
                    if (requireContext().prefs().getBoolean(C.CHAT_TRANSLATE, false) && channelId != null && Build.SUPPORTED_64_BIT_ABIS.firstOrNull() == "arm64-v8a") {
                        viewLifecycleOwner.lifecycleScope.launch {
                            repeatOnLifecycle(Lifecycle.State.STARTED) {
                                viewModel.translateAllMessages.collectLatest {
                                    if (it != null) {
                                        adapter?.translateAllMessages = it
                                        viewModel.translateAllMessages.value = null
                                    }
                                }
                            }
                        }
                        viewModel.checkTranslateAllMessages(channelId)
                    }
                    if (chatUrl != null) {
                        viewModel.startReplay(
                            channelId = channelId,
                            channelLogin = channelLogin,
                            chatUrl = chatUrl,
                            getCurrentPosition = (parentFragment as PlayerFragment)::getCurrentPosition,
                            getCurrentSpeed = (parentFragment as PlayerFragment)::getCurrentSpeed
                        )
                    }
                } else {
                    chatReplayUnavailable.visibility = View.VISIBLE
                }
            }
            if ((view.parent?.parent?.parent?.parent as? View)?.id != R.id.slidingLayout) {
                ViewCompat.setOnApplyWindowInsetsListener(view) { _, windowInsets ->
                    if (activity?.findViewById<LinearLayout>(R.id.navBarContainer)?.isVisible == false) {
                        val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
                        view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                            bottomMargin = insets.bottom
                        }
                    }
                    WindowInsetsCompat.CONSUMED
                }
            }
        }
    }

    override fun initialize() {
        if (!requireContext().prefs().getBoolean(C.CHAT_DISABLE, false)) {
            val args = requireArguments()
            val channelId = args.getString(KEY_CHANNEL_ID)
            val channelLogin = args.getString(KEY_CHANNEL_LOGIN)
            if (args.getBoolean(KEY_IS_LIVE)) {
                viewModel.startLive(requireContext().prefs().getString(C.NETWORK_LIBRARY, "OkHttp"), channelId, channelLogin, args.getString(KEY_CHANNEL_NAME), args.getString(KEY_STREAM_ID))
            } else {
                val videoId = args.getString(KEY_VIDEO_ID)
                val startTime = args.getInt(KEY_START_TIME)
                if (videoId != null && startTime != -1) {
                    viewModel.startReplay(
                        channelId = channelId,
                        channelLogin = channelLogin,
                        videoId = videoId,
                        startTime = startTime,
                        getCurrentPosition = (parentFragment as PlayerFragment)::getCurrentPosition,
                        getCurrentSpeed = (parentFragment as PlayerFragment)::getCurrentSpeed
                    )
                }
            }
        }
    }

    private fun onChatMessagesChanged(changes: List<ChatMessageStore.Change>) {
        val adapter = adapter ?: return
        val messageDialog = messageDialog
        val replyDialog = replyDialog
        var added = false
        var appended = 0
        changes.forEach { change ->
            when (change) {
                is ChatMessageStore.Change.Appended -> {
                    if (change.removedFromHead > 0) {
                        adapter.notifyItemRangeRemoved(0, change.removedFromHead)
                    }
                    adapter.notifyItemRangeInserted(change.insertedAt, change.messages.size)
                    appended += change.messages.size
                    change.messages.forEach { message ->
                        messageDialog?.newMessage(message)
                        replyDialog?.newMessage(message)
                    }
                    added = true
                }
                is ChatMessageStore.Change.Prepended -> {
                    adapter.notifyItemRangeInserted(0, change.messages.size)
                    messageDialog?.addMessages(change.messages)
                    replyDialog?.addMessages(change.messages)
                    added = true
                }
                is ChatMessageStore.Change.Cleared -> adapter.notifyItemRangeRemoved(0, change.count)
            }
        }
        if (added && (pipMode || (!isChatTouched && !fingerResting && binding.btnDown.isGone)) && adapter.itemCount > 0) {
            binding.recyclerView.scrollToPosition(adapter.itemCount - 1)
        } else if (appended > 0 && !pipMode && binding.btnDown.isVisible) {
            setUnseen(unseenMessages + appended)
        }
    }

    private fun scrollToNewest() {
        val count = adapter?.itemCount ?: return
        if (count > 0) _binding?.recyclerView?.scrollToPosition(count - 1)
    }

    private fun setUnseen(count: Int) {
        unseenMessages = count
        val button = _binding?.btnDown ?: return
        button.text = if (count > 0) {
            resources.getQuantityString(R.plurals.chat_new_messages, count, java.text.NumberFormat.getIntegerInstance().format(count))
        } else getString(R.string.scroll_down)
    }

    fun showNotice(text: CharSequence) {
        _binding?.chatToast?.show(text)
    }

    override fun onResume() {
        super.onResume()
        val args = requireArguments()
        val channelId = args.getString(KEY_CHANNEL_ID)
        val channelLogin = args.getString(KEY_CHANNEL_LOGIN)
        if (args.getBoolean(KEY_IS_LIVE)) {
            viewModel.resumeLive(channelId, channelLogin)
        } else {
            viewModel.resumeReplay(
                channelId = channelId,
                channelLogin = channelLogin,
                chatUrl = args.getString(KEY_CHAT_URL),
                videoId = args.getString(KEY_VIDEO_ID),
                startTime = args.getInt(KEY_START_TIME),
                getCurrentPosition = (parentFragment as PlayerFragment)::getCurrentPosition,
                getCurrentSpeed = (parentFragment as PlayerFragment)::getCurrentSpeed
            )
        }
    }

    fun supportsPipMode() = _binding != null && adapter != null

    /** Keep the existing list and drafts; PiP displays messages without chat actions. */
    fun setPipMode(enabled: Boolean) {
        if (pipMode == enabled) return
        pipMode = enabled
        applyPipChrome()
        if (enabled) {
            _binding?.let {
                it.root.clearFocus()
                val count = it.recyclerView.adapter?.itemCount ?: 0
                if (count > 0) it.recyclerView.scrollToPosition(count - 1)
            }
        } else {
            // PiP followed the newest message without a scroll-state transition.
            // Restore normal following instead of retaining the old scrolled-up flag.
            isChatTouched = false
            _binding?.btnDown?.visibility = View.GONE
        }
    }

    private fun applyPipChrome() {
        _binding?.let {
            it.root.firstChildOnly = pipMode
            it.chatContentColumn.firstChildOnly = pipMode
            it.chatViewportFrame.firstChildOnly = pipMode
        }
    }

    fun debugSections(): List<DebugSection> = if (isAdded) viewModel.debugSections() else emptyList()

    fun isActive(): Boolean? {
        return viewModel.isActive()
    }

    fun disconnect() {
        viewModel.disconnect()
    }

    private fun renderPointsPill(pill: ChatViewModel.PointsPill?) {
        val binding = _binding ?: return
        val icon = pill?.iconUrl
        if (icon != null && binding.pointsIcon.tag != icon) {
            binding.pointsIcon.tag = icon
            binding.pointsIcon.imageTintList = null
            SvagaHubUi.loadImage(binding.pointsIcon, icon)
        }
        val text = when {
            pill == null -> null
            pill.free -> "∞"
            pill.balance != null -> compactPoints(pill.balance)
            else -> null
        }
        binding.pointsBalance.isVisible = text != null
        binding.pointsBalance.text = text
        binding.channelRewards.contentDescription = listOfNotNull(getString(R.string.channel_rewards_title), text).joinToString(", ")
    }

    private fun compactPoints(value: Int): String {
        val number = java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        return when {
            value >= 1_000_000 -> getString(R.string.points_millions, number.format(value / 1_000_000.0))
            value >= 10_000 -> getString(R.string.points_thousands, number.format(value / 1_000.0))
            else -> java.text.NumberFormat.getIntegerInstance().format(value)
        }
    }

    fun broadcasterLook(): Pair<String?, String?>? = if (isAdded) viewModel.broadcasterColor to viewModel.broadcasterBadgeUrl() else null

    fun updatePointsBalance(balance: Int, free: Boolean, iconUrl: String?) {
        if (isAdded) viewModel.updatePointsBalance(balance, free, iconUrl)
    }

    /** Null when signed out. */
    fun selfInfo(): ChatSelfInfo? = if (isAdded) viewModel.selfInfo(arguments?.getString(KEY_CHANNEL_LOGIN)) else null

    fun reconnect() {
        val channelLogin = requireArguments().getString(KEY_CHANNEL_LOGIN)
        if (channelLogin != null) {
            viewModel.startLiveChat(requireArguments().getString(KEY_CHANNEL_ID), channelLogin)
            if (requireContext().prefs().getBoolean(C.CHAT_RECENT, true)) {
                viewModel.loadRecentMessages(requireContext().prefs().getString(C.NETWORK_LIBRARY, "OkHttp"), channelLogin)
            }
        }
        viewModel.autoReconnect = true
    }

    fun reloadEmotes() {
        viewModel.reloadEmotes(
            requireArguments().getString(KEY_CHANNEL_ID),
            requireArguments().getString(KEY_CHANNEL_LOGIN)
        )
    }

    fun startReplayChatLoad() {
        viewModel.startReplayChatLoad()
    }

    fun updatePosition(position: Long) {
        viewModel.updatePosition(position)
    }

    fun updateSpeed(speed: Float) {
        viewModel.updateSpeed(speed)
    }

    fun updateStreamId(id: String?) {
        viewModel.streamId = id
    }

    fun getTranslateAllMessages(): Boolean {
        return viewModel.translateAllMessages.value == true
    }

    fun toggleTranslateAllMessages(enable: Boolean) {
        viewModel.translateAllMessages.value = enable
    }

    fun emoteMenuIsVisible() = binding.emoteMenu.isVisible

    fun toggleEmoteMenu(enable: Boolean) {
        if (enable) {
            binding.emoteMenu.visibility = View.VISIBLE
        } else {
            binding.emoteMenu.visibility = View.GONE
        }
        toggleBackPressedCallback(enable)
    }

    fun toggleBackPressedCallback(enable: Boolean) {
        if (enable) {
            requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backPressedCallback)
        } else {
            backPressedCallback.remove()
        }
    }

    fun appendEmote(emote: Emote) {
        binding.editText.text.append(emote.name).append(' ')
    }

    fun onEmoteLongPressed(emote: Emote) {
        if (!childFragmentManager.isStateSaved) {
            ImageClickedDialog.newInstance(
                url = emote.url4x ?: emote.url3x ?: emote.url2x ?: emote.url1x,
                name = emote.name,
                format = emote.format,
                isAnimated = emote.isAnimated,
                source = emote.source,
                thirdParty = emote.thirdParty,
                emoteId = null,
                isOverlay = emote.isOverlayEmote,
                canFavorite = true,
            ).show(childFragmentManager, "imageDialog")
        }
    }

    private fun setupEmotePickerSearch() {
        with(binding) {
            val emoteQuality = requireContext().prefs().getString(C.CHAT_IMAGE_QUALITY, "4") ?: "4"
            val searchAdapter = EmotesAdapter(
                fragment = this@ChatFragment,
                clickListener = { appendEmote(it) },
                emoteQuality = emoteQuality,
                longClickListener = { onEmoteLongPressed(it) },
            )
            val columnWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 50f, resources.displayMetrics).toInt()
            emoteSearchRecycler.itemAnimator = null
            emoteSearchRecycler.layoutManager = GridAutofitLayoutManager(requireContext(), columnWidth)
            emoteSearchRecycler.adapter = searchAdapter

            emoteSearchClear.setOnClickListener {
                emoteSearchInput.text?.clear()
            }

            emoteSearchInput.addTextChangedListener(onTextChanged = { text, _, _, _ ->
                val query = text?.toString()?.trim().orEmpty()
                emoteSearchClear.isVisible = query.isNotEmpty()
                if (query.isEmpty()) {
                    emoteSearchRecycler.visibility = View.GONE
                    tabLayout.visibility = View.VISIBLE
                    viewPager.visibility = View.VISIBLE
                } else {
                    tabLayout.visibility = View.GONE
                    viewPager.visibility = View.GONE
                    emoteSearchRecycler.visibility = View.VISIBLE
                    val personal = viewModel.userStvEmoteSetId?.let { setId ->
                        synchronized(viewModel.personalEmoteSets) {
                            viewModel.personalEmoteSets[setId]
                        }
                    } ?: emptyList()
                    val twitch = synchronized(viewModel.userEmotes) { viewModel.userEmotes.toList() }
                    val thirdParty = synchronized(viewModel.thirdPartyEmotes) { viewModel.thirdPartyEmotes.toList() }
                    val results = EmotePickerSearch.filterEmotes(
                        emotes = personal + thirdParty + twitch,
                        rawQuery = query,
                        favorites = favoriteEmotesManager.favorites.value,
                    )
                    searchAdapter.submitList(results)
                }
            })
        }
    }

    private fun attachSwipeToReply(targetRecyclerView: RecyclerView) {
        val maxSwipePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 60f, resources.displayMetrics)
        val triggerSwipePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 42f, resources.displayMetrics)

        val callback = object : ItemTouchHelper.Callback() {
            private var armedHolder: RecyclerView.ViewHolder? = null
            private var hapticFired = false

            override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
                if (pipMode) return 0
                val pos = viewHolder.bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return 0
                val msg = adapter?.getMessageAt(pos) ?: return 0
                val canReply = !msg.isReply && !msg.id.isNullOrBlank() && !msg.userLogin.isNullOrBlank() && !msg.message.isNullOrBlank()
                return if (canReply) makeMovementFlags(0, ItemTouchHelper.LEFT) else 0
            }

            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float = 2.0f

            override fun getSwipeEscapeVelocity(defaultValue: Float): Float = Float.MAX_VALUE

            override fun onChildDraw(
                c: android.graphics.Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean,
            ) {
                val clampedDx = dX.coerceIn(-maxSwipePx, 0f)
                if (isCurrentlyActive) {
                    if (-clampedDx >= triggerSwipePx) {
                        armedHolder = viewHolder
                        if (!hapticFired) {
                            hapticFired = true
                            viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                    } else if (-clampedDx < triggerSwipePx * 0.7f) {
                        armedHolder = null
                        hapticFired = false
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, clampedDx, dY, actionState, isCurrentlyActive)
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                val shouldReply = armedHolder === viewHolder
                armedHolder = null
                hapticFired = false
                if (shouldReply) {
                    val pos = viewHolder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) {
                        adapter?.getMessageAt(pos)?.let { msg ->
                            onReplyClicked(msg.id, msg.userLogin, msg.userName, msg.message)
                        }
                    }
                }
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(targetRecyclerView)
    }

    /**
     * Update the high visibility mode for the chat adapter.
     * Called when the chat is reparented between sidebar and floating modes.
     * High visibility (bold text + shadow) should only apply to floating chat.
     */
    fun updateHighVisibility(isFloating: Boolean) {
        adapter?.let { chatAdapter ->
            val useHighVisibility = isFloating && requireContext().prefs().getBoolean(C.FLOATING_CHAT_HIGH_VISIBILITY, true)
            val useDarkOverlay = isFloating
            if (chatAdapter.useHighVisibility != useHighVisibility || chatAdapter.useDarkOverlay != useDarkOverlay) {
                chatAdapter.useHighVisibility = useHighVisibility
                chatAdapter.useDarkOverlay = useDarkOverlay
                chatAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun sendMessage(replyId: String? = null): Boolean {
        with(binding) {
            (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(editText.windowToken, 0)
            editText.clearFocus()
            toggleEmoteMenu(false)
            replyView.visibility = View.GONE
            send.setOnClickListener { sendMessage() }
            editText.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                    sendMessage()
                } else {
                    false
                }
            }
            val text = editText.text.trim()
            editText.text.clear()
            return if (text.isNotEmpty()) {
                viewModel.send(
                    message = text,
                    replyId = replyId,
                    networkLibrary = requireContext().prefs().getString(C.NETWORK_LIBRARY, "OkHttp"),
                    gqlHeaders = TwitchApiHelper.getGQLHeaders(requireContext(), true),
                    helixHeaders = TwitchApiHelper.getHelixHeaders(requireContext()),
                    accountId = requireContext().tokenPrefs().getString(C.USER_ID, null),
                    channelId = requireArguments().getString(KEY_CHANNEL_ID),
                    channelLogin = requireArguments().getString(KEY_CHANNEL_LOGIN),
                    useApiCommands = requireContext().prefs().getBoolean(C.DEBUG_API_COMMANDS, true),
                    useApiChatMessages = requireContext().prefs().getBoolean(C.DEBUG_API_CHAT_MESSAGES, true),
                    enableIntegrity = requireContext().prefs().getBoolean(C.ENABLE_INTEGRITY, false),
                )
                val lastIndex = synchronized(viewModel.chatMessages) {
                    viewModel.chatMessages.lastIndex
                }
                recyclerView.scrollToPosition(lastIndex)
                true
            } else {
                false
            }
        }
    }

    override fun onCreateMessageClickedChatAdapter(): MessageClickedChatAdapter? {
        return adapter?.createMessageClickedChatAdapter()
    }

    override fun onCreateReplyClickedChatAdapter(): ReplyClickedChatAdapter? {
        return adapter?.createReplyClickedChatAdapter()
    }

    override fun onReplyClicked(replyId: String?, userLogin: String?, userName: String?, message: String?) {
        with(binding) {
            if (!replyId.isNullOrBlank()) {
                messageDialog?.dismiss()
                replyView.visibility = View.VISIBLE
                replyText.text = message?.let {
                    val name = if (userName != null && userLogin != null && !userLogin.equals(userName, true)) {
                        when (requireContext().prefs().getString(C.UI_NAME_DISPLAY, "0")) {
                            "0" -> "${userName}(${userLogin})"
                            "1" -> userName
                            else -> userLogin
                        }
                    } else {
                        userName ?: userLogin
                    }
                    getString(R.string.replying_to_message, name, message)
                }
                replyClose.setOnClickListener {
                    replyView.visibility = View.GONE
                    send.setOnClickListener { sendMessage() }
                    editText.setOnKeyListener { _, keyCode, event ->
                        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                            sendMessage()
                        } else {
                            false
                        }
                    }
                }
                send.setOnClickListener { sendMessage(replyId) }
                editText.setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                        sendMessage(replyId)
                    } else {
                        false
                    }
                }
            }
            editText.apply {
                requestFocus()
                WindowCompat.getInsetsController(this@ChatFragment.requireActivity().window, this).show(WindowInsetsCompat.Type.ime())
            }
        }
    }

    override fun onCopyMessageClicked(message: String) {
        binding.editText.setText(message)
    }

    override fun onViewProfileClicked(id: String?, login: String?, name: String?, channelImage: String?) {
        findNavController().navigate(
            ChannelPagerFragmentDirections.actionGlobalChannelPagerFragment(
                channelId = id,
                channelLogin = login,
                channelName = name,
                channelImage = channelImage
            )
        )
        (parentFragment as? PlayerFragment)?.minimize()
    }

    override fun onTranslateMessageClicked(chatMessage: ChatMessage, languageTag: String?) {
        val message = chatMessage.message ?: chatMessage.systemMsg
        if (message != null) {
            if (languageTag != null) {
                translateMessage(message, chatMessage, languageTag)
            } else {
                val languageIdentifier = languageIdentifier ?: LanguageIdentification.getClient().also { languageIdentifier = it }
                languageIdentifier.identifyLanguage(message)
                    .addOnSuccessListener { tag ->
                        translateMessage(message, chatMessage, tag)
                    }
                    .addOnFailureListener {
                        val previousTranslation = chatMessage.translatedMessage
                        chatMessage.translatedMessage = getString(R.string.translate_failed_id)
                        chatMessage.translationFailed = true
                        chatMessage.messageLanguage = null
                        adapter?.let { adapter ->
                            synchronized(viewModel.chatMessages) {
                                viewModel.chatMessages.indexOf(chatMessage).takeIf { it != -1 }
                            }?.let {
                                (binding.recyclerView.layoutManager?.findViewByPosition(it) as? TextView)?.let {
                                    adapter.updateTranslation(chatMessage, it, previousTranslation)
                                } ?: adapter.notifyItemChanged(it)
                            }
                        }
                        messageDialog?.updateTranslation(chatMessage, previousTranslation)
                        replyDialog?.updateTranslation(chatMessage, previousTranslation)
                    }
            }
        }
    }

    private fun translateMessage(message: String, chatMessage: ChatMessage, tag: String) {
        val targetLanguage = requireContext().prefs().getString(C.CHAT_TRANSLATE_TARGET, "en") ?: "en"
        if (tag != "und" && tag != targetLanguage) {
            TranslateLanguage.fromLanguageTag(tag)?.let { sourceLanguage ->
                val translator = translators[sourceLanguage] ?: Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(sourceLanguage)
                        .setTargetLanguage(targetLanguage)
                        .build()
                ).also {
                    if (translators.size >= 3) {
                        val entry = translators.entries.first()
                        translators.remove(entry.key)
                        entry.value.close()
                    }
                    translators[sourceLanguage] = it
                }
                translator.translate(message)
                    .addOnSuccessListener { text ->
                        val languageName = Locale.forLanguageTag(sourceLanguage).displayLanguage
                        val previousTranslation = chatMessage.translatedMessage
                        chatMessage.translatedMessage = getString(R.string.translated_message, languageName, text)
                        chatMessage.translationFailed = false
                        chatMessage.messageLanguage = null
                        adapter?.let { adapter ->
                            synchronized(viewModel.chatMessages) {
                                viewModel.chatMessages.indexOf(chatMessage).takeIf { it != -1 }
                            }?.let {
                                (binding.recyclerView.layoutManager?.findViewByPosition(it) as? TextView)?.let {
                                    adapter.updateTranslation(chatMessage, it, previousTranslation)
                                } ?: adapter.notifyItemChanged(it)
                            }
                        }
                        messageDialog?.updateTranslation(chatMessage, previousTranslation)
                        replyDialog?.updateTranslation(chatMessage, previousTranslation)
                    }
                    .addOnFailureListener {
                        val languageName = Locale.forLanguageTag(sourceLanguage).displayLanguage
                        val previousTranslation = chatMessage.translatedMessage
                        chatMessage.translatedMessage = getString(R.string.translate_failed, languageName)
                        chatMessage.translationFailed = true
                        chatMessage.messageLanguage = sourceLanguage
                        adapter?.let { adapter ->
                            synchronized(viewModel.chatMessages) {
                                viewModel.chatMessages.indexOf(chatMessage).takeIf { it != -1 }
                            }?.let {
                                (binding.recyclerView.layoutManager?.findViewByPosition(it) as? TextView)?.let {
                                    adapter.updateTranslation(chatMessage, it, previousTranslation)
                                } ?: adapter.notifyItemChanged(it)
                            }
                        }
                        messageDialog?.updateTranslation(chatMessage, previousTranslation)
                        replyDialog?.updateTranslation(chatMessage, previousTranslation)
                    }
            }
        } else {
            val previousTranslation = chatMessage.translatedMessage
            chatMessage.translatedMessage = getString(R.string.translate_failed_id)
            chatMessage.translationFailed = true
            chatMessage.messageLanguage = null
            adapter?.let { adapter ->
                synchronized(viewModel.chatMessages) {
                    viewModel.chatMessages.indexOf(chatMessage).takeIf { it != -1 }
                }?.let {
                    (binding.recyclerView.layoutManager?.findViewByPosition(it) as? TextView)?.let {
                        adapter.updateTranslation(chatMessage, it, previousTranslation)
                    } ?: adapter.notifyItemChanged(it)
                }
            }
            messageDialog?.updateTranslation(chatMessage, previousTranslation)
            replyDialog?.updateTranslation(chatMessage, previousTranslation)
        }
    }

    private fun showLanguageDownloadDialog(chatMessage: ChatMessage, sourceLanguage: String) {
        val languageName = Locale.forLanguageTag(sourceLanguage).displayLanguage
        requireContext().getAlertDialogBuilder()
            .setMessage(getString(R.string.download_language_model_message, languageName))
            .setNegativeButton(getString(R.string.no), null)
            .setPositiveButton(getString(R.string.yes)) { _, _ ->
                val targetLanguage = requireContext().prefs().getString(C.CHAT_TRANSLATE_TARGET, "en") ?: "en"
                val translator = translators[sourceLanguage] ?: Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(sourceLanguage)
                        .setTargetLanguage(targetLanguage)
                        .build()
                ).also {
                    if (translators.size >= 3) {
                        val entry = translators.entries.first()
                        translators.remove(entry.key)
                        entry.value.close()
                    }
                    translators[sourceLanguage] = it
                }
                translator.downloadModelIfNeeded()
                    .addOnSuccessListener {
                        val message = chatMessage.message ?: chatMessage.systemMsg
                        if (message != null) {
                            translator.translate(message)
                                .addOnSuccessListener { text ->
                                    val languageName = Locale.forLanguageTag(sourceLanguage).displayLanguage
                                    val previousTranslation = chatMessage.translatedMessage
                                    chatMessage.translatedMessage = getString(R.string.translated_message, languageName, text)
                                    chatMessage.translationFailed = false
                                    chatMessage.messageLanguage = null
                                    adapter?.let { adapter ->
                                        synchronized(viewModel.chatMessages) {
                                            viewModel.chatMessages.indexOf(chatMessage).takeIf { it != -1 }
                                        }?.let {
                                            (binding.recyclerView.layoutManager?.findViewByPosition(it) as? TextView)?.let {
                                                adapter.updateTranslation(chatMessage, it, previousTranslation)
                                            } ?: adapter.notifyItemChanged(it)
                                        }
                                    }
                                    messageDialog?.updateTranslation(chatMessage, previousTranslation)
                                    replyDialog?.updateTranslation(chatMessage, previousTranslation)
                                }
                        }
                    }
            }
            .show()
    }

    override fun onNetworkLost() {
        if (requireArguments().getBoolean(KEY_IS_LIVE)) viewModel.onNetworkLost()
    }

    override fun onNetworkRestored() {
        if (isResumed) {
            val args = requireArguments()
            val channelId = args.getString(KEY_CHANNEL_ID)
            val channelLogin = args.getString(KEY_CHANNEL_LOGIN)
            if (args.getBoolean(KEY_IS_LIVE)) {
                viewModel.resumeLive(channelId, channelLogin)
            } else {
                viewModel.resumeReplay(
                    channelId = channelId,
                    channelLogin = channelLogin,
                    chatUrl = args.getString(KEY_CHAT_URL),
                    videoId = args.getString(KEY_VIDEO_ID),
                    startTime = args.getInt(KEY_START_TIME),
                    getCurrentPosition = (parentFragment as PlayerFragment)::getCurrentPosition,
                    getCurrentSpeed = (parentFragment as PlayerFragment)::getCurrentSpeed
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!requireArguments().getBoolean(KEY_IS_LIVE) || !requireContext().prefs().getBoolean(C.PLAYER_KEEP_CHAT_OPEN, false)) {
            viewModel.stopLiveChat()
            viewModel.stopReplayChat()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        viewModel.messageListener = null
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        languageIdentifier?.close()
        translators.forEach {
            it.value.close()
        }
    }

    class SpaceTokenizer : MultiAutoCompleteTextView.Tokenizer {

        override fun findTokenStart(text: CharSequence, cursor: Int): Int {
            var i = cursor

            while (i > 0 && text[i - 1] != ' ') {
                i--
            }
            while (i < cursor && text[i] == ' ') {
                i++
            }

            return i
        }

        override fun findTokenEnd(text: CharSequence, cursor: Int): Int {
            var i = cursor
            val len = text.length

            while (i < len) {
                if (text[i] == ' ') {
                    return i
                } else {
                    i++
                }
            }

            return len
        }

        override fun terminateToken(text: CharSequence): CharSequence {
            return "${if (text.startsWith(':')) text.substring(1) else text} "
        }
    }

    companion object {
        private const val KEY_IS_LIVE = "isLive"
        private const val KEY_CHANNEL_ID = "channel_id"
        private const val PREDICTION_TICK_MS = 250L
        private const val PREDICTION_FLIP_MS = 4_000L
        private const val KEY_CHANNEL_LOGIN = "channel_login"
        private const val KEY_CHANNEL_NAME = "channel_name"
        private const val KEY_STREAM_ID = "streamId"
        private const val KEY_VIDEO_ID = "videoId"
        private const val KEY_CHAT_URL = "chatUrl"
        private const val KEY_START_TIME = "startTime"

        fun newInstance(channelId: String?, channelLogin: String?, channelName: String?, streamId: String?): ChatFragment {
            return ChatFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(KEY_IS_LIVE, true)
                    putString(KEY_CHANNEL_ID, channelId)
                    putString(KEY_CHANNEL_LOGIN, channelLogin)
                    putString(KEY_CHANNEL_NAME, channelName)
                    putString(KEY_STREAM_ID, streamId)
                }
            }
        }

        fun newInstance(channelId: String?, channelLogin: String?, videoId: String?, startTime: Int?): ChatFragment {
            return ChatFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(KEY_IS_LIVE, false)
                    putString(KEY_CHANNEL_ID, channelId)
                    putString(KEY_CHANNEL_LOGIN, channelLogin)
                    putString(KEY_VIDEO_ID, videoId)
                    putInt(KEY_START_TIME, (startTime ?: -1))
                }
            }
        }

        fun newLocalInstance(channelId: String?, channelLogin: String?, chatUrl: String?): ChatFragment {
            return ChatFragment().apply {
                arguments = Bundle().apply {
                    putString(KEY_CHANNEL_ID, channelId)
                    putString(KEY_CHANNEL_LOGIN, channelLogin)
                    putString(KEY_CHAT_URL, chatUrl)
                }
            }
        }
    }
}
