package com.github.andreyasadchy.xtra.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI

/** A stretch of a VoD Twitch muted for copyrighted audio, and whether its original sound is still there. */
data class VodMutedRange(val startMs: Long, val endMs: Long, val restored: Boolean = false)

object VodMutedRanges {
    const val QUERY = "query VideoMuteInfo(\$id: ID!) { video(id: \$id) { muteInfo { mutedSegmentConnection { nodes { offset duration } } } } }"

    /** Muted ranges from [QUERY]'s response, or null when the response has no such video. */
    fun parse(json: Json, response: String): List<VodMutedRange>? {
        val video = try {
            (json.parseToJsonElement(response) as? JsonObject)?.obj("data")?.obj("video")
        } catch (_: Exception) {
            null
        } ?: return null
        val nodes = video.obj("muteInfo")?.obj("mutedSegmentConnection")?.get("nodes") as? JsonArray ?: return emptyList()
        return nodes.mapNotNull { node ->
            val fields = node as? JsonObject ?: return@mapNotNull null
            val offset = (fields["offset"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            val duration = (fields["duration"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            if (offset < 0 || duration <= 0) null else VodMutedRange(offset * 1000, (offset + duration) * 1000)
        }.sortedBy { it.startMs }
    }

    /** The `audio_only` media playlist of a VoD multivariant playlist, resolved against [baseUrl]. */
    fun audioOnlyPlaylistUrl(multivariant: String, baseUrl: String): String? =
        multivariant.lineSequence().map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") && it.contains("/audio_only/") }
            ?.let { resolve(baseUrl, it) }

    /**
     * For each of [ranges], the original (`N-unmuted.mp4`) of its first muted segment in [mediaPlaylist],
     * or null when the range lists none. Null for the whole list when the recording is TS: Twitch keeps
     * no originals for it.
     */
    fun originalsToCheck(mediaPlaylist: String, playlistUrl: String, ranges: List<VodMutedRange>): List<String?>? {
        val lines = mediaPlaylist.lineSequence().map { it.trim() }.toList()
        if (lines.none { it.startsWith("#EXT-X-MAP") }) return null
        val segments = mutableListOf<Triple<Long, Long, String>>()
        var startMs = 0L
        var durationMs = 0L
        for (line in lines) {
            when {
                line.startsWith("#EXTINF:") -> durationMs =
                    ((line.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0) * 1000).toLong()
                line.isNotEmpty() && !line.startsWith("#") -> {
                    segments += Triple(startMs, startMs + durationMs, line)
                    startMs += durationMs
                }
            }
        }
        return ranges.map { range ->
            segments.firstOrNull { (start, end, name) ->
                start < range.endMs && end > range.startMs && MUTED_NAME.containsMatchIn(name)
            }?.let { (_, _, name) -> resolve(playlistUrl, name.replace(MUTED_NAME, "$1-unmuted.mp4")) }
        }
    }

    private val MUTED_NAME = Regex("(\\d+)-(?:un)?muted\\.mp4$")

    private fun resolve(base: String, reference: String): String? =
        try {
            URI(base).resolve(reference).toString()
        } catch (_: Exception) {
            null
        }

    private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
}
