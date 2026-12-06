package com.github.andreyasadchy.xtra.svagaplus

import java.net.URI
import java.net.URLDecoder
import java.util.UUID

/**
 * The authorize link must be Twitch's with our redirect and state, and only a redirect
 * carrying our state may hand its code to the server.
 */
object SvagaOAuth {

    private const val TWITCH_AUTH_HOST = "id.twitch.tv"
    private const val TWITCH_AUTH_PATH = "/oauth2/authorize"

    sealed interface Callback {
        data class Code(val code: String) : Callback
        data class Denied(val error: String, val description: String?) : Callback
        data object StateMismatch : Callback
        data object Incomplete : Callback
    }

    fun newState(): String = UUID.randomUUID().toString()

    fun isTrustedAuthorizeUrl(url: String, expectedRedirectUri: String, expectedState: String): Boolean {
        val uri = parse(url) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals(TWITCH_AUTH_HOST, ignoreCase = true)) return false
        if (uri.path?.trimEnd('/') != TWITCH_AUTH_PATH) return false
        val query = queryParams(uri)
        return query["response_type"] == "code" &&
            query["state"] == expectedState &&
            sameEndpoint(query["redirect_uri"], expectedRedirectUri)
    }

    fun parseCallback(url: String, redirectUri: String, expectedState: String): Callback? {
        if (!sameEndpoint(url, redirectUri)) return null
        val query = parse(url)?.let(::queryParams) ?: return null
        if (query["state"] != expectedState) return Callback.StateMismatch
        query["error"]?.takeIf { it.isNotBlank() }?.let { error ->
            return Callback.Denied(error, query["error_description"]?.takeIf { it.isNotBlank() })
        }
        val code = query["code"]?.takeIf { it.isNotBlank() } ?: return Callback.Incomplete
        return Callback.Code(code)
    }

    private fun sameEndpoint(a: String?, b: String?): Boolean {
        val x = a?.let(::parse) ?: return false
        val y = b?.let(::parse) ?: return false
        return x.scheme.equals(y.scheme, ignoreCase = true) &&
            x.host.equals(y.host, ignoreCase = true) &&
            effectivePort(x) == effectivePort(y) &&
            (x.path ?: "").trimEnd('/') == (y.path ?: "").trimEnd('/')
    }

    private fun effectivePort(uri: URI): Int = when {
        uri.port != -1 -> uri.port
        uri.scheme.equals("https", ignoreCase = true) -> 443
        else -> 80
    }

    private fun parse(url: String): URI? = try {
        URI(url.trim()).takeIf { it.scheme != null && !it.host.isNullOrBlank() }
    } catch (_: Exception) {
        null
    }

    private fun queryParams(uri: URI): Map<String, String> {
        val raw = uri.rawQuery ?: return emptyMap()
        return raw.split('&').filter { it.isNotEmpty() }.associate { pair ->
            val name = pair.substringBefore('=')
            val value = pair.substringAfter('=', "")
            decode(name) to decode(value)
        }
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }
}
