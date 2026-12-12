package org.opentune.tuner.reference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opentune.pitch.YinPitchDetector
import org.opentune.tuner.Note
import org.opentune.tuner.NoteMath
import kotlin.math.abs

class SineSynthTest {
    private val rate = 44100

    private fun synth(hz: Double = 440.0, volume: Float = 1f, playing: Boolean = true) =
        SineSynth(rate).also {
            it.frequencyHz = hz
            it.volume = volume
            it.playing = playing
        }

    private fun render(s: SineSynth, frames: Int, chunk: Int = 1024): ShortArray {
        val all = ShortArray(frames)
        val buf = ShortArray(chunk)
        var done = 0
        while (done < frames) {
            val n = minOf(chunk, frames - done)
            s.render(buf, n)
            System.arraycopy(buf, 0, all, done, n)
            done += n
        }
        return all
    }

    private fun peak(x: ShortArray, from: Int = 0, to: Int = x.size): Int {
        var p = 0
        for (i in from until to) p = maxOf(p, abs(x[i].toInt()))
        return p
    }

    private fun toFloats(x: ShortArray, from: Int, count: Int) = FloatArray(count) { x[from + it] / 32768f }

    @Test
    fun theGeneratedFrequencyIsMeasuredCorrectlyByTheRealPitchDetector() {
        // Closed loop: what the tone generator plays is what the tuner would read.
        val detector = YinPitchDetector(rate)
        for (hz in doubleArrayOf(41.2, 82.41, 110.0, 196.0, 261.63, 440.0, 659.26, 1318.51, 2093.0)) {
            val pcm = render(synth(hz), rate)
            val r = detector.detect(toFloats(pcm, rate / 2, 4096))
            val cents = NoteMath.centsBetween(r.frequencyHz, hz)
            assertTrue("$hz Hz measured as ${r.frequencyHz} ($cents cents)", abs(cents) < 0.5)
        }
    }

    @Test
    fun setNoteUsesTheCalibratedReference() {
        val s = synth()
        s.setNote(Note.parse("A4")!!)
        assertEquals(440.0, s.frequencyHz, 1e-9)
        s.setNote(Note.parse("A4")!!, 432.0)
        assertEquals(432.0, s.frequencyHz, 1e-9)
        s.setNote(Note.parse("E2")!!, 440.0)
        assertEquals(82.4069, s.frequencyHz, 1e-3)
    }

    @Test
    fun fadesInFromSilenceWithoutAPop() {
        val pcm = render(synth(220.0), 4000)
        assertTrue("first sample should be ~0, was ${pcm[0]}", abs(pcm[0].toInt()) < 100)
        // Reaches full level after the 15 ms ramp.
        assertTrue(peak(pcm, 2000, 4000) > 0.85 * 0.9 * 32767)
    }

    @Test
    fun fadesOutToExactSilenceAfterStop() {
        val s = synth(220.0)
        render(s, 8000)
        s.playing = false
        val pcm = render(s, 2000)
        assertEquals("silent after the ramp", 0, peak(pcm, 1000, 2000))
        assertTrue(s.isSilent)
        // Silence is persistent.
        assertEquals(0, peak(render(s, 5000)))
    }

    @Test
    fun noSampleToSampleJumpAnywhereWhileStartingChangingFrequencyAndStopping() {
        val s = synth(300.0)
        val all = ArrayList<Short>()
        val buf = ShortArray(500)
        fun block() { s.render(buf, buf.size); buf.forEach { all.add(it) } }
        repeat(6) { block() }
        s.frequencyHz = 1200.0 // abrupt change while playing
        repeat(6) { block() }
        s.volume = 0.2f // abrupt volume change
        repeat(6) { block() }
        s.playing = false
        repeat(6) { block() }
        var maxJump = 0
        for (i in 1 until all.size) maxJump = maxOf(maxJump, abs(all[i] - all[i - 1]))
        // A 1.2 kHz sine at 0.9 full-scale moves at most 2*pi*1200/44100*0.9*32767 ~ 5000 per sample;
        // a click from a discontinuity would be several times that.
        assertTrue("largest step $maxJump", maxJump < 5200)
    }

    @Test
    fun volumeScalesTheAmplitude() {
        val full = peak(render(synth(volume = 1f), 6000), 3000, 6000)
        val half = peak(render(synth(volume = 0.5f), 6000), 3000, 6000)
        assertEquals(0.5, half.toDouble() / full, 0.02)
        assertEquals(0, peak(render(synth(volume = 0f), 6000)))
    }

    @Test
    fun outputNeverClips() {
        assertTrue(peak(render(synth(volume = 1f), rate)) <= (0.9 * 32767).toInt() + 1)
    }

    @Test
    fun volumeIsClampedToItsRange() {
        val s = synth()
        s.volume = 5f
        assertEquals(1f, s.volume, 0f)
        s.volume = -1f
        assertEquals(0f, s.volume, 0f)
    }

    @Test
    fun outputIsIndependentOfBlockSize() {
        val reference = render(synth(333.3), 20000, chunk = 20000)
        for (chunk in intArrayOf(1, 13, 256, 1000, 4096)) {
            assertTrue("chunk $chunk", reference.contentEquals(render(synth(333.3), 20000, chunk)))
        }
    }

    @Test
    fun phaseStaysBoundedOverLongPlayback() {
        val s = synth(997.0)
        repeat(2000) { render(s, 4096, 4096) } // ~3 minutes
        val pcm = render(s, 4096)
        val r = YinPitchDetector(rate).detect(toFloats(pcm, 0, 4096))
        assertEquals(997.0, r.frequencyHz, 0.5)
    }

    @Test
    fun rejectsFrequenciesItCannotRepresent() {
        for (bad in doubleArrayOf(0.0, 5.0, 30000.0)) {
            try {
                synth().frequencyHz = bad
                throw AssertionError("expected IllegalArgumentException for $bad")
            } catch (expected: IllegalArgumentException) {
                // ok
            }
        }
    }

    @Test
    fun startsSilentAndResetSilences() {
        val s = SineSynth(rate)
        assertTrue(s.isSilent)
        s.playing = true
        render(s, 2000)
        assertFalse(s.isSilent)
        s.reset()
        assertTrue(s.isSilent)
        assertEquals(0, peak(render(s, 500)))
    }
}
