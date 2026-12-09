package com.civicos.core.model

/** Calcula las advertencias de Civic OS a partir de una fotografía. */
object WarningEvaluator {
    const val OVERHEAT_C = 110.0
    const val LOW_FUEL_PERCENT = 12.0

    fun evaluate(
        snapshot: VehicleSnapshot,
        hasStoredDtcs: Boolean = false,
        tires: List<TireReading> = emptyList(),
    ): Set<VehicleWarning> = buildSet {
        if (hasStoredDtcs || snapshot.checkEngineOn == true) add(VehicleWarning.CHECK_ENGINE)
        snapshot.coolantTempC?.let { if (it >= OVERHEAT_C) add(VehicleWarning.OVERHEATING) }
        snapshot.fuelLevelPercent?.let { if (it <= LOW_FUEL_PERCENT) add(VehicleWarning.LOW_FUEL) }
        when (BatteryHealthEvaluator.assess(snapshot.batteryVoltage, snapshot.engineRunning)) {
            ChargingAssessment.DISCHARGED, ChargingAssessment.NOT_CHARGING -> add(VehicleWarning.LOW_BATTERY)
            ChargingAssessment.OVERCHARGING -> add(VehicleWarning.OVERVOLTAGE)
            else -> Unit
        }
        if (snapshot.doors?.anyOpen == true) add(VehicleWarning.DOOR_OPEN)
        if (tires.any { it.status() in setOf(TireStatus.LOW, TireStatus.CRITICAL, TireStatus.HIGH) }) {
            add(VehicleWarning.TIRE_PRESSURE)
        }
    }
}
