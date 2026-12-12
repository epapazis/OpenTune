package org.opentune.audio

import android.media.AudioAttributes
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.opentune.metronome.BeatEvent
import org.opentune.metronome.MetronomeConfig
import org.opentune.metronome.MetronomeRenderer

/**
 * Plays the metronome through an [AudioTrack].
 *
 * Click timing comes from [MetronomeRenderer], which places each click at a sample-exact position in
 * the audio stream, so it does not depend on handler or timer jitter. [beats] is emitted when the
 * device's playback position passes each beat, so the visual indicator and vibration follow what is
 * actually heard rather than what was merely queued.
 *
 * No foreground service is used: the metronome runs while the app is on screen and stops when the
 * app leaves the foreground (see `MainActivity`).
 */
class MetronomePlayer(private val scope: CoroutineScope) {

    private val renderer = MetronomeRenderer(SAMPLE_RATE)
    private var job: Job? = null

    /**
     * Identifies the current run. [stop] and [start] bump it, so a loop that is still winding down
     * can tell it is stale and must neither keep playing nor touch the newer run's state.
     */
    @Volatile
    private var generation = 0

    private val _beats = MutableSharedFlow<BeatEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** One event per audible beat. */
    val beats: SharedFlow<BeatEvent> = _beats

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    /** Current settings. Changes apply from the next beat, even while playing. */
    var config: MetronomeConfig
        get() = renderer.config
        set(value) {
            renderer.config = value
        }

    @Synchronized
    fun start() {
        if (job != null) return
        renderer.reset()
        val mine = ++generation
        _isRunning.value = true
        job = scope.launch(Dispatchers.IO) { run(mine) }
    }

    @Synchronized
    fun stop() {
        generation++
        job?.cancel()
        job = null
        _isRunning.value = false
    }

    private suspend fun run(mine: Int) {
        var track: AudioTrack? = null
        try {
            track = buildOutputTrack(
                usage = AudioAttributes.USAGE_MEDIA,
                contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
                bufferFrames = CHUNK_FRAMES * 3,
            )
            track.play()

            val buffer = ShortArray(CHUNK_FRAMES)
            val fresh = ArrayList<BeatEvent>(4)
            val pending = ArrayDeque<BeatEvent>()

            while (generation == mine && currentCoroutineContext().isActive) {
                fresh.clear()
                renderer.render(buffer, CHUNK_FRAMES, fresh)
                pending.addAll(fresh)
                if (track.write(buffer, 0, CHUNK_FRAMES) < 0) break // device lost

                // Release each beat once the speaker has actually reached it. The head position is a
                // 32-bit counter that is reported signed, so widen it as unsigned.
                val head = track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL
                while (pending.isNotEmpty() && head > pending.first().frame) {
                    _beats.tryEmit(pending.removeFirst())
                }
            }
        } finally {
            track?.let {
                try {
                    it.pause()
                    it.flush()
                    it.stop()
                } catch (_: IllegalStateException) {
                    // Already stopped.
                }
                it.release()
            }
            synchronized(this) {
                // Only the current run may clear shared state; a stale one must leave it alone.
                if (generation == mine) {
                    generation++
                    job = null
                    _isRunning.value = false
                }
            }
        }
    }

    private companion object {
        /** 512 frames ≈ 11.6 ms: small enough for tight visual sync, big enough to avoid underruns. */
        const val CHUNK_FRAMES = 512
    }
}
