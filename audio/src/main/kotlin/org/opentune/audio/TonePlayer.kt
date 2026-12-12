package org.opentune.audio

import android.media.AudioAttributes
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.opentune.tuner.reference.SineSynth
import kotlin.coroutines.coroutineContext

/**
 * Plays a continuous sine-wave reference tone through the speaker or headphones.
 *
 * Synthesis happens locally in [SineSynth]; this class only streams the samples to an [AudioTrack].
 * The track exists only while a tone is sounding (or fading out) and is released as soon as it falls
 * silent, so an idle player holds no audio resources and uses no CPU.
 */
class TonePlayer(private val scope: CoroutineScope) {

    private val synth = SineSynth(SAMPLE_RATE)
    private val lock = Any()
    private var job: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    /** Starts (or retunes, if already playing) the tone. */
    fun start(frequencyHz: Double, volume: Float) {
        synchronized(lock) {
            synth.frequencyHz = frequencyHz
            synth.volume = volume
            synth.playing = true
            _isPlaying.value = true
            if (job == null) job = scope.launch(Dispatchers.IO) { run() }
        }
    }

    /** Changes the pitch of a tone that is already sounding, without a click. */
    fun setFrequency(frequencyHz: Double) {
        synth.frequencyHz = frequencyHz
    }

    fun setVolume(volume: Float) {
        synth.volume = volume
    }

    /** Fades the tone out over ~15 ms; the audio output is released once it is silent. */
    fun stop() {
        synchronized(lock) {
            synth.playing = false
            _isPlaying.value = false
        }
    }

    private suspend fun run() {
        val me = coroutineContext.job
        var track: AudioTrack? = null
        try {
            track = buildOutputTrack(
                usage = AudioAttributes.USAGE_MEDIA,
                contentType = AudioAttributes.CONTENT_TYPE_MUSIC,
                bufferFrames = CHUNK_FRAMES * 4,
            )
            track.play()
            val buffer = ShortArray(CHUNK_FRAMES)
            while (true) {
                // Decide to finish and clear `job` atomically with start(), so a start() that races
                // with the fade-out either keeps this loop alive or launches a fresh one.
                val finished = synchronized(lock) {
                    if (synth.isSilent) {
                        job = null
                        true
                    } else {
                        false
                    }
                }
                if (finished) break

                synth.render(buffer, CHUNK_FRAMES)
                if (track.write(buffer, 0, CHUNK_FRAMES) < 0) break // device lost
                if (!me.isActive) break
            }
        } finally {
            track?.let {
                try {
                    it.stop()
                } catch (_: IllegalStateException) {
                    // Never started.
                }
                it.release()
            }
            synchronized(lock) {
                if (job === me) job = null
                if (job == null) {
                    synth.reset()
                    _isPlaying.value = false
                }
            }
        }
    }

    private companion object {
        /** 512 frames ≈ 11.6 ms, so volume and pitch changes are heard almost immediately. */
        const val CHUNK_FRAMES = 512
    }
}
