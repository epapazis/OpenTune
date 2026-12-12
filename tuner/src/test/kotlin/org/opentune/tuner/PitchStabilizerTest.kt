package org.opentune.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchStabilizerTest {

    private fun raw(hz: Double, a4: Double = 440.0, confidence: Double = 0.95): RawPitch {
        val m = NoteMath.nearestNote(hz, a4)!!
        return RawPitch(m.note, hz, m.targetHz, m.cents, confidence)
    }

    private fun hzAt(note: String, cents: Double) = NoteMath.shiftByCents(NoteMath.frequencyOf(Note.parse(note)!!), cents)

    @Test
    fun nothingIsShownUntilEnoughFramesAgree() {
        val s = PitchStabilizer(StabilizerConfig(lockFrames = 3))
        assertNull(s.update(raw(440.0)))
        assertNull(s.update(raw(440.0)))
        val third = s.update(raw(440.0))
        assertNotNull(third)
        assertEquals("A4", third!!.note.toString())
    }

    @Test
    fun disagreeingFramesNeverLock() {
        val s = PitchStabilizer(StabilizerConfig(lockFrames = 3))
        val notes = listOf(440.0, 493.88, 440.0, 493.88, 440.0, 493.88)
        for (hz in notes) assertNull(s.update(raw(hz)))
    }

    @Test
    fun aSingleOutlierFrameDoesNotMoveTheReadingMuch() {
        val s = PitchStabilizer(StabilizerConfig.NORMAL)
        repeat(8) { s.update(raw(hzAt("A4", 2.0))) }
        val steady = s.update(raw(hzAt("A4", 2.0)))!!
        val afterOutlier = s.update(raw(hzAt("A4", 40.0)))!!
        assertEquals(steady.cents, afterOutlier.cents, 1.0)
        assertEquals("A4", afterOutlier.note.toString())
    }

    @Test
    fun smoothingConvergesOnTheTrueValue() {
        val s = PitchStabilizer(StabilizerConfig.NORMAL)
        var last: StablePitch? = null
        repeat(30) { last = s.update(raw(hzAt("D3", -12.0))) }
        assertEquals(-12.0, last!!.cents, 0.01)
        assertEquals(NoteMath.shiftByCents(NoteMath.frequencyOf(Note.parse("D3")!!), -12.0), last!!.frequencyHz, 0.001)
    }

    @Test
    fun aVeryFlatStringStaysOnItsNoteInsteadOfJumpingToTheNeighbour() {
        val s = PitchStabilizer(StabilizerConfig.NORMAL)
        repeat(6) { s.update(raw(hzAt("E2", 0.0))) }
        // Detune 60 cents flat: the nearest chromatic note is now D#2, but E2 should stay locked.
        var last: StablePitch? = null
        repeat(15) { last = s.update(raw(hzAt("E2", -60.0))) }
        assertEquals("E2", last!!.note.toString())
        assertEquals(-60.0, last!!.cents, 1.0)
    }

    @Test
    fun movesToANewNoteOnlyAfterItPersists() {
        val cfg = StabilizerConfig(lockFrames = 2, switchFrames = 4, releaseFrames = 6, holdCents = 70.0, medianWindow = 1, smoothing = 1.0)
        val s = PitchStabilizer(cfg)
        repeat(3) { s.update(raw(hzAt("A3", 0.0))) }
        // Jump a fifth up to E4.
        for (i in 1..3) assertEquals("A3", s.update(raw(hzAt("E4", 0.0)))!!.note.toString())
        assertEquals("E4", s.update(raw(hzAt("E4", 0.0)))!!.note.toString())
    }

    @Test
    fun aBriefDropoutIsBridgedAndALongOneReleases() {
        val cfg = StabilizerConfig(lockFrames = 1, switchFrames = 1, releaseFrames = 3, holdCents = 70.0, medianWindow = 1, smoothing = 1.0)
        val s = PitchStabilizer(cfg)
        s.update(raw(440.0))
        for (i in 1..3) assertNotNull("frame $i of dropout should be held", s.update(null))
        assertNull(s.update(null))
        assertNull(s.update(null))
    }

    @Test
    fun afterReleaseANewNoteHasToLockAgain() {
        val s = PitchStabilizer(StabilizerConfig(lockFrames = 2, switchFrames = 2, releaseFrames = 1, holdCents = 70.0, medianWindow = 1, smoothing = 1.0))
        repeat(2) { s.update(raw(440.0)) }
        s.update(null)
        assertNull(s.update(null)) // released
        assertNull(s.update(raw(329.63))) // first frame of a new lock
        assertEquals("E4", s.update(raw(329.63))!!.note.toString())
    }

    @Test
    fun offConfigurationPassesDetectionsStraightThrough() {
        val s = PitchStabilizer(StabilizerConfig.OFF)
        val r = s.update(raw(hzAt("G3", 17.0)))!!
        assertEquals("G3", r.note.toString())
        assertEquals(17.0, r.cents, 1e-9)
        assertNull(s.update(null))
    }

    @Test
    fun resetForgetsEverything() {
        val s = PitchStabilizer(StabilizerConfig.OFF)
        s.update(raw(440.0))
        s.reset()
        assertNull(s.update(null))
    }

    @Test
    fun stableUnderRealisticJitterAroundATrueValue() {
        // +-4 cents of deterministic wobble around +7 cents.
        val s = PitchStabilizer(StabilizerConfig.NORMAL)
        val wobble = doubleArrayOf(3.0, -4.0, 2.0, 4.0, -3.0, 1.0, -2.0, 4.0, -4.0, 0.0, 3.0, -1.0)
        val shown = mutableListOf<Double>()
        for (round in 0 until 6) for (w in wobble) s.update(raw(hzAt("B3", 7.0 + w)))?.let { shown.add(it.cents) }
        val tail = shown.takeLast(24)
        val spread = tail.max() - tail.min()
        assertTrue("displayed spread $spread should be much tighter than the 8-cent input spread", spread < 4.0)
        assertEquals(7.0, tail.average(), 1.0)
    }

    @Test
    fun configRejectsNonsense() {
        for (make in listOf(
            { StabilizerConfig(lockFrames = 0) },
            { StabilizerConfig(medianWindow = 0) },
            { StabilizerConfig(smoothing = 0.0) },
            { StabilizerConfig(smoothing = 1.5) },
            { StabilizerConfig(holdCents = 30.0) },
        )) {
            try {
                make()
                throw AssertionError("expected IllegalArgumentException")
            } catch (expected: IllegalArgumentException) {
                // ok
            }
        }
    }
}
