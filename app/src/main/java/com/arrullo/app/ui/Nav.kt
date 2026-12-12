package com.arrullo.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.arrullo.app.data.EventType
import com.arrullo.app.ui.screens.BottleScreen
import com.arrullo.app.ui.screens.BreastScreen
import com.arrullo.app.ui.screens.GrowthScreen
import com.arrullo.app.ui.screens.HomeScreen
import com.arrullo.app.ui.screens.LogFormScreen
import com.arrullo.app.ui.screens.MoreScreen
import com.arrullo.app.ui.screens.PumpScreen
import com.arrullo.app.ui.screens.SettingsScreen
import com.arrullo.app.ui.screens.SleepScreen
import com.arrullo.app.ui.screens.StatsScreen
import com.arrullo.app.ui.screens.TimelineScreen

object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val GROWTH = "growth"
    const val FAMILY = "family"
    const val BREAST = "breast"
    const val BOTTLE = "bottle"
    const val PUMP = "pump"
    const val SLEEP = "sleep"
    const val MORE = "more"
    const val STATS = "stats"
    const val LOG = "log/{type}"
    fun log(type: EventType) = "log/${type.name}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Inicio", Icons.Rounded.Home),
    Tab(Routes.HISTORY, "Día a día", Icons.Rounded.History),
    Tab(Routes.GROWTH, "Crecer", Icons.Rounded.ChildCare),
    Tab(Routes.FAMILY, "Familia", Icons.Rounded.Groups),
)

@Composable
fun ArrulloNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            NavHost(navController = nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) { HomeScreen(vm, go) }
                composable(Routes.HISTORY) { TimelineScreen(vm) { go(Routes.STATS) } }
                composable(Routes.GROWTH) { GrowthScreen(vm) }
                composable(Routes.FAMILY) { SettingsScreen(vm) }
                composable(Routes.BREAST) { BreastScreen(vm, back) }
                composable(Routes.BOTTLE) { BottleScreen(vm, back) }
                composable(Routes.PUMP) { PumpScreen(vm, back) }
                composable(Routes.SLEEP) { SleepScreen(vm, back) }
                composable(Routes.MORE) { MoreScreen(back, go) }
                composable(Routes.STATS) { StatsScreen(vm, back) }
                composable(Routes.LOG) { entry ->
                    LogFormScreen(vm, EventType.of(entry.arguments?.getString("type") ?: ""), back)
                }
            }
        }
    }
}

/** Estructura común de las pantallas secundarias: barra superior con "atrás". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás") }
                }
            },
            actions = actions,
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        content()
    }
}
