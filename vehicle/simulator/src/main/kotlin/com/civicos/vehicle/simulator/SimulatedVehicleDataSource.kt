package com.civicos.vehicle.simulator

import com.civicos.core.model.ConnectionState
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.TireReading
import com.civicos.core.model.TpmsDataProvider
import com.civicos.core.model.TpmsSourceType
import com.civicos.core.model.VehicleDataSource
import com.civicos.core.model.VehicleSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Fuente de datos simulada. Implementa la misma interfaz que el adaptador OBD2 real. */
class SimulatedVehicleDataSource(
    private val scope: CoroutineScope,
    private val tickMs: Long = 100L,
    private val clock: () -> Long = System::currentTimeMillis,
    private val engine: SimulatorEngine = SimulatorEngine(),
) : VehicleDataSource, TpmsDataProvider {

    override val type: DataSourceType = DataSourceType.SIMULATOR
    override val sourceType: TpmsSourceType = TpmsSourceType.SIMULATOR

    private val _controls = MutableStateFlow(SimulatorControls())
    val controls: StateFlow<SimulatorControls> = _controls.asStateFlow()

    private val _snapshot = MutableStateFlow(VehicleSnapshot.EMPTY)
    override val snapshot: StateFlow<VehicleSnapshot> = _snapshot.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _tires = MutableStateFlow<List<TireReading>>(emptyList())
    override val readings: StateFlow<List<TireReading>> = _tires.asStateFlow()

    private var job: Job? = null

    fun updateControls(transform: (SimulatorControls) -> SimulatorControls) {
        _controls.update(transform)
    }

    fun resetControls() {
        _controls.value = SimulatorControls()
    }

    override suspend fun start() {
        if (job?.isActive == true) return
        _connectionState.value = ConnectionState.Connected(description = "Simulador Civic OS", protocol = "Simulado")
        job = scope.launch {
            while (isActive) {
                val now = clock()
                val c = _controls.value
                _snapshot.value = engine.step(c, tickMs / 1000.0, now)
                _tires.value = engine.tires(c, now)
                delay(tickMs)
            }
        }
    }

    override suspend fun stop() {
        job?.cancel()
        job = null
        _connectionState.value = ConnectionState.Disconnected
        _snapshot.value = VehicleSnapshot.EMPTY
        _tires.value = emptyList()
    }

    override suspend fun readTroubleCodes(): DtcReadResult = DtcReadResult(
        codes = _controls.value.injectedDtcs,
        source = type,
        timestampMs = clock(),
    )
}
