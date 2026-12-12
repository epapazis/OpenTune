package org.opentune.tuner

/** The 12 pitch classes of the chromatic scale, named with sharps. */
enum class NoteName(val symbol: String) {
    C("C"), CS("C#"), D("D"), DS("D#"), E("E"), F("F"),
    FS("F#"), G("G"), GS("G#"), A("A"), AS("A#"), B("B");

    val isAccidental: Boolean get() = symbol.length > 1
}

/**
 * A note of the equal-tempered scale, identified by its MIDI number
 * (60 = C4 "middle C", 69 = A4).
 */
@JvmInline
value class Note(val midi: Int) : Comparable<Note> {

    init {
        require(midi in MIN_MIDI..MAX_MIDI) { "MIDI note $midi is outside $MIN_MIDI..$MAX_MIDI" }
    }

    val name: NoteName get() = NoteName.entries[midi % 12]

    /** Scientific pitch notation octave: C4 is middle C, so MIDI 12 is C0. */
    val octave: Int get() = midi / 12 - 1

    override fun compareTo(other: Note): Int = midi.compareTo(other.midi)

    /** "A4", "C#3". */
    override fun toString(): String = "${name.symbol}$octave"

    companion object {
        const val MIN_MIDI = 0
        const val MAX_MIDI = 127

        fun of(name: NoteName, octave: Int): Note = Note((octave + 1) * 12 + name.ordinal)

        fun fromMidiOrNull(midi: Int): Note? = if (midi in MIN_MIDI..MAX_MIDI) Note(midi) else null

        private val PATTERN = Regex("^([A-Ga-g])([#♯b♭]?)(-?\\d{1,2})$")
        private val SEMITONES = intArrayOf(9, 11, 0, 2, 4, 5, 7) // A B C D E F G

        /**
         * Parses scientific pitch notation such as `E2`, `C#4`, `Db3`, `bb1`, `F♯3`.
         * Enharmonic spellings (`Cb4`, `B#3`) are accepted. Returns null for anything that is not
         * a valid note in the MIDI range.
         */
        fun parse(text: String): Note? {
            val m = PATTERN.matchEntire(text.trim()) ?: return null
            val letter = m.groupValues[1].uppercase()[0]
            val accidental = when (m.groupValues[2]) {
                "#", "♯" -> 1
                "b", "♭" -> -1
                else -> 0
            }
            val octave = m.groupValues[3].toIntOrNull() ?: return null
            val midi = (octave + 1) * 12 + SEMITONES[letter - 'A'] + accidental
            return fromMidiOrNull(midi)
        }
    }
}
