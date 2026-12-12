package org.opentune.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opentune.metronome.BeatAccent
import org.opentune.metronome.MetronomeConfig
import org.opentune.metronome.TimeSignature
import org.opentune.tuner.Note
import org.opentune.tuner.StabilizerConfig

class AppSettingsTest {

    @Test
    fun defaultsMatchTheSpecification() {
        val s = AppSettings()
        assertEquals(440.0, s.a4Hz, 0.0)
        assertEquals("chromatic_all", s.presetId)
        assertEquals(ThemeMode.SYSTEM, s.themeMode)
        assertTrue("history is opt-out, off-device storage does not exist", s.historyEnabled)
        assertEquals(5.0, s.toleranceCents, 0.0)
        assertEquals(100, s.metronome.bpm)
    }

    @Test
    fun defaultsProduceAValidTunerConfig() {
        val cfg = AppSettings().toTunerConfig()
        assertEquals(440.0, cfg.a4Hz, 0.0)
        assertEquals(StabilizerConfig.NORMAL, cfg.stabilizer)
        assertTrue(cfg.targets.isEmpty())
    }

    @Test
    fun settingsFlowThroughToTheTunerConfig() {
        val strings = listOf(Note.parse("E2")!!, Note.parse("A2")!!)
        val cfg = AppSettings(
            a4Hz = 432.0,
            sensitivity = 0.9,
            toleranceCents = 12.0,
            stabilization = StabilizationLevel.STRONG,
            noiseFilter = false,
        ).toTunerConfig(strings)
        assertEquals(432.0, cfg.a4Hz, 0.0)
        assertEquals(0.9, cfg.sensitivity, 0.0)
        assertEquals(12.0, cfg.toleranceCents, 0.0)
        assertEquals(StabilizerConfig.STRONG, cfg.stabilizer)
        assertEquals(false, cfg.noiseFilter)
        assertEquals(strings, cfg.targets)
    }

    @Test
    fun everyStabilizationLevelIsDistinct() {
        assertEquals(StabilizationLevel.entries.size, StabilizationLevel.entries.map { it.config }.toSet().size)
    }

    @Test
    fun sanitizingClampsOutOfRangeValues() {
        val s = AppSettings(
            a4Hz = 1000.0,
            sensitivity = -3.0,
            toleranceCents = 99.0,
            toneMidi = 500,
            toneVolume = 7f,
        ).sanitized()
        assertEquals(480.0, s.a4Hz, 0.0)
        assertEquals(0.0, s.sensitivity, 0.0)
        assertEquals(25.0, s.toleranceCents, 0.0)
        assertEquals(AppSettings.TONE_MAX_MIDI, s.toneMidi)
        assertEquals(1f, s.toneVolume, 0f)

        val low = AppSettings(a4Hz = 100.0, toleranceCents = 0.0, toneMidi = -4).sanitized()
        assertEquals(400.0, low.a4Hz, 0.0)
        assertEquals(1.0, low.toleranceCents, 0.0)
        assertEquals(AppSettings.TONE_MIN_MIDI, low.toneMidi)
    }

    @Test
    fun sanitizingReplacesNaNAndInfinity() {
        val s = AppSettings(a4Hz = Double.NaN, sensitivity = Double.POSITIVE_INFINITY, toleranceCents = Double.NaN, toneVolume = Float.NaN).sanitized()
        assertEquals(440.0, s.a4Hz, 0.0)
        assertEquals(0.5, s.sensitivity, 0.0)
        assertEquals(5.0, s.toleranceCents, 0.0)
        assertEquals(0.7f, s.toneVolume, 0f)
        s.toTunerConfig() // must not throw
    }

    @Test
    fun sanitizedSettingsAlwaysBuildAValidTunerConfig() {
        for (a4 in doubleArrayOf(-1.0, 0.0, 399.9, 480.1, 1e9, Double.NaN)) {
            AppSettings(a4Hz = a4).sanitized().toTunerConfig()
        }
    }

    @Test
    fun sanitizingCleansTheRecentList() {
        val s = AppSettings(presetId = "  ", recentPresetIds = listOf("a", "", "b", "a", "c", "d", "e", "f", "g")).sanitized()
        assertEquals("chromatic_all", s.presetId)
        assertEquals(listOf("a", "b", "c", "d", "e"), s.recentPresetIds)
    }

    @Test
    fun a4PresetsAreAllInsideTheAllowedRange() {
        for ((name, hz) in AppSettings.A4_PRESETS) assertTrue("$name = $hz", hz in 400.0..480.0)
        assertEquals(440.0, AppSettings.A4_PRESETS.first().second, 0.0)
    }

    // ---- recent list ------------------------------------------------------------------------

    @Test
    fun recentPresetsMoveToTheFrontWithoutDuplicates() {
        var recent = emptyList<String>()
        for (id in listOf("a", "b", "c", "a", "d", "e", "f")) recent = RecentPresets.push(recent, id)
        assertEquals(listOf("f", "e", "d", "a", "c"), recent)
        assertEquals(listOf("c", "f", "e", "d", "a"), RecentPresets.push(recent, "c"))
    }

    // ---- codec ------------------------------------------------------------------------------

    @Test
    fun idListsRoundTrip() {
        val ids = listOf("guitar_standard", "custom_12", "bass_drop_d")
        assertEquals(ids, SettingsCodec.decodeIds(SettingsCodec.encodeIds(ids)))
        assertEquals(emptyList<String>(), SettingsCodec.decodeIds(null))
        assertEquals(emptyList<String>(), SettingsCodec.decodeIds(""))
        assertEquals(listOf("a", "b"), SettingsCodec.decodeIds(" a , ,b,"))
    }

    @Test
    fun accentsRoundTrip() {
        val accents = listOf(BeatAccent.STRONG, BeatAccent.MUTED, BeatAccent.MEDIUM)
        assertEquals(accents, SettingsCodec.decodeAccents(SettingsCodec.encodeAccents(accents), TimeSignature.THREE_FOUR))
    }

    @Test
    fun badStoredAccentsFallBackToTheDefaultPattern() {
        val sig = TimeSignature.FOUR_FOUR
        assertEquals(sig.defaultAccents(), SettingsCodec.decodeAccents(null, sig))
        assertEquals(sig.defaultAccents(), SettingsCodec.decodeAccents("STRONG,WEAK", sig)) // wrong count
        assertEquals(sig.defaultAccents(), SettingsCodec.decodeAccents("STRONG,WEAK,LOUD,WEAK", sig)) // unknown name
    }

    @Test
    fun metronomeRestoreNeverThrows() {
        val m = SettingsCodec.metronome(bpm = 9999, beats = 0, unit = 3, accents = "garbage", sound = true, volume = Float.NaN)
        assertEquals(MetronomeConfig.MAX_BPM, m.bpm)
        assertEquals(TimeSignature.FOUR_FOUR, m.signature)
        assertEquals(4, m.accents.size)
        assertEquals(0.8f, m.volume, 0f)

        val low = SettingsCodec.metronome(bpm = -5, beats = 6, unit = 8, accents = null, sound = false, volume = 0.3f)
        assertEquals(MetronomeConfig.MIN_BPM, low.bpm)
        assertEquals(TimeSignature.SIX_EIGHT, low.signature)
        assertEquals(TimeSignature.SIX_EIGHT.defaultAccents(), low.accents)
        assertEquals(false, low.soundEnabled)
    }
}
