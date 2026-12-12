package org.opentune.pitch

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Fundamental-frequency estimator based on the YIN algorithm
 * (de Cheveigné & Kawahara, "YIN, a fundamental frequency estimator for speech and music",
 * JASA 111(4), 2002).
 *
 * Steps:
 *  1. Difference function d(tau) = sum_j (x[j] - x[j+tau])^2 over an integration window of
 *     `windowSize / 2` samples. It is computed from an FFT-based cross-correlation, so the cost is
 *     O(N log N) instead of O(N^2).
 *  2. Cumulative mean normalised difference d'(tau), which removes the bias towards tau = 0.
 *  3. Absolute threshold: the *first* dip below [threshold] is taken as the period (then followed
 *     down to its local minimum). Choosing the first dip is what stops a harmonic or a
 *     sub-harmonic from being reported instead of the fundamental.
 *  4. Parabolic interpolation around the minimum for sub-sample period resolution.
 *
 * Instances own scratch buffers and are **not thread-safe**; use one per audio thread.
 *
 * @param sampleRate sampling rate of the audio in Hz.
 * @param windowSize number of samples analysed per call; must be a power of two. The lowest
 *   detectable frequency is about `sampleRate / (windowSize / 2)` (≈21.5 Hz for 4096 @ 44.1 kHz).
 * @param threshold YIN absolute threshold; lower is stricter. 0.10–0.20 is the usual range.
 * @param minFrequencyHz lowest frequency to report.
 * @param maxFrequencyHz highest frequency to report.
 */
