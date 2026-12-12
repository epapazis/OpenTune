package org.opentune.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.opentune.instruments.InstrumentCatalog
import org.opentune.instruments.InstrumentType
import org.opentune.instruments.TuningPreset
import org.opentune.ui.SubScreen
import org.opentune.ui.TabPage
import org.opentune.ui.containerViewModel
import org.opentune.ui.glyph
import org.opentune.ui.theme.NumericStyle

/** Screen 2: choose an instrument. */
@Composable
fun InstrumentsScreen(onOpen: (InstrumentType) -> Unit) {
    val vm = containerViewModel<LibraryViewModel> { c, _ -> LibraryViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()

    TabPage("Instruments") {
        for (type in InstrumentCatalog.instruments) {
            val count = state.presetsFor(type).size
            Card(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(type) }) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(type.glyph(), fontSize = 32.sp)
                    Column(Modifier.weight(1f)) {
                        Text(type.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (type == InstrumentType.CHROMATIC || type == InstrumentType.PIANO) "Any note" else "$count tuning${if (count == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Screen 3: choose a tuning for one instrument, then go and tune. */
@Composable
fun InstrumentTuningScreen(
    type: InstrumentType,
    onBack: () -> Unit,
    onTune: () -> Unit,
    onAddCustom: (InstrumentType) -> Unit,
) {
    val vm = containerViewModel<LibraryViewModel> { c, _ -> LibraryViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val presets = state.presetsFor(type)

    SubScreen(
        title = type.displayName,
        onBack = onBack,
        actions = {
            if (type.supportsCustom) {
                IconButton(onClick = { onAddCustom(type) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add custom tuning")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(presets, key = { it.id }) { preset ->
                PresetRow(
                    preset = preset,
                    selected = preset.id == state.selectedPresetId,
                    favorite = preset.id in state.favoriteIds,
                    onSelect = {
                        vm.select(preset.id)
                        onTune()
                    },
                    onToggleFavorite = { vm.toggleFavorite(preset.id) },
                )
            }
            if (type.supportsCustom) {
                item {
                    TextButton(onClick = { onAddCustom(type) }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Create a custom ${type.displayName.lowercase()} tuning")
                    }
                }
            }
        }
    }
}

@Composable
fun PresetRow(
    preset: TuningPreset,
    selected: Boolean,
    favorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onSelect)) {
        Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(Modifier.weight(1f)) {
                Text(preset.name + if (!preset.builtIn) "  (custom)" else "", style = MaterialTheme.typography.titleMedium)
                Text(preset.summary, style = NumericStyle.copy(fontSize = 14.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = if (favorite) "Remove ${preset.name} from favourites" else "Add ${preset.name} to favourites",
                    tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
