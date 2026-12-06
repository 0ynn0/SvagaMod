package com.github.andreyasadchy.xtra.svagaplus

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Message
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.res.use
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.github.andreyasadchy.xtra.R
import com.google.android.material.button.MaterialButton
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.google.android.material.color.MaterialColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Svaga+ viewer sign-in and Telegram linking.
 *
 * Sign-in catches the Twitch redirect before the Svaga+ site loads, so the one-time code is
 * exchanged exactly once, by the app. Telegram linking loads the same authorize link WITHOUT
 * catching the redirect, because the site shows its Telegram step only right after its own
 * code exchange. The sheet closes once `/viewer/me` reports Telegram as linked.
 */
@AndroidEntryPoint
class SvagaAuthDialog : DialogFragment() {

    @Inject
    lateinit var authManager: SvagaAuthManager

    private var titleView: TextView? = null
    private var statusView: TextView? = null
    private var pageProgress: ProgressBar? = null
    private var panel: LinearLayout? = null
    private var panelTitle: TextView? = null
    private var panelSubtitle: TextView? = null
    private var fakeBar: SvagaProgressBar? = null
    private var actionRow: LinearLayout? = null
    private var primaryButton: MaterialButton? = null
    private var secondaryButton: MaterialButton? = null
    private var webContainer: FrameLayout? = null
    private var webView: WebView? = null
    private var popupView: WebView? = null

    /** Set only while signing in; in Telegram mode the site handles the redirect itself. */
    private var request: SvagaSignInRequest? = null
    private var callbackHandled = false

