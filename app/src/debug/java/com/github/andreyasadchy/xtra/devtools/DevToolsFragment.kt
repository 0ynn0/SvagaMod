package com.github.andreyasadchy.xtra.devtools

import com.github.andreyasadchy.xtra.util.tokenPrefs
import com.github.andreyasadchy.xtra.util.C
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.chuckerteam.chucker.api.Chucker
import com.github.andreyasadchy.xtra.BuildConfig
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthManager
import com.github.andreyasadchy.xtra.svagaplus.SvagaBackend
import com.github.andreyasadchy.xtra.svagaplus.SvagaBackendSwitcher
import com.github.andreyasadchy.xtra.svagaplus.SvagaJwt
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerAccount
import com.github.andreyasadchy.xtra.ui.settings.MaterialPreferenceFragment
import com.github.andreyasadchy.xtra.util.getAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@AndroidEntryPoint
class DevToolsFragment : MaterialPreferenceFragment() {

    @Inject
    lateinit var backendSwitcher: SvagaBackendSwitcher

    @Inject
    lateinit var authManager: SvagaAuthManager

    private lateinit var backendCategory: PreferenceCategory
    private lateinit var accountPref: Preference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen

        backendCategory = screen.category("Бэкенд Сваги+")
        renderBackends()

        val account = screen.category("Аккаунт Сваги+")
        accountPref = account.item("Аккаунт", "Не подключён")
        account.item("Проверить токен на сервере", "GET /api/viewer/me; 401 и 422 сбрасывают аккаунт") {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = authManager.refreshAccount()
                toast(if (result == null) "Сервер отклонил токен, аккаунт сброшен" else "Токен принят: @${result.twitchLogin}")
            }
        }
        account.item("Испортить токен", "Меняет подпись: следующий запрос к серверу должен сбросить аккаунт") {
            val token = authManager.currentToken
            if (token == null) {
                toast("Сначала подключите аккаунт")
            } else {
                authManager.overrideTokenForDebug(SvagaJwt.corruptSignature(token))
                toast("Токен испорчен. Нажмите «Проверить токен» или откройте чат")
            }
        }

        // Channel Points need the web GQL token.
        val twitch = screen.category("Twitch-вход")
        val tokens = requireContext().tokenPrefs()
        fun has(value: String?) = if (value.isNullOrBlank()) "нет" else "есть"
        twitch.item("Аккаунт", tokens.getString(C.USERNAME, null)?.let { "@$it (id ${tokens.getString(C.USER_ID, null)})" } ?: "вход не выполнен")
        twitch.item(
            "Токены",
            "Helix: ${has(tokens.getString(C.TOKEN, null))} · GQL: ${has(tokens.getString(C.GQL_TOKEN2, null))} · " +
                "веб GQL (награды): ${has(tokens.getString(C.GQL_TOKEN_WEB, null))} · integrity-заголовки: ${has(tokens.getString(C.GQL_HEADERS, null))}",
        )

        val web = screen.category("WebView")
        web.item("Очистить cookie Twitch", "Следующий вход в Свагу+ спросит пароль Twitch") {
            val removed = clearCookies(TWITCH_COOKIE_URLS)
            toast("Удалено cookie Twitch: $removed")
        }
        web.item("Очистить хранилище сайта Сваги+", "localStorage и cookie текущего бэкенда во WebView") {
            val origin = backendSwitcher.currentUrl
            WebStorage.getInstance().deleteOrigin(origin)
            val removed = clearCookies(listOf(origin))
            toast("Хранилище $origin очищено, cookie: $removed")
        }

        val network = screen.category("Сеть")
        network.item("Инспектор запросов Сваги+", "Chucker; токены и cookie скрыты") {
            startActivity(Chucker.getLaunchIntent(requireContext()))
        }

        val ui = screen.category("Интерфейс")
        ui.addPreference(SwitchPreferenceCompat(ctx).apply {
            key = EnvironmentChip.PREF_SHOW
            title = "Плашка окружения"
            summary = "«DEV · бэкенд» вверху каждого экрана. Долгое нажатие прячет её до следующего экрана"
            setDefaultValue(true)
            isIconSpaceReserved = false
            isSingleLineTitle = false
        })

        val build = screen.category("Сборка")
        build.item(
            "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "${BuildConfig.APPLICATION_ID} · ${BuildConfig.BUILD_TYPE}\n" +
                "staging: " + (SvagaBackend.normalize(BuildConfig.SVAGA_STAGING_URL)
                    ?.let { "задан в local.properties" } ?: "не задан (svaga.stagingUrl в local.properties)"),
        )
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                authManager.account.collectLatest(::renderAccount)
            }
        }
    }

    private fun renderBackends() {
        backendCategory.removeAll()
        val current = backendSwitcher.currentUrl
        val staging = BuildConfig.SVAGA_STAGING_URL
        SvagaBackend.presets(staging, includeLocal = true).forEach { preset ->
            val active = preset.url.equals(current, ignoreCase = true)
            val title = when (preset.kind) {
                SvagaBackend.Kind.PROD -> "Prod"
                SvagaBackend.Kind.STAGING -> "Staging"
                SvagaBackend.Kind.LOCAL -> "Local (adb reverse tcp:5170 tcp:5170)"
                SvagaBackend.Kind.CUSTOM -> "Свой"
            }
            backendCategory.item(if (active) "✓ $title" else title, preset.url) { applyBackend(preset.url) }
        }
        val customActive = SvagaBackend.kindOf(current, staging) == SvagaBackend.Kind.CUSTOM
        backendCategory.item(
            if (customActive) "✓ Свой адрес" else "Свой адрес…",
            if (customActive) current else "Любой http(s)-адрес",
        ) { askCustomBackend(current) }
    }

    private fun applyBackend(url: String) {
        val applied = backendSwitcher.switchTo(url)
        if (applied == null) {
            toast("Неверный адрес: $url")
        } else {
            toast("Бэкенд: $applied")
            renderBackends()
        }
    }

    private fun askCustomBackend(current: String) {
        val ctx = requireContext()
        val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 18f, resources.displayMetrics).toInt()
        val input = EditText(ctx).apply {
            setText(current)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        val box = LinearLayout(ctx).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        ctx.getAlertDialogBuilder()
            .setTitle("Адрес бэкенда")
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ -> applyBackend(input.text?.toString().orEmpty()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun renderAccount(account: SvagaViewerAccount?) {
        if (!::accountPref.isInitialized) return
        if (account == null) {
            accountPref.title = "Не подключён"
            accountPref.summary = "Бэкенд: ${backendSwitcher.currentUrl}"
            return
        }
        val claims = SvagaJwt.decode(account.token)
        val expiry = claims?.expiresAtSec?.let { exp ->
            val daysLeft = (exp * 1000 - System.currentTimeMillis()) / 86_400_000
            "до ${DateFormat.getDateTimeInstance().format(Date(exp * 1000))} (дней: $daysLeft)"
        } ?: "срок не указан"
        accountPref.title = "@${account.twitchLogin}"
        accountPref.summary = buildString {
            append("id ${claims?.subject ?: "?"} · тип ${claims?.type ?: "?"} · $expiry\n")
            append("Telegram: ${if (account.telegramLinked) "привязан" else "не привязан"}")
            if (account.colorBanned) append(" · цвета заблокированы")
            append("\nБэкенд: ${backendSwitcher.currentUrl}")
        }
    }

    /** Returns how many cookies were found. */
    private fun clearCookies(urls: List<String>): Int {
        val manager = CookieManager.getInstance()
        var count = 0
        urls.forEach { url ->
            val host = url.toUri().host ?: return@forEach
            val names = manager.getCookie(url)
                ?.split(';')
                ?.mapNotNull { it.substringBefore('=').trim().takeIf(String::isNotEmpty) }
                .orEmpty()
            names.forEach { name ->
                manager.setCookie(url, "$name=; Max-Age=0; Path=/")
                manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=$host")
                val parent = host.substringAfter('.', "")
                if (parent.contains('.')) {
                    manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.$parent")
                }
            }
            count += names.size
        }
        manager.flush()
        return count
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    private fun PreferenceScreen.category(title: String): PreferenceCategory =
        PreferenceCategory(context).also {
            it.title = title
            it.isIconSpaceReserved = false
            addPreference(it)
        }

    private fun PreferenceCategory.item(
        title: String,
        summary: String? = null,
        onClick: (() -> Unit)? = null,
    ): Preference = Preference(context).also { pref ->
        pref.title = title
        pref.summary = summary
        pref.isIconSpaceReserved = false
        pref.isSingleLineTitle = false
        if (onClick != null) {
            pref.setOnPreferenceClickListener {
                onClick()
                true
            }
        }
        addPreference(pref)
    }

    private companion object {
        val TWITCH_COOKIE_URLS = listOf("https://www.twitch.tv", "https://id.twitch.tv", "https://passport.twitch.tv")
    }
}
