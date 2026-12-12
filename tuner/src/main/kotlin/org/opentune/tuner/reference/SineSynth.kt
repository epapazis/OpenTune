package org.opentune.tuner.reference

import org.opentune.tuner.Note
import org.opentune.tuner.NoteMath
import kotlin.math.PI
import kotlin.math.sin

/**
 * Click-free sine-wave generator for the reference tone.
 *
 * - Phase is accumulated, never reset, so changing the frequency while playing does not produce a
 *   discontinuity in the waveform.
 * - Output gain moves towards its target by a fixed slope ([RAMP_SECONDS] for a full 0..1 swing), so
 *   starting, stopping and volume changes fade instead of popping.
 * - Output is 16-bit mono PCM, peak-limited to [MAX_AMPLITUDE] so the speaker is never driven to clipping.
 *
 * Not thread-safe except for the three `@Volatile` control properties, which the audio thread reads
 * once per block.
 */
class SineSynth(private val sampleRate: Int) {

    @Volatile
    var frequencyHz: Double = 440.0
        set(value) {
            require(value in MIN_FREQUENCY_HZ..maxFrequencyHz) { "frequency $value Hz outside $MIN_FREQUENCY_HZ..$maxFrequencyHz" }
            field = value
        }

    /** 0..1. */
    @Volatile
    var volume: Float = 0.7f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** Playing fades the tone in; false fades it out to silence. */
    @Volatile
    var playing: Boolean = false

    private val maxFrequencyHz: Double get() = sampleRate / 2.0 - 1.0

    private var phase = 0.0
    private var gain = 0.0
    private val rampPerSample = 1.0 / (RAMP_SECONDS * sampleRate)

    /** True when the output is, and will stay, completely silent. */
    val isSilent: Boolean get() = !playing && gain == 0.0

    fun render(out: ShortArray, frames: Int) {
        require(frames in 0..out.size) { "frames out of range" }
        val step = 2.0 * PI * frequencyHz / sampleRate
        val target = if (playing) volume.toDouble() else 0.0
        for (i in 0 until frames) {
            gain = when {
                gain < target -> minOf(gain + rampPerSample, target)
                gain > target -> maxOf(gain - rampPerSample, target)
                else -> gain
            }
            out[i] = (sin(phase) * gain * MAX_AMPLITUDE * Short.MAX_VALUE).toInt().toShort()
            phase += step
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
        }
    }

    /** Immediately silences the output and rewinds to phase zero. */
    fun reset() {
        phase = 0.0
        gain = 0.0
        playing = false
    }

    /** Sets the frequency to that of [note] under the given A4 reference. */
    fun setNote(note: Note, a4Hz: Double = NoteMath.DEFAULT_A4_HZ) {
        frequencyHz = NoteMath.frequencyOf(note, a4Hz)
    }

    companion object {
        const val MIN_FREQUENCY_HZ = 20.0
        const val MAX_AMPLITUDE = 0.9
        const val RAMP_SECONDS = 0.015
    }
}