    private var linkMode = false
    private var waitingForTelegram = false
    private var linkedHandled = false
    private var pollJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, com.google.android.material.R.style.ThemeOverlay_Material3_Dialog)
        linkMode = savedInstanceState?.getBoolean(STATE_LINK_MODE)
            ?: (arguments?.getString(ARG_MODE) == MODE_LINK_TELEGRAM)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LINK_MODE, linkMode)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val topBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(8f), dp(8f), dp(4f))
        }
        val title = TextView(ctx).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f) }
        titleView = title
        topBar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(ImageButton(ctx).apply {
            setImageResource(R.drawable.baseline_close_black_36)
            contentDescription = getString(R.string.close)
            background = null
            setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
            setOnClickListener { dismissAllowingStateLoss() }
        })
        root.addView(topBar)

        val status = TextView(ctx).apply {
            setPadding(dp(16f), 0, dp(16f), dp(6f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        statusView = status
        root.addView(status)

        val actions = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(12f), 0, dp(12f), dp(8f))
            isVisible = false
        }
        val secondary = SvagaHubUi.rect(MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle))
        val primary = SvagaHubUi.rect(MaterialButton(ctx))
        actions.addView(secondary)
        actions.addView(primary, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8f)
        })
        actionRow = actions
        primaryButton = primary
        secondaryButton = secondary
        root.addView(actions)

        val bar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3f))
            isVisible = false
        }
        pageProgress = bar
        root.addView(bar)

        root.addView(buildWorkingPanel(ctx))

        val web = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(520f))
            isVisible = false
        }
        val wv = WebView(ctx).apply {
            configure(this)
            webViewClient = MainClient()
            webChromeClient = PopupChromeClient()
        }
        webView = wv
        web.addView(wv)
        webContainer = web
        root.addView(web)
        return root
    }

    private fun buildWorkingPanel(ctx: android.content.Context): View {
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24f), dp(8f), dp(24f), dp(36f))
            isVisible = false
        }
        column.addView(
            ImageView(ctx).apply {
                setImageResource(R.mipmap.ic_launcher_round)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dp(72f), dp(72f)),
        )
        val headline = TextView(ctx).apply {
            gravity = Gravity.CENTER
            TextViewCompat.setTextAppearance(this, com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall)
        }
        column.addView(headline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16f)
        })
        val subtitle = TextView(ctx).apply {
            gravity = Gravity.CENTER
            TextViewCompat.setTextAppearance(this, com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
        }
        column.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        })
        val fake = SvagaProgressBar(ctx)
        column.addView(fake, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8f)).apply {
            topMargin = dp(28f)
            marginStart = dp(16f)
            marginEnd = dp(16f)
        })
        panel = column
        panelTitle = headline
        panelSubtitle = subtitle
        fakeBar = fake
        return column
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            authManager.account.collect { account ->
                if (linkMode && account?.telegramLinked == true) onTelegramLinked()
            }
        }
        if (linkMode) startTelegramLink() else startSignIn()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog?.setOnKeyListener { _, keyCode, event ->
            if (keyCode != KeyEvent.KEYCODE_BACK || event.action != KeyEvent.ACTION_UP) return@setOnKeyListener false
            val popup = popupView
            val main = webView
            when {
                popup != null -> closePopup(popup)
                main != null && webContainer?.isVisible == true && main.canGoBack() -> main.goBack()
                else -> return@setOnKeyListener false
            }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        // Back from the Telegram app: check at once instead of waiting for the next poll.
        if (linkMode && waitingForTelegram) checkTelegramLinked()
    }

    private fun startSignIn() {
        callbackHandled = false
        request = null
        showWorking(getString(R.string.svaga_signin_title), getString(R.string.svaga_signin_wait), restart = true)
        viewLifecycleOwner.lifecycleScope.launch {
            authManager.beginSignIn()
                .onSuccess { req ->
                    request = req
                    // Stays hidden: a viewer who allowed Svaga+ before is redirected without seeing Twitch.
                    webView?.loadUrl(req.authorizeUrl)
                }
                .onFailure { showError(it.message ?: getString(R.string.connection_error)) { startSignIn() } }
        }
    }

    private fun handleRedirect(url: String): Boolean {
        val req = request ?: return false
        val callback = SvagaOAuth.parseCallback(url, req.redirectUri, req.state) ?: return false
        if (callbackHandled) return true
        callbackHandled = true
        webView?.stopLoading()
        when (callback) {
            is SvagaOAuth.Callback.Code -> exchange(callback.code, req.redirectUri)
            is SvagaOAuth.Callback.Denied -> showError(callback.description ?: getString(R.string.svaga_signin_denied)) { startSignIn() }
            SvagaOAuth.Callback.StateMismatch,
            SvagaOAuth.Callback.Incomplete -> showError(getString(R.string.svaga_signin_state_mismatch)) { startSignIn() }
        }
        return true
    }

    private fun exchange(code: String, redirectUri: String) {
        showWorking(getString(R.string.svaga_signin_title), getString(R.string.svaga_signin_wait), restart = false)
        viewLifecycleOwner.lifecycleScope.launch {
            authManager.completeOAuthCode(code, redirectUri)
                .onSuccess { account ->
                    request = null
                    fakeBar?.finish {
                        if (account.telegramLinked) {
                            toast(getString(R.string.svaga_signin_success, account.twitchLogin))
                            dismissAllowingStateLoss()
                        } else {
                            showTelegramOffer(account)
                        }
                    }
                }
                .onFailure { showError(it.message ?: getString(R.string.connection_error)) { startSignIn() } }
        }
    }

    private fun showTelegramOffer(account: SvagaViewerAccount) {
        webView?.loadUrl("about:blank")
        showMessage(getString(R.string.svaga_tg_title), getString(R.string.svaga_tg_offer, account.twitchLogin))
        showActions(
            primary = getString(R.string.svaga_tg_link_action) to {
                linkMode = true
                startTelegramLink()
            },
            secondary = getString(R.string.svaga_tg_later) to {
                toast(getString(R.string.svaga_signin_success_no_tg, account.twitchLogin))
                dismissAllowingStateLoss()
            },
        )
    }

    private fun startTelegramLink() {
        if (authManager.currentToken == null) {
            // The banner is shown only while connected; if the token died meanwhile, sign in first.
            linkMode = false
            startSignIn()
            return
        }
        request = null
        waitingForTelegram = false
        showWorking(getString(R.string.svaga_tg_title), getString(R.string.svaga_tg_loading), restart = true)
        viewLifecycleOwner.lifecycleScope.launch {
            authManager.beginSignIn()
                .onSuccess { req ->
                    // request stays null: the site exchanges this code and shows its Telegram step.
                    webView?.loadUrl(req.authorizeUrl)
                }
                .onFailure { showError(it.message ?: getString(R.string.connection_error)) { startTelegramLink() } }
        }
    }

    private fun onTelegramLeftToBot() {
        waitingForTelegram = true
        statusView?.text = getString(R.string.svaga_tg_waiting)
        showActions(
            primary = getString(R.string.svaga_tg_check) to { checkTelegramLinked(reportNotYet = true) },
            secondary = null,
        )
        pollJob?.cancel()
        pollJob = viewLifecycleOwner.lifecycleScope.launch {
            repeat(POLL_ATTEMPTS) {
                delay(POLL_INTERVAL_MS)
                if (authManager.refreshAccount()?.telegramLinked == true) return@launch
            }
        }
    }

    private fun checkTelegramLinked(reportNotYet: Boolean = false) {
        viewLifecycleOwner.lifecycleScope.launch {
            val account = authManager.refreshAccount()
            if (account?.telegramLinked != true && reportNotYet) {
                toast(getString(R.string.svaga_tg_not_yet))
            }
        }
    }

    private fun onTelegramLinked() {
        if (linkedHandled) return
        linkedHandled = true
        pollJob?.cancel()
        toast(getString(R.string.svaga_tg_linked_toast))
        dismissAllowingStateLoss()
    }

    private fun openTelegram(url: String): Boolean {
        val uri = url.toUri()
        val candidates = buildList {
            SvagaTelegramLinks.toTgScheme(url)?.let { add(it.toUri()) }
            add(uri)
        }
        for (target in candidates) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, target))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        toast(getString(R.string.svaga_tg_open_failed))
        return false
    }

    private fun showWorking(title: String, subtitle: String, restart: Boolean) {
        titleView?.text = null
        statusView?.isVisible = false
        actionRow?.isVisible = false
        pageProgress?.isVisible = false
        webContainer?.isVisible = false
        panelTitle?.text = title
        panelSubtitle?.text = subtitle
        panel?.isVisible = true
        if (restart) fakeBar?.start() else fakeBar?.resume()
    }

    private fun showWeb(title: String, hint: String) {
        fakeBar?.pause()
        panel?.isVisible = false
        actionRow?.isVisible = false
        titleView?.text = title
        statusView?.text = hint
        statusView?.isVisible = true
        webContainer?.isVisible = true
    }

    private fun showMessage(title: String, text: String) {
        fakeBar?.reset()
        panel?.isVisible = false
        pageProgress?.isVisible = false
        webContainer?.isVisible = false
        titleView?.text = title
        statusView?.text = text
        statusView?.isVisible = true
    }

    private fun showError(text: String, retry: () -> Unit) {
        showMessage(titleView?.text?.takeIf { it.isNotEmpty() }?.toString() ?: panelTitle?.text?.toString().orEmpty(), text)
        showActions(primary = getString(R.string.svaga_signin_retry) to retry, secondary = null)
    }

    private fun revealPage(url: String) {
        if (panel?.isVisible != true || callbackHandled || url == "about:blank") return
        if (linkMode) {
            fakeBar?.finish { showWeb(getString(R.string.svaga_tg_title), getString(R.string.svaga_tg_hint)) }
        } else {
            showWeb(getString(R.string.svaga_signin_title), getString(R.string.svaga_signin_hint))
        }
    }

    private fun showActions(primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
        primaryButton?.apply {
            text = primary.first
            setOnClickListener { primary.second() }
        }
        secondaryButton?.apply {
            isVisible = secondary != null
            text = secondary?.first
            setOnClickListener { secondary?.second?.invoke() }
        }
        actionRow?.isVisible = true
    }

    private fun toast(text: String) {
        context?.let { Toast.makeText(it, text, Toast.LENGTH_LONG).show() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(view: WebView) {
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        // The site opens the Telegram bot (or Telegram Login) with window.open after a request.
        view.settings.javaScriptCanOpenWindowsAutomatically = true
        view.settings.setSupportMultipleWindows(true)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        applyDarkMode(view)
    }

    private fun routeExternal(url: String): Boolean {
        if (SvagaTelegramLinks.isTelegramChatLink(url)) {
            if (openTelegram(url) && linkMode) onTelegramLeftToBot()
            return true
        }
        val scheme = url.toUri().scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            } catch (_: Exception) {
            }
            return true
        }
        return false
    }

    private inner class MainClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            route(request.url.toString())

        @Deprecated("Called on API < 24")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = route(url)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (handleRedirect(url)) return
            if (webContainer?.isVisible == true) pageProgress?.isVisible = true
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (callbackHandled) return
            pageProgress?.isVisible = false
            revealPage(url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            // The site routes to /viewer/settings once Telegram is linked (client-side navigation).
            if (linkMode && SvagaTelegramLinks.isViewerSettingsPage(url)) checkTelegramLinked()
        }

        private fun route(url: String): Boolean = handleRedirect(url) || routeExternal(url)
    }

    private inner class PopupChromeClient : WebChromeClient() {
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val container = webContainer ?: return false
            popupView?.let { closePopup(it) }
            val popup = WebView(view.context).apply {
                configure(this)
                webViewClient = PopupClient()
                webChromeClient = this@PopupChromeClient
            }
            container.addView(popup, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            popupView = popup
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = popup
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            closePopup(window)
        }
    }

    private inner class PopupClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            route(view, request.url.toString())

        @Deprecated("Called on API < 24")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = route(view, url)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (SvagaTelegramLinks.isTelegramChatLink(url)) {
                view.stopLoading()
                route(view, url)
            }
        }

        private fun route(view: WebView, url: String): Boolean {
            val wasChatLink = SvagaTelegramLinks.isTelegramChatLink(url)
            val handled = routeExternal(url)
            if (handled && wasChatLink) view.post { closePopup(view) }
            return handled
        }
    }

    private fun closePopup(popup: WebView) {
        if (popupView === popup) popupView = null
        (popup.parent as? ViewGroup)?.removeView(popup)
        popup.destroy()
    }

    private fun applyDarkMode(view: WebView) {
        val isLightTheme = requireContext().obtainStyledAttributes(intArrayOf(androidx.appcompat.R.attr.isLightTheme)).use {
            it.getBoolean(0, false)
        }
        @Suppress("DEPRECATION")
        if (!isLightTheme) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                WebSettingsCompat.setForceDark(view.settings, WebSettingsCompat.FORCE_DARK_ON)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
                WebSettingsCompat.setForceDarkStrategy(view.settings, WebSettingsCompat.DARK_STRATEGY_WEB_THEME_DARKENING_ONLY)
            }
        }
    }

    override fun onDestroyView() {
        pollJob?.cancel()
        popupView?.let { closePopup(it) }
        webView?.destroy()
        webView = null
        webContainer = null
        pageProgress = null
        fakeBar?.reset()
        fakeBar = null
        panel = null
        panelTitle = null
        panelSubtitle = null
        statusView = null
        titleView = null
        actionRow = null
        primaryButton = null
        secondaryButton = null
        super.onDestroyView()
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    companion object {
        const val TAG = "SvagaAuthDialog"

        private const val ARG_MODE = "mode"
        private const val MODE_LINK_TELEGRAM = "link_telegram"
        private const val STATE_LINK_MODE = "link_mode"

        /** About three minutes of /viewer/me checks after the viewer left for the bot. */
        private const val POLL_ATTEMPTS = 36
        private const val POLL_INTERVAL_MS = 5_000L

        fun signIn(): SvagaAuthDialog = SvagaAuthDialog()

        fun linkTelegram(): SvagaAuthDialog = SvagaAuthDialog().apply {
            arguments = Bundle().apply { putString(ARG_MODE, MODE_LINK_TELEGRAM) }
        }

        fun showOnce(manager: FragmentManager, dialog: SvagaAuthDialog = signIn()) {
            if (manager.findFragmentByTag(TAG) == null) dialog.show(manager, TAG)
        }
    }
}
