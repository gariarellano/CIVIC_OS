package com.civicos.feature.vehicle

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
import com.civicos.core.designsystem.OptionSelector
import com.civicos.feature.battery.BatteryScreen
import com.civicos.feature.diagnostics.DiagnosticsScreen
import com.civicos.feature.shell.VehicleTab
import com.civicos.feature.shell.VehicleUiState
import com.civicos.feature.honda.HondaDataScreen
import com.civicos.feature.performance.PerformanceScreen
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
        when (tab) {
            VehicleTab.DIAGNOSTICS -> DiagnosticsScreen(state)
            VehicleTab.BATTERY -> BatteryScreen(state)
            VehicleTab.TRIPS -> TripsScreen(state)
            VehicleTab.HONDA -> HondaDataScreen(state)
            VehicleTab.PERFORMANCE -> PerformanceScreen(state)
        }
    }
}
