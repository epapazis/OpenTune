package org.opentune.pitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class YinPitchDetectorTest {

    private fun detector(sampleRate: Int = TestSignals.SAMPLE_RATE) = YinPitchDetector(sampleRate)

    @Test
    fun pureSineIsDetectedWithinHalfACentAcrossTheInstrumentRange() {
        val d = detector()
        // Low B0 on a 5-string bass up to C8 on a piano.
        val frequencies = doubleArrayOf(
            30.87, 41.20, 55.0, 65.41, 82.41, 98.0, 110.0, 146.83, 196.0, 220.0, 246.94,
            261.63, 293.66, 329.63, 440.0, 659.26, 880.0, 1318.51, 2093.0, 4186.0,
        )
        for (f in frequencies) {
            val r = d.detect(TestSignals.sine(f))
            assertTrue("no pitch for $f Hz", r.isPitched)
            val err = TestSignals.centsError(r.frequencyHz, f)
            assertTrue("$f Hz: measured ${r.frequencyHz} (${"%.3f".format(err)} cents off)", abs(err) < 0.5)
            assertTrue("$f Hz: low confidence ${r.probability}", r.probability > 0.95)
        }
    }

    @Test
    fun detectionDoesNotDependOnPhase() {
        val d = detector()
        for (phase in doubleArrayOf(0.0, 0.7, 1.9, 3.1, 5.5)) {
            val r = d.detect(TestSignals.sine(196.0, phase = phase))
            assertEquals(196.0, r.frequencyHz, 0.1)
        }
    }

    @Test
    fun otherSampleRatesWork() {
        for (rate in intArrayOf(8000, 16000, 22050, 48000)) {
            val r = YinPitchDetector(rate).detect(TestSignals.sine(220.0, sampleRate = rate))
            val err = TestSignals.centsError(r.frequencyHz, 220.0)
            assertTrue("rate $rate: ${r.frequencyHz}", abs(err) < 1.5)
        }
    }

    @Test
    fun fundamentalIsReportedNotAHarmonicWhenUpperPartialsAreStronger() {
        val d = detector()
        // Low guitar/bass strings on a phone microphone: partials 2-3 louder than the fundamental.
        for (f in doubleArrayOf(41.20, 82.41, 110.0, 196.0, 329.63, 659.26)) {
            val r = d.detect(TestSignals.pluckedString(f))
            val err = TestSignals.centsError(r.frequencyHz, f)
            assertTrue("$f Hz plucked: measured ${r.frequencyHz}", abs(err) < 3.0)
        }
    }

    @Test
    fun sawtoothAndSquareWavesAreDetectedAtTheirFundamental() {
        val d = detector()
        val f = 146.83
        val saw = FloatArray(4096) { i ->
            val t = (i * f / TestSignals.SAMPLE_RATE) % 1.0
            (0.5 * (2.0 * t - 1.0)).toFloat()
        }
        val square = FloatArray(4096) { i ->
            val t = (i * f / TestSignals.SAMPLE_RATE) % 1.0
            if (t < 0.5) 0.4f else -0.4f
        }
        for (x in listOf(saw, square)) {
            val r = d.detect(x)
            assertTrue(abs(TestSignals.centsError(r.frequencyHz, f)) < 3.0)
        }
    }

    /** Adds seeded white noise so that signalRms / noiseRms equals [snrDb]. */
    private fun withNoise(signal: FloatArray, snrDb: Double, seed: Long): FloatArray {
        val noise = TestSignals.whiteNoise(signal.size, amplitude = 1.0, seed = seed)
        val gain = TestSignals.rms(signal) / Math.pow(10.0, snrDb / 20.0) / TestSignals.rms(noise)
        return TestSignals.mix(signal, FloatArray(noise.size) { (noise[it] * gain).toFloat() })
    }

    @Test
    fun pluckedStringsStayWithinAFewCentsAt10dBSignalToNoise() {
        // Measured over 60 seeds (see docs/PITCH_DETECTION.md): p95 <= 7 cents at 10 dB for
        // plucked-string timbres. Fixed seeds keep this test deterministic.
        val d = detector()
        for (f in doubleArrayOf(82.41, 110.0, 329.63)) {
            for (seed in 1L..10L) {
                val r = d.detect(withNoise(TestSignals.pluckedString(f), 10.0, seed))
                assertTrue("$f Hz seed $seed: not pitched", r.isPitched)
                val err = abs(TestSignals.centsError(r.frequencyHz, f))
                assertTrue("$f Hz seed $seed: $err cents", err < 10.0)
            }
        }
    }

    @Test
    fun pureTonesAreAccurateAtModerateNoise() {
        val d = detector()
        for (seed in 1L..10L) {
            val r = d.detect(withNoise(TestSignals.sine(329.63, amplitude = 0.3), 15.0, seed))
            assertTrue(abs(TestSignals.centsError(r.frequencyHz, 329.63)) < 1.0)
        }
        for (seed in 1L..10L) {
            val r = d.detect(withNoise(TestSignals.sine(110.0, amplitude = 0.3), 30.0, seed))
            assertTrue(abs(TestSignals.centsError(r.frequencyHz, 110.0)) < 1.0)
        }
    }

    @Test
    fun silenceHasNoPitch() {
        val r = detector().detect(FloatArray(4096))
        assertFalse(r.isPitched)
    }

    @Test
    fun constantOffsetIsNotMistakenForAPitch() {
        val r = detector().detect(FloatArray(4096) { 0.3f })
        assertFalse(r.isPitched)
    }

    @Test
    fun whiteNoiseIsRejectedByTheDefaultConfidenceFloor() {
        val d = detector()
        for (seed in 1L..20L) {
            val r = d.detect(TestSignals.whiteNoise(4096, amplitude = 0.3, seed = seed))
            // The engine's default minimum confidence is 0.80; noise must stay below it.
            assertTrue("seed $seed produced probability ${r.probability}", r.probability < 0.80)
        }
    }

    @Test
    fun frequencyRangeLimitsAreHonoured() {
        val d = detector()
        d.minFrequencyHz = 300.0
        d.maxFrequencyHz = 1000.0
        // 110 Hz is below the range; its octave multiples inside the range may be reported
        // (that is the point of narrowing the range), but never the 110 Hz itself.
        val r = d.detect(TestSignals.sine(110.0))
        assertTrue(!r.isPitched || r.frequencyHz >= 295.0)
    }

    @Test
    fun failsLoudlyOnATooShortBuffer() {
        try {
            detector().detect(FloatArray(100))
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun windowSizeMustBeAPowerOfTwo() {
        try {
            YinPitchDetector(44100, windowSize = 3000)
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }
}
