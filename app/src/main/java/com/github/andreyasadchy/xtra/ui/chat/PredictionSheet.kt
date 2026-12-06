package com.github.andreyasadchy.xtra.ui.chat

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.model.chat.Prediction
import com.github.andreyasadchy.xtra.model.gql.chat.ChannelPointRewardRedemptionResponse
import com.github.andreyasadchy.xtra.model.gql.chat.ChannelPointRewardRedemptionResponse.Outcome
import com.github.andreyasadchy.xtra.repository.ChannelPointRewardsRepository
import com.github.andreyasadchy.xtra.ui.common.IntegrityDialog
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.github.andreyasadchy.xtra.ui.view.CenteredImageSpan
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** A bet is one explicit, amount-labelled tap and is never retried. */
@AndroidEntryPoint
class PredictionSheet : BottomSheetDialogFragment(), IntegrityDialog.CallbackListener {
    @Inject lateinit var sessions: ChannelPointRewardsSessionProvider
    @Inject lateinit var repository: ChannelPointRewardsRepository
    private val chatViewModel: ChatViewModel by viewModels({ requireParentFragment() })

    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var outcomes: LinearLayout
    private lateinit var footer: TextView
    private lateinit var betButtons: LinearLayout
    private lateinit var customBox: LinearLayout
    private lateinit var amount: EditText
    private var sending = false
    private var pointsIcon: Drawable? = null
    private val number = NumberFormat.getIntegerInstance()

