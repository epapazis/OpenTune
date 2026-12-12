package org.opentune.ui.metronome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opentune.AppContainer
import org.opentune.metronome.BeatAccent
import org.opentune.metronome.MetronomeConfig
import org.opentune.metronome.TapTempo
import org.opentune.metronome.TimeSignature
import org.opentune.settings.AppSettings

data class MetronomeUiState(
    val config: MetronomeConfig = MetronomeConfig(),
    val vibration: Boolean = false,
    val running: Boolean = false,
    /** 0-based beat currently sounding, or -1 when stopped. */
    val currentBeat: Int = -1,
)

class MetronomeViewModel(private val container: AppContainer) : ViewModel() {

    private val currentBeat = MutableStateFlow(-1)
    private val tapTempo = TapTempo()

    val state: StateFlow<MetronomeUiState> = combine(
        container.settings.settings,
        container.metronomePlayer.isRunning,
        currentBeat,
    ) { s, running, beat ->
        MetronomeUiState(s.metronome, s.metronomeVibration, running, if (running) beat else -1)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MetronomeUiState())

    init {
        // Keep the audio engine in step with the saved configuration.
        container.settings.settings
            .onEach { container.metronomePlayer.config = it.metronome }
            .launchIn(viewModelScope)

        // Drive the visual indicator and optional vibration from the audible beats.
        container.metronomePlayer.beats
            .onEach { beat ->
                currentBeat.value = beat.beatInBar
                if (state.value.vibration && beat.accent != BeatAccent.MUTED) {
                    container.haptics.tick(accent = beat.accent == BeatAccent.STRONG)
                }
            }
            .launchIn(viewModelScope)
    }

    fun toggle() {
        if (state.value.running) {
            container.metronomePlayer.stop()
            currentBeat.value = -1
        } else {
            container.metronomePlayer.config = state.value.config
            container.metronomePlayer.start()
        }
    }

    fun setBpm(bpm: Int) = edit { it.copy(metronome = it.metronome.withBpmClamped(bpm)) }

    fun nudgeBpm(delta: Int) = setBpm(state.value.config.bpm + delta)

    fun setSignature(signature: TimeSignature) = edit { it.copy(metronome = it.metronome.withSignature(signature)) }

    fun cycleAccent(index: Int) = edit { it.copy(metronome = it.metronome.withAccentCycled(index)) }

    fun setSound(enabled: Boolean) = edit { it.copy(metronome = it.metronome.copy(soundEnabled = enabled)) }

    fun setVolume(volume: Float) = edit { it.copy(metronome = it.metronome.copy(volume = volume.coerceIn(0f, 1f))) }

    fun setVibration(enabled: Boolean) = edit { it.copy(metronomeVibration = enabled) }

    fun tap() {
        tapTempo.tap(System.nanoTime() / 1_000_000)?.let { setBpm(it) }
    }

    private fun edit(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }
}
