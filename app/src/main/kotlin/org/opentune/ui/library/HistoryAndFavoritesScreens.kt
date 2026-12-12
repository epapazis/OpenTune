package org.opentune.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.data.HistoryEntry
import org.opentune.ui.SubScreen
import org.opentune.ui.containerViewModel
import org.opentune.ui.theme.NumericStyle
import java.text.DateFormat
import java.util.Date

/** Screen 7: tuning history, stored only on this device. */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val vm = containerViewModel<LibraryViewModel> { c, _ -> LibraryViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    SubScreen(
        title = "Tuning history",
        onBack = onBack,
        actions = {
            if (state.history.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear all history")
                }
            }
        },
    ) { padding ->
        if (state.history.isEmpty()) {
            Text(
                "Nothing here yet. When you tune at least one note for a few seconds, the session is listed here. " +
                    "History is kept only on this device and can be turned off in Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.history, key = { it.id }) { entry ->
                    HistoryRow(entry, onDelete = { vm.deleteHistory(entry.id) })
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all history?") },
            text = { Text("Every entry is deleted from this device. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    vm.clearHistory()
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onDelete: () -> Unit) {
    val whenText = remember(entry.startedAtMillis) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entry.startedAtMillis))
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.presetName, style = MaterialTheme.typography.titleMedium)
                Text(whenText + " · " + formatDuration(entry.durationSeconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Tuned: " + entry.tunedNotes.joinToString(" "),
                    style = NumericStyle.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Close, contentDescription = "Delete this entry") }
        }
    }
}

private fun formatDuration(seconds: Int): String =
    if (seconds < 60) "${seconds}s" else "${seconds / 60}m ${seconds % 60}s"

/** Screen 8: starred tunings. */
@Composable
fun FavoritesScreen(onBack: () -> Unit, onTune: () -> Unit) {
    val vm = containerViewModel<LibraryViewModel> { c, _ -> LibraryViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()

    SubScreen(title = "Favourites", onBack = onBack) { padding ->
        if (state.favorites.isEmpty()) {
            Text(
                "No favourites yet. Tap the star next to any tuning on the Instruments tab to keep it here for quick access.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
        } else {
            LazyColumn(
                Modifier.padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.favorites, key = { it.id }) { preset ->
                    PresetRow(
                        preset = preset,
                        selected = preset.id == state.selectedPresetId,
                        favorite = true,
                        onSelect = {
                            vm.select(preset.id)
                            onTune()
                        },
                        onToggleFavorite = { vm.toggleFavorite(preset.id) },
                    )
                }
            }
        }
    }
}
