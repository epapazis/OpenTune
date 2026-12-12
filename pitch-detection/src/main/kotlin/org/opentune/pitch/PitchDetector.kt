package org.opentune.pitch

/** Estimates the fundamental frequency of a fixed-size block of mono PCM samples. */
interface PitchDetector {
    /** Number of samples [detect] expects. */
    val windowSize: Int

    /**
     * @param samples mono audio in -1..1; the first [windowSize] samples are analysed.
     */
    fun detect(samples: FloatArray): PitchResult
}
