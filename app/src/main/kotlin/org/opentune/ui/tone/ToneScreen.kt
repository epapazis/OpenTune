package org.opentune.ui.tone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.settings.AppSettings
import org.opentune.tuner.NoteName
import org.opentune.ui.SectionHeader
import org.opentune.ui.SliderRow
import org.opentune.ui.TabPage
import org.opentune.ui.containerViewModel
import org.opentune.ui.theme.NumericStyle
import kotlin.math.roundToInt

/** Screen 4: reference tone generator. */
@Composable
fun ToneScreen() {
    val vm = containerViewModel<ToneViewModel> { c, _ -> ToneViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val note = state.note

    TabPage("Reference tone") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(note.toString(), style = MaterialTheme.typography.displayMedium)
            Text(
                "%.2f Hz".format(state.frequencyHz),
                style = NumericStyle.copy(fontSize = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(onClick = vm::togglePlay, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(if (state.playing) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
            Text(if (state.playing) "  Stop tone" else "  Play tone", style = MaterialTheme.typography.titleMedium)
        }

        SectionHeader("Note")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(NoteName.entries.toList(), key = { it.ordinal }) { pitchClass ->
                FilterChip(
                    selected = note.name == pitchClass,
                    onClick = { vm.setNote((note.octave + 1) * 12 + pitchClass.ordinal) },
                    label = { Text(pitchClass.symbol) },
                )
            }
        }

        SectionHeader("Octave")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FilledTonalIconButton(
                onClick = { vm.setNote(note.midi - 12) },
                enabled = note.midi - 12 >= AppSettings.TONE_MIN_MIDI,
            ) { Icon(Icons.Filled.Remove, contentDescription = "Octave down") }
            Text("${note.octave}", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.size(width = 48.dp, height = 32.dp))
            FilledTonalIconButton(
                onClick = { vm.setNote(note.midi + 12) },
                enabled = note.midi + 12 <= AppSettings.TONE_MAX_MIDI,
            ) { Icon(Icons.Filled.Add, contentDescription = "Octave up") }
        }

        SectionHeader("Reference pitch")
        SliderRow(
            title = "A4 =",
            valueText = "%.1f Hz".format(state.a4Hz),
            value = state.a4Hz.toFloat(),
            range = 400f..480f,
            onChange = { vm.setA4((it * 2).roundToInt() / 2.0) },
            subtitle = "Also used by the tuner",
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppSettings.A4_PRESETS, key = { it.second }) { (name, hz) ->
                FilterChip(
                    selected = state.a4Hz == hz,
                    onClick = { vm.setA4(hz) },
                    label = { Text("${hz.roundToInt()} · $name") },
                )
            }
        }

        SectionHeader("Volume")
        SliderRow(
            title = "Volume",
            valueText = "${(state.volume * 100).roundToInt()}%",
            value = state.volume,
            range = 0f..1f,
            onChange = vm::setVolume,
        )
        Text(
            "The tone is generated on your device as a pure sine wave.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
