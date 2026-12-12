package org.opentune.ui.metronome

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.metronome.BeatAccent
import org.opentune.metronome.MetronomeConfig
import org.opentune.metronome.TimeSignature
import org.opentune.ui.SectionHeader
import org.opentune.ui.SliderRow
import org.opentune.ui.SwitchRow
import org.opentune.ui.TabPage
import org.opentune.ui.containerViewModel
import org.opentune.ui.theme.NumericStyle
import kotlin.math.roundToInt

/** Screen 5: metronome. */
@Composable
fun MetronomeScreen() {
    val vm = containerViewModel<MetronomeViewModel> { c, _ -> MetronomeViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val config = state.config

    TabPage("Metronome") {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(onClick = { vm.nudgeBpm(-1) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Filled.Remove, contentDescription = "Slower")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${config.bpm}", style = NumericStyle.copy(fontSize = 72.sp), color = MaterialTheme.colorScheme.onBackground)
                Text("BPM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalIconButton(onClick = { vm.nudgeBpm(+1) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Filled.Add, contentDescription = "Faster")
            }
        }

        SliderRow(
            title = "Tempo",
            valueText = "${config.bpm} BPM",
            value = config.bpm.toFloat(),
            range = MetronomeConfig.MIN_BPM.toFloat()..MetronomeConfig.MAX_BPM.toFloat(),
            onChange = { vm.setBpm(it.roundToInt()) },
        )

        BeatIndicator(config, state.currentBeat, onCycle = vm::cycleAccent)
        Text(
            "Tap a beat to change its accent: strong, medium, weak or muted.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = vm::toggle, modifier = Modifier.weight(1f).height(56.dp)) {
                Icon(if (state.running) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null)
                Text(if (state.running) "  Stop" else "  Start", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(onClick = vm::tap, modifier = Modifier.weight(1f).height(56.dp)) {
                Text("Tap tempo", style = MaterialTheme.typography.titleMedium)
            }
        }

        SectionHeader("Time signature")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TimeSignature.PRESETS, key = { it.toString() }) { sig ->
                FilterChip(
                    selected = config.signature == sig,
                    onClick = { vm.setSignature(sig) },
                    label = { Text(sig.toString()) },
                )
            }
        }
        Text(
            "Tempo counts the note value in the bottom number: in 6/8, each click is an eighth note.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionHeader("Feedback")
        SwitchRow("Sound", checked = config.soundEnabled, onChange = vm::setSound)
        SwitchRow("Vibration", "Pulse on every audible beat", state.vibration, vm::setVibration)
        SliderRow(
            title = "Volume",
            valueText = "${(config.volume * 100).roundToInt()}%",
            value = config.volume,
            range = 0f..1f,
            onChange = vm::setVolume,
        )
        Text(
            "The metronome plays while OpenTune is on screen and stops when you leave the app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One dot per beat of the bar. The dot's size shows its accent; the lit dot is the beat now sounding. */
@Composable
private fun BeatIndicator(config: MetronomeConfig, currentBeat: Int, onCycle: (Int) -> Unit) {
    val activeColor = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        config.accents.forEachIndexed { index, accent ->
            val diameter: Dp = when (accent) {
                BeatAccent.STRONG -> 44.dp
                BeatAccent.MEDIUM -> 36.dp
                BeatAccent.WEAK -> 28.dp
                BeatAccent.MUTED -> 28.dp
            }
            val lit = index == currentBeat
            val fill by animateColorAsState(
                targetValue = when {
                    accent == BeatAccent.MUTED -> Color.Transparent
                    lit -> activeColor
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                label = "beat$index",
            )
            val accentName = accent.name.lowercase()
            Box(
                Modifier
                    .size(diameter)
                    .clip(CircleShape)
                    .background(fill)
                    .border(
                        BorderStroke(2.dp, if (lit) activeColor else MaterialTheme.colorScheme.outline),
                        CircleShape,
                    )
                    .clickable(role = Role.Button) { onCycle(index) }
                    .semantics {
                        contentDescription = "Beat ${index + 1}, $accentName. Tap to change."
                        stateDescription = if (lit) "sounding" else ""
                    },
            )
        }
    }
}
