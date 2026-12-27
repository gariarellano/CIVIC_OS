package com.civicos.feature.developer

import androidx.lifecycle.ViewModel
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DoorState
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcModule
import com.civicos.core.model.GearPosition
import com.civicos.data.VehicleRepository
import com.civicos.vehicle.simulator.SimulatorControls
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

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
    fun setAc(on: Boolean) = update { it.copy(acOn = on) }
    fun setHeadlights(on: Boolean) = update { it.copy(headlightsOn = on) }
    fun setDoors(transform: (DoorState) -> DoorState) = update { it.copy(doors = transform(it.doors)) }
    fun setFuelOverride(percent: Float?) = update { it.copy(fuelLevelOverride = percent?.toDouble()) }
    fun setOutsideTemp(c: Float) = update { it.copy(outsideTempC = c.toDouble()) }

    fun toggleDtc(code: String) = update { c ->
        val exists = c.injectedDtcs.any { it.displayCode == code }
        c.copy(
            injectedDtcs = if (exists) c.injectedDtcs.filterNot { it.displayCode == code }
            else c.injectedDtcs + if (code == AIRBAG_SAMPLE) {
                DiagnosticTroubleCode("B0002", DtcKind.STORED, module = DtcModule.AIRBAG, failureType = "13", activeNow = false)
            } else {
                DiagnosticTroubleCode(code, DtcKind.STORED)
            },
        )
    }

    fun reset() = simulator.resetControls()

    companion object {
        private const val AIRBAG_SAMPLE = "B0002-13"
        val SAMPLE_DTCS = listOf("P0300", "P0171", "P0420", "P0456", "P0562", "U0100", "P1457", AIRBAG_SAMPLE)
    }
}
