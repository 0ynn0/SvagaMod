package com.github.andreyasadchy.xtra.svagaplus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SvagaViewerApi @Inject constructor(
    private val api: SvagaPlusApi,
    private val json: Json,
) {
    private val resolve: (String?) -> String? = api::resolveAbsoluteUrl

    suspend fun channels(token: String?) = authed(token, "GET", "/api/viewer/channels") {
        SvagaViewerParsers.channels(it, resolve)
    }

    suspend fun presets() = public("/api/viewer/presets") { SvagaViewerParsers.presets(it) }

    suspend fun fontPresets() = public("/api/viewer/font-presets") { SvagaViewerParsers.fontPresets(it, resolve) }

    suspend fun slots(token: String?) = authed(token, "GET", "/api/viewer/color-slots") { SvagaViewerParsers.slots(it) }

    suspend fun saveSlot(token: String?, index: Int, kind: String, value: String, effects: SvagaNameEffects?) =
        authed(token, "PUT", "/api/viewer/color-slots/$index", buildJsonObject {
            put("kind", kind)
            put("value", value)
            put("name_effects", effectsJson(effects))
        }) { Unit }

    suspend fun deleteSlot(token: String?, index: Int) = authed(token, "DELETE", "/api/viewer/color-slots/$index") { Unit }

    /** PUT returns only `name_css`, `font_preset_id` and `name_effects`; the caller keeps the rest. */
    suspend fun saveStyle(token: String?, channel: String, body: JsonObject) =
        authed(token, "PUT", "/api/viewer/channel/${segment(channel)}/color", body) { SvagaViewerParsers.savedStyle(it) }

    suspend fun resetStyle(token: String?, channel: String) =
        authed(token, "DELETE", "/api/viewer/channel/${segment(channel)}/color") { Unit }

    suspend fun collection(token: String?) = authed(token, "GET", "/api/viewer/collectible-badges") {
        SvagaViewerParsers.collection(it, resolve)
    }

    suspend fun selectCollectible(token: String?, badgeId: String?) =
        authed(token, "PUT", "/api/viewer/collectible-badge-selection", buildJsonObject {
            if (badgeId == null) put("badge_id", JsonNull) else put("badge_id", badgeId)
        }) { SvagaViewerParsers.collection(it, resolve) }

    suspend fun unseen(token: String?) = authed(token, "GET", "/api/viewer/collectible-badges/unseen") {
        SvagaViewerParsers.unseen(it, resolve)
    }

    suspend fun markSeen(token: String?, grantId: String) =
        authed(token, "POST", "/api/viewer/collectible-badges/${segment(grantId)}/seen", JsonObject(emptyMap())) { Unit }

    suspend fun subscriptions(token: String?) = authed(token, "GET", "/api/viewer/subscriptions") {
        SvagaViewerParsers.subscriptions(it, resolve)
    }

    suspend fun credits(token: String?) = authed(token, "GET", "/api/viewer/credits") { SvagaViewerParsers.credits(it) }

    private suspend fun <T> public(path: String, parse: (JsonObject) -> T): SvagaResult<T> =
        execute(null, "GET", path, null, parse)

    private suspend fun <T> authed(
        token: String?,
        method: String,
        path: String,
        body: JsonObject? = null,
        parse: (JsonObject) -> T,
    ): SvagaResult<T> {
        if (token.isNullOrBlank()) return SvagaResult.NoAccount
        return execute(token, method, path, body, parse)
    }

    private suspend fun <T> execute(
        token: String?,
        method: String,
        path: String,
        body: JsonObject?,
        parse: (JsonObject) -> T,
    ): SvagaResult<T> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(api.getBackendUrl() + path)
            .header("Accept", "application/json")
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .method(method, body?.toString()?.toRequestBody(JSON))
            .build()
        try {
            api.httpClient.newCall(request).execute().use { res ->
                val raw = res.body.string()
                val obj = raw.takeIf { it.isNotBlank() }?.let {
                    try {
                        json.parseToJsonElement(it) as? JsonObject
                    } catch (_: Exception) {
                        null
                    }
                }
                when {
                    token != null && SvagaAuthManager.isRejectedTokenStatus(res.code) -> SvagaResult.Rejected
                    !res.isSuccessful -> SvagaViewerParsers.failure(res.code, obj)
                    else -> SvagaResult.Ok(parse(obj ?: JsonObject(emptyMap())))
                }
            }
        } catch (e: Exception) {
            SvagaResult.Failed(0, null)
        }
    }

    private fun segment(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun effectsJson(effects: SvagaNameEffects?) = SvagaStyleDraft.effectsJson(effects)

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
