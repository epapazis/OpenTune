package org.opentune.ui.tuner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opentune.AppContainer
import org.opentune.audio.MicrophoneException
import org.opentune.audio.MicrophoneTuner
import org.opentune.instruments.InstrumentCatalog
import org.opentune.instruments.TuningPreset
import org.opentune.settings.AppSettings
import org.opentune.settings.RecentPresets
import org.opentune.tuner.Note
import org.opentune.tuner.NoteMath
import org.opentune.tuner.TunerConfig
import org.opentune.tuner.TunerFrame
import org.opentune.tuner.TunerReading
import org.opentune.tuner.TuningStatus

data class TunerUiState(
    val listening: Boolean = false,
    /** Microphone loudness 0..1 for the activity indicator. */
    val level: Float = 0f,
    val reading: TunerReading? = null,
    /** A user-readable problem (permission denied, microphone busy), or null. */
    val error: String? = null,
    val permissionDenied: Boolean = false,
    val preset: TuningPreset = InstrumentCatalog.DEFAULT,
    /** Notes of the current preset that reached "in tune" during this session. */
    val tunedNotes: Set<Note> = emptySet(),
    val recents: List<TuningPreset> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

class TunerViewModel(private val container: AppContainer, app: Application) : AndroidViewModel(app) {

    private data class Session(
        val listening: Boolean = false,
        val level: Float = 0f,
        val reading: TunerReading? = null,
        val error: String? = null,
        val permissionDenied: Boolean = false,
        val tuned: Set<Note> = emptySet(),
    )

    private val session = MutableStateFlow(Session())

    /** What the microphone thread reads each block; updated whenever settings or the preset change. */
    @Volatile
    private var tunerConfig: TunerConfig = AppSettings().toTunerConfig()

    private val microphone = MicrophoneTuner(app) { tunerConfig }

    val state: StateFlow<TunerUiState> = combine(
        session,
        container.settings.settings,
        container.tunings.allPresets,
    ) { s, settings, presets ->
        val byId = presets.associateBy { it.id }
        val preset = byId[settings.presetId] ?: InstrumentCatalog.DEFAULT
        tunerConfig = settings.toTunerConfig(preset.strings)
        TunerUiState(
            listening = s.listening,
            level = s.level,
            reading = s.reading,
            error = s.error,
            permissionDenied = s.permissionDenied,
            preset = preset,
            tunedNotes = s.tuned,
            recents = settings.recentPresetIds.mapNotNull { byId[it] },
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TunerUiState())

    private var listenJob: Job? = null
    private var sessionStartedAt = 0L
    private var inTuneFrames = 0

    /** Starts the microphone. Call only after the user tapped Start and permission is granted. */
    fun startListening() {
        if (listenJob?.isActive == true) return
        session.value = Session(listening = true)
        sessionStartedAt = System.currentTimeMillis()
        inTuneFrames = 0
        listenJob = viewModelScope.launch {
            try {
                microphone.frames().conflate().collect { onFrame(it) }
            } catch (e: MicrophoneException) {
                session.update { it.copy(error = e.message) }
            } finally {
                finishSession()
            }
        }
    }

    /** Stops listening and releases the microphone. Safe to call at any time. */
    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            session.update { it.copy(permissionDenied = false, error = null) }
            startListening()
        } else {
            session.update { it.copy(permissionDenied = true) }
        }
    }

    fun selectPreset(id: String) {
        viewModelScope.launch {
            container.settings.update { it.copy(presetId = id, recentPresetIds = RecentPresets.push(it.recentPresetIds, id)) }
        }
        session.update { it.copy(tuned = emptySet(), reading = null) }
    }

    /** Plays [note] for a couple of seconds so the user can tune by ear against the string. */
    fun playReference(note: Note) {
        val settings = state.value.settings
        container.tonePlayer.start(NoteMath.frequencyOf(note, settings.a4Hz), settings.toneVolume)
        viewModelScope.launch {
            delay(REFERENCE_TONE_MS)
            container.tonePlayer.stop()
        }
    }

    private fun onFrame(frame: TunerFrame) {
        val reading = frame.reading
        val settings = state.value.settings

        if (reading != null && reading.status == TuningStatus.IN_TUNE) {
            inTuneFrames++
            if (inTuneFrames == IN_TUNE_FRAMES_TO_CONFIRM) {
                if (settings.hapticOnInTune) container.haptics.inTune()
                session.update { it.copy(tuned = it.tuned + reading.note) }
            }
        } else {
            inTuneFrames = 0
        }
        session.update { it.copy(level = frame.level, reading = reading) }
    }

    private suspend fun finishSession() {
        val ended = session.value
        session.value = Session(permissionDenied = ended.permissionDenied, error = ended.error)

        val settings = state.value.settings
        val seconds = ((System.currentTimeMillis() - sessionStartedAt) / 1000).toInt()
        if (!settings.historyEnabled || ended.tuned.isEmpty() || seconds < MIN_HISTORY_SECONDS) return

        // The session was most likely cancelled; make sure the entry still gets written.
        withContext(NonCancellable) {
            container.tunings.recordHistory(
                startedAtMillis = sessionStartedAt,
                preset = state.value.preset,
                tunedNotes = ended.tuned.sortedBy { it.midi },
                durationSeconds = seconds,
            )
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }

    private companion object {
        /** About a quarter of a second at ~21 results per second. */
        const val IN_TUNE_FRAMES_TO_CONFIRM = 5
        const val MIN_HISTORY_SECONDS = 3
        const val REFERENCE_TONE_MS = 2_500L
    }
}
