package com.github.andreyasadchy.xtra.ui.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.hls.DefaultHlsDataSourceFactory
import androidx.media3.exoplayer.hls.HlsDataSourceFactory
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Plays the original sound of DMCA-muted VoD segments. Twitch keeps `N-unmuted.mp4` next to
 * `N-muted.mp4` for fMP4 recordings: the same audio/video segment before muting, on the same
 * CDN and without a token. TS recordings lose the original with the mute, so `.ts` stays as is.
 */
internal object VodUnmute {
    private val MUTED_SEGMENT = Regex("^(https://[^?#]+/)(\\d+)-muted\\.mp4((?:\\?[^#]*)?)$")

    /** `…/<rendition>/N-muted.mp4` → `…/<rendition>/N-unmuted.mp4`, or null for any other URL. */
    fun unmutedUrl(url: String): String? =
        MUTED_SEGMENT.matchEntire(url)?.destructured?.let { (path, number, query) -> "$path$number-unmuted.mp4$query" }
}

/** The VoD source's segment loader, restoring muted sound when [unmute] is on. */
@OptIn(UnstableApi::class)
internal fun vodHlsDataSourceFactory(upstream: DataSource.Factory, unmute: Boolean): HlsDataSourceFactory =
    if (unmute) VodUnmuteHlsDataSourceFactory(upstream) else DefaultHlsDataSourceFactory(upstream)

/**
 * Tries the original of every muted fMP4 segment first and falls back to the muted one when
 * Twitch refuses it, so a missing original can never reach the player as a load error.
 * One factory serves one VoD; it remembers the originals Twitch refused.
 */
@OptIn(UnstableApi::class)
internal class VodUnmuteHlsDataSourceFactory(private val upstream: DataSource.Factory) : HlsDataSourceFactory {
    private val missing: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    override fun createDataSource(dataType: Int): DataSource = upstream.createDataSource().let { source ->
        if (dataType == C.DATA_TYPE_MEDIA) UnmutingDataSource(source, missing) else source
    }
}

@OptIn(UnstableApi::class)
internal class UnmutingDataSource(
    private val upstream: DataSource,
    private val missing: MutableSet<String>,
) : DataSource {

    override fun open(dataSpec: DataSpec): Long {
        val unmuted = VodUnmute.unmutedUrl(dataSpec.uri.toString())
        if (unmuted == null || unmuted in missing) return upstream.open(dataSpec)
        val original = dataSpec.withUri(unmuted.toUri())
        // A resumed load must continue the file it started on, and that was the original.
        if (dataSpec.position != 0L) return upstream.open(original)
        try {
            return upstream.open(original)
        } catch (_: HttpDataSource.InvalidResponseCodeException) {
            // Remembered even for a server error: a resumed load must stay on the muted file it fell back to.
            missing += unmuted
            try {
                upstream.close()
            } catch (_: Exception) {
            }
        }
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = upstream.read(buffer, offset, length)

    override fun close() = upstream.close()

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders
}
