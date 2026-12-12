package org.opentune.tuner

import org.opentune.pitch.NoiseFilter
import org.opentune.pitch.YinPitchDetector
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The complete real-time analysis pipeline, with no Android dependency:
 *
 * ```
 * PCM chunks → noise filter → sliding window → noise gate → YIN → confidence check
 *            → quantise to note/string → stabiliser → TunerReading
 * ```
 *
 * The audio layer simply calls [feed] with whatever the microphone delivers. Analysis runs every
 * [hopSize] samples on the most recent [windowSize] samples, so results arrive at a steady rate
 * regardless of how the platform chunks the audio.
 *
 * Not thread-safe except for [config], which may be replaced from any thread; the new value takes
 * effect at the next analysis step.
 */
class TunerEngine(
    private val sampleRate: Int,
    config: TunerConfig = TunerConfig(),
    val windowSize: Int = DEFAULT_WINDOW_SIZE,
    val hopSize: Int = DEFAULT_HOP_SIZE,
) {
    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(hopSize in 1..windowSize) { "hopSize must be in 1..windowSize" }
    }

    @Volatile
    var config: TunerConfig = config

    private val detector = YinPitchDetector(sampleRate, windowSize)
    private val filter = NoiseFilter(sampleRate)
    private var stabilizer = PitchStabilizer(config.stabilizer)
    private var appliedConfig: TunerConfig = config

    init {
        val (lo, hi) = detectionRange(config)
        detector.minFrequencyHz = lo
        detector.maxFrequencyHz = hi
    }

    private val ring = FloatArray(windowSize)
    private val snapshot = FloatArray(windowSize)
    private val scratch = FloatArray(max(hopSize, 1024))
    private var writePos = 0
    private var filled = 0
    private var sinceAnalysis = 0

    /**
     * Supplies the next block of microphone samples (mono, -1..1).
     *
     * @return the outcome of the most recent analysis step triggered by this call, or null if not
     *   enough new audio has arrived for one yet.
     */
    fun feed(samples: FloatArray, length: Int = samples.size): TunerFrame? {
        require(length in 0..samples.size) { "length out of range" }
        var latest: TunerFrame? = null
        var offset = 0
        while (offset < length) {
            val n = min(min(length - offset, hopSize - sinceAnalysis), scratch.size)
            System.arraycopy(samples, offset, scratch, 0, n)
            if (appliedConfig.noiseFilter) filter.process(scratch, n)
            for (i in 0 until n) {
                ring[writePos] = scratch[i]
                writePos = (writePos + 1) % windowSize
            }
            filled = min(windowSize, filled + n)
            sinceAnalysis += n
            offset += n
            if (sinceAnalysis >= hopSize) {
                sinceAnalysis = 0
                if (filled >= windowSize) latest = analyse()
            }
        }
        return latest
    }

    /** Forgets all audio and locked notes, e.g. when the microphone restarts. */
    fun reset() {
        filled = 0
        writePos = 0
        sinceAnalysis = 0
        filter.reset()
        stabilizer.reset()
    }

    private fun analyse(): TunerFrame {
        val cfg = config
        applyConfig(cfg)

        // Chronological copy of the ring buffer (oldest sample first).
        val tail = windowSize - writePos
        System.arraycopy(ring, writePos, snapshot, 0, tail)
        System.arraycopy(ring, 0, snapshot, tail, writePos)

        val rms = rms(snapshot)
        val level = levelFor(rms)

        // Noise gate: ignore weak signals without spending an FFT on them.
        if (rms <= 0.0 || 20.0 * log10(rms) < cfg.noiseGateDb) {
            return TunerFrame(level, toReading(stabilizer.update(null), cfg))
        }

        val result = detector.detect(snapshot)
        val raw = if (result.isPitched && result.probability >= cfg.minConfidence) {
            quantise(result.frequencyHz, result.probability, cfg)
        } else {
            null
        }
        return TunerFrame(level, toReading(stabilizer.update(raw), cfg))
    }

    /** Reacts to config changes: rebuilds what depends on them. */
    private fun applyConfig(cfg: TunerConfig) {
        if (cfg === appliedConfig) return
        val old = appliedConfig
        appliedConfig = cfg

        if (cfg.stabilizer != old.stabilizer) {
            stabilizer = PitchStabilizer(cfg.stabilizer)
        } else if (cfg.a4Hz != old.a4Hz || cfg.targets != old.targets) {
            // Locked targets are only valid for the old reference/tuning.
            stabilizer.reset()
        }
        if (cfg.noiseFilter && !old.noiseFilter) filter.reset()

        if (cfg.targets != old.targets || cfg.a4Hz != old.a4Hz) {
            val (lo, hi) = detectionRange(cfg)
            detector.minFrequencyHz = lo
            detector.maxFrequencyHz = hi
        }
    }

    private fun quantise(frequencyHz: Double, confidence: Double, cfg: TunerConfig): RawPitch? {
        val match = (if (cfg.targets.isEmpty()) {
            NoteMath.nearestNote(frequencyHz, cfg.a4Hz)
        } else {
            NoteMath.nearestOf(frequencyHz, cfg.targets, cfg.a4Hz)
        }) ?: return null
        return RawPitch(match.note, frequencyHz, match.targetHz, match.cents, confidence)
    }

    private fun toReading(p: StablePitch?, cfg: TunerConfig): TunerReading? = p?.let {
        TunerReading(
            note = it.note,
            frequencyHz = it.frequencyHz,
            targetHz = it.targetHz,
            cents = it.cents,
            status = TuningStatus.classify(it.cents, cfg.toleranceCents),
            confidence = it.confidence,
        )
    }

    private fun rms(x: FloatArray): Double {
        var sum = 0.0
        for (v in x) sum += v.toDouble() * v
        return sqrt(sum / x.size)
    }

    /** Maps RMS to 0..1 on a -60..0 dBFS scale for the level meter. */
    private fun levelFor(rms: Double): Float {
        if (rms <= 0.0) return 0f
        return ((20.0 * log10(rms) + 60.0) / 60.0).coerceIn(0.0, 1.0).toFloat()
    }

    companion object {
        /** 4096 samples = 93 ms at 44.1 kHz; resolves down to ~21 Hz. */
        const val DEFAULT_WINDOW_SIZE = 4096

        /** New analysis every 2048 samples = ~46 ms at 44.1 kHz (about 21 results/s). */
        const val DEFAULT_HOP_SIZE = 2048

        const val MIN_DETECTABLE_HZ = 25.0
        const val MAX_DETECTABLE_HZ = 5000.0

        /**
         * Frequency range the detector should search for a configuration. Chromatic mode covers
         * everything; with targets the range hugs the strings (a fifth of margin below, above), which
         * also stops harmonics of a loud string being reported as a note.
         */
        fun detectionRange(cfg: TunerConfig): Pair<Double, Double> {
            if (cfg.targets.isEmpty()) return MIN_DETECTABLE_HZ to MAX_DETECTABLE_HZ
            val lowest = cfg.targets.minOf { NoteMath.frequencyOf(it, cfg.a4Hz) }
            val highest = cfg.targets.maxOf { NoteMath.frequencyOf(it, cfg.a4Hz) }
            return max(MIN_DETECTABLE_HZ, lowest / 1.5) to min(MAX_DETECTABLE_HZ, highest * 1.5)
        }
    }
}
