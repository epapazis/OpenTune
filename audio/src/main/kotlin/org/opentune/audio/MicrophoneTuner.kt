package org.opentune.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.opentune.tuner.TunerConfig
import org.opentune.tuner.TunerEngine
import org.opentune.tuner.TunerFrame
import kotlin.math.max

/** The microphone could not be opened or kept running. [message] is safe to show to the user. */
class MicrophoneException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Live pitch detection from the microphone.
 *
 * The microphone is open **only while the flow returned by [frames] is being collected**. Cancelling
 * the collector (leaving the screen, stopping the tuner, the app going to the background) stops and
 * releases the [AudioRecord] in a `finally` block, so there is no path that leaves it open.
 *
 * Audio is analysed in memory by [TunerEngine] and discarded. Nothing is written to disk, nothing is
 * sent anywhere, and the app has no network permission with which it could be.
 */
class MicrophoneTuner(
    context: Context,
    private val configProvider: () -> TunerConfig,
) {
    private val appContext = context.applicationContext

    /**
     * Cold flow of analysis results (about 21 per second). Throws [MicrophoneException] if the
     * permission is missing, the microphone is busy, or it fails repeatedly.
     */
    fun frames(): Flow<TunerFrame> = flow {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw MicrophoneException("Microphone permission is needed to listen to your instrument.")
        }

        val engine = TunerEngine(SAMPLE_RATE, configProvider())
        val shorts = ShortArray(CHUNK_SAMPLES)
        val floats = FloatArray(CHUNK_SAMPLES)

        // `open` is whatever the finally block must release; it is null whenever no record is held,
        // so a failed reopen can never lead to a double release.
        var open: AudioRecord? = null
        var restarts = 0
        try {
            var record = openRecord()
            open = record
            while (currentCoroutineContext().isActive) {
                val read = record.read(shorts, 0, CHUNK_SAMPLES)
                if (read < 0) {
                    // Device lost (e.g. headset unplugged, another app took the mic): try to recover.
                    if (++restarts > MAX_RESTARTS) {
                        throw MicrophoneException("The microphone stopped responding (error $read).")
                    }
                    release(record)
                    open = null
                    delay(RESTART_DELAY_MS)
                    record = openRecord()
                    open = record
                    engine.reset()
                    continue
                }
                if (read == 0) continue
                restarts = 0

                for (i in 0 until read) floats[i] = shorts[i] / 32768f
                engine.config = configProvider()
                engine.feed(floats, read)?.let { emit(it) }
            }
        } finally {
            open?.let { release(it) }
        }
    }.flowOn(Dispatchers.IO)

    private fun openRecord(): AudioRecord {
        val minBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBytes <= 0) throw MicrophoneException("This device cannot record audio at 44.1 kHz.")

        val record = try {
            AudioRecord(
                preferredSource(),
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBytes, CHUNK_SAMPLES * 2 * 4),
            )
        } catch (e: SecurityException) {
            throw MicrophoneException("Microphone permission is needed to listen to your instrument.", e)
        } catch (e: IllegalArgumentException) {
            throw MicrophoneException("The microphone could not be configured.", e)
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw MicrophoneException("The microphone is unavailable. Is another app using it?")
        }
        try {
            record.startRecording()
        } catch (e: IllegalStateException) {
            record.release()
            throw MicrophoneException("The microphone could not be started.", e)
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record.release()
            throw MicrophoneException("The microphone is in use by another app.")
        }
        return record
    }

    /**
     * Prefers the *unprocessed* source, which skips automatic gain control and noise suppression
     * that distort level and can smear pitch. Falls back to the regular microphone source.
     */
    private fun preferredSource(): Int {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val unprocessedSupported =
            audioManager?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        return if (unprocessedSupported) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.MIC
    }

    private fun release(record: AudioRecord) {
        try {
            record.stop()
        } catch (_: IllegalStateException) {
            // Already stopped.
        }
        record.release()
    }

    private companion object {
        /** 1024 samples ≈ 23 ms per read: low latency without waking the CPU needlessly. */
        const val CHUNK_SAMPLES = 1024
        const val MAX_RESTARTS = 3
        const val RESTART_DELAY_MS = 300L
    }
}
