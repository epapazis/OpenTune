package org.opentune.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * End-to-end tests of the real analysis pipeline (filter → window → gate → YIN → stabiliser)
 * driven with synthetic audio delivered in uneven chunks, the way a microphone delivers it.
 * Only the AudioRecord hardware is absent.
 */
class TunerEngineTest {
    private val rate = 44100

    /** Continuous audio source: keeps phase across chunks so the stream is gap-free. */
    private class Source(private val rate: Int, private val gen: (t: Double) -> Double) {
        private var n = 0L
        fun next(count: Int): FloatArray = FloatArray(count) { gen((n++).toDouble() / rate).toFloat() }
    }

    private fun tone(hz: Double, amplitude: Double = 0.4) = Source(rate) { t -> amplitude * sin(2 * PI * hz * t) }

    private fun pluck(hz: Double, amplitude: Double = 0.4) = Source(rate) { t ->
        val a = doubleArrayOf(0.30, 0.50, 0.40, 0.30, 0.22, 0.15)
        var v = 0.0
        for (k in a.indices) v += a[k] * sin(2 * PI * hz * (k + 1) * t)
        amplitude * v
    }

    /** Feeds [seconds] of audio in irregular chunk sizes and returns the last frame produced. */
    private fun run(engine: TunerEngine, src: Source, seconds: Double, seed: Long = 1): TunerFrame? {
        val rng = Random(seed)
        var remaining = (seconds * rate).toInt()
        var last: TunerFrame? = null
        while (remaining > 0) {
            val n = minOf(remaining, 200 + rng.nextInt(1800)) // 200..2000 samples, like AudioRecord reads
            engine.feed(src.next(n))?.let { last = it }
            remaining -= n
        }
        return last
    }

    private fun hz(note: String, cents: Double = 0.0, a4: Double = 440.0) =
        NoteMath.shiftByCents(NoteMath.frequencyOf(Note.parse(note)!!, a4), cents)

    @Test
    fun detectsAnInTuneNoteWithOctaveAndFrequency() {
        val engine = TunerEngine(rate)
        val frame = run(engine, tone(440.0), 1.0)!!
        val r = frame.reading!!
        assertEquals("A4", r.note.toString())
        assertEquals(440.0, r.frequencyHz, 0.1)
        assertEquals(0.0, r.cents, 0.5)
        assertEquals(TuningStatus.IN_TUNE, r.status)
    }

    @Test
    fun detectsEveryChromaticNoteOfAnOctave() {
        for (i in 0 until 12) {
            val note = Note(52 + i) // E3..D#4
            val engine = TunerEngine(rate)
            val r = run(engine, tone(NoteMath.frequencyOf(note)), 1.0)!!.reading
            assertNotNull("no reading for $note", r)
            assertEquals(note, r!!.note)
            assertTrue("$note off by ${r.cents} cents", abs(r.cents) < 1.0)
        }
    }

    @Test
    fun reportsSharpAndFlatWithTheRightSignAndMagnitude() {
        val sharp = run(TunerEngine(rate), tone(hz("A4", +20.0)), 1.0)!!.reading!!
        assertEquals("A4", sharp.note.toString())
        assertEquals(20.0, sharp.cents, 1.0)
        assertEquals(TuningStatus.SHARP, sharp.status)

        val flat = run(TunerEngine(rate), tone(hz("A4", -20.0)), 1.0)!!.reading!!
        assertEquals("A4", flat.note.toString())
        assertEquals(-20.0, flat.cents, 1.0)
        assertEquals(TuningStatus.FLAT, flat.status)
    }

    @Test
    fun octaveNumbersAreRight() {
        val cases = mapOf("E1" to 41.2034, "E2" to 82.4069, "E3" to 164.8138, "E4" to 329.6276, "E5" to 659.2551, "E6" to 1318.5102)
        for ((name, f) in cases) {
            val r = run(TunerEngine(rate), tone(f), 1.0)!!.reading
            assertEquals(name, r!!.note.toString())
        }
    }

