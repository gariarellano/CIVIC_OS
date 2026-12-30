package com.civicos.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicPalette
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.CockpitBackground
import com.civicos.core.designsystem.FixedDesignCanvas
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.LocalCivicColors
import com.civicos.core.designsystem.SportDarkColors
import com.civicos.core.designsystem.SportLightColors
import com.civicos.core.model.MaintenanceLevel
import com.civicos.core.model.MaintenanceStatus
import com.civicos.feature.dashboard.HomeScreen
import com.civicos.feature.dashboard.homeNotice
import com.civicos.feature.developer.DeveloperScreen
import com.civicos.feature.honda.HondaDataScreen
import com.civicos.feature.maintenance.MaintenanceViewModel
import com.civicos.feature.map.MapScreen
import com.civicos.feature.map.MapViewModel
import com.civicos.feature.obd.ObdConnectionScreen
import com.civicos.feature.pending.PendingFeatureScreen
import com.civicos.feature.settings.SettingsScreen
import com.civicos.feature.settings.UpdateViewModel
import com.civicos.feature.splash.SplashScreen
import com.civicos.feature.trips.TripsScreen
import com.civicos.feature.vehicle.HealthHubScreen
import com.civicos.feature.vehicle.SportHubScreen
import com.civicos.launcher.AppPickerOverlay
import com.civicos.launcher.AppsScreen
import com.civicos.launcher.DockShortcut
import com.civicos.launcher.LauncherViewModel
import com.civicos.media.MediaScreen
import kotlinx.coroutines.delay

@Composable
fun CivicOsRoot() {
    FixedDesignCanvas {
        val rootNav = rememberNavController()
        NavHost(
            navController = rootNav,
            startDestination = "splash",
            modifier = Modifier.fillMaxSize().background(CivicTheme.colors.background),
            enterTransition = { fadeIn(tween(400)) },
            exitTransition = { fadeOut(tween(300)) },
        ) {
            composable("splash") {
                SplashScreen(onFinished = {
                    rootNav.navigate("main") { popUpTo("splash") { inclusive = true } }
                })
            }
            composable("main") { MainShell() }
        }
    }
}

/**
 * Distribución principal (lienzo 1280 × 720): barra superior, menú lateral,
 * área de contenido y dock inferior de aplicaciones.
 */
@Composable
fun MainShell(
    viewModel: VehicleViewModel = hiltViewModel(),
    launcher: LauncherViewModel = hiltViewModel(),
    maintenance: MaintenanceViewModel = hiltViewModel(),
    driveMode: DriveModeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val serviceReminder by maintenance.startupReminder.collectAsStateWithLifecycle()
    val apps by launcher.apps.collectAsStateWithLifecycle()
    val picker by launcher.picker.collectAsStateWithLifecycle()
    val toast by launcher.toast.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val sportOn = state.preferences.sportSoundEnabled

    val updates: UpdateViewModel = hiltViewModel()
    val update by updates.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { updates.watch() }

    // Como launcher, "atrás" en Inicio no debe cerrar la app.
    BackHandler(enabled = currentRoute == null || currentRoute == Routes.HOME) {}

    val openShortcut: (DockShortcut) -> Unit = { shortcut ->
        if (shortcut == DockShortcut.OBD2) nav.navigateSingle(Routes.OBD) else launcher.openShortcut(shortcut)
    }

    // Sport no cambia un acento: cambia la luz de toda la cabina.
    val baseColors = CivicTheme.colors
    val shellColors = when {
        !sportOn -> baseColors
        baseColors.isDark -> SportDarkColors
        else -> SportLightColors
    }

    CompositionLocalProvider(LocalCivicColors provides shellColors) {
        Box(Modifier.fillMaxSize()) {
            val onHome = currentRoute == null || currentRoute == Routes.HOME
            CockpitBackground(vivid = onHome, Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize()) {
                TopStatusBar(
                    state = state,
                    showModeSwitch = RailDestination.forRoute(currentRoute) == RailDestination.SPORT,
                    sportOn = sportOn,
                    onSportChange = driveMode::setSport,
                    onOpenObd = { nav.navigateSingle(Routes.OBD) },
                    notice = if (onHome) homeNotice(state, update.release?.version?.toString()) else null,
                    onOpenNotice = { nav.navigateSingle(it) },
                )
                Row(Modifier.weight(1f)) {
                    NavRail(
                        selected = RailDestination.forRoute(currentRoute),
                        onSelect = { d -> nav.navigateSingle(d.route) },
                    )
                    Box(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
                        ContentNavHost(nav, state, launcher, openShortcut)
                    }
                }
            }

            ModeFlash(sportOn)

            picker?.let { request ->
                AppPickerOverlay(
                    request = request,
                    allApps = apps,
                    onChoose = { app -> launcher.choose(request.shortcut, app) },
                    onDismiss = launcher::dismissPicker,
                )
            }

            if (serviceReminder.isNotEmpty()) {
                ServiceReminderBanner(
                    reminders = serviceReminder,
                    onOpen = {
                        maintenance.dismissReminder()
                        nav.navigateSingle(Routes.health(HealthTab.MAINTENANCE))
                    },
                    onDismiss = maintenance::dismissReminder,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp),
                )
            }

            toast?.let { message ->
                LaunchedEffect(message) {
                    delay(2_500)
                    launcher.consumeToast()
                }
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).clip(RoundedCornerShape(50))
                        .background(CivicTheme.colors.cardElevated).padding(horizontal = 24.dp, vertical = 12.dp),
                ) { Text(message, color = CivicTheme.colors.text, fontSize = 20.sp) }
            }
        }
    }
}

