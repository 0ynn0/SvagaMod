package com.github.andreyasadchy.xtra.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VodMutedRangesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesMuteInfoIntoSortedMillisecondRanges() {
        val response = """
            {"data":{"video":{"muteInfo":{"mutedSegmentConnection":{"nodes":[
              {"offset":9720,"duration":180},{"offset":1080,"duration":180},{"offset":5,"duration":0}
            ]}}}}}
        """.trimIndent()

        assertEquals(
            listOf(VodMutedRange(1_080_000, 1_260_000), VodMutedRange(9_720_000, 9_900_000)),
            VodMutedRanges.parse(json, response),
        )
    }

    @Test
    fun aVideoWithoutMutingHasNoRangesAndAMissingVideoHasNoAnswer() {
        assertEquals(emptyList<VodMutedRange>(), VodMutedRanges.parse(json, """{"data":{"video":{"muteInfo":null}}}"""))
        assertNull(VodMutedRanges.parse(json, """{"data":{"video":null}}"""))
        assertNull(VodMutedRanges.parse(json, """{"errors":[{"message":"service error"}]}"""))
        assertNull(VodMutedRanges.parse(json, "not json"))
    }

    @Test
    fun findsTheAudioOnlyPlaylist() {
        val multivariant = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID="chunked",NAME="1080p60"
            #EXT-X-STREAM-INF:BANDWIDTH=8000000,VIDEO="chunked"
            https://cdn.example/abc_olesha_1_2/chunked/index-muted-XYZ.m3u8
            #EXT-X-MEDIA:TYPE=VIDEO,GROUP-ID="audio_only",NAME="Audio Only"
            #EXT-X-STREAM-INF:BANDWIDTH=220000,CODECS="mp4a.40.2",VIDEO="audio_only"
            https://cdn.example/abc_olesha_1_2/audio_only/index-muted-XYZ.m3u8
        """.trimIndent()

        assertEquals(
            "https://cdn.example/abc_olesha_1_2/audio_only/index-muted-XYZ.m3u8",
            VodMutedRanges.audioOnlyPlaylistUrl(multivariant, "https://usher.ttvnw.net/vod/v2/1.m3u8"),
        )
        assertNull(VodMutedRanges.audioOnlyPlaylistUrl("#EXTM3U\nhttps://cdn.example/x/chunked/index.m3u8", "https://usher.ttvnw.net/"))
    }

    @Test
    fun checksTheFirstMutedSegmentOfEachRange() {
        val url = "https://cdn.example/abc_olesha_1_2/audio_only/index-muted-XYZ.m3u8"
        val playlist = """
            #EXTM3U
            #EXT-X-MAP:URI="init-0.mp4"
            #EXTINF:10.000,
            0.mp4
            #EXTINF:10.000,
            1-muted.mp4
            #EXTINF:10.000,
            2-unmuted.mp4
            #EXTINF:10.000,
            3.mp4
            #EXTINF:10.000,
            4.mp4
            #EXT-X-ENDLIST
        """.trimIndent()
        val ranges = listOf(VodMutedRange(10_000, 30_000), VodMutedRange(30_000, 50_000))

        assertEquals(
            listOf("https://cdn.example/abc_olesha_1_2/audio_only/1-unmuted.mp4", null),
            VodMutedRanges.originalsToCheck(playlist, url, ranges),
        )
    }

    @Test
    fun aTsRecordingHasNoOriginalsToCheck() {
        val playlist = "#EXTM3U\n#EXTINF:10.000,\n0-muted.ts\n#EXT-X-ENDLIST"

        assertNull(VodMutedRanges.originalsToCheck(playlist, "https://cdn.example/x/audio_only/index.m3u8", listOf(VodMutedRange(0, 10_000))))
    }
}
