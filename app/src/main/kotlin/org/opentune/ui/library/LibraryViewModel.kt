package org.opentune.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opentune.AppContainer
import org.opentune.data.HistoryEntry
import org.opentune.instruments.InstrumentCatalog
import org.opentune.instruments.InstrumentType
import org.opentune.instruments.TuningParser
import org.opentune.instruments.TuningPreset
import org.opentune.settings.RecentPresets

data class LibraryUiState(
    val presets: List<TuningPreset> = InstrumentCatalog.presets,
    val favoriteIds: Set<String> = emptySet(),
    val favorites: List<TuningPreset> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val selectedPresetId: String = InstrumentCatalog.DEFAULT.id,
) {
    val custom: List<TuningPreset> get() = presets.filter { !it.builtIn }
    fun presetsFor(type: InstrumentType): List<TuningPreset> = presets.filter { it.instrument == type }
}

/** Result of validating and saving the custom-tuning form. */
sealed interface SaveResult {
    data class Saved(val presetId: String) : SaveResult
    data class Invalid(val message: String) : SaveResult
}

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<LibraryUiState> = combine(
        container.tunings.allPresets,
        container.tunings.favoriteIds,
        container.tunings.favoritePresets,
        container.tunings.history,
        container.settings.settings,
    ) { presets, favIds, favs, history, settings ->
        LibraryUiState(presets, favIds.toSet(), favs, history, settings.presetId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun select(presetId: String) {
        viewModelScope.launch {
            container.settings.update { it.copy(presetId = presetId, recentPresetIds = RecentPresets.push(it.recentPresetIds, presetId)) }
        }
    }

    fun toggleFavorite(presetId: String) {
        val isFavorite = presetId in state.value.favoriteIds
        viewModelScope.launch { container.tunings.setFavorite(presetId, !isFavorite) }
    }

    /**
     * Validates the form text and saves the tuning. [rowId] is null for a new tuning.
     * Validation is done here (not only in the UI) so no invalid tuning can reach the database.
     */
    suspend fun saveCustom(rowId: Long?, instrument: InstrumentType, name: String, notesText: String): SaveResult {
        TuningParser.validateName(name)?.let { return SaveResult.Invalid(it) }
        if (!instrument.supportsCustom) return SaveResult.Invalid("${instrument.displayName} does not support custom tunings.")
        return when (val parsed = TuningParser.parse(notesText)) {
            is TuningParser.Result.Error -> SaveResult.Invalid(parsed.message)
            is TuningParser.Result.Ok -> SaveResult.Saved(container.tunings.saveCustom(rowId, instrument, name, parsed.strings))
        }
    }

    fun deleteCustom(presetId: String) {
        viewModelScope.launch {
            // If the deleted tuning was active, fall back to chromatic so the tuner never points at nothing.
            if (state.value.selectedPresetId == presetId) {
                container.settings.update { it.copy(presetId = InstrumentCatalog.DEFAULT.id) }
            }
            container.tunings.deleteCustom(presetId)
        }
    }

    fun deleteHistory(id: Long) {
        viewModelScope.launch { container.tunings.deleteHistory(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { container.tunings.clearHistory() }
    }
}