class YinPitchDetector(
    private val sampleRate: Int,
    override val windowSize: Int = 4096,
    var threshold: Double = 0.15,
    minFrequencyHz: Double = 25.0,
    maxFrequencyHz: Double = 5000.0,
) : PitchDetector {

    /** Lowest frequency to report. May be changed between calls, e.g. when the instrument changes. */
    var minFrequencyHz: Double = minFrequencyHz
        set(value) {
            require(value > 0) { "minFrequencyHz must be positive" }
            field = value
        }

    /** Highest frequency to report. */
    var maxFrequencyHz: Double = maxFrequencyHz
        set(value) {
            require(value > 0) { "maxFrequencyHz must be positive" }
            field = value
        }

    private val half = windowSize / 2
    private val fft = Fft(windowSize)

    private val reA = DoubleArray(windowSize)
    private val imA = DoubleArray(windowSize)
    private val reB = DoubleArray(windowSize)
    private val imB = DoubleArray(windowSize)
    private val energyPrefix = DoubleArray(windowSize + 1)
    private val diff = DoubleArray(half)
    private val cmnd = DoubleArray(half)

    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(windowSize >= 64 && (windowSize and (windowSize - 1)) == 0) {
            "windowSize must be a power of two >= 64, was $windowSize"
        }
    }

    override fun detect(samples: FloatArray): PitchResult {
        require(samples.size >= windowSize) {
            "need at least $windowSize samples, got ${samples.size}"
        }

        // Remove DC so a constant offset cannot masquerade as periodicity.
        var sum = 0.0
        for (i in 0 until windowSize) sum += samples[i]
        val mean = sum / windowSize

        var energy = 0.0
        energyPrefix[0] = 0.0
        for (i in 0 until windowSize) {
            val v = samples[i] - mean
            reB[i] = v
            imB[i] = 0.0
            reA[i] = if (i < half) v else 0.0
            imA[i] = 0.0
            energy += v * v
            energyPrefix[i + 1] = energy
        }
        val rms = sqrt(energy / windowSize)
        if (rms < SILENCE_RMS) return PitchResult.none(rms)

        // Cross-correlation c[tau] = sum_{j<half} x[j] * x[j+tau], via FFT.
        fft.forward(reA, imA)
        fft.forward(reB, imB)
        for (k in 0 until windowSize) {
            // conj(A) * B
            val ar = reA[k]
            val ai = -imA[k]
            val br = reB[k]
            val bi = imB[k]
            reA[k] = ar * br - ai * bi
            imA[k] = ar * bi + ai * br
        }
        fft.inverse(reA, imA)

        // Difference function folded straight into the cumulative-mean-normalised form.
        val e0 = energyPrefix[half]
        diff[0] = 0.0
        cmnd[0] = 1.0
        var running = 0.0
        for (tau in 1 until half) {
            val eTau = energyPrefix[tau + half] - energyPrefix[tau]
            val d = max(0.0, e0 + eTau - 2.0 * reA[tau])
            diff[tau] = d
            running += d
            cmnd[tau] = if (running > 0.0) d * tau / running else 1.0
        }

        val tauMin = max(2, floor(sampleRate / maxFrequencyHz).toInt())
        val tauMax = min(half - 2, ceil(sampleRate / minFrequencyHz).toInt())
        if (tauMin >= tauMax) return PitchResult.none(rms)

        var best = -1
        var tau = tauMin
        while (tau < tauMax) {
            if (cmnd[tau] < threshold) {
                // Deepest point of this dip (the contiguous run below the threshold). Walking
                // downhill instead would stop at the first noise ripple on the slope.
                var deepest = tau
                while (tau + 1 < tauMax && cmnd[tau + 1] < threshold) {
                    tau++
                    if (cmnd[tau] < cmnd[deepest]) deepest = tau
                }
                best = deepest
                break
            }
            tau++
        }
        if (best < 0) {
            // Nothing below the threshold: fall back to the deepest dip and let the caller
            // decide from `probability` whether that is good enough.
            best = tauMin
            for (t in tauMin until tauMax) if (cmnd[t] < cmnd[best]) best = t
        }

        val refined = refinePeriod(parabolic(best))
        val probability = (1.0 - cmnd[best]).coerceIn(0.0, 1.0)
        return PitchResult(sampleRate / refined, probability, rms)
    }

    /**
     * Sharpens a coarse period estimate by locating the difference-function minimum near an
     * integer *multiple* of it and dividing back down. A fixed sub-sample error in locating that
     * minimum then counts 1/m as much, which matters for short periods (high notes) and noisy input.
     * Falls back to [coarse] whenever the minimum is not a clean dip close to where it should be.
     */
    private fun refinePeriod(coarse: Double): Double {
        val m = min(min(((half - 4) / coarse).toInt(), (coarse / 2.0).toInt()), MAX_MULTIPLE)
        if (m < 2) return coarse

        val center = Math.round(m * coarse).toInt()
        val window = max(1, min(m + 1, (coarse / 4.0).toInt()))
        val lo = max(1, center - window)
        val hi = min(half - 2, center + window)
        if (hi - lo < 2) return coarse

        var arg = lo
        for (t in lo..hi) if (diff[t] < diff[arg]) arg = t
        if (arg == lo || arg == hi) return coarse

        val s0 = diff[arg - 1]
        val s1 = diff[arg]
        val s2 = diff[arg + 1]
        val denominator = 2.0 * (2.0 * s1 - s2 - s0)
        val shift = if (denominator == 0.0) 0.0 else ((s2 - s0) / denominator).coerceIn(-1.0, 1.0)

        val refined = (arg + shift) / m
        return if (kotlin.math.abs(refined / coarse - 1.0) < MAX_REFINEMENT) refined else coarse
    }

    /** Sub-sample position of the minimum of [cmnd] near [tau]. */
    private fun parabolic(tau: Int): Double {
        if (tau <= 0 || tau >= half - 1) return tau.toDouble()
        val s0 = cmnd[tau - 1]
        val s1 = cmnd[tau]
        val s2 = cmnd[tau + 1]
        val denominator = 2.0 * (2.0 * s1 - s2 - s0)
        if (denominator == 0.0) return tau.toDouble()
        val shift = ((s2 - s0) / denominator).coerceIn(-1.0, 1.0)
        return tau + shift
    }

    private companion object {
        /** Below this level (≈ -120 dBFS) the window is treated as digital silence. */
        const val SILENCE_RMS = 1e-6

        /** Upper bound on the period multiple used for refinement. */
        const val MAX_MULTIPLE = 16

        /** Reject refinements that move the estimate by more than this fraction (2 %). */
        const val MAX_REFINEMENT = 0.02
    }
}
