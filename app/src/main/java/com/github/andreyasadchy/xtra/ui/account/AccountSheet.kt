package com.github.andreyasadchy.xtra.ui.account

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthDialog
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerAccount
import com.github.andreyasadchy.xtra.ui.login.LoginActivity
import com.github.andreyasadchy.xtra.ui.main.MainActivity
import com.github.andreyasadchy.xtra.ui.settings.SettingsActivity
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubActivity
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.github.andreyasadchy.xtra.util.getAlertDialogBuilder
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AccountSheet : BottomSheetDialogFragment() {

    @Inject
    lateinit var twitch: TwitchAccountProfile

    @Inject
    lateinit var svaga: SvagaAuthManager

    private var content: LinearLayout? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val column = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }
        content = column
        return column
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        twitch.refresh()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(twitch.account, svaga.account, svaga.reconnectNeeded) { t, s, r -> Triple(t, s, r) }
                    .collect { (t, s, r) -> render(t, s, r) }
            }
        }
    }

    private fun render(account: TwitchAccount?, svagaAccount: SvagaViewerAccount?, reconnect: Boolean) {
        val column = content ?: return
        column.removeAllViews()

        column.addView(sectionTitle(getString(R.string.account_section_twitch)))
        column.addView(card {
            val profile = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                if (account != null) {
                    contentDescription = account.displayName ?: account.login
                    setBackgroundResource(TypedValue().also {
                        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
                    }.resourceId)
                    setOnClickListener { openOwnChannel(account) }
                }
            }
            val avatar = ImageView(requireContext())
            if (account?.avatarUrl != null) SvagaHubUi.loadImage(avatar, account.avatarUrl, circle = true)
            else avatar.setImageResource(R.drawable.ic_account_placeholder)
            profile.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))
            profile.addView(texts(
                title = account?.let { it.displayName ?: it.login } ?: getString(R.string.account_twitch_signed_out),
                subtitle = account?.let { "@${it.login}" } ?: getString(R.string.account_twitch_signed_out_hint),
            ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(profile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(button(getString(if (account != null) R.string.log_out else R.string.log_in), outlined = account != null) {
                if (account != null) confirmTwitchLogout(account) else twitchLogin()
            })
        })

        column.addView(sectionTitle(getString(R.string.account_section_svaga)))
        column.addView(card {
            val avatar = ImageView(requireContext())
            if (svagaAccount?.avatarUrl != null) SvagaHubUi.loadImage(avatar, svagaAccount.avatarUrl, circle = true)
            else avatar.setImageResource(R.mipmap.ic_launcher_round)
            addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))
            val subtitle = when {
                svagaAccount == null && reconnect -> getString(R.string.svaga_account_reconnect_summary)
                svagaAccount == null -> getString(R.string.account_svaga_signed_out_hint)
                svagaAccount.telegramLinked -> getString(R.string.svaga_hub_tg_linked)
                else -> getString(R.string.svaga_hub_tg_not_linked)
            }
            addView(texts(
                title = svagaAccount?.let { "@${it.twitchLogin}" } ?: getString(R.string.account_svaga_signed_out),
                subtitle = subtitle,
                subtitleColor = if (svagaAccount != null && !svagaAccount.telegramLinked) MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError) else null,
            ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (svagaAccount == null) {
                addView(button(getString(if (reconnect) R.string.svaga_reconnect_action else R.string.svaga_connect_action), outlined = false) {
                    SvagaAuthDialog.showOnce(parentFragmentManager)
                    dismiss()
                })
            }
        })
        if (svagaAccount != null) {
            val actions = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
            }
            actions.addView(button(getString(R.string.svaga_hub_title), outlined = false) {
                startActivity(SvagaHubActivity.intent(requireContext()))
                dismiss()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (!svagaAccount.telegramLinked) {
                actions.addView(button(getString(R.string.svaga_tg_link_action), outlined = true) {
                    SvagaAuthDialog.showOnce(parentFragmentManager, SvagaAuthDialog.linkTelegram())
                    dismiss()
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
            }
            column.addView(actions)
        }

        column.addView(MaterialButton(requireContext(), null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.settings)
            setOnClickListener {
                (activity as? MainActivity)?.settingsResultLauncher?.launch(Intent(requireContext(), SettingsActivity::class.java))
                    ?: startActivity(Intent(requireContext(), SettingsActivity::class.java))
                dismiss()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.END
            topMargin = dp(12)
        })
    }

    private fun openOwnChannel(account: TwitchAccount) {
        val activity = activity as? MainActivity ?: return
        activity.openChannel(account.userId, account.login, account.displayName, account.avatarUrl)
        dismiss()
    }

    private fun twitchLogin() {
        val activity = activity as? MainActivity ?: return
        activity.loginResultLauncher?.launch(Intent(activity, LoginActivity::class.java))
        dismiss()
    }

    private fun confirmTwitchLogout(account: TwitchAccount) {
        val activity = activity as? MainActivity ?: return
        activity.getAlertDialogBuilder()
            .setTitle(R.string.logout_title)
            .setMessage(getString(R.string.logout_msg, account.login))
            .setNegativeButton(R.string.no, null)
            .setPositiveButton(R.string.yes) { _, _ ->
                activity.logoutResultLauncher?.launch(Intent(activity, LoginActivity::class.java))
            }
            .show()
        dismiss()
    }

    private fun card(build: LinearLayout.() -> Unit): View {
        val card = MaterialCardView(requireContext()).apply {
            radius = dp(6).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            setStrokeColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant))
        }
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
        }
        row.build()
        card.addView(row)
        return card
    }

    private fun texts(title: String, subtitle: String, subtitleColor: Int? = null) = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), 0, dp(8), 0)
        addView(TextView(context).apply {
            text = title
            maxLines = 1
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
        })
        addView(TextView(context).apply {
            text = subtitle
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            subtitleColor?.let(::setTextColor)
        })
    }

    private fun button(text: String, outlined: Boolean, onClick: () -> Unit) =
        SvagaHubUi.rect(if (outlined) MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle) else MaterialButton(requireContext())).apply {
            this.text = text
            setOnClickListener { onClick() }
        }

    private fun sectionTitle(text: String) = TextView(requireContext()).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
        setPadding(dp(4), dp(14), 0, dp(8))
    }.also { it.isVisible = true }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    override fun onDestroyView() {
        content = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "AccountSheet"
    }
}
