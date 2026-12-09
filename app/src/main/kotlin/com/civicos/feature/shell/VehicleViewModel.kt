package com.civicos.feature.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.TireReading
import com.civicos.core.model.TpmsSourceType
import com.civicos.core.model.VehicleSnapshot
import com.civicos.core.model.VehicleWarning
import com.civicos.data.BatterySessionStats
import com.civicos.data.SystemStatus
import com.civicos.data.SystemStatusMonitor
import com.civicos.data.VehicleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Estado compartido por el tablero y todas las pantallas. */
data class VehicleUiState(
    val snapshot: VehicleSnapshot = VehicleSnapshot.EMPTY,
    val preferences: UserPreferences = UserPreferences.DEFAULT,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val tires: List<TireReading> = emptyList(),
    val tpmsSource: TpmsSourceType? = null,
    val warnings: Set<VehicleWarning> = emptySet(),
    val system: SystemStatus = SystemStatus(),
    val battery: BatterySessionStats = BatterySessionStats(),
) {
    val nowMs: Long get() = system.nowMs
    val isStale: Boolean get() = snapshot.isStale(nowMs)

    /**
     * Restricción de interacción en movimiento: sólo aplica a datos reales.
     * Con el simulador se permite usar la pantalla de desarrollador.
     */
    val isMovingWithRealData: Boolean
        get() = snapshot.source.isReal && (snapshot.speedKmh ?: 0.0) > MOVING_THRESHOLD_KMH

    companion object {
        const val MOVING_THRESHOLD_KMH = 8.0
    }
}

@HiltViewModel
class VehicleViewModel @Inject constructor(
    repository: VehicleRepository,
    systemStatusMonitor: SystemStatusMonitor,
) : ViewModel() {

    private val vehicle = combine(
        repository.snapshot,
        repository.preferences,
        repository.connectionState,
        repository.tires,
        repository.tpmsSource,
    ) { snapshot, prefs, connection, tires, tpms ->
        VehicleUiState(snapshot = snapshot, preferences = prefs, connection = connection, tires = tires, tpmsSource = tpms)
    }

    val uiState: StateFlow<VehicleUiState> = combine(
        vehicle,
        repository.warnings,
        systemStatusMonitor.status,
        repository.batteryStats,
    ) { base, warnings, system, battery ->
        base.copy(warnings = warnings, system = system, battery = battery)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleUiState())
}
