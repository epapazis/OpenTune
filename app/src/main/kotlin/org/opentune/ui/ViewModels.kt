package org.opentune.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.Composable
import org.opentune.AppContainer
import org.opentune.OpenTuneApp

/** Creates ViewModels that take the [AppContainer], without a DI framework. */
private class ContainerFactory(private val build: (AppContainer, Application) -> ViewModel) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as OpenTuneApp
        return build(app.container, app) as T
    }
}

@Composable
inline fun <reified VM : ViewModel> containerViewModel(noinline build: (AppContainer, Application) -> VM): VM =
    viewModel(factory = containerFactory(build))

@PublishedApi
internal fun containerFactory(build: (AppContainer, Application) -> ViewModel): ViewModelProvider.Factory =
    ContainerFactory(build)
