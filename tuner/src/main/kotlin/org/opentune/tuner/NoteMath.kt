package org.opentune.tuner

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

/** The note a frequency is closest to, and how far off it is. */
data class NoteMatch(
    val note: Note,
    /** Frequency of [note] under the A4 reference that was used. */
    val targetHz: Double,
    /** Signed deviation from [targetHz] in cents; negative = flat, positive = sharp. */
    val cents: Double,
)

/** Frequency / note / cents conversions for 12-tone equal temperament. */
object NoteMath {
    const val DEFAULT_A4_HZ = 440.0
    const val MIN_A4_HZ = 400.0
    const val MAX_A4_HZ = 480.0
    const val CENTS_PER_OCTAVE = 1200.0

    private const val A4_MIDI = 69
    private val LN2 = ln(2.0)

    fun isValidA4(hz: Double): Boolean = hz in MIN_A4_HZ..MAX_A4_HZ

    /** Frequency of a (possibly fractional) MIDI note number. */
    fun midiToFrequency(midi: Double, a4Hz: Double = DEFAULT_A4_HZ): Double =
        a4Hz * 2.0.pow((midi - A4_MIDI) / 12.0)

    fun frequencyOf(note: Note, a4Hz: Double = DEFAULT_A4_HZ): Double =
        midiToFrequency(note.midi.toDouble(), a4Hz)

    /** Fractional MIDI note number of [frequencyHz]; 69.0 is exactly [a4Hz]. */
    fun frequencyToExactMidi(frequencyHz: Double, a4Hz: Double = DEFAULT_A4_HZ): Double {
        require(frequencyHz > 0) { "frequency must be positive, was $frequencyHz" }
        return A4_MIDI + 12.0 * ln(frequencyHz / a4Hz) / LN2
    }

    /** Signed distance of [frequencyHz] above [referenceHz] in cents (1200 per octave). */
    fun centsBetween(frequencyHz: Double, referenceHz: Double): Double {
        require(frequencyHz > 0 && referenceHz > 0) { "frequencies must be positive" }
        return CENTS_PER_OCTAVE * ln(frequencyHz / referenceHz) / LN2
    }

    /** Applies a cents offset to a frequency. */
    fun shiftByCents(frequencyHz: Double, cents: Double): Double =
        frequencyHz * 2.0.pow(cents / CENTS_PER_OCTAVE)

    /**
     * The chromatic note nearest to [frequencyHz], or null if that note would fall outside the
     * MIDI range 0..127.
     */
    fun nearestNote(frequencyHz: Double, a4Hz: Double = DEFAULT_A4_HZ): NoteMatch? {
        if (frequencyHz <= 0.0 || frequencyHz.isNaN() || frequencyHz.isInfinite()) return null
        val exact = frequencyToExactMidi(frequencyHz, a4Hz)
        val rounded = floor(exact + 0.5).toInt()
        val note = Note.fromMidiOrNull(rounded) ?: return null
        return NoteMatch(note, frequencyOf(note, a4Hz), (exact - rounded) * 100.0)
    }

    /**
     * Which of [candidates] is closest to [frequencyHz] (by cents, i.e. on a log scale).
     * Used by instrument tuning modes, where only the open strings are valid targets.
     */
    fun nearestOf(frequencyHz: Double, candidates: List<Note>, a4Hz: Double = DEFAULT_A4_HZ): NoteMatch? {
        if (candidates.isEmpty() || frequencyHz <= 0.0 || frequencyHz.isNaN() || frequencyHz.isInfinite()) return null
        var best: Note? = null
        var bestCents = 0.0
        for (c in candidates) {
            val cents = centsBetween(frequencyHz, frequencyOf(c, a4Hz))
            if (best == null || abs(cents) < abs(bestCents)) {
                best = c
                bestCents = cents
            }
        }
        return NoteMatch(best!!, frequencyOf(best, a4Hz), bestCents)
    }
}
