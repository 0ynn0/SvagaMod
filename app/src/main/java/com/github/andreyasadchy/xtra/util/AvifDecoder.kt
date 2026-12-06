package com.github.andreyasadchy.xtra.util

import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import kotlinx.coroutines.runInterruptible
import okio.BufferedSource
import okio.ByteString.Companion.encodeUtf8
import java.nio.ByteBuffer

/** Coil has no AVIF decoder, and Svaga+ nickname paint presets are AVIF. */
@RequiresApi(Build.VERSION_CODES.S)
class AvifDecoder(private val source: ImageSource) : Decoder {

    override suspend fun decode(): DecodeResult = runInterruptible {
        val bytes = source.use { it.source().readByteArray() }
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, _, _ ->
            // Drawn into canvas layers by the name spans; software bitmaps keep that simple.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        DecodeResult(image = drawable.asImage(), isSampled = false)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isAvif(result.source.source())) return null
            return AvifDecoder(result.source)
        }
    }

    companion object {
        private val FTYP = "ftyp".encodeUtf8()
        private val AVIF = "avif".encodeUtf8()
        private val AVIS = "avis".encodeUtf8()

        /** ISO-BMFF `ftyp` box with an `avif` (still) or `avis` (sequence) major brand. */
        fun isAvif(source: BufferedSource): Boolean =
            source.rangeEquals(4, FTYP) && (source.rangeEquals(8, AVIF) || source.rangeEquals(8, AVIS))
    }
}
