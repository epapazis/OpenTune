package org.opentune.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NoteMathTest {

    // ---- note -> frequency ----------------------------------------------------------------

    @Test
    fun a4IsTheReferenceFrequency() {
        assertEquals(440.0, NoteMath.frequencyOf(Note.parse("A4")!!), 1e-9)
        assertEquals(432.0, NoteMath.frequencyOf(Note.parse("A4")!!, 432.0), 1e-9)
    }

    @Test
    fun knownFrequenciesInEqualTemperament() {
        val expected = mapOf(
            "C0" to 16.3516, "A0" to 27.5, "E1" to 41.2034, "B0" to 30.8677, "C2" to 65.4064,
            "E2" to 82.4069, "A2" to 110.0, "D3" to 146.8324, "G3" to 195.9977, "B3" to 246.9417,
            "C4" to 261.6256, "E4" to 329.6276, "A4" to 440.0, "E5" to 659.2551, "C8" to 4186.009,
        )
        for ((name, hz) in expected) {
            assertEquals(name, hz, NoteMath.frequencyOf(Note.parse(name)!!), hz * 1e-5)
        }
    }

    @Test
    fun octaveDoublesFrequency() {
        for (midi in 0..115) {
            val low = NoteMath.frequencyOf(Note(midi))
            val high = NoteMath.frequencyOf(Note(midi + 12))
            assertEquals(2.0, high / low, 1e-12)
        }
    }

    @Test
    fun a4CalibrationScalesEveryNote() {
        for (a4 in doubleArrayOf(400.0, 415.0, 432.0, 440.0, 442.0, 466.0, 480.0)) {
            val ratio = a4 / 440.0
            for (midi in intArrayOf(28, 45, 60, 69, 76, 100)) {
                assertEquals(
                    NoteMath.frequencyOf(Note(midi)) * ratio,
                    NoteMath.frequencyOf(Note(midi), a4),
                    1e-9,
                )
            }
        }
    }

    // ---- frequency -> note ----------------------------------------------------------------

    @Test
    fun everyMidiNoteRoundTripsThroughItsOwnFrequency() {
        for (a4 in doubleArrayOf(415.0, 440.0, 466.0)) {
            for (midi in 0..127) {
                val note = Note(midi)
                val match = NoteMath.nearestNote(NoteMath.frequencyOf(note, a4), a4)
                assertNotNull(match)
                assertEquals(note, match!!.note)
                assertEquals(0.0, match.cents, 1e-9)
                assertEquals(NoteMath.frequencyOf(note, a4), match.targetHz, 1e-9)
            }
        }
    }

    @Test
    fun nearestNoteReportsOctaveAndName() {
        val m = NoteMath.nearestNote(82.41)!!
        assertEquals(NoteName.E, m.note.name)
        assertEquals(2, m.note.octave)
        assertEquals("E2", m.note.toString())

        assertEquals("C4", NoteMath.nearestNote(261.63)!!.note.toString())
        assertEquals("A#3", NoteMath.nearestNote(233.08)!!.note.toString())
        assertEquals("C#5", NoteMath.nearestNote(554.37)!!.note.toString())
    }

    @Test
    fun outOfRangeFrequenciesGiveNoNote() {
        assertNull(NoteMath.nearestNote(0.0))
        assertNull(NoteMath.nearestNote(-5.0))
        assertNull(NoteMath.nearestNote(Double.NaN))
        assertNull(NoteMath.nearestNote(Double.POSITIVE_INFINITY))
        assertNull(NoteMath.nearestNote(1.0)) // far below MIDI 0
        assertNull(NoteMath.nearestNote(100_000.0)) // far above MIDI 127
    }

    // ---- cents ----------------------------------------------------------------------------

    @Test
    fun aSemitoneIsOneHundredCentsAndAnOctaveTwelveHundred() {
        assertEquals(100.0, NoteMath.centsBetween(NoteMath.frequencyOf(Note(61)), NoteMath.frequencyOf(Note(60))), 1e-9)
        assertEquals(1200.0, NoteMath.centsBetween(880.0, 440.0), 1e-9)
        assertEquals(-1200.0, NoteMath.centsBetween(220.0, 440.0), 1e-9)
        assertEquals(0.0, NoteMath.centsBetween(440.0, 440.0), 1e-12)
    }

    @Test
    fun signOfCentsMatchesSharpAndFlat() {
        val sharp = NoteMath.nearestNote(NoteMath.shiftByCents(440.0, +20.0))!!
        assertEquals(69, sharp.note.midi)
        assertEquals(+20.0, sharp.cents, 1e-9)

        val flat = NoteMath.nearestNote(NoteMath.shiftByCents(440.0, -35.0))!!
        assertEquals(69, flat.note.midi)
        assertEquals(-35.0, flat.cents, 1e-9)
    }

    @Test
    fun centsDeviationIsMeasuredAgainstTheCalibratedReference() {
        // 440 Hz played against a 432 Hz reference is ~31.8 cents sharp of A4.
        val m = NoteMath.nearestNote(440.0, 432.0)!!
        assertEquals(69, m.note.midi)
        assertEquals(1200.0 * Math.log(440.0 / 432.0) / Math.log(2.0), m.cents, 1e-9)
        assertTrue(m.cents in 31.0..32.5)
    }

    @Test
    fun shiftByCentsInvertsCentsBetween() {
        for (cents in doubleArrayOf(-49.9, -10.0, -0.5, 0.0, 0.5, 10.0, 49.9)) {
            val shifted = NoteMath.shiftByCents(196.0, cents)
            assertEquals(cents, NoteMath.centsBetween(shifted, 196.0), 1e-9)
        }
    }

    @Test
    fun noteBoundaryRoundsToTheNearerSemitone() {
        val justBelow = NoteMath.nearestNote(NoteMath.shiftByCents(440.0, 49.9))!!
        assertEquals(69, justBelow.note.midi)
        val justAbove = NoteMath.nearestNote(NoteMath.shiftByCents(440.0, 50.1))!!
        assertEquals(70, justAbove.note.midi)
        assertTrue(justAbove.cents < 0)
    }

    // ---- targets (instrument mode) --------------------------------------------------------

    @Test
    fun nearestOfPicksTheClosestStringOnALogScale() {
        val guitar = listOf("E2", "A2", "D3", "G3", "B3", "E4").map { Note.parse(it)!! }
        assertEquals("A2", NoteMath.nearestOf(108.0, guitar)!!.note.toString())
        assertEquals("E2", NoteMath.nearestOf(80.0, guitar)!!.note.toString())
        assertEquals("E4", NoteMath.nearestOf(400.0, guitar)!!.note.toString())
        // 130 Hz sits between A2 (110) and D3 (146.8); in cents it is closer to D3.
        assertEquals("D3", NoteMath.nearestOf(130.0, guitar)!!.note.toString())
    }

    @Test
    fun nearestOfWithNoCandidatesIsNull() {
        assertNull(NoteMath.nearestOf(440.0, emptyList()))
    }

    // ---- Note parsing ---------------------------------------------------------------------

    @Test
    fun parsesScientificPitchNotation() {
        assertEquals(60, Note.parse("C4")!!.midi)
        assertEquals(69, Note.parse("A4")!!.midi)
        assertEquals(40, Note.parse("E2")!!.midi)
        assertEquals(61, Note.parse("C#4")!!.midi)
        assertEquals(61, Note.parse("Db4")!!.midi)
        assertEquals(58, Note.parse("bb3")!!.midi)
        assertEquals(66, Note.parse("F♯4")!!.midi)
        assertEquals(59, Note.parse("Cb4")!!.midi) // enharmonic B3
        assertEquals(60, Note.parse("B#3")!!.midi) // enharmonic C4
        assertEquals(0, Note.parse("C-1")!!.midi)
        assertEquals(127, Note.parse("G9")!!.midi)
        assertEquals(47, Note.parse(" B2 ")!!.midi)
    }

    @Test
    fun rejectsInvalidNotes() {
        for (bad in listOf("", "H4", "C", "4", "C##4", "A10", "G#9", "C-2", "E 2", "A4.5", "Zb3")) {
            assertNull("'$bad' should not parse", Note.parse(bad))
        }
    }

    @Test
    fun toStringParsesBackToTheSameNote() {
        for (midi in 0..127) {
            val n = Note(midi)
            assertEquals(n, Note.parse(n.toString()))
        }
    }

    @Test
    fun all128MidiNotesHaveTheTwelveChromaticNames() {
        val names = (0 until 12).map { Note(60 + it).name.symbol }
        assertEquals(listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"), names)
        assertEquals(4, Note(60).octave)
        assertEquals(-1, Note(0).octave)
        assertTrue(abs(NoteMath.frequencyOf(Note(0)) - 8.1758) < 1e-3)
    }
}
