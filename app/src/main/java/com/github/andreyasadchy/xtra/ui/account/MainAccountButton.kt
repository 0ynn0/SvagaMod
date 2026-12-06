package com.github.andreyasadchy.xtra.ui.account

import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.findNavController
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.target
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.CircleCropTransformation
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.google.android.material.appbar.MaterialToolbar
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

object MainAccountButton {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun twitchAccountProfile(): TwitchAccountProfile
        fun svagaAuthManager(): SvagaAuthManager
    }

    /** Call right after `setupWithNavController`; does nothing on screens that show Up. */
    fun install(fragment: Fragment, toolbar: MaterialToolbar) {
        if (toolbar.navigationIcon != null) return
        val deps = EntryPointAccessors.fromApplication(fragment.requireContext().applicationContext, Deps::class.java)
        val profile = deps.twitchAccountProfile()
        val svaga = deps.svagaAuthManager()
        val sizePx = (32 * toolbar.resources.displayMetrics.density).toInt()
        toolbar.setNavigationOnClickListener {
            if (fragment.childFragmentManager.findFragmentByTag(AccountSheet.TAG) == null) {
                AccountSheet().show(fragment.childFragmentManager, AccountSheet.TAG)
            }
        }
        var loadedUrl: String? = null
        var loadedAvatar: Drawable? = null
        var shownAvatar: Drawable? = null
        var shownConnected = false
        fun show(avatar: Drawable?, connected: Boolean) {
            shownAvatar = avatar
            shownConnected = connected
            val base = avatar ?: ContextCompat.getDrawable(toolbar.context, R.drawable.ic_account_placeholder) ?: return
            toolbar.navigationIcon = AccountAvatarDrawable(base, connected, sizePx)
            toolbar.navigationContentDescription = fragment.getString(
                if (connected) R.string.account_button_connected else R.string.account_button_not_connected,
            )
        }
        show(null, connected = false)
        // setupWithNavController clears a top-level screen's navigation icon on every
        // destination change (dialog closing, tab switch), so restore the avatar.
        val navController = fragment.findNavController()
        val ownDestination = navController.currentDestination?.id
        val restore = NavController.OnDestinationChangedListener { _, destination, _ ->
            if (destination.id == ownDestination) show(shownAvatar, shownConnected)
        }
        navController.addOnDestinationChangedListener(restore)
        fragment.viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = navController.removeOnDestinationChangedListener(restore)
        })
        profile.refresh()
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            fragment.viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(profile.account, svaga.account) { twitch, svagaAccount -> twitch to svagaAccount }
                    .collect { (twitch, svagaAccount) ->
                        val connected = twitch != null && svagaAccount != null
                        val url = twitch?.avatarUrl
                        when {
                            url == null -> show(null, connected)
                            url == loadedUrl && loadedAvatar != null -> show(loadedAvatar, connected)
                            else -> {
                                show(null, connected)
                                loadAvatar(toolbar, url, sizePx) { drawable ->
                                    loadedUrl = url
                                    loadedAvatar = drawable
                                    show(drawable, svaga.account.value != null && profile.account.value != null)
                                }
                            }
                        }
                    }
            }
        }
    }

    private fun loadAvatar(toolbar: MaterialToolbar, url: String, px: Int, onLoaded: (Drawable) -> Unit) {
        val context = toolbar.context
        context.imageLoader.enqueue(
            ImageRequest.Builder(context)
                .data(url)
                .size(Size(px, px))
                .transformations(CircleCropTransformation())
                .target(onSuccess = { image -> onLoaded(image.asDrawable(context.resources)) })
                .build()
        )
    }
}