    @Test
    fun harmonicRichStringsAreReadAtTheirFundamentalNotAHarmonic() {
        val strings = listOf("E2", "A2", "D3", "G3", "B3", "E4", "E1", "G2", "C2")
        for (s in strings) {
            val r = run(TunerEngine(rate), pluck(hz(s, 3.0)), 1.2)!!.reading
            assertNotNull("no reading for $s", r)
            assertEquals(s, r!!.note.toString())
            assertEquals("$s cents", 3.0, r.cents, 1.5)
        }
    }

    @Test
    fun a4CalibrationAppliesImmediately() {
        val engine = TunerEngine(rate)
        val source = tone(432.0)
        var r = run(engine, source, 1.0)!!.reading!!
        // Against 440 Hz, 432 Hz is ~31.8 cents flat of A4.
        assertEquals("A4", r.note.toString())
        assertEquals(-31.77, r.cents, 1.0)

        engine.config = engine.config.copy(a4Hz = 432.0)
        r = run(engine, source, 1.0)!!.reading!!
        assertEquals("A4", r.note.toString())
        assertEquals(0.0, r.cents, 1.0)
        assertEquals(432.0, r.targetHz, 1e-9)
        assertEquals(TuningStatus.IN_TUNE, r.status)
    }

    @Test
    fun toleranceControlsTheInTuneBand() {
        val src = { tone(hz("A4", 8.0)) }
        val tight = TunerEngine(rate, TunerConfig(toleranceCents = 5.0))
        assertEquals(TuningStatus.SHARP, run(tight, src(), 1.0)!!.reading!!.status)
        val loose = TunerEngine(rate, TunerConfig(toleranceCents = 10.0))
        assertEquals(TuningStatus.IN_TUNE, run(loose, src(), 1.0)!!.reading!!.status)
    }

    @Test
    fun silenceProducesNoReading() {
        val frame = run(TunerEngine(rate), Source(rate) { 0.0 }, 1.0)!!
        assertNull(frame.reading)
        assertEquals(0f, frame.level, 0f)
    }

    @Test
    fun weakSignalsBelowTheGateAreIgnoredAndSensitivityLowersTheGate() {
        // About -58 dBFS RMS: below the default gate (-47.5 dBFS), above the maximum-sensitivity gate (-65 dBFS).
        val quiet = { tone(220.0, amplitude = 0.0018) }
        assertNull(run(TunerEngine(rate, TunerConfig(sensitivity = 0.5)), quiet(), 1.0)!!.reading)
        val sensitive = run(TunerEngine(rate, TunerConfig(sensitivity = 1.0)), quiet(), 1.5)!!.reading
        assertNotNull(sensitive)
        assertEquals("A3", sensitive!!.note.toString())
    }

    @Test
    fun steadyBackgroundNoiseIsRejected() {
        val rng = Random(5)
        val noise = Source(rate) { rng.nextGaussian() * 0.02 }
        val frame = run(TunerEngine(rate), noise, 2.0)!!
        assertNull("noise must not be reported as a note", frame.reading)
    }

    @Test
    fun aNoteIsStillFoundInsideModerateBackgroundNoise() {
        val rng = Random(9)
        val src = Source(rate) { t -> 0.3 * sin(2 * PI * 196.0 * t) + rng.nextGaussian() * 0.012 }
        val r = run(TunerEngine(rate), src, 1.5)!!.reading
        assertNotNull(r)
        assertEquals("G3", r!!.note.toString())
        assertEquals(0.0, r.cents, 3.0)
    }

    @Test
    fun levelMeterTracksInputLoudness() {
        val quiet = run(TunerEngine(rate), tone(440.0, 0.01), 0.6)!!.level
        val loud = run(TunerEngine(rate), tone(440.0, 0.5), 0.6)!!.level
        assertTrue("quiet=$quiet loud=$loud", loud > quiet)
        assertTrue(loud in 0f..1f && quiet in 0f..1f)
    }

