package com.github.andreyasadchy.xtra.ui.svaga

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.ActivitySvagaHubBinding
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthDialog
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerAccount
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerRepository
import com.github.andreyasadchy.xtra.ui.settings.SettingsActivity
import com.github.andreyasadchy.xtra.util.applyTheme
import com.google.android.material.tabs.TabLayoutMediator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SvagaHubActivity : AppCompatActivity() {

    @Inject
    lateinit var auth: SvagaAuthManager

    @Inject
    lateinit var repository: SvagaViewerRepository

    private lateinit var binding: ActivitySvagaHubBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyTheme()
        enableEdgeToEdge()
        binding = ActivitySvagaHubBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets()

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.refresh -> refresh(force = true)
                R.id.openSite -> openSite()
                R.id.settings -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        binding.signIn.setOnClickListener { SvagaAuthDialog.showOnce(supportFragmentManager) }

        binding.pager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = TABS.size
            override fun createFragment(position: Int): Fragment = when (TABS[position]) {
                Tab.STYLE -> SvagaStyleFragment()
                Tab.COLLECTION -> SvagaCollectionFragment()
                Tab.SUBSCRIPTIONS -> SvagaSubscriptionsFragment()
            }
        }
        TabLayoutMediator(binding.tabs, binding.pager) { tab, position ->
            tab.setText(TABS[position].title)
        }.attach()
        intent.getStringExtra(EXTRA_TAB)?.let { name ->
            TABS.indexOfFirst { it.name == name }.takeIf { it >= 0 }?.let { binding.pager.setCurrentItem(it, false) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(auth.account, auth.reconnectNeeded, repository.state) { account, reconnect, state ->
                        Triple(account, reconnect, state)
                    }.collect { (account, reconnect, state) ->
                        renderAccount(account, reconnect, state.error)
                        binding.loading.isVisible = state.loading
                    }
                }
                // Reload when the viewer signs in, switches account or links Telegram.
                launch {
                    auth.account.distinctUntilChangedBy { it?.let { a -> a.token + a.telegramLinked } }.collect { account ->
                        if (account == null) repository.clear() else refresh(force = false)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Telegram may have been linked in the bot meanwhile.
        if (auth.account.value?.telegramLinked == false) lifecycleScope.launch { auth.refreshAccount() }
    }

    private fun refresh(force: Boolean) {
        lifecycleScope.launch { repository.refresh(force) }
    }

    private fun renderAccount(account: SvagaViewerAccount?, reconnect: Boolean, error: String?) = with(binding) {
        val signedIn = account != null
        signedOut.isVisible = !signedIn
        pager.isVisible = signedIn
        tabs.isVisible = signedIn
        accountRow.isVisible = signedIn
        toolbar.menu.findItem(R.id.refresh)?.isVisible = signedIn
        if (account != null) {
            login.text = getString(R.string.svaga_hub_login, account.twitchLogin)
            accountStatus.setText(if (account.telegramLinked) R.string.svaga_hub_tg_linked else R.string.svaga_hub_tg_not_linked)
            if (avatar.tag != account.avatarUrl) {
                avatar.tag = account.avatarUrl
                SvagaHubUi.loadImage(avatar, account.avatarUrl, circle = true)
                if (account.avatarUrl == null) avatar.setImageResource(R.mipmap.ic_launcher_round)
            }
        }
        when {
            !signedIn && reconnect -> showNotice(
                getString(R.string.svaga_reconnect_prompt), getString(R.string.svaga_account_reconnect_summary),
                getString(R.string.svaga_reconnect_action),
            ) { SvagaAuthDialog.showOnce(supportFragmentManager) }
            signedIn && error == SvagaViewerRepository.ERROR_NETWORK -> showNotice(
                getString(R.string.svaga_hub_offline_title), getString(R.string.svaga_hub_offline_text),
                getString(R.string.svaga_signin_retry),
            ) { refresh(force = true) }
            account != null && !account.telegramLinked -> showNotice(
                getString(R.string.svaga_tg_banner_title), getString(R.string.svaga_tg_banner_summary),
                getString(R.string.svaga_tg_banner_action),
            ) { SvagaAuthDialog.showOnce(supportFragmentManager, SvagaAuthDialog.linkTelegram()) }
            else -> noticeCard.isVisible = false
        }
    }

    private fun showNotice(title: String, text: String, action: String, onAction: () -> Unit) = with(binding) {
        noticeCard.isVisible = true
        noticeTitle.text = title
        noticeText.text = text
        noticeAction.text = action
        noticeAction.setOnClickListener { onAction() }
    }

    private fun openSite() {
        val url = auth.getViewerConnectUrl().removeSuffix("/viewer-connect") + "/viewer/settings"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: Exception) {
        }
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.appBar.updatePadding(top = insets.top, left = insets.left, right = insets.right)
            binding.pager.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = insets.left
                rightMargin = insets.right
            }
            binding.pager.updatePadding(bottom = insets.bottom)
            binding.signedOut.updatePadding(bottom = insets.bottom)
            windowInsets
        }
    }

    private enum class Tab(val title: Int) {
        STYLE(R.string.svaga_hub_tab_style),
        COLLECTION(R.string.svaga_hub_tab_collection),
        SUBSCRIPTIONS(R.string.svaga_hub_tab_subscriptions),
    }

    companion object {
        private val TABS = Tab.entries
        private const val EXTRA_TAB = "tab"

        fun intent(context: Context, tab: String? = null): Intent =
            Intent(context, SvagaHubActivity::class.java).apply { tab?.let { putExtra(EXTRA_TAB, it) } }
    }
}
