package com.github.andreyasadchy.xtra.svagaplus

import kotlin.math.exp

/**
 * Fake progress for work of unknown length: ease-in to [RAMP_TO] over [RAMP_MS] (a normal
 * sign-in), then a creep towards [CREEP_TO] that never ends by itself.
 */
object SvagaFakeProgress {
    const val RAMP_MS = 2_600L
    const val RAMP_TO = 0.82f
    const val CREEP_TO = 0.96f
    private const val CREEP_TAU_MS = 5_000.0

    fun at(elapsedMs: Long): Float {
        if (elapsedMs <= 0L) return 0f
        if (elapsedMs < RAMP_MS) {
            val t = elapsedMs.toFloat() / RAMP_MS
            return RAMP_TO * t * t
        }
        val creep = 1.0 - exp(-(elapsedMs - RAMP_MS) / CREEP_TAU_MS)
        return (RAMP_TO + (CREEP_TO - RAMP_TO) * creep).toFloat()
    }
}
