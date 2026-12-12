package org.opentune.settings

import org.opentune.instruments.InstrumentCatalog
import org.opentune.metronome.BeatAccent
import org.opentune.metronome.MetronomeConfig
import org.opentune.metronome.TimeSignature
import org.opentune.tuner.Note
import org.opentune.tuner.NoteMath
import org.opentune.tuner.StabilizerConfig
import org.opentune.tuner.TunerConfig
import org.opentune.tuner.TuningStatus

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** How strongly the displayed reading is smoothed; maps to [StabilizerConfig]. */
enum class StabilizationLevel(val config: StabilizerConfig) {
    OFF(StabilizerConfig.OFF),
    LIGHT(StabilizerConfig.LIGHT),
    NORMAL(StabilizerConfig.NORMAL),
    STRONG(StabilizerConfig.STRONG),
}

/**
 * Every user preference. Persisted by the data layer; this class holds no Android types so its rules
 * can be unit-tested on the JVM.
 *
 * Values read back from storage go through [sanitized], so a corrupt or out-of-range value can
 * never crash the tuner: it falls back to something valid instead.
 */
data class AppSettings(
    // Tuner
    val a4Hz: Double = NoteMath.DEFAULT_A4_HZ,
    val sensitivity: Double = TunerConfig.DEFAULT_SENSITIVITY,
    val toleranceCents: Double = TuningStatus.DEFAULT_TOLERANCE_CENTS,
    val stabilization: StabilizationLevel = StabilizationLevel.NORMAL,
    val noiseFilter: Boolean = true,
    val hapticOnInTune: Boolean = false,
    val historyEnabled: Boolean = true,
    val presetId: String = InstrumentCatalog.DEFAULT.id,
    val recentPresetIds: List<String> = emptyList(),

    // Appearance
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keepScreenOn: Boolean = true,

    // Reference tone
    val toneMidi: Int = 69,
    val toneVolume: Float = 0.7f,

    // Metronome
    val metronome: MetronomeConfig = MetronomeConfig(),
    val metronomeVibration: Boolean = false,
) {

    /** Detection settings for the tuner, aimed at [targets] (empty = chromatic). */
    fun toTunerConfig(targets: List<Note> = emptyList()): TunerConfig = TunerConfig(
        a4Hz = a4Hz,
        sensitivity = sensitivity,
        toleranceCents = toleranceCents,
        stabilizer = stabilization.config,
        noiseFilter = noiseFilter,
        targets = targets,
    )

    /** Clamps every field into its valid range; never throws. */
    fun sanitized(): AppSettings = copy(
        a4Hz = if (a4Hz.isFinite()) a4Hz.coerceIn(NoteMath.MIN_A4_HZ, NoteMath.MAX_A4_HZ) else NoteMath.DEFAULT_A4_HZ,
        sensitivity = if (sensitivity.isFinite()) sensitivity.coerceIn(0.0, 1.0) else TunerConfig.DEFAULT_SENSITIVITY,
        toleranceCents = if (toleranceCents.isFinite()) {
            toleranceCents.coerceIn(TuningStatus.MIN_TOLERANCE_CENTS, TuningStatus.MAX_TOLERANCE_CENTS)
        } else {
            TuningStatus.DEFAULT_TOLERANCE_CENTS
        },
        presetId = presetId.ifBlank { InstrumentCatalog.DEFAULT.id },
        recentPresetIds = recentPresetIds.filter { it.isNotBlank() }.distinct().take(RecentPresets.MAX),
        toneMidi = toneMidi.coerceIn(TONE_MIN_MIDI, TONE_MAX_MIDI),
        toneVolume = if (toneVolume.isFinite()) toneVolume.coerceIn(0f, 1f) else 0.7f,
    )

    companion object {
        /** C1 .. B7: the useful range of a reference tone on phone speakers and headphones. */
        const val TONE_MIN_MIDI = 24
        const val TONE_MAX_MIDI = 107

        /** Common concert-pitch presets offered next to the manual control. */
        val A4_PRESETS: List<Pair<String, Double>> = listOf(
            "Standard" to 440.0,
            "Orchestral" to 442.0,
            "Verdi / \"scientific\"" to 432.0,
            "Classical" to 430.0,
            "Baroque" to 415.0,
            "Renaissance" to 466.0,
        )
    }
}

/** Most-recently-used list helper. */
object RecentPresets {
    const val MAX = 5

    /** Moves [id] to the front, dropping duplicates and anything beyond [MAX]. */
    fun push(current: List<String>, id: String): List<String> =
        (listOf(id) + current.filter { it != id }).take(MAX)
}

/** Encodings used by the persistence layer, kept here so they are tested. */
object SettingsCodec {
    private const val SEPARATOR = ","

    fun encodeIds(ids: List<String>): String = ids.joinToString(SEPARATOR)

    fun decodeIds(text: String?): List<String> =
        text.orEmpty().split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }

    fun encodeAccents(accents: List<BeatAccent>): String = accents.joinToString(SEPARATOR) { it.name }

    /** Falls back to the signature's default pattern if the stored pattern does not fit. */
    fun decodeAccents(text: String?, signature: TimeSignature): List<BeatAccent> {
        val parsed = decodeIds(text).map { name -> BeatAccent.entries.firstOrNull { it.name == name } }
        return if (parsed.size == signature.beats && parsed.none { it == null }) {
            parsed.filterNotNull()
        } else {
            signature.defaultAccents()
        }
    }

    /** Builds a valid metronome config from possibly-bad stored values. */
    fun metronome(
        bpm: Int,
        beats: Int,
        unit: Int,
        accents: String?,
        sound: Boolean,
        volume: Float,
    ): MetronomeConfig {
        val signature = runCatching { TimeSignature(beats, unit) }.getOrDefault(TimeSignature.FOUR_FOUR)
        return MetronomeConfig(
            bpm = bpm.coerceIn(MetronomeConfig.MIN_BPM, MetronomeConfig.MAX_BPM),
            signature = signature,
            accents = decodeAccents(accents, signature),
            soundEnabled = sound,
            volume = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0.8f,
        )
    }
}
