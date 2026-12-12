package org.opentune.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.opentune.instruments.InstrumentType
import org.opentune.settings.AppSettings
import org.opentune.ui.library.CustomTuningsScreen
import org.opentune.ui.library.FavoritesScreen
import org.opentune.ui.library.HistoryScreen
import org.opentune.ui.library.InstrumentTuningScreen
import org.opentune.ui.library.InstrumentsScreen
import org.opentune.ui.metronome.MetronomeScreen
import org.opentune.ui.settings.AboutScreen
import org.opentune.ui.settings.SettingsScreen
import org.opentune.ui.theme.OpenTuneTheme
import org.opentune.ui.tone.ToneScreen
import org.opentune.ui.tuner.TunerScreen

private object Routes {
    const val TUNER = "tuner"
    const val INSTRUMENTS = "instruments"
    const val TONE = "tone"
    const val METRONOME = "metronome"
    const val MORE = "more"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val INSTRUMENT = "instrument/{type}"
    const val CUSTOM = "custom?instrument={instrument}"

    fun instrument(type: InstrumentType) = "instrument/${type.id}"
    fun custom(type: InstrumentType?) = if (type == null) "custom" else "custom?instrument=${type.id}"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

private val topLevel = listOf(
    TopLevel(Routes.TUNER, "Tuner", Icons.Filled.GraphicEq),
    TopLevel(Routes.INSTRUMENTS, "Instruments", Icons.Filled.LibraryMusic),
    TopLevel(Routes.TONE, "Tone", Icons.Filled.Waves),
    TopLevel(Routes.METRONOME, "Metronome", Icons.Filled.Timer),
    TopLevel(Routes.MORE, "More", Icons.Filled.MoreHoriz),
)

@Composable
fun OpenTuneRoot(settings: AppSettings) {
    OpenTuneTheme(settings.themeMode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppNavigation()
        }
    }
}

@Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showNav = route in topLevel.map { it.route }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Tablets and landscape phones get a side rail; portrait phones get a bottom bar.
        val useRail = maxWidth >= 600.dp
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showNav && !useRail) {
                    NavigationBar {
                        for (item in topLevel) {
                            NavigationBarItem(
                                selected = route == item.route,
                                onClick = { nav.navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }
            },
        ) { inner ->
            Row(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) {
                if (showNav && useRail) {
                    NavigationRail {
                        for (item in topLevel) {
                            NavigationRailItem(
                                selected = route == item.route,
                                onClick = { nav.navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }
                AppNavHost(nav, Modifier.weight(1f).fillMaxSize())
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppNavHost(nav: NavHostController, modifier: Modifier = Modifier) {
    val backToTuner: () -> Unit = {
        // Back to the tuner without stacking a second copy of it.
        if (!nav.popBackStack(Routes.TUNER, inclusive = false)) nav.navigateTopLevel(Routes.TUNER)
    }

    NavHost(navController = nav, startDestination = Routes.TUNER, modifier = modifier) {
        composable(Routes.TUNER) { TunerScreen(onChooseInstrument = { nav.navigateTopLevel(Routes.INSTRUMENTS) }) }
        composable(Routes.INSTRUMENTS) { InstrumentsScreen(onOpen = { nav.navigate(Routes.instrument(it)) }) }
        composable(Routes.TONE) { ToneScreen() }
        composable(Routes.METRONOME) { MetronomeScreen() }
        composable(Routes.MORE) {
            MoreScreen(
                onFavorites = { nav.navigate(Routes.FAVORITES) },
                onHistory = { nav.navigate(Routes.HISTORY) },
                onCustom = { nav.navigate(Routes.custom(null)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onAbout = { nav.navigate(Routes.ABOUT) },
            )
        }

        composable(
            Routes.INSTRUMENT,
            arguments = listOf(navArgument("type") { type = NavType.StringType }),
        ) { backStack ->
            val type = backStack.arguments?.getString("type")?.let { InstrumentType.fromId(it) }
            if (type == null) {
                // Unknown instrument id (should not happen): leave instead of showing an empty page.
                LaunchedEffect(Unit) { nav.popBackStack() }
            } else {
                InstrumentTuningScreen(
                    type = type,
                    onBack = { nav.popBackStack() },
                    onTune = backToTuner,
                    onAddCustom = { nav.navigate(Routes.custom(it)) },
                )
            }
        }
        composable(
            Routes.CUSTOM,
            arguments = listOf(
                navArgument("instrument") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStack ->
            val start = backStack.arguments?.getString("instrument")?.let { InstrumentType.fromId(it) }
            CustomTuningsScreen(startWith = start, onBack = { nav.popBackStack() })
        }
        composable(Routes.FAVORITES) { FavoritesScreen(onBack = { nav.popBackStack() }, onTune = backToTuner) }
        composable(Routes.HISTORY) { HistoryScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
    }
}

@Composable
private fun MoreScreen(
    onFavorites: () -> Unit,
    onHistory: () -> Unit,
    onCustom: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
) {
    TabPage("More") {
        Column(Modifier.fillMaxWidth()) {
            MoreItem("Favourites", "Your starred tunings", Icons.Filled.Favorite, onFavorites)
            MoreItem("Tuning history", "Sessions saved on this device", Icons.Filled.History, onHistory)
            MoreItem("Custom tunings", "Create, edit and delete your own", Icons.Filled.Tune, onCustom)
            MoreItem("Settings", "Concert pitch, sensitivity, theme", Icons.Filled.Settings, onSettings)
            MoreItem("About, open source and privacy", null, Icons.Filled.Info, onAbout)
        }
    }
}

@Composable
private fun MoreItem(title: String, subtitle: String?, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
