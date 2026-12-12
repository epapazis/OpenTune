package org.opentune.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.opentune.ui.SectionHeader
import org.opentune.ui.SubScreen

/** Screen 10: about, open source and privacy. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { appVersionName(context) }

    SubScreen(title = "About", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text("OpenTune", style = MaterialTheme.typography.headlineMedium)
            Text("Version $version", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Body("A free, open-source chromatic tuner. No advertisements, no subscriptions, no accounts, no tracking.")

            SectionHeader("Privacy")
            Body("Everything happens on your device. The microphone is used only while you are tuning, to find the pitch of the sound in real time.")
            Bullet("Audio is analysed in memory and discarded. It is never recorded, saved or sent anywhere.")
            Bullet("The microphone is requested only when you tap Start, and released when you stop or leave the app.")
            Bullet("OpenTune has no internet permission, so it could not send your data even by mistake. It works in airplane mode.")
            Bullet("The only permissions are Microphone (listening) and Vibrate (optional haptics). Nothing about contacts, location, camera or storage is requested.")
            Bullet("Custom tunings, favourites, history and settings are stored privately on this device and are excluded from cloud backup.")

            SectionHeader("Open source")
            Body("OpenTune is licensed under the Apache License 2.0. Anyone may read, modify, build and redistribute it. The pitch-detection engine (a YIN implementation) lives in the pitch-detection module of the source repository; see README.md for build instructions and how to report security issues.")

            SectionHeader("Third-party components")
            Body("All are open source under the Apache License 2.0. No proprietary SDKs, analytics or advertising libraries are included.")
            Bullet("Kotlin and kotlinx.coroutines (JetBrains)")
            Bullet("Jetpack Compose, Material 3, Navigation, Lifecycle (AndroidX)")
            Bullet("Room and DataStore (AndroidX)")
        }
    }
}

/** The installed version name, or "?" if it cannot be read. */
@Suppress("DEPRECATION") // getPackageInfo(String, Int) is deprecated on API 33+ but works on every supported version
private fun appVersionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
} catch (_: PackageManager.NameNotFoundException) {
    "?"
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
}
