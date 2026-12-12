package org.opentune

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.opentune.audio.MetronomePlayer
import org.opentune.audio.TonePlayer
import org.opentune.data.SettingsRepository
import org.opentune.data.TuningRepository
import org.opentune.data.db.OpenTuneDatabase

/**
 * Hand-rolled dependency container: no DI framework, so there is no reflection, code generation or
 * extra dependency to audit. Created once by [OpenTuneApp].
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Scope for audio players that outlive any single screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsRepository(appContext)
    val tunings = TuningRepository(OpenTuneDatabase.create(appContext))

    val tonePlayer = TonePlayer(appScope)
    val metronomePlayer = MetronomePlayer(appScope)
    val haptics = Haptics(appContext)

    /** Silences everything that makes sound. Called when the app leaves the foreground. */
    fun stopAllPlayers() {
        tonePlayer.stop()
        metronomePlayer.stop()
    }
}
