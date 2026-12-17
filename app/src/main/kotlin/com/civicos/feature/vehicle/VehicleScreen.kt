package com.civicos.feature.vehicle

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.civicos.core.designsystem.LocalAnimationsEnabled
import com.civicos.core.designsystem.OptionSelector
import com.civicos.feature.battery.BatteryScreen
import com.civicos.feature.diagnostics.DiagnosticsScreen
import com.civicos.feature.shell.VehicleTab
import com.civicos.feature.shell.VehicleUiState
import com.civicos.feature.honda.HondaDataScreen
import com.civicos.feature.maintenance.MaintenanceScreen
import com.civicos.feature.performance.PerformanceScreen
import com.civicos.feature.sport.SportScreen
import com.civicos.feature.trips.TripsScreen

@Composable
fun VehicleScreen(state: VehicleUiState, initialTab: VehicleTab) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    Column(Modifier.fillMaxSize()) {
        OptionSelector(
            options = VehicleTab.entries,
            selected = tab,
            label = { it.label },
            onSelect = { tab = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        val animate = LocalAnimationsEnabled.current
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (!animate) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    // Desliza hacia el lado de la pestaña elegida, con desvanecido corto.
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 6 * dir } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 6 * dir } + fadeOut(tween(160)))
                }
            },
            label = "vehicleTab",
            modifier = Modifier.fillMaxSize(),
        ) { current ->
            when (current) {
                VehicleTab.DIAGNOSTICS -> DiagnosticsScreen(state)
                VehicleTab.MAINTENANCE -> MaintenanceScreen(state)
                VehicleTab.BATTERY -> BatteryScreen(state)
                VehicleTab.TRIPS -> TripsScreen(state)
                VehicleTab.HONDA -> HondaDataScreen(state)
                VehicleTab.PERFORMANCE -> PerformanceScreen(state)
                VehicleTab.SPORT -> SportScreen(state)
            }
        }
    }
}
