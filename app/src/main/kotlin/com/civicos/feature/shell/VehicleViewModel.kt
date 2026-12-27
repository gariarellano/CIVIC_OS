package com.civicos.feature.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.civicos.core.datastore.UserPreferences
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.MaintenanceStatus
import com.civicos.core.model.TripStats
import com.civicos.core.model.VehicleSnapshot
import com.civicos.core.model.VehicleWarning
import com.civicos.data.BatterySessionStats
import com.civicos.data.MaintenanceRepository
import com.civicos.data.SystemStatus
import com.civicos.data.SystemStatusMonitor
import com.civicos.data.TripRecorder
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
    /** Viaje en curso (null si no hay). */
    val currentTrip: TripStats? = null,
    /** Consumo personal en L/100 km según tus viajes; null si aún no hay suficientes datos. */
    val personalLitersPer100Km: Double? = null,
    val warnings: Set<VehicleWarning> = emptySet(),
    val system: SystemStatus = SystemStatus(),
    val battery: BatterySessionStats = BatterySessionStats(),
    /** Próximo servicio de mantenimiento (null si aún no hay registros). */
    val nextService: MaintenanceStatus? = null,
    /** Última lectura de códigos (sólo cuando la pides). */
    val lastDtc: DtcReadResult? = null,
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
    trips: TripRecorder,
    maintenance: MaintenanceRepository,
) : ViewModel() {

    private val vehicle = combine(
        repository.snapshot,
        repository.preferences,
        repository.connectionState,
        trips.currentTrip,
        trips.personalLitersPer100Km,
    ) { snapshot, prefs, connection, trip, personal ->
        VehicleUiState(snapshot = snapshot, preferences = prefs, connection = connection, currentTrip = trip, personalLitersPer100Km = personal)
    }

    val uiState: StateFlow<VehicleUiState> = combine(
        vehicle,
        repository.warnings,
        systemStatusMonitor.status,
        repository.batteryStats,
        maintenance.nextService,
    ) { base, warnings, system, battery, next ->
        base.copy(warnings = warnings, system = system, battery = battery, nextService = next)
    }.combine(repository.lastDtcResult) { base, dtc ->
        base.copy(lastDtc = dtc)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleUiState())
}
