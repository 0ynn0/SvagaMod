package com.github.andreyasadchy.xtra.ui.chat

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.model.chat.Poll
import com.github.andreyasadchy.xtra.model.gql.chat.ChannelPointRewardRedemptionResponse
import com.github.andreyasadchy.xtra.model.gql.chat.ChannelPointRewardRedemptionResponse.Outcome
import com.github.andreyasadchy.xtra.repository.ChannelPointRewardsRepository
import com.github.andreyasadchy.xtra.ui.common.IntegrityDialog
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.github.andreyasadchy.xtra.util.getAlertDialogBuilder
import com.github.andreyasadchy.xtra.util.prefs
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

@AndroidEntryPoint
class PollSheet : BottomSheetDialogFragment(), IntegrityDialog.CallbackListener {
    @Inject lateinit var sessions: ChannelPointRewardsSessionProvider
    @Inject lateinit var repository: ChannelPointRewardsRepository
    private val chatViewModel: ChatViewModel by viewModels({ requireParentFragment() })

    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var choices: LinearLayout
    private lateinit var footer: TextView
    private lateinit var vote: MaterialButton
    private var pointsIcon: android.graphics.drawable.Drawable? = null
    private var selected: String? = null
    private var sending = false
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
        choices = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(choices, matchWrap(top = 10))
        footer = text(13f).apply { gravity = Gravity.CENTER; setTextColor(secondary()) }
        root.addView(footer, matchWrap(top = 10))
        vote = MaterialButton(context).apply {
            cornerRadius = dp(4)
            insetTop = 0
            insetBottom = 0
            isAllCaps = false
            backgroundTintList = ColorStateList.valueOf(PURPLE)
            setTextColor(Color.WHITE)
            setOnClickListener { onVoteClicked() }
        }
        root.addView(vote, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply { topMargin = dp(10) })
        return ScrollView(context).apply { addView(root) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val scope = viewLifecycleOwner.lifecycleScope
        scope.launch { viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { chatViewModel.currentPoll.collect { render() } } }
        scope.launch { viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { chatViewModel.pollVotes.collect { render() } } }
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                chatViewModel.pointsPill.collect { pill ->
                    pointsIcon = PredictionSheet.loadPointsIcon(requireContext(), pill?.iconUrl)
                    render()
                }
            }
        }
        scope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    renderStatus(chatViewModel.currentPoll.value)
                    delay(1000)
                }
            }
        }
    }

    private fun render() {
        if (!::choices.isInitialized) return
        val poll = chatViewModel.currentPoll.value
        if (poll == null) {
            dismissAllowingStateLoss()
            return
        }
        title.text = poll.title
        renderStatus(poll)
        val list = poll.choices.orEmpty()
        val total = max(poll.totalVotes ?: list.sumOf { it.totalVotes ?: 0 }, 1)
        val open = poll.status == "ACTIVE"
        // The free vote's choice; "" when Twitch said it was used but not on which choice.
        val voted = poll.id?.let { chatViewModel.pollVotes.value[it] }
        val cost = poll.pointsVoteCost
        val extraOpen = open && voted != null && cost != null
        // Extra votes go to the same choice unless the poll allows several.
        if (extraOpen && !poll.multiChoice && !voted.isNullOrEmpty()) selected = voted
        fun selectable(choice: Poll.PollChoice) = open && choice.id != null && when {
            voted == null -> true
            !extraOpen -> false
            poll.multiChoice || voted.isEmpty() -> true
            else -> choice.id == voted
        }
        val winning = if (!open) list.maxOfOrNull { it.totalVotes ?: 0 } else null
        choices.removeAllViews()
        list.forEachIndexed { index, choice ->
            val share = ((choice.totalVotes ?: 0) * 100.0 / total).roundToInt()
            val mine = choice.id != null && choice.id == voted
            val picked = selectable(choice) && choice.id == selected
            val winner = winning != null && winning > 0 && winning == choice.totalVotes
            choices.addView(choiceRow(choice, share, mine || picked, winner, clickable = selectable(choice)), matchWrap(top = if (index == 0) 0 else 6))
        }
        val votedTitle = voted?.let { id -> list.find { it.id == id }?.title }
        val extra = poll.id?.let { chatViewModel.pollExtraVotes.value[it] }?.takeIf { it > 0 }
        footer.text = listOfNotNull(
            resources.getQuantityString(R.plurals.poll_votes, poll.totalVotes ?: 0, number.format(poll.totalVotes ?: 0)),
            votedTitle?.let { getString(R.string.poll_your_vote, it) },
            extra?.let { getString(R.string.poll_your_extra, resources.getQuantityString(R.plurals.poll_votes, it, number.format(it))) },
        ).joinToString("\n")
        val chosen = list.find { it.id != null && it.id == selected && selectable(it) }
        // One button: the free vote, then (if the channel allows) one paid vote per tap.
        vote.isVisible = open && (voted == null || cost != null)
        val price = if (voted != null) cost else null
        vote.isEnabled = chosen != null && !sending &&
            (price == null || chatViewModel.pointsPill.value?.balance?.let { price <= it } ?: true)
        vote.text = if (price != null) {
            SpannableStringBuilder(getString(R.string.poll_vote_again)).append(" (").append(withPointsIcon(number.format(price))).append(")")
        } else getString(R.string.poll_vote)
    }

    private fun renderStatus(poll: Poll?) {
        if (!::status.isInitialized || poll == null) return
        val endsAt = chatViewModel.poll.card.value?.takeIf { it.item.id == poll.id }?.endsAt
        status.text = if (poll.status == "ACTIVE" && endsAt != null) {
            getString(R.string.poll_closes_in, DateUtils.formatElapsedTime(((endsAt - SystemClock.elapsedRealtime()) / 1000).coerceAtLeast(0)))
        } else if (poll.status == "ACTIVE") getString(R.string.poll_label) else getString(R.string.poll_ended)
    }

    private fun choiceRow(choice: Poll.PollChoice, share: Int, highlighted: Boolean, winner: Boolean, clickable: Boolean): View {
        val context = requireContext()
        val fill = ClipDrawable(GradientDrawable().apply {
            cornerRadius = dp(4).toFloat()
            setColor(ColorUtils.setAlphaComponent(PURPLE, if (highlighted || winner) 0x88 else 0x55))
        }, Gravity.START, ClipDrawable.HORIZONTAL).apply { level = share * 100 }
        val frame = GradientDrawable().apply {
            cornerRadius = dp(4).toFloat()
            setColor(surface())
            if (highlighted) setStroke(dp(2), PURPLE)
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = LayerDrawable(arrayOf(frame, fill))
            addView(text(15f, bold = true).apply {
                text = if (winner) "🏆 ${choice.title}" else choice.title
                maxLines = 2
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(text(13f).apply {
                text = "${number.format(choice.totalVotes ?: 0)} · "
                setTextColor(secondary())
            })
            addView(text(15f, bold = true).apply { text = getString(R.string.prediction_share, share) })
            if (clickable) {
                isClickable = true
                isFocusable = true
                foreground = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
                setOnClickListener {
                    selected = choice.id
                    render()
                }
            }
        }
    }

    /** The first paid vote asks first (with "Don't show again"). */
    private fun onVoteClicked() {
        val poll = chatViewModel.currentPoll.value ?: return
        val voted = poll.id?.let { chatViewModel.pollVotes.value[it] }
        val cost = poll.pointsVoteCost
        if (voted == null || cost == null) {
            castVote(paid = false)
            return
        }
        val prefs = requireContext().prefs()
        if (prefs.getBoolean(PREF_SKIP_PAID_VOTE_WARNING, false)) {
            castVote(paid = true)
            return
        }
        val context = requireContext()
        val pointsName = chatViewModel.pointsPill.value?.name ?: getString(R.string.poll_points_default)
        val dontShow = android.widget.CheckBox(context).apply { setText(R.string.poll_dont_show) }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), 0)
            addView(text(16f).apply {
                text = SpannableStringBuilder(getString(R.string.poll_extra_confirm)).append(" ")
                    .append(withPointsIcon(number.format(cost))).append(" ").append(pointsName)
            })
            addView(dontShow, matchWrap(top = 8))
        }
        context.getAlertDialogBuilder()
            .setView(body)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.poll_confirm_ok) { _, _ ->
                if (dontShow.isChecked) prefs.edit().putBoolean(PREF_SKIP_PAID_VOTE_WARNING, true).apply()
                castVote(paid = true)
            }
            .show()
    }

    private fun withPointsIcon(value: String): CharSequence {
        val icon = pointsIcon?.constantState?.newDrawable(resources)?.mutate()
            ?: androidx.core.content.ContextCompat.getDrawable(requireContext(), R.drawable.ic_channel_point_rewards)?.mutate()?.apply { setTint(Color.WHITE) }
            ?: return value
        icon.setBounds(0, 0, dp(16), dp(16))
        return SpannableStringBuilder("\u00A0 ").append(value).apply {
            setSpan(com.github.andreyasadchy.xtra.ui.view.CenteredImageSpan(icon), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun castVote(paid: Boolean) {
        if (sending) return
        val poll = chatViewModel.currentPoll.value ?: return
        val pollId = poll.id ?: return
        val choice = poll.choices?.find { it.id != null && it.id == selected } ?: return
        val count = 1
        val points = if (paid) poll.pointsVoteCost ?: return else 0
        val session = session()
        val userId = session.accountId
        if (!session.canRedeem || userId.isNullOrBlank()) {
            Toast.makeText(requireContext(), R.string.channel_rewards_login, Toast.LENGTH_LONG).show()
            return
        }
        sending = true
        render()
        val context = requireContext().applicationContext
        val viewModel = chatViewModel
        viewLifecycleOwner.lifecycleScope.launch {
            val message = try {
                val response = repository.votePoll(session.headers, pollId, choice.id!!, userId, UUID.randomUUID().toString(), points)
                when (response.outcome()) {
                    Outcome.SUCCESS -> if (paid) {
                        viewModel.pollExtraVotes.value = viewModel.pollExtraVotes.value + (pollId to (viewModel.pollExtraVotes.value[pollId] ?: 0) + count)
                        (parentFragment as? ChatFragment)?.refreshPoints()
                        context.getString(R.string.poll_extra_done, context.resources.getQuantityString(R.plurals.poll_votes, count, number.format(count)), choice.title.orEmpty())
                    } else {
                        viewModel.pollVotes.value = viewModel.pollVotes.value + (pollId to choice.id)
                        context.getString(R.string.poll_vote_done, choice.title.orEmpty())
                    }
                    Outcome.REJECTED -> if (response.detail() == ChannelPointRewardRedemptionResponse.FAILED_INTEGRITY) {
                        if (childFragmentManager.fragments.none { it is IntegrityDialog }) IntegrityDialog.show(childFragmentManager, IntegrityDialog.CALLBACK_REWARDS)
                        context.getString(R.string.prediction_integrity)
                    } else {
                        // The free vote was already used (on Twitch or elsewhere): offer the paid ones.
                        if (!paid && response.detail() == "TOKENS_REQUIRED" && viewModel.pollVotes.value[pollId] == null) {
                            viewModel.pollVotes.value = viewModel.pollVotes.value + (pollId to "")
                        }
                        rejection(context, response.detail())
                    }
                    Outcome.UNKNOWN -> context.getString(R.string.poll_unknown) + (response.detail()?.let { "\n" + context.getString(R.string.channel_rewards_twitch_code, it) } ?: "")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context.getString(R.string.poll_unknown)
            }
            sending = false
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            render()
        }
    }

    private fun rejection(context: Context, code: String?): String = when (code) {
        "POLL_NOT_FOUND", "POLL_NOT_ACTIVE" -> context.getString(R.string.poll_error_closed)
        "VOTE_ID_CONFLICT" -> context.getString(R.string.poll_error_in_progress)
        "MULTI_CHOICE_VOTE_FORBIDDEN" -> context.getString(R.string.poll_error_multiple)
        "INSUFFICIENT_COMMUNITY_POINTS_BALANCE" -> context.getString(R.string.poll_error_points)
        "INSUFFICIENT_BITS_BALANCE" -> context.getString(R.string.poll_error_bits)
        "TOKENS_REQUIRED" -> context.getString(R.string.poll_error_tokens)
        "USER_FORBIDDEN" -> context.getString(R.string.poll_error_forbidden)
        "SELF_BITS_VOTE_NOT_ALLOWED" -> context.getString(R.string.poll_error_self_bits)
        "RATE_LIMITED", "HTTP_429" -> context.getString(R.string.prediction_error_rate)
        else -> context.getString(R.string.poll_error) + (code?.let { "\n" + context.getString(R.string.channel_rewards_twitch_code, it) } ?: "")
    }

    override fun onIntegrityDialogCallback(callback: String?) {
        if (callback == IntegrityDialog.CALLBACK_REWARDS) context?.let { Toast.makeText(it, R.string.prediction_integrity_done, Toast.LENGTH_SHORT).show() }
    }

    private fun session() = sessions.current(requireArguments().getString(CHANNEL_ID), requireArguments().getString(CHANNEL_LOGIN))

    private fun text(sizeSp: Float, bold: Boolean = false) = TextView(requireContext()).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun box(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(4).toFloat()
        setColor(color)
    }

    private fun secondary(): Int = themeColor(android.R.attr.textColorSecondary, Color.GRAY)

    private fun surface(): Int = themeColor(com.google.android.material.R.attr.colorSurfaceContainerHigh, 0xFF26262C.toInt())

    private fun themeColor(attr: Int, fallback: Int): Int = requireContext().obtainStyledAttributes(intArrayOf(attr)).let { attrs ->
        attrs.getColor(0, fallback).also { attrs.recycle() }
    }

    private fun matchWrap(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    companion object {
        const val TAG = "pollSheet"
        private const val CHANNEL_ID = "pollChannelId"
        private const val CHANNEL_LOGIN = "pollChannelLogin"
        private const val PURPLE = 0xFF9147FF.toInt()
        private const val PREF_SKIP_PAID_VOTE_WARNING = "poll_skip_paid_vote_warning"

        fun newInstance(channelId: String, channelLogin: String) = PollSheet().apply {
            arguments = Bundle().apply { putString(CHANNEL_ID, channelId); putString(CHANNEL_LOGIN, channelLogin) }
        }
    }
}
