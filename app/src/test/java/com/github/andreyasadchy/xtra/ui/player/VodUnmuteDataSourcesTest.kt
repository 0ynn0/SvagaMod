package com.github.andreyasadchy.xtra.ui.player

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [34])
class VodUnmuteDataSourcesTest {
    private val base = "https://d1m7jfoe9zdc1j.cloudfront.net/a1b2c3_olesha_123_456/chunked"
    private val muted = "$base/108-muted.mp4"
    private val original = "$base/108-unmuted.mp4"

    @Test
    fun mapsOnlyMutedFmp4Segments() {
        assertEquals(original, VodUnmute.unmutedUrl(muted))
        assertEquals("$original?x=1", VodUnmute.unmutedUrl("$muted?x=1"))
        assertNull(VodUnmute.unmutedUrl("$base/108-muted.ts"))
        assertNull(VodUnmute.unmutedUrl("$base/108.mp4"))
        assertNull(VodUnmute.unmutedUrl("$base/init-0.mp4"))
        assertNull(VodUnmute.unmutedUrl(original))
        assertNull(VodUnmute.unmutedUrl("http://cdn.example/x/108-muted.mp4"))
    }

    @Test
    fun playsTheOriginalWhenTwitchHasIt() {
        val source = FakeSource(mapOf(muted to "silence", original to "speech"))
        val factory = VodUnmuteHlsDataSourceFactory { source }

        assertEquals("speech", factory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted))
        assertEquals(listOf(original), source.opened)
    }

    @Test
    fun fallsBackToTheMutedSegmentAndRemembersTheRefusal() {
        val source = FakeSource(mapOf(muted to "silence"), refused = setOf(original))
        val factory = VodUnmuteHlsDataSourceFactory { source }

        assertEquals("silence", factory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted))
        assertEquals("silence", factory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted))
        assertEquals(listOf(original, muted, muted), source.opened)
    }

    @Test
    fun aNetworkErrorReachesThePlayerForItsOwnRetry() {
        val source = FakeSource(mapOf(muted to "silence"), offline = setOf(original))
        val factory = VodUnmuteHlsDataSourceFactory { source }

        val error = runCatching { factory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted) }.exceptionOrNull()

        assertEquals(IOException::class.java, error?.javaClass)
        assertEquals(listOf(original), source.opened)
    }

    @Test
    fun aResumedLoadStaysOnTheFileItStartedOn() {
        val restored = FakeSource(mapOf(muted to "silence", original to "speech"))
        val restoredFactory = VodUnmuteHlsDataSourceFactory { restored }
        assertEquals("ech", restoredFactory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted, position = 3))
        assertEquals(listOf(original), restored.opened)

        val refused = FakeSource(mapOf(muted to "silence"), refused = setOf(original))
        val refusedFactory = VodUnmuteHlsDataSourceFactory { refused }
        refusedFactory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted)
        assertEquals("ence", refusedFactory.createDataSource(C.DATA_TYPE_MEDIA).drain(muted, position = 3))
        assertEquals(listOf(original, muted, muted), refused.opened)
    }

    @Test
    fun leavesPlaylistsInitSegmentsAndTsAlone() {
        val ts = "$base/108-muted.ts"
        val playlist = "$base/index-muted-ABC.m3u8"
        val init = "$base/init-0.mp4"
        val source = FakeSource(mapOf(ts to "ts", playlist to "#EXTM3U", init to "init", muted to "silence"))
        val factory = VodUnmuteHlsDataSourceFactory { source }

        factory.createDataSource(C.DATA_TYPE_MEDIA).drain(ts)
        factory.createDataSource(C.DATA_TYPE_MANIFEST).drain(playlist)
        factory.createDataSource(C.DATA_TYPE_MEDIA_INITIALIZATION).drain(init)
        factory.createDataSource(C.DATA_TYPE_MANIFEST).drain(muted)

        assertEquals(listOf(ts, playlist, init, muted), source.opened)
    }

    @Test
    fun theSwitchOffLoadsTwitchsSegmentsAsListed() {
        val source = FakeSource(mapOf(muted to "silence", original to "speech"))

        assertEquals("silence", vodHlsDataSourceFactory({ source }, unmute = false).createDataSource(C.DATA_TYPE_MEDIA).drain(muted))
    }

    private class FakeSource(
        private val bodies: Map<String, String>,
        private val refused: Set<String> = emptySet(),
        private val offline: Set<String> = emptySet(),
    ) : DataSource {
        val opened = mutableListOf<String>()
        private var body: ByteArray? = null
        private var position = 0
        private var uri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) {}

        override fun open(dataSpec: DataSpec): Long {
            val url = dataSpec.uri.toString()
            opened += url
            if (url in offline) throw IOException("offline")
            if (url in refused || url !in bodies) {
                throw HttpDataSource.InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), dataSpec, ByteArray(0))
            }
            body = bodies.getValue(url).toByteArray()
            position = dataSpec.position.toInt()
            uri = dataSpec.uri
            return C.LENGTH_UNSET.toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val current = body!!
            if (position >= current.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, current.size - position)
            current.copyInto(buffer, offset, position, position + count)
            position += count
            return count
        }

        override fun getUri(): Uri? = uri

        override fun close() {
            body = null
        }
    }

    private fun DataSource.drain(uri: String, position: Long = 0L): String {
        val output = java.io.ByteArrayOutputStream()
        open(DataSpec.Builder().setUri(uri).setPosition(position).build())
        val chunk = ByteArray(4)
        while (true) {
            val read = read(chunk, 0, chunk.size)
            if (read == C.RESULT_END_OF_INPUT) break
            output.write(chunk, 0, read)
        }
        close()
        return output.toString(Charsets.UTF_8.name())
    }
}
