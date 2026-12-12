package org.opentune.pitch

import kotlin.math.PI

/**
 * Cheap, stateful band-limiting for live microphone audio: a first-order high-pass (removes DC
 * offset and handling rumble) followed by a first-order low-pass (tames hiss above the range of
 * any tunable instrument).
 *
 * Neither stage shifts the *period* of the signal, so pitch is unaffected. State carries over
 * between calls, so feed consecutive chunks of one continuous stream through the same instance.
 */
class NoiseFilter(
    sampleRate: Int,
    highPassHz: Double = 20.0,
    lowPassHz: Double = 6000.0,
) {
    private val hpAlpha: Double
    private val lpAlpha: Double

    private var prevIn = 0.0
    private var prevHp = 0.0
    private var lp = 0.0

    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(highPassHz > 0 && lowPassHz > highPassHz) { "need 0 < highPassHz < lowPassHz" }
        val dt = 1.0 / sampleRate
        val rcHigh = 1.0 / (2.0 * PI * highPassHz)
        hpAlpha = rcHigh / (rcHigh + dt)
        val rcLow = 1.0 / (2.0 * PI * lowPassHz)
        lpAlpha = dt / (rcLow + dt)
    }

    /** Filters `buffer[0 until length]` in place. */
    fun process(buffer: FloatArray, length: Int = buffer.size) {
        for (i in 0 until length) {
            val x = buffer[i].toDouble()
            val hp = hpAlpha * (prevHp + x - prevIn)
            prevIn = x
            prevHp = hp
            lp += lpAlpha * (hp - lp)
            buffer[i] = lp.toFloat()
        }
    }

    fun reset() {
        prevIn = 0.0
        prevHp = 0.0
        lp = 0.0
    }
}