/** Destello breve que cubre el cambio de luz entre Confort y Sport. */
@Composable
private fun ModeFlash(sportOn: Boolean) {
    val animate = LocalAnimationsEnabled.current
    val alpha = remember { Animatable(0f) }
    var last by remember { mutableStateOf(sportOn) }
    LaunchedEffect(sportOn) {
        if (sportOn == last) return@LaunchedEffect
        last = sportOn
        if (!animate) return@LaunchedEffect
        alpha.snapTo(1f)
        alpha.animateTo(0f, tween(520))
    }
    val color = if (sportOn) CivicPalette.SportRed else CivicTheme.colors.primary
    Canvas(Modifier.fillMaxSize()) { if (alpha.value > 0.01f) drawRect(color, alpha = alpha.value) }
}

/** Aviso al arrancar con los servicios que ya tocan. Se cierra solo a los 15 s. */
@Composable
private fun ServiceReminderBanner(
    reminders: List<MaintenanceStatus>,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier,
) {
    val colors = CivicTheme.colors
    LaunchedEffect(reminders) {
        delay(15_000)
        onDismiss()
    }
    val urgent = reminders.any { it.level == MaintenanceLevel.DUE }
    val tint = if (urgent) colors.danger else colors.warning
    Row(
        modifier.width(600.dp).clip(RoundedCornerShape(12.dp)).background(colors.cardElevated)
            .border(2.dp, tint, RoundedCornerShape(12.dp)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Build, null, tint = tint, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Ya toca mantenimiento", color = tint, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            reminders.take(3).forEach { Text(it.reminderText(), color = colors.text, fontSize = 22.sp) }
            if (reminders.size > 3) Text("y ${reminders.size - 3} más", color = colors.secondaryText, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        CivicButton("Ver", onClick = onOpen)
        Spacer(Modifier.width(8.dp))
        CivicButton("Cerrar", onClick = onDismiss, outlined = true, color = colors.secondaryText)
    }
}

private fun NavHostController.navigateSingle(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = false }
        launchSingleTop = true
    }
}

@Composable
private fun ContentNavHost(
    nav: NavHostController,
    state: VehicleUiState,
    launcher: LauncherViewModel,
    openShortcut: (DockShortcut) -> Unit,
) {
    val animate = LocalAnimationsEnabled.current
    // Uno solo para Inicio y Mapa: al abrirlo en grande las calles ya están cargadas.
    val map: MapViewModel = hiltViewModel()
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = {
            if (animate) fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.97f) else EnterTransition.None
        },
        exitTransition = { if (animate) fadeOut(tween(140)) else ExitTransition.None },
        popEnterTransition = {
            if (animate) fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.97f) else EnterTransition.None
        },
        popExitTransition = { if (animate) fadeOut(tween(140)) else ExitTransition.None },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                state = state,
                launcher = launcher,
                map = map,
                onOpenRoute = { nav.navigateSingle(it) },
                onOpenShortcut = openShortcut,
            )
        }
        composable(
            Routes.SPORT,
            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = SportTab.DASHBOARD.name }),
        ) { entry ->
            val tab = SportTab.entries.firstOrNull { it.name == entry.arguments?.getString("tab") } ?: SportTab.DASHBOARD
            SportHubScreen(state = state, initialTab = tab)
        }
        composable(
            Routes.HEALTH,
            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = HealthTab.SUMMARY.name }),
        ) { entry ->
            val tab = HealthTab.entries.firstOrNull { it.name == entry.arguments?.getString("tab") } ?: HealthTab.SUMMARY
            HealthHubScreen(state = state, initialTab = tab)
        }
        composable(Routes.TRIPS) { TripsScreen(state) }
        composable(Routes.MAP) { MapScreen(state, map) }
        composable(Routes.MEDIA) { MediaScreen(launcher) }
        composable(Routes.APPS) {
            AppsScreen(
                viewModel = launcher,
                onOpenDiagnostics = { nav.navigateSingle(Routes.health(HealthTab.CODES)) },
                onOpenObd = { nav.navigateSingle(Routes.OBD) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                launcher = launcher,
                moving = !state.isStale && (state.snapshot.speedKmh ?: 0.0) >= 1.0,
                onOpenObd = { nav.navigateSingle(Routes.OBD) },
                onOpenDeveloper = { nav.navigateSingle(Routes.DEVELOPER) },
                onOpenHondaLab = { nav.navigateSingle(Routes.HONDA_LAB) },
            )
        }
        composable(Routes.OBD) {
            // Se llega desde Ajustes: "atrás" regresa ahí.
            BackHandler { nav.navigateSingle(Routes.SETTINGS) }
            ObdConnectionScreen(state = state)
        }
        composable(Routes.DEVELOPER) {
            BackHandler { nav.navigateSingle(Routes.SETTINGS) }
            DeveloperScreen(state = state)
        }
        composable(Routes.HONDA_LAB) {
            BackHandler { nav.navigateSingle(Routes.SETTINGS) }
            HondaDataScreen(state)
        }
        composable(Routes.PENDING, arguments = listOf(navArgument("feature") { type = NavType.StringType })) { entry ->
            val feature = PendingFeature.entries.firstOrNull { it.name == entry.arguments?.getString("feature") }
                ?: PendingFeature.ASSISTANT
            PendingFeatureScreen(feature)
        }
    }
}
