package org.opentune.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.opentune.settings.AppSettings
import org.opentune.settings.SettingsCodec
import java.io.IOException

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Preferences, stored with Jetpack DataStore in the app's private storage.
 * Every read is sanitised, so a damaged file can only ever produce valid settings.
 */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .distinctUntilChanged()

    /** Atomically applies [transform] to the current settings and saves the (sanitised) result. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings()).sanitized()) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            a4Hz = this[A4_HZ] ?: d.a4Hz,
            sensitivity = this[SENSITIVITY] ?: d.sensitivity,
            toleranceCents = this[TOLERANCE] ?: d.toleranceCents,
            stabilization = enumOrDefault(this[STABILIZATION], d.stabilization),
            noiseFilter = this[NOISE_FILTER] ?: d.noiseFilter,
            hapticOnInTune = this[HAPTIC_IN_TUNE] ?: d.hapticOnInTune,
            historyEnabled = this[HISTORY_ENABLED] ?: d.historyEnabled,
            presetId = this[PRESET_ID] ?: d.presetId,
            recentPresetIds = SettingsCodec.decodeIds(this[RECENT_PRESETS]),
            themeMode = enumOrDefault(this[THEME], d.themeMode),
            keepScreenOn = this[KEEP_SCREEN_ON] ?: d.keepScreenOn,
            toneMidi = this[TONE_MIDI] ?: d.toneMidi,
            toneVolume = this[TONE_VOLUME] ?: d.toneVolume,
            metronome = SettingsCodec.metronome(
                bpm = this[MET_BPM] ?: d.metronome.bpm,
                beats = this[MET_BEATS] ?: d.metronome.signature.beats,
                unit = this[MET_UNIT] ?: d.metronome.signature.unit,
                accents = this[MET_ACCENTS],
                sound = this[MET_SOUND] ?: d.metronome.soundEnabled,
                volume = this[MET_VOLUME] ?: d.metronome.volume,
            ),
            metronomeVibration = this[MET_VIBRATION] ?: d.metronomeVibration,
        ).sanitized()
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: AppSettings) {
        this[A4_HZ] = s.a4Hz
        this[SENSITIVITY] = s.sensitivity
        this[TOLERANCE] = s.toleranceCents
        this[STABILIZATION] = s.stabilization.name
        this[NOISE_FILTER] = s.noiseFilter
        this[HAPTIC_IN_TUNE] = s.hapticOnInTune
        this[HISTORY_ENABLED] = s.historyEnabled
        this[PRESET_ID] = s.presetId
        this[RECENT_PRESETS] = SettingsCodec.encodeIds(s.recentPresetIds)
        this[THEME] = s.themeMode.name
        this[KEEP_SCREEN_ON] = s.keepScreenOn
        this[TONE_MIDI] = s.toneMidi
        this[TONE_VOLUME] = s.toneVolume
        this[MET_BPM] = s.metronome.bpm
        this[MET_BEATS] = s.metronome.signature.beats
        this[MET_UNIT] = s.metronome.signature.unit
        this[MET_ACCENTS] = SettingsCodec.encodeAccents(s.metronome.accents)
        this[MET_SOUND] = s.metronome.soundEnabled
        this[MET_VOLUME] = s.metronome.volume
        this[MET_VIBRATION] = s.metronomeVibration
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private companion object {
        val A4_HZ = doublePreferencesKey("a4_hz")
        val SENSITIVITY = doublePreferencesKey("sensitivity")
        val TOLERANCE = doublePreferencesKey("tolerance_cents")
        val STABILIZATION = stringPreferencesKey("stabilization")
        val NOISE_FILTER = booleanPreferencesKey("noise_filter")
        val HAPTIC_IN_TUNE = booleanPreferencesKey("haptic_in_tune")
        val HISTORY_ENABLED = booleanPreferencesKey("history_enabled")
        val PRESET_ID = stringPreferencesKey("preset_id")
        val RECENT_PRESETS = stringPreferencesKey("recent_presets")
        val THEME = stringPreferencesKey("theme")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val TONE_MIDI = intPreferencesKey("tone_midi")
        val TONE_VOLUME = floatPreferencesKey("tone_volume")
        val MET_BPM = intPreferencesKey("metronome_bpm")
        val MET_BEATS = intPreferencesKey("metronome_beats")
        val MET_UNIT = intPreferencesKey("metronome_unit")
        val MET_ACCENTS = stringPreferencesKey("metronome_accents")
        val MET_SOUND = booleanPreferencesKey("metronome_sound")
        val MET_VOLUME = floatPreferencesKey("metronome_volume")
        val MET_VIBRATION = booleanPreferencesKey("metronome_vibration")
    }
}
