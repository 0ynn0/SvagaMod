package com.github.andreyasadchy.xtra.svagaplus

import android.webkit.WebStorage
import androidx.core.net.toUri

object SvagaWebSession {

    /**
     * Drops the site's localStorage (its viewer token from the Telegram step); Twitch cookies
     * stay because they belong to the app's Twitch sign-in. Main thread only.
     */
    fun clearSiteData(anyBackendUrl: String) {
        val uri = anyBackendUrl.toUri()
        val scheme = uri.scheme ?: return
        val authority = uri.encodedAuthority ?: return
        try {
            WebStorage.getInstance().deleteOrigin("$scheme://$authority")
        } catch (_: Exception) {
            // No WebView provider installed or it is updating; nothing to clear then.
        }
    }
}
