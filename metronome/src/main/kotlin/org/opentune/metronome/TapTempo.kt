package org.opentune.metronome

import kotlin.math.roundToInt

/**
 * Derives a tempo from the user tapping a button.
 *
 * Averages the intervals between the most recent [maxTaps] taps. A pause longer than [resetAfterMs]
 * starts a new measurement, so the first tap after a break never produces a bogus tempo.
 * The clock is supplied by the caller (milliseconds, any monotonic source), which keeps this class
 * deterministic and testable.
 */
class TapTempo(
    private val maxTaps: Int = 8,
    private val resetAfterMs: Long = 2000,
) {
    private val taps = ArrayDeque<Long>()

    /**
     * Registers a tap at [timeMs].
     * @return the tempo in BPM (clamped to the metronome range), or null until two taps are known.
     */
    fun tap(timeMs: Long): Int? {
        if (taps.isNotEmpty() && timeMs - taps.last() > resetAfterMs) taps.clear()
        // Ignore a bounce / duplicate event at the same instant.
        if (taps.isNotEmpty() && timeMs <= taps.last()) return currentBpm()
        taps.addLast(timeMs)
        while (taps.size > maxTaps) taps.removeFirst()
        return currentBpm()
    }

    fun reset() = taps.clear()

    private fun currentBpm(): Int? {
        if (taps.size < 2) return null
        val averageMs = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
        return (60_000.0 / averageMs).roundToInt().coerceIn(MetronomeConfig.MIN_BPM, MetronomeConfig.MAX_BPM)
    }
}
