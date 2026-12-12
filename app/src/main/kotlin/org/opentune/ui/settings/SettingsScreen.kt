package org.opentune.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.settings.AppSettings
import org.opentune.settings.StabilizationLevel
import org.opentune.settings.ThemeMode
import org.opentune.tuner.NoteMath
import org.opentune.tuner.TuningStatus
import org.opentune.ui.SectionHeader
import org.opentune.ui.SliderRow
import org.opentune.ui.SubScreen
import org.opentune.ui.SwitchRow
import org.opentune.ui.containerViewModel
import kotlin.math.roundToInt

/** Screen 9: settings and preferences. Every change is saved immediately and applies at once. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm = containerViewModel<SettingsViewModel> { c, _ -> SettingsViewModel(c) }
    val s by vm.settings.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    SubScreen(title = "Settings", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionHeader("Concert pitch")
            SliderRow(
                title = "A4 reference",
                valueText = "%.1f Hz".format(s.a4Hz),
                value = s.a4Hz.toFloat(),
                range = NoteMath.MIN_A4_HZ.toFloat()..NoteMath.MAX_A4_HZ.toFloat(),
                onChange = { vm.setA4((it * 2).roundToInt() / 2.0) },
                subtitle = "400–480 Hz. The tuner recalibrates immediately.",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppSettings.A4_PRESETS, key = { it.second }) { (name, hz) ->
                    FilterChip(
                        selected = s.a4Hz == hz,
                        onClick = { vm.setA4(hz) },
                        label = { Text("${hz.roundToInt()} · $name") },
                    )
                }
            }
            OutlinedButton(onClick = vm::resetA4, enabled = s.a4Hz != NoteMath.DEFAULT_A4_HZ) {
                Text("Reset to 440 Hz")
            }

            SectionHeader("Detection")
            SliderRow(
                title = "Microphone sensitivity",
                valueText = "${(s.sensitivity * 100).roundToInt()}%",
                value = s.sensitivity.toFloat(),
                range = 0f..1f,
                onChange = { v -> vm.edit { it.copy(sensitivity = v.toDouble()) } },
                subtitle = "Higher picks up quieter notes but also more background sound.",
            )
            SliderRow(
                title = "In-tune tolerance",
                valueText = "±${s.toleranceCents.roundToInt()} cents",
                value = s.toleranceCents.toFloat(),
                range = TuningStatus.MIN_TOLERANCE_CENTS.toFloat()..TuningStatus.MAX_TOLERANCE_CENTS.toFloat(),
                steps = (TuningStatus.MAX_TOLERANCE_CENTS - TuningStatus.MIN_TOLERANCE_CENTS).toInt() - 1,
                onChange = { v -> vm.edit { it.copy(toleranceCents = v.roundToInt().toDouble()) } },
                subtitle = "How close counts as \"in tune\" (the green zone).",
            )
            Text("Pitch stabilisation", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            Text(
                "Smooths the display. Stronger is steadier; lighter reacts faster.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StabilizationLevel.entries.toList(), key = { it.name }) { level ->
                    FilterChip(
                        selected = s.stabilization == level,
                        onClick = { vm.edit { it.copy(stabilization = level) } },
                        label = { Text(level.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                    )
                }
            }
            SwitchRow(
                title = "Noise filtering",
                subtitle = "Removes rumble and hiss outside the range of musical instruments.",
                checked = s.noiseFilter,
                onChange = { v -> vm.edit { it.copy(noiseFilter = v) } },
            )

            SectionHeader("Feedback")
            SwitchRow(
                title = "Haptic feedback",
                subtitle = "A short vibration when a string reaches the in-tune zone.",
                checked = s.hapticOnInTune,
                onChange = { v -> vm.edit { it.copy(hapticOnInTune = v) } },
            )

            SectionHeader("Appearance")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ThemeMode.entries.toList(), key = { it.name }) { mode ->
                    FilterChip(
                        selected = s.themeMode == mode,
                        onClick = { vm.edit { it.copy(themeMode = mode) } },
                        label = { Text(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                    )
                }
            }
            SwitchRow(
                title = "Keep screen on",
                subtitle = "Stops the display from sleeping while OpenTune is open.",
                checked = s.keepScreenOn,
                onChange = { v -> vm.edit { it.copy(keepScreenOn = v) } },
            )

            SectionHeader("Privacy")
            SwitchRow(
                title = "Save tuning history",
                subtitle = "Which notes you tuned and when. Stored only on this device. Never includes audio.",
                checked = s.historyEnabled,
                onChange = { v -> vm.edit { it.copy(historyEnabled = v) } },
            )

            SectionHeader("Reset")
            Button(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset all settings")
            }
            Text(
                "Your custom tunings, favourites and history are not affected.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all settings?") },
            text = { Text("Concert pitch, sensitivity, tolerance, theme and the other options go back to their defaults.") },
            confirmButton = {
                Button(onClick = {
                    vm.resetAll()
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}
