package com.github.andreyasadchy.xtra.ui.player.debug

import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.github.andreyasadchy.xtra.devtools.DebugSection
import java.util.Locale

/** Main thread only. */
@OptIn(UnstableApi::class)
internal object PlayerDebugReport {

    fun videoSections(exo: ExoPlayer?, controller: Player?, renderFps: Double?, display: List<Pair<String, String>>): List<DebugSection> {
        val player: Player? = exo ?: controller
        val sections = mutableListOf<DebugSection>()
        sections += DebugSection("Воспроизведение", playbackRows(player))
        if (exo == null) {
            sections += DebugSection(
                "ExoPlayer",
                listOf("Статус" to "нет доступа (MediaPlayer, Cast или плеер ещё не создан)") +
                    (controller?.videoSize?.let { listOf("Размер кадра" to "${it.width}×${it.height}") } ?: emptyList()),
            )
        } else {
            sections += DebugSection("Видео", videoRows(exo, renderFps))
            sections += DebugSection("Аудио", audioRows(exo))
            sections += DebugSection("Сеть и загрузка", networkRows())
        }
        sections += DebugSection("Изображение на экране", display)
        sections += DebugSection("Устройство", deviceRows())
        return sections
    }

    private fun playbackRows(player: Player?): List<Pair<String, String>> {
        if (player == null) return listOf("Плеер" to "нет")
        val state = when (player.playbackState) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            else -> player.playbackState.toString()
        }
        val rows = mutableListOf(
            "Состояние" to "$state · ${if (player.isPlaying) "играет" else if (player.playWhenReady) "ждёт" else "пауза"}",
            "Скорость" to "×%.2f".format(Locale.US, player.playbackParameters.speed),
            "Позиция" to "${ms(player.currentPosition)} / ${if (player.duration > 0) ms(player.duration) else "—"}",
            "Буфер впереди" to ms(player.totalBufferedDuration),
        )
        if (player.isCurrentMediaItemLive) {
            val offset = player.currentLiveOffset
            rows += "Отставание от эфира" to if (offset >= 0) ms(offset) else "—"
        }
        player.playerError?.let { rows += "Ошибка плеера" to "${it.errorCodeName}: ${it.message.orEmpty().take(100)}" }
        return rows
    }

    private fun videoRows(exo: ExoPlayer, renderFps: Double?): List<Pair<String, String>> {
        val format = exo.videoFormat
        val counters = exo.videoDecoderCounters?.also { it.ensureUpdated() }
        val decoder = PlayerDebugStats.videoDecoder
        val rows = mutableListOf(
            "Кодек" to (format?.let { listOfNotNull(it.sampleMimeType, it.codecs).joinToString(" · ") } ?: "—"),
            "Разрешение" to (format?.let { "${it.width}×${it.height}" } ?: "—"),
            "FPS потока" to (format?.frameRate?.takeIf { it > 0 }?.let { "%.2f".format(Locale.US, it) } ?: "—"),
            "FPS отрисовки" to (renderFps?.let { "%.1f".format(Locale.US, it) } ?: "—"),
            "Битрейт трека" to bitrate(format),
            "Цвет" to (format?.colorInfo?.toLogString() ?: "SDR / не указан"),
            "Декодер" to (decoder?.let { "$it (${if (isSoftwareDecoder(it)) "программный" else "аппаратный"})" } ?: "—"),
            "Инициализация декодера" to if (PlayerDebugStats.videoDecoderInitMs > 0) "${PlayerDebugStats.videoDecoderInitMs} мс" else "—",
        )
        if (counters != null) {
            rows += "Кадров показано" to counters.renderedOutputBufferCount.toString()
            rows += "Пропущено / брошено" to "${counters.skippedOutputBufferCount} / ${counters.droppedBufferCount}"
            rows += "Макс. подряд брошено" to counters.maxConsecutiveDroppedBufferCount.toString()
            rows += "Сбросов до ключевого" to counters.droppedToKeyframeCount.toString()
        }
        rows += "Брошено (события)" to "${PlayerDebugStats.droppedFramesTotal}, последнее ${DebugSection.age(PlayerDebugStats.lastDropAtMs)}"
        rows += "Поверхность" to if (PlayerDebugStats.surfaceWidth > 0) "${PlayerDebugStats.surfaceWidth}×${PlayerDebugStats.surfaceHeight}" else "—"
        return rows
    }

    private fun audioRows(exo: ExoPlayer): List<Pair<String, String>> {
        val format = exo.audioFormat ?: return listOf("Аудио" to "нет дорожки")
        return listOf(
            "Кодек" to listOfNotNull(format.sampleMimeType, format.codecs).joinToString(" · "),
            "Частота / каналы" to "${format.sampleRate} Гц / ${format.channelCount}",
            "Битрейт" to bitrate(format),
            "Декодер" to (PlayerDebugStats.audioDecoder ?: "—"),
        )
    }

    private fun networkRows(): List<Pair<String, String>> {
        val s = PlayerDebugStats
        val segmentSpeed = if (s.lastSegmentMs > 0) bps(s.lastSegmentBytes * 8_000 / s.lastSegmentMs) else "—"
        return listOf(
            "Оценка канала" to if (s.bandwidthEstimateBps > 0) bps(s.bandwidthEstimateBps) else "—",
            "Сегментов загружено" to s.segmentsLoaded.toString(),
            "Последний сегмент" to if (s.lastSegmentMs > 0) "${bytes(s.lastSegmentBytes)} за ${s.lastSegmentMs} мс ($segmentSpeed)" else "—",
            "Плейлистов загружено" to "${s.playlistsLoaded}, последний ${if (s.lastPlaylistMs > 0) "${s.lastPlaylistMs} мс" else "—"}",
            "Ошибок загрузки" to s.loadErrors.toString(),
            "Последняя ошибка" to listOfNotNull(s.lastPlayerError ?: s.lastLoadError, DebugSection.age(s.lastErrorAtMs).takeIf { s.lastErrorAtMs > 0 })
                .joinToString(" · ").ifEmpty { "—" },
        )
    }

    private fun deviceRows(): List<Pair<String, String>> = listOf(
        "Модель" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    )

    fun isSoftwareDecoder(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.startsWith("omx.google.") || lower.startsWith("c2.android.") ||
            lower.contains("ffmpeg") || lower.contains(".sw.") || lower.endsWith(".sw")
    }

    private fun bitrate(format: Format?): String {
        if (format == null) return "—"
        val avg = format.averageBitrate.takeIf { it > 0 }
        val peak = format.peakBitrate.takeIf { it > 0 }
        val main = format.bitrate.takeIf { it > 0 }
        return when {
            avg != null && peak != null && avg != peak -> "${bps(avg.toLong())} (пик ${bps(peak.toLong())})"
            main != null -> bps(main.toLong())
            else -> "—"
        }
    }

    fun bps(value: Long): String = when {
        value >= 1_000_000 -> "%.1f Мбит/с".format(Locale.US, value / 1_000_000.0)
        value >= 1_000 -> "%.0f кбит/с".format(Locale.US, value / 1_000.0)
        else -> "$value бит/с"
    }

    fun bytes(value: Long): String = when {
        value >= 1_048_576 -> "%.2f МБ".format(Locale.US, value / 1_048_576.0)
        value >= 1_024 -> "%.0f КБ".format(Locale.US, value / 1_024.0)
        else -> "$value Б"
    }

    fun ms(value: Long): String {
        if (value < 0) return "—"
        if (value < 10_000) return "$value мс"
        val totalSeconds = value / 1000
        val h = totalSeconds / 3600
        val m = totalSeconds % 3600 / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
