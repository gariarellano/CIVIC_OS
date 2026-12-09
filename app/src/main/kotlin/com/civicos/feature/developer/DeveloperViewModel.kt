package com.civicos.feature.developer

import androidx.lifecycle.ViewModel
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DoorState
import com.civicos.core.model.GearPosition
import com.civicos.core.model.TirePosition
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.simulator.SimulatorControls
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class DeveloperViewModel @Inject constructor(
    private val repository: VehicleRepository,
) : ViewModel() {
    private val simulator = repository.simulator

    val controls: StateFlow<SimulatorControls> = simulator.controls

    private fun update(block: (SimulatorControls) -> SimulatorControls) = simulator.updateControls(block)

    fun setEngine(on: Boolean) = update { it.copy(engineOn = on) }
    fun setAutoDrive(on: Boolean) = update { it.copy(autoDrive = on) }
    fun setThrottle(v: Float) = update { it.copy(throttle = v.toDouble(), autoDrive = false) }
    fun setBrake(v: Float) = update { it.copy(brake = v.toDouble(), autoDrive = false) }
    fun setGear(g: GearPosition) = update { it.copy(gearSelector = g, autoDrive = false) }
    fun setOverheat(on: Boolean) = update { it.copy(forceOverheat = on) }
    fun setLowBattery(on: Boolean) = update { it.copy(forceLowBattery = on) }
    fun setHeadlights(on: Boolean) = update { it.copy(headlightsOn = on) }
    fun setDoors(transform: (DoorState) -> DoorState) = update { it.copy(doors = transform(it.doors)) }
    fun setFuelOverride(percent: Float?) = update { it.copy(fuelLevelOverride = percent?.toDouble()) }
    fun setOutsideTemp(c: Float) = update { it.copy(outsideTempC = c.toDouble()) }

    fun setTirePressure(position: TirePosition, psi: Float?) = update {
        val map = it.tirePressureOverridesPsi.toMutableMap()
        if (psi == null) map.remove(position) else map[position] = psi.toDouble()
        it.copy(tirePressureOverridesPsi = map)
    }

    fun toggleDtc(code: String) = update { c ->
        val exists = c.injectedDtcs.any { it.code == code }
        c.copy(
            injectedDtcs = if (exists) c.injectedDtcs.filterNot { it.code == code }
            else c.injectedDtcs + DiagnosticTroubleCode(code, DtcKind.STORED),
        )
    }

    fun reset() = simulator.resetControls()

    companion object {
        val SAMPLE_DTCS = listOf("P0300", "P0171", "P0420", "P0456", "P0562", "U0100", "P1457")
    }
}
