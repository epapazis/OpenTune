package org.opentune.pitch

/**
 * Outcome of analysing one window of audio.
 *
 * @property frequencyHz Estimated fundamental frequency, or [NO_FREQUENCY] when no period was found.
 * @property probability How periodic the window is, in 0..1 (1 = perfectly periodic). Derived from
 *   the YIN cumulative-mean-normalised difference: `1 - d'(tau)`.
 * @property rms Root-mean-square level of the (DC-removed) window, in full-scale units (0..1).
 */
data class PitchResult(
    val frequencyHz: Double,
    val probability: Double,
    val rms: Double,
) {
    val isPitched: Boolean get() = frequencyHz > 0.0

    companion object {
        const val NO_FREQUENCY = -1.0

        /** No pitch could be determined. */
        fun none(rms: Double = 0.0) = PitchResult(NO_FREQUENCY, 0.0, rms)
    }
}
