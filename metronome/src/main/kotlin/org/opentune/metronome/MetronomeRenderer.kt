package org.opentune.metronome

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.sin

/** A beat that starts at [frame] (counted from the first sample ever rendered). */
data class BeatEvent(
    /** 0-based position within the bar. */
    val beatInBar: Int,
    val accent: BeatAccent,
    val frame: Long,
)

/**
 * Generates metronome audio sample-accurately.
 *
 * Timing is derived from the *audio clock*, not from timers: each beat's position is computed as an
 * exact fractional frame count and rounded only when it is placed, so a click is never more than half
 * a sample from where it belongs and rounding error does not accumulate. Tempo and accent changes
 * take effect at the next beat; the beat in progress is never cut short.
 *
 * The platform layer repeatedly calls [render] to fill an audio buffer, writes it to the output
 * device, and uses the returned [BeatEvent]s (with the device's playback position) to drive the
 * visual indicator and vibration in sync with what is actually heard.
 *
 * Not thread-safe, except that [config] may be replaced from any thread.
 */
class MetronomeRenderer(
    private val sampleRate: Int,
    config: MetronomeConfig = MetronomeConfig(),
) {
    @Volatile
    var config: MetronomeConfig = config

    private val clicks: Map<BeatAccent, FloatArray> = mapOf(
        BeatAccent.STRONG to synthClick(sampleRate, 1600.0, 1.00f),
        BeatAccent.MEDIUM to synthClick(sampleRate, 1200.0, 0.80f),
        BeatAccent.WEAK to synthClick(sampleRate, 900.0, 0.60f),
    )

    private var framesRendered = 0L
    private var nextBeatExact = 0.0
    private var nextBeatFrame = 0L
    private var beatInBar = 0

    private var activeClick: FloatArray? = null
    private var activeClickPos = 0
    private var activeClickGain = 0f

    /**
     * Fills `out[0 until frames]` with 16-bit mono PCM and appends the beats that started inside
     * this block to [events].
     */
    fun render(out: ShortArray, frames: Int, events: MutableList<BeatEvent>) {
        require(frames in 0..out.size) { "frames out of range" }
        for (i in 0 until frames) {
            val absolute = framesRendered + i
            if (absolute >= nextBeatFrame) startBeat(absolute, events)

            var sample = 0f
            val click = activeClick
            if (click != null) {
                sample = click[activeClickPos] * activeClickGain
                if (++activeClickPos >= click.size) activeClick = null
            }
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
        framesRendered += frames
    }

    /** Restarts from the first beat of a bar. */
    fun reset() {
        framesRendered = 0
        nextBeatExact = 0.0
        nextBeatFrame = 0
        beatInBar = 0
        activeClick = null
        activeClickPos = 0
    }

    private fun startBeat(frame: Long, events: MutableList<BeatEvent>) {
        val cfg = config
        if (beatInBar >= cfg.signature.beats) beatInBar = 0 // signature shortened mid-bar
        val accent = cfg.accents[beatInBar]

        events.add(BeatEvent(beatInBar, accent, frame))

        val wave = if (cfg.soundEnabled) clicks[accent] else null
        activeClick = wave
        activeClickPos = 0
        activeClickGain = cfg.volume

        beatInBar = (beatInBar + 1) % cfg.signature.beats
        nextBeatExact += framesPerBeat(cfg.bpm)
        nextBeatFrame = nextBeatExact.roundToLong()
    }

    private fun framesPerBeat(bpm: Int): Double = sampleRate * 60.0 / bpm

    companion object {
        /**
         * A short percussive click: a sine burst with a 1 ms attack (no speaker pop) and an
         * exponential decay, about 40 ms long.
         */
        fun synthClick(sampleRate: Int, frequencyHz: Double, amplitude: Float): FloatArray {
            val length = (sampleRate * 0.040).toInt()
            val attack = (sampleRate * 0.001).toInt().coerceAtLeast(1)
            return FloatArray(length) { i ->
                val t = i.toDouble() / sampleRate
                val envelope = exp(-t / 0.007) * if (i < attack) i.toDouble() / attack else 1.0
                (amplitude * envelope * sin(2.0 * PI * frequencyHz * t)).toFloat()
            }
        }
    }
}
