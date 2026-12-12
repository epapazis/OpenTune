package org.opentune

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import org.opentune.settings.AppSettings
import org.opentune.ui.OpenTuneRoot

class MainActivity : ComponentActivity() {

    private val container get() = (application as OpenTuneApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsState(initial = AppSettings())

            // Keep the screen awake while tuning if the user wants that.
            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            OpenTuneRoot(settings)
        }
    }

    override fun onStop() {
        // No foreground service is used, so nothing may keep sounding once the app is not visible.
        container.stopAllPlayers()
        super.onStop()
    }
}
