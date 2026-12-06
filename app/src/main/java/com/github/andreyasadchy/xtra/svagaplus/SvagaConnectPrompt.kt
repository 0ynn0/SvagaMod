package com.github.andreyasadchy.xtra.svagaplus

import android.view.View
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.isTelevision
import com.github.andreyasadchy.xtra.util.prefs
import com.github.andreyasadchy.xtra.util.tokenPrefs
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import javax.inject.Inject
import javax.inject.Singleton

/** "Reconnect" after the server rejected the token; "Connect" once per Twitch account without Svaga+. */
@Singleton
class SvagaConnectPrompt @Inject constructor(
    private val authManager: SvagaAuthManager,
) {
    private var shownThisProcess = false

    fun maybeShow(activity: FragmentActivity, anchor: View?) {
        if (shownThisProcess || activity.isTelevision()) return
        val root = activity.findViewById<View>(android.R.id.content) ?: return

        if (authManager.reconnectNeeded.value) {
            shownThisProcess = true
            show(activity, root, anchor, R.string.svaga_reconnect_prompt, R.string.svaga_reconnect_action) {
                authManager.dismissReconnect()
            }
            return
        }

        if (authManager.account.value != null) return
        val twitchUserId = activity.tokenPrefs().getString(C.USER_ID, null)?.takeIf { it.isNotBlank() } ?: return
        val promptedKey = PREF_PROMPTED_PREFIX + twitchUserId
        if (activity.prefs().getBoolean(promptedKey, false)) return
        activity.prefs().edit { putBoolean(promptedKey, true) }
        shownThisProcess = true
        show(activity, root, anchor, R.string.svaga_connect_prompt, R.string.svaga_connect_action, onDismissed = null)
    }

    private fun show(
        activity: FragmentActivity,
        root: View,
        anchor: View?,
        textRes: Int,
        actionRes: Int,
        onDismissed: (() -> Unit)?,
    ) {
        Snackbar.make(root, textRes, PROMPT_DURATION_MS)
            .setAction(actionRes) { openSignIn(activity) }
            .apply { if (anchor != null && anchor.isShown) setAnchorView(anchor) }
            .addCallback(object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                    onDismissed?.invoke()
                }
            })
            .show()
    }

    private fun openSignIn(activity: FragmentActivity) {
        val fm = activity.supportFragmentManager
        if (!fm.isStateSaved && fm.findFragmentByTag(SvagaAuthDialog.TAG) == null) {
            SvagaAuthDialog().show(fm, SvagaAuthDialog.TAG)
        }
    }

    private companion object {
        const val PREF_PROMPTED_PREFIX = "svaga_connect_prompted_"
        const val PROMPT_DURATION_MS = 8_000
    }
}
