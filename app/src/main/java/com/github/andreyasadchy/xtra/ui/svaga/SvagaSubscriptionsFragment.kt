package com.github.andreyasadchy.xtra.ui.svaga

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthDialog
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaHubState
import com.github.andreyasadchy.xtra.svagaplus.SvagaSubscription
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SvagaSubscriptionsFragment : Fragment() {

    @Inject
    lateinit var repository: SvagaViewerRepository

    @Inject
    lateinit var auth: SvagaAuthManager

    private var content: LinearLayout? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        content = column
        return NestedScrollView(ctx).apply { addView(column) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(repository.state, auth.account) { state, _ -> state }.collect(::render)
            }
        }
    }

    private fun render(state: SvagaHubState) {
        val column = content ?: return
        column.removeAllViews()
        val account = auth.account.value
        when {
            account != null && !account.telegramLinked -> {
                column.addView(message(getString(R.string.svaga_style_empty_tg_text)))
                column.addView(SvagaHubUi.rect(MaterialButton(requireContext())).apply {
                    setText(R.string.svaga_tg_link_action)
                    setOnClickListener { SvagaAuthDialog.showOnce(childFragmentManager, SvagaAuthDialog.linkTelegram()) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                })
            }
            state.subscriptions.isEmpty() -> column.addView(message(
                getString(if (state.loading) R.string.svaga_hub_loading else R.string.svaga_subs_empty),
            ))
            else -> state.subscriptions.forEach { sub ->
                val credits = state.credits.filter { it.subscriptionId != null && it.subscriptionId == sub.id }
                column.addView(card(sub, credits.size, credits.sumOf { it.months }), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(12) })
            }
        }
    }

    private fun card(sub: SvagaSubscription, creditCount: Int, creditMonths: Int): View {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            radius = dp(6).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            setStrokeColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant))
            alpha = if (sub.isActive && !sub.isBanned) 1f else 0.7f
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val avatar = ImageView(ctx)
        SvagaHubUi.loadImage(avatar, sub.channelAvatar, circle = true)
        header.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)))
        val names = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        names.addView(TextView(ctx).apply {
            text = sub.channelName
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
        })
        val tags = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        when {
            sub.isBanned -> tags.addView(SvagaHubUi.tag(ctx, getString(R.string.svaga_subs_banned), 0xFFFC8181.toInt()))
            !sub.isActive -> tags.addView(SvagaHubUi.tag(ctx, getString(R.string.svaga_subs_inactive), 0xFFA1A1AA.toInt()))
            else -> tags.addView(SvagaHubUi.tag(ctx, getString(R.string.svaga_subs_active), 0xFF68D391.toInt()))
        }
        milestone(sub.totalMonths)?.let {
            tags.addView(SvagaHubUi.tag(ctx, it, 0xFFFBBF24.toInt()), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            })
        }
        names.addView(tags, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        header.addView(names, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (!sub.currentBadgeUrl.isNullOrBlank()) {
            val badge = ImageView(ctx)
            SvagaHubUi.loadImage(badge, sub.currentBadgeUrl)
            header.addView(badge, LinearLayout.LayoutParams(dp(32), dp(32)))
        }
        column.addView(header)

        val tiles = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, 0)
        }
        tiles.addView(tile(getString(R.string.svaga_subs_streak), SvagaHubUi.months(sub.streak)), tileParams())
        tiles.addView(tile(getString(R.string.svaga_subs_tenure), SvagaHubUi.monthYear(sub.firstDate)?.let { getString(R.string.svaga_subs_since, it) } ?: SvagaHubUi.months(sub.totalMonths)), tileParams())
        SvagaHubUi.dayMonth(sub.nextPaymentDate)?.let { tiles.addView(tile(getString(R.string.svaga_subs_renewal), it), tileParams()) }
        column.addView(tiles)

        if (sub.tiers.size >= 2) column.addView(tierProgress(sub))
        if (creditCount > 0) {
            column.addView(TextView(ctx).apply {
                text = getString(R.string.svaga_subs_credits, creditCount, SvagaHubUi.months(creditMonths))
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                setPadding(0, dp(10), 0, 0)
            })
        }
        card.addView(column)
        return card
    }

    private fun tierProgress(sub: SvagaSubscription): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(14), 0, 0)
        }
        val next = sub.tiers.firstOrNull { it.monthsRequired > sub.totalMonths }
        val previous = sub.tiers.lastOrNull { it.monthsRequired <= sub.totalMonths }?.monthsRequired ?: 0
        box.addView(TextView(ctx).apply {
            text = if (next == null) {
                getString(R.string.svaga_subs_tier_max)
            } else {
                getString(R.string.svaga_subs_tier_next, SvagaHubUi.months(next.monthsRequired - sub.totalMonths))
            }
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
        })
        box.addView(LinearProgressIndicator(ctx).apply {
            max = 1000
            trackCornerRadius = dp(2)
            trackThickness = dp(6)
            progress = if (next == null) 1000 else {
                val span = (next.monthsRequired - previous).coerceAtLeast(1)
                ((sub.totalMonths - previous).coerceAtLeast(0) * 1000 / span)
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        val icons = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        sub.tiers.forEach { tier ->
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                alpha = if (tier.monthsRequired <= sub.totalMonths) 1f else 0.4f
            }
            val image = ImageView(ctx)
            SvagaHubUi.loadImage(image, tier.badgeUrl)
            cell.addView(image, LinearLayout.LayoutParams(dp(28), dp(28)))
            cell.addView(TextView(ctx).apply {
                text = getString(R.string.svaga_subs_tier_months, tier.monthsRequired)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelSmall)
            })
            icons.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(icons)
        return box
    }

    private fun tile(label: String, value: String): View = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        addView(TextView(context).apply {
            text = label
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelSmall)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
        })
        addView(TextView(context).apply {
            text = value
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
        })
    }

    private fun tileParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    /** Milestones match the website. */
    private fun milestone(months: Int): String? = when {
        months >= 36 -> "3 года"
        months >= 24 -> "2 года"
        months >= 12 -> "Год"
        months >= 6 -> "Полгода"
        months >= 3 -> "3 месяца"
        else -> null
    }

    private fun message(value: String) = TextView(requireContext()).apply {
        text = value
        gravity = Gravity.CENTER
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
        setPadding(dp(16), dp(48), dp(16), dp(16))
    }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    override fun onDestroyView() {
        content = null
        super.onDestroyView()
    }
}
