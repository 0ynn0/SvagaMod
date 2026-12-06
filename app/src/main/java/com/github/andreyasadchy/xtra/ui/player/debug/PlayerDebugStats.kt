package com.github.andreyasadchy.xtra.ui.player.debug

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.github.andreyasadchy.xtra.devtools.DevTools
import java.io.IOException
import java.lang.ref.WeakReference

/**
 * The ExoPlayer lives in the playback service (same process, main looper); [attach] is called
 * where it is built. Everything is read on the main thread.
 */
@OptIn(UnstableApi::class)
object PlayerDebugStats {

    private var playerRef: WeakReference<ExoPlayer>? = null

    /** Null with MediaPlayer, before playback or in release builds. */
    val player: ExoPlayer? get() = playerRef?.get()

    var videoDecoder: String? = null
        private set
    var videoDecoderInitMs = 0L
        private set
    var audioDecoder: String? = null
        private set
    var bandwidthEstimateBps = 0L
        private set
    var droppedFramesTotal = 0L
        private set
    var lastDropAtMs = 0L
        private set
    var surfaceWidth = 0
        private set
    var surfaceHeight = 0
        private set
    var segmentsLoaded = 0
        private set
    var lastSegmentBytes = 0L
        private set
    var lastSegmentMs = 0L
        private set
    var playlistsLoaded = 0
        private set
    var lastPlaylistMs = 0L
        private set
    var loadErrors = 0
        private set
    var lastLoadError: String? = null
        private set
    var lastPlayerError: String? = null
        private set
    var lastErrorAtMs = 0L
        private set

    private val listener = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            videoDecoder = decoderName
            videoDecoderInitMs = initializationDurationMs
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            audioDecoder = decoderName
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            bandwidthEstimateBps = bitrateEstimate
        }

        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            droppedFramesTotal += droppedFrames
            lastDropAtMs = System.currentTimeMillis()
        }

        override fun onSurfaceSizeChanged(eventTime: AnalyticsListener.EventTime, width: Int, height: Int) {
            surfaceWidth = width
            surfaceHeight = height
        }

        override fun onLoadCompleted(
            eventTime: AnalyticsListener.EventTime,
            loadEventInfo: LoadEventInfo,
            mediaLoadData: MediaLoadData,
        ) {
            when (mediaLoadData.dataType) {
                C.DATA_TYPE_MANIFEST -> {
                    playlistsLoaded++
                    lastPlaylistMs = loadEventInfo.loadDurationMs
                }
                C.DATA_TYPE_MEDIA, C.DATA_TYPE_MEDIA_INITIALIZATION -> {
                    segmentsLoaded++
                    lastSegmentBytes = loadEventInfo.bytesLoaded
                    lastSegmentMs = loadEventInfo.loadDurationMs
                }
            }
        }

        override fun onLoadError(
            eventTime: AnalyticsListener.EventTime,
            loadEventInfo: LoadEventInfo,
            mediaLoadData: MediaLoadData,
            error: IOException,
            wasCanceled: Boolean,
        ) {
            if (wasCanceled) return
            loadErrors++
            lastLoadError = "${error.javaClass.simpleName}: ${error.message.orEmpty().take(120)}"
            lastErrorAtMs = System.currentTimeMillis()
        }

        override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
            lastPlayerError = "${error.errorCodeName}: ${error.message.orEmpty().take(120)}"
            lastErrorAtMs = System.currentTimeMillis()
        }
    }

    /** No-op outside debug builds. Main thread. */
    fun attach(player: ExoPlayer) {
        if (!DevTools.isAvailable) return
        playerRef?.get()?.removeAnalyticsListener(listener)
        reset()
        playerRef = WeakReference(player)
        player.addAnalyticsListener(listener)
    }

    private fun reset() {
        videoDecoder = null
        videoDecoderInitMs = 0L
        audioDecoder = null
        bandwidthEstimateBps = 0L
        droppedFramesTotal = 0L
        lastDropAtMs = 0L
        surfaceWidth = 0
        surfaceHeight = 0
        segmentsLoaded = 0
        lastSegmentBytes = 0L
        lastSegmentMs = 0L
        playlistsLoaded = 0
        lastPlaylistMs = 0L
        loadErrors = 0
        lastLoadError = null
        lastPlayerError = null
        lastErrorAtMs = 0L
    }
}