    @Test
    fun readingDisappearsAfterTheNoteStops() {
        val engine = TunerEngine(rate)
        assertNotNull(run(engine, tone(329.63), 1.0)!!.reading)
        // Then silence: after the hold period the display must clear.
        val after = run(engine, Source(rate) { 0.0 }, 1.0)!!
        assertNull(after.reading)
    }

    @Test
    fun instrumentModeSnapsToTheNearestOpenString() {
        val guitar = listOf("E2", "A2", "D3", "G3", "B3", "E4").map { Note.parse(it)!! }
        val engine = TunerEngine(rate, TunerConfig(targets = guitar))
        // An A string that is 18 cents flat.
        val r = run(engine, pluck(hz("A2", -18.0)), 1.2)!!.reading!!
        assertEquals("A2", r.note.toString())
        assertEquals(-18.0, r.cents, 2.0)
        assertEquals(TuningStatus.FLAT, r.status)
    }

    @Test
    fun instrumentModeShowsALargeDetuneRelativeToTheStringNotTheNearestSemitone() {
        val guitar = listOf("E2", "A2", "D3", "G3", "B3", "E4").map { Note.parse(it)!! }
        val engine = TunerEngine(rate, TunerConfig(targets = guitar))
        // D string dropped almost a semitone (85 cents flat) while the player tunes up.
        val r = run(engine, pluck(hz("D3", -85.0)), 1.5)!!.reading!!
        assertEquals("D3", r.note.toString())
        assertEquals(-85.0, r.cents, 3.0)
    }

    @Test
    fun changingTheTuningTargetsResetsLocking() {
        val engine = TunerEngine(rate)
        assertEquals("A2", run(engine, pluck(110.0), 1.2)!!.reading!!.note.toString())
        engine.config = engine.config.copy(targets = listOf(Note.parse("A2")!!, Note.parse("D3")!!))
        val r = run(engine, pluck(hz("D3", 4.0)), 1.2)!!.reading!!
        assertEquals("D3", r.note.toString())
    }

    @Test
    fun resultsArriveAtAFixedRateIndependentOfChunkSize() {
        val engine = TunerEngine(rate)
        var frames = 0
        val src = tone(440.0)
        // One second fed in 100-sample chunks.
        repeat(441) { if (engine.feed(src.next(100)) != null) frames++ }
        // 44100 / 2048 = 21 hop boundaries. The first one (at 2048 samples) arrives before the
        // 4096-sample window is full, so it produces no analysis: 21 - 1 = 20 frames.
        assertEquals(20, frames)
    }

    @Test
    fun theDetectionRangeNarrowsAroundTheSelectedStrings() {
        val (lo, hi) = TunerEngine.detectionRange(TunerConfig(targets = listOf(Note.parse("E2")!!, Note.parse("E4")!!)))
        assertEquals(82.41 / 1.5, lo, 0.1)
        assertEquals(329.63 * 1.5, hi, 0.1)
        val (clo, chi) = TunerEngine.detectionRange(TunerConfig())
        assertEquals(TunerEngine.MIN_DETECTABLE_HZ, clo, 0.0)
        assertEquals(TunerEngine.MAX_DETECTABLE_HZ, chi, 0.0)
    }

    @Test
    fun configValidation() {
        for (make in listOf<() -> Any>(
            { TunerConfig(a4Hz = 399.0) },
            { TunerConfig(a4Hz = 481.0) },
            { TunerConfig(sensitivity = 1.5) },
            { TunerConfig(minConfidence = -0.1) },
        )) {
            try {
                make()
                throw AssertionError("expected IllegalArgumentException")
            } catch (expected: IllegalArgumentException) {
                // ok
            }
        }
        assertEquals(-47.5, TunerConfig(sensitivity = 0.5).noiseGateDb, 1e-9)
        assertEquals(-30.0, TunerConfig(sensitivity = 0.0).noiseGateDb, 1e-9)
        assertEquals(-65.0, TunerConfig(sensitivity = 1.0).noiseGateDb, 1e-9)
    }
}
