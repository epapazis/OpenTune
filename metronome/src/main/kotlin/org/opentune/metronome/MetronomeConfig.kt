package org.opentune.metronome

/** How strongly a beat is accented. [MUTED] beats keep their place in the bar but make no sound. */
enum class BeatAccent {
    STRONG, MEDIUM, WEAK, MUTED;

    /** Next accent when the user taps a beat dot: strong → medium → weak → muted → strong. */
    fun next(): BeatAccent = entries[(ordinal + 1) % entries.size]
}

/**
 * A time signature. The tempo (BPM) counts the note value in [unit], so in 6/8 at 120 BPM there are
 * 120 eighth-note clicks per minute and a bar lasts three seconds.
 */
data class TimeSignature(val beats: Int, val unit: Int) {
    init {
        require(beats in 1..MAX_BEATS) { "beats must be in 1..$MAX_BEATS, was $beats" }
        require(unit in VALID_UNITS) { "unit must be one of $VALID_UNITS, was $unit" }
    }

    /** True for 6/8, 9/8, 12/8-style meters whose beats group in threes. */
    val isCompound: Boolean get() = unit == 8 && beats >= 6 && beats % 3 == 0

    /** First beat strong; in compound meters every third beat is medium; the rest weak. */
    fun defaultAccents(): List<BeatAccent> = List(beats) { i ->
        when {
            i == 0 -> BeatAccent.STRONG
            isCompound && i % 3 == 0 -> BeatAccent.MEDIUM
            else -> BeatAccent.WEAK
        }
    }

    override fun toString() = "$beats/$unit"

    companion object {
        const val MAX_BEATS = 16
        private val VALID_UNITS = setOf(2, 4, 8, 16)

        val TWO_TWO = TimeSignature(2, 2)
        val TWO_FOUR = TimeSignature(2, 4)
        val THREE_FOUR = TimeSignature(3, 4)
        val FOUR_FOUR = TimeSignature(4, 4)
        val FIVE_FOUR = TimeSignature(5, 4)
        val THREE_EIGHT = TimeSignature(3, 8)
        val SIX_EIGHT = TimeSignature(6, 8)
        val SEVEN_EIGHT = TimeSignature(7, 8)
        val NINE_EIGHT = TimeSignature(9, 8)
        val TWELVE_EIGHT = TimeSignature(12, 8)

        val PRESETS = listOf(
            TWO_FOUR, THREE_FOUR, FOUR_FOUR, FIVE_FOUR, TWO_TWO,
            THREE_EIGHT, SIX_EIGHT, SEVEN_EIGHT, NINE_EIGHT, TWELVE_EIGHT,
        )
    }
}

/**
 * @property bpm Clicks per minute, 30..300.
 * @property accents One accent per beat of [signature].
 * @property soundEnabled When false the metronome still reports beats (for the visual indicator and
 *   vibration) but produces silence.
 * @property volume 0..1 output gain.
 */
data class MetronomeConfig(
    val bpm: Int = DEFAULT_BPM,
    val signature: TimeSignature = TimeSignature.FOUR_FOUR,
    val accents: List<BeatAccent> = signature.defaultAccents(),
    val soundEnabled: Boolean = true,
    val volume: Float = 0.8f,
) {
    init {
        require(bpm in MIN_BPM..MAX_BPM) { "bpm must be in $MIN_BPM..$MAX_BPM, was $bpm" }
        require(accents.size == signature.beats) {
            "need ${signature.beats} accents for $signature, got ${accents.size}"
        }
        require(volume in 0f..1f) { "volume must be in 0..1, was $volume" }
    }

    /** Switches time signature and resets the accent pattern to that signature's default. */
    fun withSignature(newSignature: TimeSignature): MetronomeConfig =
        copy(signature = newSignature, accents = newSignature.defaultAccents())

    /** Cycles the accent of beat [index] (0-based). */
    fun withAccentCycled(index: Int): MetronomeConfig =
        copy(accents = accents.mapIndexed { i, a -> if (i == index) a.next() else a })

    fun withBpmClamped(value: Int): MetronomeConfig = copy(bpm = value.coerceIn(MIN_BPM, MAX_BPM))

    companion object {
        const val MIN_BPM = 30
        const val MAX_BPM = 300
        const val DEFAULT_BPM = 100
    }
}