    override fun onCreateDialog(savedInstanceState: Bundle?) =
        (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(16))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = box(surface())
        }
        title = text(18f, bold = true).apply { gravity = Gravity.CENTER }
        status = text(13f).apply { gravity = Gravity.CENTER }
        header.addView(title, matchWrap())
        header.addView(status, matchWrap())
        root.addView(header, matchWrap())

        outcomes = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(outcomes, matchWrap(top = 10))

        footer = text(13f).apply { gravity = Gravity.CENTER; setTextColor(secondary()) }
        root.addView(footer, matchWrap(top = 10))

        betButtons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        root.addView(betButtons, matchWrap(top = 10))

        // A custom amount: the outcome buttons above bet it.
        customBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        amount = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setHint(R.string.prediction_custom_amount)
            setText(DEFAULT_BET.toString())
            gravity = Gravity.CENTER
            addTextChangedListener { if (!sending) render() }
        }
        customBox.addView(amount, matchWrap())
        val quick = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(10, 100, 1_000, 10_000).forEach { value ->
            quick.addView(quickButton(number.format(value)) { setAmount(value) }, LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginEnd = dp(6) })
        }
        quick.addView(quickButton(getString(R.string.prediction_amount_all)) { balance()?.let(::setAmount) }, LinearLayout.LayoutParams(0, dp(32), 1f))
        customBox.addView(quick, matchWrap(top = 4))
        root.addView(customBox, matchWrap(top = 6))
        return ScrollView(context).apply { addView(root) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val scope = viewLifecycleOwner.lifecycleScope
        scope.launch { viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { chatViewModel.currentPrediction.collect { render() } } }
        scope.launch { viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { chatViewModel.predictionBets.collect { render() } } }
        scope.launch { viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { chatViewModel.predictionManager.collect { render() } } }
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                chatViewModel.pointsPill.collect { pill ->
                    pointsIcon = loadPointsIcon(requireContext(), pill?.iconUrl)
                    render()
                }
            }
        }
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    renderTexts(chatViewModel.currentPrediction.value)
                    delay(1000)
                }
            }
        }
    }

    private fun balance(): Int? = chatViewModel.pointsPill.value?.balance

    private fun enteredPoints(): Int = amount.text?.toString()?.toIntOrNull() ?: 0

    private fun setAmount(value: Int) {
        val limited = value.coerceAtMost(MAX_BET).let { v -> balance()?.let { v.coerceAtMost(it) } ?: v }
        amount.setText(limited.toString())
        amount.setSelection(amount.text.length)
    }

    /** Streamers (and prediction managers, once Twitch said so) cannot bet on their channel. */
    private fun isManager(): Boolean {
        val session = session()
        return chatViewModel.predictionManager.value || (!session.accountId.isNullOrBlank() && session.accountId == session.channelId)
    }

    private fun render() {
        if (!::outcomes.isInitialized) return
        val prediction = chatViewModel.currentPrediction.value
        if (prediction == null) {
            dismissAllowingStateLoss()
            return
        }
        title.text = prediction.title
        val list = prediction.outcomes.orEmpty()
        val total = list.sumOf { it.totalPoints?.toLong() ?: 0L }
        outcomes.removeAllViews()
        if (list.size == 2) {
            val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(outcomeColumn(prediction, list[0], 0, 2, total, alignEnd = false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(View(requireContext()).apply { setBackgroundColor(ColorUtils.setAlphaComponent(secondary(), 0x55)) }, LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(8); marginEnd = dp(8) })
            row.addView(outcomeColumn(prediction, list[1], 1, 2, total, alignEnd = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            outcomes.addView(row, matchWrap())
        } else {
            list.forEachIndexed { index, outcome ->
                outcomes.addView(outcomeColumn(prediction, outcome, index, list.size, total, alignEnd = false).apply {
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = box(ColorUtils.setAlphaComponent(outcomeColor(index, list.size), 0x22))
                }, matchWrap(top = if (index == 0) 0 else 6))
            }
        }
        renderTexts(prediction)
        renderBets(prediction)
    }

    private fun renderTexts(prediction: Prediction?) {
        if (!::status.isInitialized || prediction == null) return
        val endsAt = prediction.createdAt?.let { created -> prediction.predictionWindowSeconds?.let { created + it * 1000L } }
        val now = System.currentTimeMillis()
        status.text = when (prediction.status) {
            "ACTIVE" -> endsAt?.let { getString(R.string.prediction_closes_in, DateUtils.formatElapsedTime(((it - now) / 1000).coerceAtLeast(0))) }
                ?: getString(R.string.prediction_open)
            "LOCKED" -> getString(R.string.prediction_closed)
            "RESOLVED", "RESOLVE_PENDING" -> winnerTitle(prediction)?.let { getString(R.string.prediction_winner, it) } ?: getString(R.string.prediction_closed)
            else -> getString(R.string.prediction_canceled)
        }
        val started = prediction.createdAt?.let {
            getString(R.string.prediction_started, DateUtils.getRelativeTimeSpanString(it, now, DateUtils.MINUTE_IN_MILLIS))
        }
        val bet = prediction.id?.let { chatViewModel.predictionBets.value[it] }?.let { (outcomeId, points) ->
            prediction.outcomes?.find { it.id == outcomeId }?.title?.let { getString(R.string.prediction_your_bet, number.format(points), it) }
        }
        footer.text = listOfNotNull(
            started,
            getString(R.string.prediction_waiting).takeIf { prediction.status == "LOCKED" || prediction.status == "RESOLVE_PENDING" },
            getString(R.string.prediction_manager).takeIf { prediction.status == "ACTIVE" && isManager() },
            bet,
        ).joinToString("\n")
        footer.isVisible = footer.text.isNotEmpty()
    }

    private fun renderBets(prediction: Prediction) {
        val list = prediction.outcomes.orEmpty()
        val open = prediction.status == "ACTIVE" && !isManager() && prediction.id != null
        betButtons.removeAllViews()
        betButtons.isVisible = open
        customBox.isVisible = open
        if (!open) return
        val points = enteredPoints()
        val enough = points in 1..MAX_BET && (balance()?.let { points <= it } ?: true)
        // After a bet Twitch accepts more points only on the same outcome.
        val chosen = prediction.id?.let { chatViewModel.predictionBets.value[it]?.first }
        list.forEachIndexed { index, outcome ->
            val color = outcomeColor(index, list.size)
            val button = MaterialButton(requireContext()).apply {
                text = withPointsIcon(number.format(points.coerceAtLeast(0)))
                if (list.size > 2) text = SpannableStringBuilder(outcome.title.orEmpty()).append("  ").append(text)
                cornerRadius = dp(4)
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                minimumWidth = 0
                backgroundTintList = ColorStateList.valueOf(color)
                setTextColor(Color.WHITE)
                isAllCaps = false
                isEnabled = enough && !sending && outcome.id != null && (chosen == null || chosen == outcome.id)
                contentDescription = getString(R.string.prediction_bet, number.format(points)) + ": " + outcome.title
                setOnClickListener { bet(prediction, outcome, points) }
            }
            if (list.size == 2) {
                betButtons.orientation = LinearLayout.HORIZONTAL
                betButtons.addView(button, LinearLayout.LayoutParams(0, dp(36), 1f).apply { if (index == 0) marginEnd = dp(8) })
            } else {
                betButtons.orientation = LinearLayout.VERTICAL
                betButtons.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)).apply { if (index > 0) topMargin = dp(6) })
            }
        }
    }

    private fun outcomeColumn(prediction: Prediction, outcome: Prediction.PredictionOutcome, index: Int, count: Int, total: Long, alignEnd: Boolean): LinearLayout {
        val color = outcomeColor(index, count)
        val gravity = if (alignEnd) Gravity.END else Gravity.START
        val share = ((outcome.totalPoints ?: 0).toLong() * 100.0 / max(total, 1L)).roundToInt()
        val ratio = (outcome.totalPoints ?: 0).takeIf { it > 0 }?.let { String.format(Locale.US, "1:%.2f", total.toDouble() / it) } ?: "-:-"
        val winner = prediction.winningOutcomeId != null && prediction.winningOutcomeId == outcome.id
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            this.gravity = gravity
            addView(text(16f, bold = true).apply {
                text = if (winner) "🏆 ${outcome.title}" else outcome.title
                setTextColor(color)
                this.gravity = gravity
                maxLines = 2
            }, matchWrap())
            addView(text(28f, bold = true).apply {
                text = getString(R.string.prediction_share, share)
                setTextColor(color)
                this.gravity = gravity
            }, matchWrap())
            addView(stat(R.drawable.ic_channel_point_rewards, number.format(outcome.totalPoints ?: 0), color, alignEnd), matchWrap(top = 2))
            addView(stat(R.drawable.ic_prediction_trophy, ratio, color, alignEnd), matchWrap())
            addView(stat(R.drawable.ic_prediction_people, number.format(outcome.totalUsers ?: 0), color, alignEnd), matchWrap())
        }
    }

    private fun stat(icon: Int, value: String, color: Int, alignEnd: Boolean) = text(13f).apply {
        text = value
        gravity = if (alignEnd) Gravity.END else Gravity.START
        val drawable = ContextCompat.getDrawable(requireContext(), icon)?.mutate()?.apply {
            setTint(color)
            setBounds(0, 0, dp(14), dp(14))
        }
        compoundDrawablePadding = dp(6)
        if (alignEnd) setCompoundDrawablesRelative(null, null, drawable, null) else setCompoundDrawablesRelative(drawable, null, null, null)
    }

    private fun winnerTitle(prediction: Prediction) = prediction.outcomes?.find { it.id == prediction.winningOutcomeId }?.title

    private fun withPointsIcon(value: String): CharSequence {
        val icon = pointsIcon?.constantState?.newDrawable(resources)?.mutate()
            ?: ContextCompat.getDrawable(requireContext(), R.drawable.ic_channel_point_rewards)?.mutate()?.apply { setTint(Color.WHITE) }
            ?: return value
        icon.setBounds(0, 0, dp(16), dp(16))
        return SpannableStringBuilder("  ").append(value).apply {
            setSpan(CenteredImageSpan(icon), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun bet(prediction: Prediction, outcome: Prediction.PredictionOutcome, points: Int) {
        if (sending) return
        val eventId = prediction.id ?: return
        val outcomeId = outcome.id ?: return
        val session = session()
        if (!session.canRedeem) {
            Toast.makeText(requireContext(), R.string.channel_rewards_login, Toast.LENGTH_LONG).show()
            return
        }
        sending = true
        isCancelable = false
        render()
        val context = requireContext().applicationContext
        val chat = parentFragment as? ChatFragment
        val viewModel = chatViewModel
        viewLifecycleOwner.lifecycleScope.launch {
            val message = try {
                val response = repository.predict(session.headers, eventId, outcomeId, points, UUID.randomUUID().toString())
                val code = response.detail()
                when (response.outcome()) {
                    Outcome.SUCCESS -> {
                        viewModel.recordPredictionBet(eventId, outcomeId, points)
                        refreshBalance(session, chat)
                        context.getString(R.string.prediction_bet_done, number.format(points), outcome.title.orEmpty())
                    }
                    Outcome.REJECTED -> when (code) {
                        ChannelPointRewardRedemptionResponse.FAILED_INTEGRITY -> {
                            if (childFragmentManager.fragments.none { it is IntegrityDialog }) IntegrityDialog.show(childFragmentManager, IntegrityDialog.CALLBACK_REWARDS)
                            context.getString(R.string.prediction_integrity)
                        }
                        "EVENT_MANAGER" -> {
                            viewModel.predictionManager.value = true
                            context.getString(R.string.prediction_error_manager)
                        }
                        else -> rejection(context, code)
                    }
                    Outcome.UNKNOWN -> context.getString(R.string.prediction_bet_unknown)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context.getString(R.string.prediction_bet_unknown)
            }
            sending = false
            isCancelable = true
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            render()
        }
    }

    private fun rejection(context: Context, code: String?): String = when (code) {
        "NOT_ENOUGH_POINTS" -> context.getString(R.string.prediction_error_points)
        "EVENT_NOT_ACTIVE" -> context.getString(R.string.prediction_error_closed)
        "MAX_POINTS_PER_EVENT" -> context.getString(R.string.prediction_error_max_event)
        "MULTIPLE_OUTCOMES" -> context.getString(R.string.prediction_error_multiple)
        "FORBIDDEN" -> context.getString(R.string.prediction_error_forbidden)
        "NOT_FOUND" -> context.getString(R.string.prediction_error_not_found)
        "DUPLICATE_TRANSACTION", "TRANSACTION_IN_PROGRESS" -> context.getString(R.string.prediction_error_in_progress)
        "REGION_LOCKED" -> context.getString(R.string.prediction_error_region)
        "CATEGORY_REGION_LOCKED" -> context.getString(R.string.prediction_error_category_region)
        "MUST_ACCEPT_TOS" -> context.getString(R.string.prediction_error_tos)
        "RATE_LIMITED", "HTTP_429" -> context.getString(R.string.prediction_error_rate)
        "SPECTATOR_MODE_INELIGIBLE" -> context.getString(R.string.prediction_error_spectator)
        "SPECTATOR_MODE_DUPLICATE" -> context.getString(R.string.prediction_error_spectator_duplicate)
        else -> context.getString(R.string.prediction_error) + (code?.let { "\n" + context.getString(R.string.channel_rewards_twitch_code, it) } ?: "")
    }

    private suspend fun refreshBalance(session: ChannelPointRewardsSession, chat: ChatFragment?) {
        val login = session.channelLogin ?: return
        runCatching { repository.load(session.networkLibrary, session.headers, login) }.getOrNull()?.let {
            chat?.updatePointsBalance(it.balance, it.freeRedemptions, it.pointsIconUrl)
        }
    }

    override fun onIntegrityDialogCallback(callback: String?) {
        if (callback == IntegrityDialog.CALLBACK_REWARDS) context?.let { Toast.makeText(it, R.string.prediction_integrity_done, Toast.LENGTH_SHORT).show() }
    }

    private fun session() = sessions.current(requireArguments().getString(CHANNEL_ID), requireArguments().getString(CHANNEL_LOGIN))

    private fun quickButton(label: String, onClick: () -> Unit) = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = label
        cornerRadius = dp(4)
        insetTop = 0
        insetBottom = 0
        minWidth = 0
        minimumWidth = 0
        setPadding(0, 0, 0, 0)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setOnClickListener { onClick() }
    }

    private fun text(sizeSp: Float, bold: Boolean = false) = TextView(requireContext()).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun box(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(4).toFloat()
        setColor(color)
    }

    /** From the theme, not the view: called while onCreateView builds the view. */
    private fun secondary(): Int = themeColor(android.R.attr.textColorSecondary, Color.GRAY)

    private fun surface(): Int = themeColor(com.google.android.material.R.attr.colorSurfaceContainerHigh, 0xFF26262C.toInt())

    private fun themeColor(attr: Int, fallback: Int): Int = requireContext().obtainStyledAttributes(intArrayOf(attr)).let { attrs ->
        attrs.getColor(0, fallback).also { attrs.recycle() }
    }

    private fun matchWrap(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    companion object {
        const val TAG = "predictionSheet"
        private const val CHANNEL_ID = "predictionChannelId"
        private const val CHANNEL_LOGIN = "predictionChannelLogin"
        private const val DEFAULT_BET = 10
        /** Twitch's per-prediction cap. */
        const val MAX_BET = 250_000

        /** Twitch's colours: blue and pink for two outcomes, all blue for more. */
        fun outcomeColor(index: Int, count: Int) = if (count == 2 && index == 1) 0xFFF5009B.toInt() else 0xFF387AFF.toInt()

        /** Null means use the generic icon; Coil caches it. */
        suspend fun loadPointsIcon(context: Context, url: String?): Drawable? {
            if (url.isNullOrBlank()) return null
            return runCatching {
                context.imageLoader.execute(ImageRequest.Builder(context).data(url).build()).image?.asDrawable(context.resources)
            }.getOrNull()
        }

        fun newInstance(channelId: String, channelLogin: String) = PredictionSheet().apply {
            arguments = Bundle().apply { putString(CHANNEL_ID, channelId); putString(CHANNEL_LOGIN, channelLogin) }
        }
    }
}
