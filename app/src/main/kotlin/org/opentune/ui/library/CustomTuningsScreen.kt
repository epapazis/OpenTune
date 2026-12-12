package org.opentune.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.opentune.instruments.CustomPresetIds
import org.opentune.instruments.InstrumentType
import org.opentune.instruments.TuningParser
import org.opentune.instruments.TuningPreset
import org.opentune.ui.SubScreen
import org.opentune.ui.containerViewModel
import org.opentune.ui.theme.NumericStyle

/** State of the create/edit form. [rowId] is null while creating a new tuning. */
private data class Editor(
    val rowId: Long?,
    val instrument: InstrumentType,
    val name: String,
    val notes: String,
    val error: String? = null,
)

/** Screen 6: create, edit, save and delete custom tunings. */
@Composable
fun CustomTuningsScreen(startWith: InstrumentType?, onBack: () -> Unit) {
    val vm = containerViewModel<LibraryViewModel> { c, _ -> LibraryViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var editor by remember { mutableStateOf<Editor?>(null) }
    var pendingDelete by remember { mutableStateOf<TuningPreset?>(null) }

    // Opened from an instrument page: go straight to a new tuning for that instrument.
    LaunchedEffect(startWith) {
        if (startWith != null && startWith.supportsCustom) {
            editor = Editor(null, startWith, name = "", notes = "")
        }
    }

    val customTypes = remember { InstrumentType.entries.filter { it.supportsCustom } }

    SubScreen(
        title = "Custom tunings",
        onBack = onBack,
        actions = {
            IconButton(onClick = { editor = Editor(null, startWith?.takeIf { it.supportsCustom } ?: InstrumentType.GUITAR, "", "") }) {
                Icon(Icons.Filled.Add, contentDescription = "New custom tuning")
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.custom.isEmpty()) {
                Text(
                    "You have not made any custom tunings yet. Tap + to create one for guitar, bass or ukulele.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (preset in state.custom) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${preset.instrument.displayName} · ${preset.summary}",
                                style = NumericStyle.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = {
                            editor = Editor(CustomPresetIds.rowIdOf(preset.id), preset.instrument, preset.name, TuningParser.format(preset.strings))
                        }) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${preset.name}") }
                        IconButton(onClick = { pendingDelete = preset }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${preset.name}")
                        }
                    }
                }
            }
        }
    }

    editor?.let { current ->
        val parsed = TuningParser.parse(current.notes)
        AlertDialog(
            onDismissRequest = { editor = null },
            title = { Text(if (current.rowId == null) "New custom tuning" else "Edit tuning") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (current.rowId == null) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(customTypes, key = { it.id }) { type ->
                                FilterChip(
                                    selected = current.instrument == type,
                                    onClick = { editor = current.copy(instrument = type) },
                                    label = { Text(type.displayName) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = current.name,
                        onValueChange = { editor = current.copy(name = it, error = null) },
                        label = { Text("Name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = current.notes,
                        onValueChange = { editor = current.copy(notes = it, error = null) },
                        label = { Text("Notes, lowest string first") },
                        placeholder = { Text("D2 A2 D3 G3 B3 E4") },
                        singleLine = true,
                        isError = current.notes.isNotBlank() && parsed is TuningParser.Result.Error,
                        supportingText = {
                            val message = current.error
                                ?: (parsed as? TuningParser.Result.Error)?.message?.takeIf { current.notes.isNotBlank() }
                            Text(message ?: "Use names like E2, F#3 or Bb2, separated by spaces.")
                        },
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        when (val result = vm.saveCustom(current.rowId, current.instrument, current.name, current.notes)) {
                            is SaveResult.Saved -> editor = null
                            is SaveResult.Invalid -> editor = current.copy(error = result.message)
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editor = null }) { Text("Cancel") } },
        )
    }

    pendingDelete?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete \"${preset.name}\"?") },
            text = { Text("This removes the tuning and its favourite star. It cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    vm.deleteCustom(preset.id)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}
