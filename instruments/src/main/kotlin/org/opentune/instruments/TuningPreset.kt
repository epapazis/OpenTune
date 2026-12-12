package org.opentune.instruments

import org.opentune.tuner.Note

/** Instrument families shown on the instrument-selection screen. */
enum class InstrumentType(val id: String, val displayName: String, val supportsCustom: Boolean) {
    CHROMATIC("chromatic", "Chromatic", false),
    GUITAR("guitar", "Guitar", true),
    BASS("bass", "Bass guitar", true),
    VIOLIN("violin", "Violin", false),
    VIOLA("viola", "Viola", false),
    CELLO("cello", "Cello", false),
    UKULELE("ukulele", "Ukulele", true),
    MANDOLIN("mandolin", "Mandolin", false),
    BANJO("banjo", "Banjo", false),
    PIANO("piano", "Piano", false);

    companion object {
        fun fromId(id: String): InstrumentType? = entries.firstOrNull { it.id == id }
    }
}

/**
 * A named set of target notes for one instrument.
 *
 * @property strings Target notes in string order (the order printed in the tuning name, usually
 *   lowest string first; reentrant tunings such as standard ukulele are *not* sorted by pitch).
 *   Empty means chromatic: any note is a valid target.
 * @property builtIn False for tunings the user created.
 */
data class TuningPreset(
    val id: String,
    val instrument: InstrumentType,
    val name: String,
    val strings: List<Note>,
    val builtIn: Boolean = true,
) {
    val isChromatic: Boolean get() = strings.isEmpty()

    /** "E2 A2 D3 G3 B3 E4", or "All notes" for chromatic presets. */
    val summary: String get() = if (strings.isEmpty()) "All notes" else TuningParser.format(strings)
}
