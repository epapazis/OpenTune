package org.opentune.pitch

import java.util.Random
import kotlin.math.PI
import kotlin.math.log2
import kotlin.math.sin

/** Synthetic audio for tests. Deterministic: every random source takes an explicit seed. */
object TestSignals {
    const val SAMPLE_RATE = 44100

    fun sine(
        frequencyHz: Double,
        size: Int = 4096,
        sampleRate: Int = SAMPLE_RATE,
        amplitude: Double = 0.5,
        phase: Double = 0.0,
    ): FloatArray = FloatArray(size) { i ->
        (amplitude * sin(2.0 * PI * frequencyHz * i / sampleRate + phase)).toFloat()
    }

    /** Sum of harmonics: `amplitudes[k]` is the amplitude of harmonic k+1. */
    fun harmonic(
        fundamentalHz: Double,
        amplitudes: DoubleArray,
        size: Int = 4096,
        sampleRate: Int = SAMPLE_RATE,
    ): FloatArray = FloatArray(size) { i ->
        var v = 0.0
        for (k in amplitudes.indices) {
            v += amplitudes[k] * sin(2.0 * PI * fundamentalHz * (k + 1) * i / sampleRate)
        }
        v.toFloat()
    }

    /** Plucked-string-like timbre: strong upper harmonics, comparatively weak fundamental. */
    fun pluckedString(fundamentalHz: Double, size: Int = 4096, sampleRate: Int = SAMPLE_RATE): FloatArray =
        harmonic(fundamentalHz, doubleArrayOf(0.30, 0.50, 0.40, 0.30, 0.22, 0.15, 0.10, 0.06), size, sampleRate)

    fun whiteNoise(size: Int, amplitude: Double, seed: Long): FloatArray {
        val rng = Random(seed)
        return FloatArray(size) { ((rng.nextDouble() * 2.0 - 1.0) * amplitude).toFloat() }
    }

    fun mix(a: FloatArray, b: FloatArray): FloatArray = FloatArray(a.size) { a[it] + b[it] }

    fun rms(x: FloatArray): Double {
        var s = 0.0
        for (v in x) s += v.toDouble() * v
        return kotlin.math.sqrt(s / x.size)
    }

    fun centsError(measuredHz: Double, expectedHz: Double): Double = 1200.0 * log2(measuredHz / expectedHz)
}
