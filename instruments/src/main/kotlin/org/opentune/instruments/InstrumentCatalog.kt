package org.opentune.instruments

import org.opentune.tuner.Note

/** Every built-in tuning preset. Pure data: easy to review, extend, and unit-test. */
object InstrumentCatalog {

    private fun preset(instrument: InstrumentType, key: String, name: String, notes: String) = TuningPreset(
        id = "${instrument.id}_$key",
        instrument = instrument,
        name = name,
        strings = notes.split(' ').filter { it.isNotEmpty() }.map {
            requireNotNull(Note.parse(it)) { "Bad note '$it' in preset ${instrument.id}_$key" }
        },
    )

    val presets: List<TuningPreset> = listOf(
        preset(InstrumentType.CHROMATIC, "all", "Chromatic", ""),

        // Guitar (6-string), low to high.
        preset(InstrumentType.GUITAR, "standard", "Standard (E)", "E2 A2 D3 G3 B3 E4"),
        preset(InstrumentType.GUITAR, "drop_d", "Drop D", "D2 A2 D3 G3 B3 E4"),
        preset(InstrumentType.GUITAR, "drop_c", "Drop C", "C2 G2 C3 F3 A3 D4"),
        preset(InstrumentType.GUITAR, "open_g", "Open G", "D2 G2 D3 G3 B3 D4"),
        preset(InstrumentType.GUITAR, "open_d", "Open D", "D2 A2 D3 F#3 A3 D4"),
        preset(InstrumentType.GUITAR, "open_e", "Open E", "E2 B2 E3 G#3 B3 E4"),
        preset(InstrumentType.GUITAR, "dadgad", "DADGAD", "D2 A2 D3 G3 A3 D4"),
        preset(InstrumentType.GUITAR, "half_step_down", "Half step down", "D#2 G#2 C#3 F#3 A#3 D#4"),
        preset(InstrumentType.GUITAR, "whole_step_down", "Whole step down", "D2 G2 C3 F3 A3 D4"),

        // Bass guitar, low to high.
        preset(InstrumentType.BASS, "standard_4", "4-string standard", "E1 A1 D2 G2"),
        preset(InstrumentType.BASS, "standard_5", "5-string (low B)", "B0 E1 A1 D2 G2"),
        preset(InstrumentType.BASS, "standard_6", "6-string", "B0 E1 A1 D2 G2 C3"),
        preset(InstrumentType.BASS, "drop_d", "Drop D (4-string)", "D1 A1 D2 G2"),
        preset(InstrumentType.BASS, "drop_c", "Drop C (4-string)", "C1 G1 C2 F2"),
        preset(InstrumentType.BASS, "drop_a_5", "Drop A (5-string)", "A0 E1 A1 D2 G2"),

        // Orchestral strings.
        preset(InstrumentType.VIOLIN, "standard", "Standard (G D A E)", "G3 D4 A4 E5"),
        preset(InstrumentType.VIOLA, "standard", "Standard (C G D A)", "C3 G3 D4 A4"),
        preset(InstrumentType.CELLO, "standard", "Standard (C G D A)", "C2 G2 D3 A3"),

        // Ukulele. Standard and baritone are given in string order; standard is reentrant (G4 is
        // higher than C4).
        preset(InstrumentType.UKULELE, "standard", "Standard (GCEA)", "G4 C4 E4 A4"),
        preset(InstrumentType.UKULELE, "low_g", "Low G", "G3 C4 E4 A4"),
        preset(InstrumentType.UKULELE, "baritone", "Baritone (DGBE)", "D3 G3 B3 E4"),

        preset(InstrumentType.MANDOLIN, "standard", "Standard (G D A E)", "G3 D4 A4 E5"),
        // 5-string banjo, open G, in string order (5th string is the short high drone string).
        preset(InstrumentType.BANJO, "open_g", "Open G (5-string)", "G4 D3 G3 B3 D4"),

        // Piano has far too many strings to list; it is tuned note by note in chromatic mode.
        preset(InstrumentType.PIANO, "chromatic", "Chromatic (A0–C8)", ""),
    )

    private val byId: Map<String, TuningPreset> = presets.associateBy { it.id }

    fun byId(id: String): TuningPreset? = byId[id]

    fun forInstrument(type: InstrumentType): List<TuningPreset> = presets.filter { it.instrument == type }

    /** The instrument families that have at least one built-in preset, in display order. */
    val instruments: List<InstrumentType> = InstrumentType.entries.filter { t -> presets.any { it.instrument == t } }

    val DEFAULT: TuningPreset = presets.first()

    /** Standard guitar tuning, the most common starting point. */
    val STANDARD_GUITAR: TuningPreset = byId("guitar_standard")!!
}
