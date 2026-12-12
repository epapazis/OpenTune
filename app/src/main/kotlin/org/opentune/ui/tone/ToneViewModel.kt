package org.opentune.ui.tone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opentune.AppContainer
import org.opentune.settings.AppSettings
import org.opentune.tuner.Note
import org.opentune.tuner.NoteMath

data class ToneUiState(
    val note: Note = Note(69),
    val a4Hz: Double = NoteMath.DEFAULT_A4_HZ,
    val volume: Float = 0.7f,
    val playing: Boolean = false,
) {
    val frequencyHz: Double get() = NoteMath.frequencyOf(note, a4Hz)
}

class ToneViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<ToneUiState> = combine(
        container.settings.settings,
        container.tonePlayer.isPlaying,
    ) { s, playing ->
        ToneUiState(Note(s.toneMidi), s.a4Hz, s.toneVolume, playing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ToneUiState())

    fun togglePlay() {
        val s = state.value
        if (s.playing) container.tonePlayer.stop() else container.tonePlayer.start(s.frequencyHz, s.volume)
    }

    fun setNote(midi: Int) {
        val clamped = midi.coerceIn(AppSettings.TONE_MIN_MIDI, AppSettings.TONE_MAX_MIDI)
        edit { it.copy(toneMidi = clamped) }
        container.tonePlayer.setFrequency(NoteMath.frequencyOf(Note(clamped), state.value.a4Hz))
    }

    fun setVolume(volume: Float) {
        container.tonePlayer.setVolume(volume)
        edit { it.copy(toneVolume = volume) }
    }

    fun setA4(hz: Double) {
        val clamped = hz.coerceIn(NoteMath.MIN_A4_HZ, NoteMath.MAX_A4_HZ)
        edit { it.copy(a4Hz = clamped) }
        container.tonePlayer.setFrequency(NoteMath.frequencyOf(state.value.note, clamped))
    }

    private fun edit(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }
}
