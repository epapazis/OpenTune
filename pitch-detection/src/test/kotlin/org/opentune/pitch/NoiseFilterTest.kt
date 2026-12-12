package org.opentune.pitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoiseFilterTest {

    @Test
    fun removesDcOffset() {
        val filter = NoiseFilter(44100)
        val x = FloatArray(44100) { 0.5f }
        filter.process(x)
        // After one second the DC component has decayed to (almost) nothing.
        assertTrue("tail ${x.last()}", kotlin.math.abs(x.last()) < 1e-3)
    }

    @Test
    fun passesInBandTonesAlmostUnchanged() {
        val filter = NoiseFilter(44100)
        val tone = TestSignals.sine(440.0, size = 44100)
        val before = TestSignals.rms(tone.copyOfRange(22050, 44100))
        filter.process(tone)
        val after = TestSignals.rms(tone.copyOfRange(22050, 44100))
        assertEquals(before, after, before * 0.03)
    }

    @Test
    fun attenuatesHighFrequencyHiss() {
        val filter = NoiseFilter(44100)
        val hiss = TestSignals.sine(18000.0, size = 44100)
        val before = TestSignals.rms(hiss)
        filter.process(hiss)
        assertTrue(TestSignals.rms(hiss) < before * 0.4)
    }

    @Test
    fun doesNotMovePitch() {
        val filter = NoiseFilter(44100)
        val x = TestSignals.pluckedString(82.41, size = 16384)
        filter.process(x)
        val window = x.copyOfRange(8192, 8192 + 4096)
        val r = YinPitchDetector(44100).detect(window)
        assertTrue(kotlin.math.abs(TestSignals.centsError(r.frequencyHz, 82.41)) < 3.0)
    }

    @Test
    fun processingInChunksEqualsProcessingAtOnce() {
        val whole = TestSignals.pluckedString(196.0, size = 8192)
        val chunked = whole.copyOf()
        NoiseFilter(44100).process(whole)
        val f = NoiseFilter(44100)
        var offset = 0
        while (offset < chunked.size) {
            val n = minOf(1000, chunked.size - offset)
            val piece = chunked.copyOfRange(offset, offset + n)
            f.process(piece)
            System.arraycopy(piece, 0, chunked, offset, n)
            offset += n
        }
        for (i in whole.indices) assertEquals(whole[i], chunked[i], 1e-6f)
    }
}
