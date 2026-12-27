package com.civicos.vehicle.simulator

import com.civicos.core.model.ClearCodesConfirmation
import com.civicos.core.model.ClearCodesResult
import com.civicos.core.model.ConnectionState
import com.civicos.core.model.FreezeFrame
import com.civicos.core.model.FreezeFrameField
import com.civicos.core.model.FreezeFrameResult
import com.civicos.core.model.DataSourceType
import com.civicos.core.model.DtcReadResult
import com.civicos.core.model.ModuleReadStatus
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
        airbagStatus = ModuleReadStatus.OK,
    )

    /** Con códigos inyectados, la foto de la falla usa los valores simulados actuales. */
    override suspend fun readFreezeFrame(): FreezeFrameResult {
        val code = _controls.value.engineDtcs.firstOrNull()?.code
            ?: return FreezeFrameResult(null, "No hay foto de falla (simulador sin códigos)")
        val s = _snapshot.value
        val values = buildMap {
            s.coolantTempC?.let { put(FreezeFrameField.COOLANT_TEMP, it) }
            s.rpm?.let { put(FreezeFrameField.RPM, it) }
            s.speedKmh?.let { put(FreezeFrameField.SPEED, it) }
            s.engineLoadPercent?.let { put(FreezeFrameField.ENGINE_LOAD, it) }
            s.shortTermFuelTrimPercent?.let { put(FreezeFrameField.SHORT_TERM_FUEL_TRIM, it) }
            s.longTermFuelTrimPercent?.let { put(FreezeFrameField.LONG_TERM_FUEL_TRIM, it) }
            s.manifoldPressureKpa?.let { put(FreezeFrameField.MAP, it) }
            s.intakeAirTempC?.let { put(FreezeFrameField.INTAKE_AIR_TEMP, it) }
            s.throttlePercent?.let { put(FreezeFrameField.THROTTLE, it) }
        }
        return FreezeFrameResult(FreezeFrame(code, values, type, clock()))
    }

    override suspend fun clearTroubleCodes(confirmation: ClearCodesConfirmation): ClearCodesResult {
        _controls.update { it.copy(injectedDtcs = it.injectedDtcs - it.engineDtcs.toSet()) }
        return ClearCodesResult(true, "Códigos simulados borrados.", type, clock())
    }
}
