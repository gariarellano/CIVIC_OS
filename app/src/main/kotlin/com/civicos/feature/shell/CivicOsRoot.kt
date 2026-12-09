package com.civicos.feature.shell

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.civicos.core.designsystem.CivicTheme
import com.civicos.feature.dashboard.HomeScreen
import com.civicos.feature.dashboard.VehiclePanel
import com.civicos.feature.developer.DeveloperScreen
import com.civicos.feature.obd.ObdConnectionScreen
import com.civicos.feature.pending.PendingFeatureScreen
import com.civicos.feature.settings.SettingsScreen
import com.civicos.feature.splash.SplashScreen
import com.civicos.feature.vehicle.VehicleScreen

@Composable
fun CivicOsRoot() {
    val rootNav = rememberNavController()
    NavHost(
        navController = rootNav,
        startDestination = "splash",
        modifier = Modifier.fillMaxSize().background(CivicTheme.colors.background),
        enterTransition = { fadeIn(tween(500)) },
        exitTransition = { fadeOut(tween(400)) },
    ) {
        composable("splash") {
            SplashScreen(onFinished = {
                rootNav.navigate("main") { popUpTo("splash") { inclusive = true } }
            })
        }
        composable("main") { MainShell() }
    }
}

/**
 * Distribución principal: barra superior, panel del vehículo (40 %),
 * área dinámica (60 %) y barra de navegación inferior.
 */
@Composable
fun MainShell(viewModel: VehicleViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val selected = BottomDestination.forRoute(currentRoute, backStack?.arguments?.getString("feature"))

    Column(Modifier.fillMaxSize().background(CivicTheme.colors.background)) {
        TopStatusBar(state = state, onOpenObd = { nav.navigateSingle(Routes.OBD) })
        Row(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            VehiclePanel(
                state = state,
                modifier = Modifier.weight(0.4f).fillMaxHeight().padding(end = 6.dp, bottom = 8.dp),
            )
            Box(Modifier.weight(0.6f).fillMaxHeight().padding(start = 6.dp, bottom = 8.dp)) {
                ContentNavHost(nav = nav, state = state)
            }
        }
        BottomNavBar(selected = selected, onSelect = { nav.navigateSingle(it.route) })
    }
}

private fun NavHostController.navigateSingle(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = false }
        launchSingleTop = true
    }
}

@Composable
private fun ContentNavHost(nav: NavHostController, state: VehicleUiState) {
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(250)) },
        exitTransition = { fadeOut(tween(150)) },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                state = state,
                onOpenVehicleTab = { nav.navigateSingle(Routes.vehicle(it)) },
                onOpenObd = { nav.navigateSingle(Routes.OBD) },
                onOpenDeveloper = { nav.navigateSingle(Routes.DEVELOPER) },
            )
        }
        composable(
            Routes.VEHICLE_TAB,
            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = VehicleTab.DIAGNOSTICS.name }),
        ) { entry ->
            val tab = VehicleTab.entries.firstOrNull { it.name == entry.arguments?.getString("tab") } ?: VehicleTab.DIAGNOSTICS
            VehicleScreen(state = state, initialTab = tab)
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onOpenObd = { nav.navigateSingle(Routes.OBD) },
                onOpenDeveloper = { nav.navigateSingle(Routes.DEVELOPER) },
            )
        }
        composable(Routes.OBD) { ObdConnectionScreen(state = state) }
        composable(Routes.DEVELOPER) { DeveloperScreen(state = state) }
        composable(Routes.PENDING, arguments = listOf(navArgument("feature") { type = NavType.StringType })) { entry ->
            val feature = PendingFeature.entries.firstOrNull { it.name == entry.arguments?.getString("feature") }
                ?: PendingFeature.NAVIGATION
            PendingFeatureScreen(feature)
        }
    }
}
