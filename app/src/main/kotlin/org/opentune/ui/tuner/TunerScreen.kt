package org.opentune.ui.tuner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.tuner.Note
import org.opentune.tuner.TunerReading
import org.opentune.tuner.TuningStatus
import org.opentune.ui.containerViewModel
import org.opentune.ui.theme.LocalTunerColors
import org.opentune.ui.theme.NumericStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TunerScreen(onChooseInstrument: () -> Unit) {
    val vm = containerViewModel<TunerViewModel> { container, app -> TunerViewModel(container, app) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.onPermissionResult(granted)
    }

    // The microphone must never stay open off-screen: stop when leaving this screen or the app.
    DisposableEffect(Unit) { onDispose { vm.stopListening() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.stopListening() }

    val onToggle = {
        if (state.listening) {
            vm.stopListening()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.startListening()
        } else {
            // The permission is requested only now, in response to the user tapping Start.
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight || maxWidth >= 720.dp
        if (wide) {
            Row(
                Modifier.fillMaxSize().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PresetBar(state, onChooseInstrument, vm::selectPreset)
                    Spacer(Modifier.height(8.dp))
                    NoteHeader(state.reading, state.listening)
                    Readouts(state.reading)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MeterBlock(state)
                    StringRow(state, vm::playReference)
                    ListenControls(state, onToggle, openAppSettings)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PresetBar(state, onChooseInstrument, vm::selectPreset)
                NoteHeader(state.reading, state.listening)
                MeterBlock(state)
                Readouts(state.reading)
                StringRow(state, vm::playReference)
                Spacer(Modifier.height(12.dp))
                ListenControls(state, onToggle, openAppSettings)
            }
        }
    }
}

@Composable
private fun PresetBar(state: TunerUiState, onChooseInstrument: () -> Unit, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = onChooseInstrument,
                label = { Text("${state.preset.instrument.displayName} · ${state.preset.name}") },
                leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
        if (state.recents.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                items(state.recents, key = { it.id }) { preset ->
                    FilterChip(
                        selected = preset.id == state.preset.id,
                        onClick = { onSelect(preset.id) },
                        label = { Text(preset.name) },
                    )
                }
            }
        }
    }
}

/** The big note name with its octave, e.g. "C#4"; a dash when nothing is detected. */
@Composable
private fun NoteHeader(reading: TunerReading?, listening: Boolean) {
    val colors = LocalTunerColors.current
    val color = when (reading?.status) {
        TuningStatus.IN_TUNE -> colors.inTune
        null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onBackground
    }
    val text = if (reading == null) {
        buildAnnotatedString { append("—") }
    } else {
        val name = reading.note.name.symbol
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 112.sp)) { append(name.take(1)) }
            if (name.length > 1) {
                withStyle(SpanStyle(fontSize = 56.sp, baselineShift = BaselineShift.Superscript)) { append("#") }
            }
            withStyle(SpanStyle(fontSize = 40.sp, baselineShift = BaselineShift.Subscript)) { append(reading.note.octave.toString()) }
        }
    }
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.displayLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { contentDescription = reading?.let { "Note ${it.note}" } ?: "No note detected" },
    )
    Text(
        text = statusText(reading, listening),
        color = color,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        // Announced by screen readers when the verdict changes (it only changes a few times per note).
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun statusText(reading: TunerReading?, listening: Boolean): String = when {
    reading == null && listening -> "Play a note…"
    reading == null -> "Tap Start to listen"
    reading.status == TuningStatus.IN_TUNE -> "In tune"
    reading.status == TuningStatus.FLAT -> "Flat – tune up"
    else -> "Sharp – tune down"
}

@Composable
private fun MeterBlock(state: TunerUiState) {
    val reading = state.reading
    val description = if (reading == null) {
        "Tuning meter. No pitch detected."
    } else {
        "Tuning meter. ${reading.note} is ${abs(reading.cents).roundToInt()} cents " +
            (if (reading.status == TuningStatus.IN_TUNE) "from perfect pitch, in tune" else if (reading.cents < 0) "flat" else "sharp")
    }
    TuningMeter(
        cents = reading?.cents?.toFloat(),
        toleranceCents = state.settings.toleranceCents.toFloat(),
        status = reading?.status,
        description = description,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("♭ flat", style = MaterialTheme.typography.labelMedium, color = LocalTunerColors.current.flat)
        Text("sharp ♯", style = MaterialTheme.typography.labelMedium, color = LocalTunerColors.current.sharp)
    }
}

@Composable
private fun Readouts(reading: TunerReading?) {
    val colors = LocalTunerColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Readout(
            label = "Frequency",
            value = reading?.let { "%.1f Hz".format(it.frequencyHz) } ?: "—",
        )
        val cents = reading?.cents
        Readout(
            label = "Deviation",
            value = if (cents == null) "—" else "%+d cents".format(cents.roundToInt()),
            icon = reading?.let { r ->
                when (r.status) {
                    TuningStatus.IN_TUNE -> Icons.Filled.CheckCircle
                    TuningStatus.FLAT -> Icons.Filled.ArrowUpward
                    TuningStatus.SHARP -> Icons.Filled.ArrowDownward
                }
            },
            iconTint = when (reading?.status) {
                TuningStatus.IN_TUNE -> colors.inTune
                TuningStatus.FLAT -> colors.flat
                TuningStatus.SHARP -> colors.sharp
                null -> colors.idle
            },
        )
        Readout(
            label = "Target",
            value = reading?.let { "%.1f Hz".format(it.targetHz) } ?: "—",
        )
    }
}

@Composable
private fun Readout(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(4.dp))
            }
            Text(value, style = NumericStyle.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** One chip per string of the selected tuning. Tap a chip to hear that string's reference pitch. */
@Composable
private fun StringRow(state: TunerUiState, onPlay: (Note) -> Unit) {
    val strings = state.preset.strings
    if (strings.isEmpty()) return
    val active = state.reading?.note
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        items(strings.size, key = { it }) { index ->
            val note = strings[index]
            val tuned = note in state.tunedNotes
            FilterChip(
                selected = active == note,
                onClick = { onPlay(note) },
                label = { Text(note.toString(), style = NumericStyle.copy(fontSize = 16.sp)) },
                leadingIcon = if (tuned) {
                    { Icon(Icons.Filled.CheckCircle, contentDescription = "tuned", tint = LocalTunerColors.current.inTune, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
    Text(
        "Tap a string to hear its pitch",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun ListenControls(state: TunerUiState, onToggle: () -> Unit, onOpenSettings: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        // Microphone activity indicator.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Icon(
                if (state.listening) Icons.Filled.Mic else Icons.Filled.MicOff,
                contentDescription = if (state.listening) "Microphone on" else "Microphone off",
                tint = if (state.listening) LocalTunerColors.current.inTune else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(12.dp))
            LinearProgressIndicator(
                progress = { if (state.listening) state.level else 0f },
                modifier = Modifier.weight(1f).height(8.dp).semantics { contentDescription = "Input level" },
                color = LocalTunerColors.current.inTune,
                trackColor = LocalTunerColors.current.meterTrack,
            )
        }

        Button(
            onClick = onToggle,
            colors = if (state.listening) {
                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
            } else {
                ButtonDefaults.buttonColors()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Icon(if (state.listening) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(if (state.listening) "Stop" else "Start tuning", style = MaterialTheme.typography.titleMedium)
        }

        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
        }
        if (state.permissionDenied) {
            Text(
                "OpenTune needs the microphone only to hear your instrument. Audio is analysed on this device and never stored or sent anywhere.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
                Text("Open app settings")
            }
        }
    }
}
