package org.opentune.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opentune.AppContainer
import org.opentune.settings.AppSettings
import org.opentune.tuner.NoteMath

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun edit(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }

    fun setA4(hz: Double) = edit { it.copy(a4Hz = hz.coerceIn(NoteMath.MIN_A4_HZ, NoteMath.MAX_A4_HZ)) }

    fun resetA4() = setA4(NoteMath.DEFAULT_A4_HZ)

    fun resetAll() = edit { AppSettings() }
}
