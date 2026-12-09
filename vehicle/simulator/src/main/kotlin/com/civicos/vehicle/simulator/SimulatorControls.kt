package com.civicos.vehicle.simulator

import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DoorState
import com.civicos.core.model.GearPosition
import com.civicos.core.model.TirePosition

/** Entradas del simulador, modificables desde la pantalla de desarrollador. */
data class SimulatorControls(
    val engineOn: Boolean = true,
    /** Acelerador 0.0–1.0. */
    val throttle: Double = 0.0,
    /** Freno 0.0–1.0. */
    val brake: Double = 0.0,
    val gearSelector: GearPosition = GearPosition.DRIVE,
    /** Conducción automática de demostración (acelera y frena de forma cíclica). */
    val autoDrive: Boolean = true,
    val forceOverheat: Boolean = false,
    val forceLowBattery: Boolean = false,
    val doors: DoorState = DoorState(),
    val headlightsOn: Boolean = false,
    val injectedDtcs: List<DiagnosticTroubleCode> = emptyList(),
    /** Presión fija por neumático (PSI); sin entrada = comportamiento normal. */
    val tirePressureOverridesPsi: Map<TirePosition, Double> = emptyMap(),
    /** Si no es nulo, fija el nivel de combustible (%). */
    val fuelLevelOverride: Double? = null,
    val outsideTempC: Double = 24.0,
)
