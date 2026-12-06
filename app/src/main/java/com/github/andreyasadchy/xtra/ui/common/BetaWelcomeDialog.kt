package com.github.andreyasadchy.xtra.ui.common

import android.app.Dialog
import android.content.DialogInterface
import android.content.SharedPreferences
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.text.HtmlCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.prefs
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Marked seen only on tap or dismiss, not on show, so a crash or killed process before that shows it again. */
class BetaWelcomeDialog : DialogFragment() {

    companion object {
        private const val TAG = "betaWelcome"

        fun shouldShow(prefs: SharedPreferences) = !prefs.getBoolean(C.BETA_WELCOME_SHOWN, false)

        fun showIfNeeded(fragmentManager: FragmentManager, prefs: SharedPreferences) {
            if (!shouldShow(prefs) || fragmentManager.findFragmentByTag(TAG) != null || fragmentManager.isStateSaved) return
            BetaWelcomeDialog().show(fragmentManager, TAG)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val message = HtmlCompat.fromHtml(getString(R.string.beta_welcome_message), HtmlCompat.FROM_HTML_MODE_LEGACY)
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.beta_welcome_title)
            .setMessage(message)
            .setPositiveButton(R.string.beta_welcome_ok) { _, _ -> markShown() }
            .create()
            .apply {
                setOnShowListener { findViewById<TextView>(android.R.id.message)?.movementMethod = LinkMovementMethod.getInstance() }
            }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        markShown()
    }

    private fun markShown() {
        requireContext().prefs().edit { putBoolean(C.BETA_WELCOME_SHOWN, true) }
    }
}
