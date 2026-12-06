package com.github.andreyasadchy.xtra.svagaplus

import java.net.URI

/** Prod keeps the legacy (unsuffixed) storage keys so existing installs stay signed in. */
object SvagaBackend {

    const val PROD_URL = SvagaPlusApi.DEFAULT_BACKEND_URL

    /** Vite dev server; reachable from a phone through `adb reverse tcp:5170 tcp:5170`. */
    const val LOCAL_URL = "http://localhost:5170"

    enum class Kind { PROD, STAGING, LOCAL, CUSTOM }

    data class Preset(val kind: Kind, val url: String)

    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return trimmed
    }

    fun presets(stagingUrl: String?, includeLocal: Boolean): List<Preset> = buildList {
        add(Preset(Kind.PROD, PROD_URL))
        normalize(stagingUrl)?.let { add(Preset(Kind.STAGING, it)) }
        if (includeLocal) add(Preset(Kind.LOCAL, LOCAL_URL))
    }

    fun kindOf(url: String?, stagingUrl: String?): Kind {
        val normalized = normalize(url) ?: return Kind.PROD
        return when {
            normalized.equals(PROD_URL, ignoreCase = true) -> Kind.PROD
            normalize(stagingUrl)?.equals(normalized, ignoreCase = true) == true -> Kind.STAGING
            normalized.equals(LOCAL_URL, ignoreCase = true) -> Kind.LOCAL
            else -> Kind.CUSTOM
        }
    }

    fun label(url: String?, stagingUrl: String?): String = when (kindOf(url, stagingUrl)) {
        Kind.PROD -> "prod"
        Kind.STAGING -> "staging"
        Kind.LOCAL -> "local"
        Kind.CUSTOM -> hostKey(normalize(url)) ?: "custom"
    }

    /** Empty for prod and for unparsable input, otherwise `@host[:port]`. */
    fun storageSuffix(url: String?): String {
        val normalized = normalize(url) ?: return ""
        if (normalized.equals(PROD_URL, ignoreCase = true)) return ""
        return hostKey(normalized)?.let { "@$it" } ?: ""
    }

    private fun hostKey(normalized: String?): String? {
        if (normalized == null) return null
        val uri = try {
            URI(normalized)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host?.lowercase() ?: return null
        return if (uri.port > 0) "$host:${uri.port}" else host
    }
}
