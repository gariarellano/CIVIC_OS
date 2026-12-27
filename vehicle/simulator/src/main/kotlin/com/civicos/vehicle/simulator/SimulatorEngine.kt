package com.civicos.vehicle.simulator

import com.civicos.core.model.DataSourceType
import com.civicos.core.model.GearPosition
import com.civicos.core.model.RangeEstimator
import com.civicos.core.model.TirePosition
import com.civicos.core.model.TireReading
import com.civicos.core.model.VehicleSnapshot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Modelo físico simplificado de un Civic 1.8 L con transmisión automática de
 * 5 velocidades. No pretende ser exacto: sirve para desarrollar la interfaz
 * sin vehículo. Todos los datos que produce se marcan como SIMULATOR.
 */
class SimulatorEngine(seed: Long = 2013L) {

    private val random = Random(seed)

    var speedKmh = 0.0; private set
    var rpm = 0.0; private set
    var coolantC = 25.0; private set
    var oilC = 25.0; private set
    var transmissionC = 25.0; private set
    private var acPressure = AC_OFF_KPA
    var voltage = 12.6; private set
    var fuelPercent = 68.0; private set
    var internalGear = 1; private set
    var distanceKm = 0.0; private set
    var fuelRateLph = 0.0; private set
    private var elapsedS = 0.0
    private val tireTempC = DoubleArray(4) { 25.0 }

    /** Avanza la simulación [dtSeconds] segundos y devuelve la fotografía resultante. */
    fun step(controls: SimulatorControls, dtSeconds: Double, nowMs: Long): VehicleSnapshot {
        elapsedS += dtSeconds
        val (throttle, brake, selector) = effectiveInputs(controls)
        val running = controls.engineOn

        // --- Velocidad ---
        val drivable = running && selector in DRIVE_GEARS
        val maxSpeed = if (selector == GearPosition.REVERSE) 25.0 else 185.0
        val accel = if (drivable) throttle * 11.0 else 0.0
        val decel = brake * 28.0 + 0.015 * speedKmh + if (!drivable) 2.5 else 0.3
        speedKmh = (speedKmh + (accel - decel) * dtSeconds).coerceIn(0.0, maxSpeed)
        if (selector == GearPosition.PARK) speedKmh = max(0.0, speedKmh - 40.0 * dtSeconds)
        distanceKm += speedKmh * dtSeconds / 3600.0

        // --- Marcha interna y RPM ---
        internalGear = gearForSpeed(speedKmh, selector)
        val targetRpm = when {
            !running -> 0.0
            selector == GearPosition.PARK || selector == GearPosition.NEUTRAL -> IDLE_RPM + throttle * 4_800.0
            else -> max(IDLE_RPM, IDLE_RPM * 0.4 + speedKmh * RPM_PER_KMH[internalGear - 1] + throttle * 600.0)
        }.coerceAtMost(REDLINE_RPM)
        rpm += (targetRpm - rpm) * min(1.0, dtSeconds * 4.0)
        if (!running && rpm < 50) rpm = 0.0

        // --- Temperaturas ---
        val coolantTarget = when {
            !running -> controls.outsideTempC
            controls.forceOverheat -> 121.0
            else -> 90.0
        }
        val coolantRate = if (running) 0.9 else 0.05
        coolantC = approach(coolantC, coolantTarget, coolantRate * dtSeconds)
        oilC = approach(oilC, if (running) coolantC + 6.0 else controls.outsideTempC, 0.4 * dtSeconds)

        transmissionC = approach(transmissionC, if (running) coolantC - 8.0 else controls.outsideTempC, 0.5 * dtSeconds)

        // --- Aire acondicionado ---
        val acOn = running && controls.acOn
        acPressure = approach(acPressure, if (acOn) AC_ON_KPA else AC_OFF_KPA, 60.0 * dtSeconds)

        // --- Voltaje (sistema de carga variable tipo Honda) ---
        val voltageTarget = when {
            running && controls.forceLowBattery -> 11.8
            running && throttle < 0.08 && speedKmh > 30 -> 12.7 // ELD reduce la carga al crucero
            running -> 14.2
            controls.forceLowBattery -> 11.7
            else -> 12.6
        }
        voltage = approach(voltage, voltageTarget, 0.6 * dtSeconds) + noise(0.02)

        // --- Combustible ---
        fuelRateLph = if (running) 0.7 + throttle * 11.0 + speedKmh * 0.025 else 0.0
        val litersUsed = fuelRateLph * dtSeconds / 3600.0
        fuelPercent = (fuelPercent - litersUsed / RangeEstimator.CIVIC_2013_TANK_LITERS * 100.0).coerceIn(0.0, 100.0)
        controls.fuelLevelOverride?.let { fuelPercent = it.coerceIn(0.0, 100.0) }

        // --- Neumáticos ---
        for (i in tireTempC.indices) {
            tireTempC[i] = approach(tireTempC[i], controls.outsideTempC + speedKmh * 0.18, 0.05 * dtSeconds)
        }

        val maf = if (running) fuelRateLph * 14.7 * 745.0 / 3600.0 else 0.0
        return VehicleSnapshot(
            source = DataSourceType.SIMULATOR,
            timestampMs = nowMs,
            engineRunning = running,
            checkEngineOn = controls.engineDtcs.isNotEmpty(),
            reportedDtcCount = controls.engineDtcs.size,
            speedKmh = speedKmh,
            rpm = rpm,
            coolantTempC = coolantC,
            intakeAirTempC = controls.outsideTempC + if (running) 8.0 else 0.0,
            throttlePercent = throttle * 100.0,
            engineLoadPercent = if (running) 18.0 + throttle * 70.0 else 0.0,
            manifoldPressureKpa = if (running) 30.0 + throttle * 68.0 else 101.0,
            fuelLevelPercent = fuelPercent,
            controlModuleVoltage = voltage,
            adapterVoltage = null,
            mafGramsPerSecond = maf,
            oilTempC = oilC,
            shortTermFuelTrimPercent = if (running) noise(2.0) else null,
            longTermFuelTrimPercent = if (running) 1.6 else null,
            gear = selector,
            // Igual que en el auto real: el freno sólo se informa con el auto detenido.
            brakePressed = if (speedKmh < 1.0) brake > 0.05 else null,
            acOn = acOn,
            acPressureKpa = acPressure,
            transmissionTempC = transmissionC,
            doors = controls.doors,
            headlightsOn = controls.headlightsOn,
            fuelRateLitersPerHour = fuelRateLph,
            outsideTempC = controls.outsideTempC,
        )
    }

    fun tires(controls: SimulatorControls, nowMs: Long): List<TireReading> =
        TirePosition.entries.mapIndexed { i, position ->
            val base = controls.tirePressureOverridesPsi[position] ?: (32.0 + (tireTempC[i] - 25.0) * 0.06)
            TireReading(
                position = position,
                pressurePsi = base,
                temperatureC = tireTempC[i],
                lastUpdatedMs = nowMs,
                sensorBatteryPercent = 87 - i * 3,
            )
        }

    private fun effectiveInputs(c: SimulatorControls): Triple<Double, Double, GearPosition> {
        if (!c.autoDrive || !c.engineOn) return Triple(c.throttle.coerceIn(0.0, 1.0), c.brake.coerceIn(0.0, 1.0), c.gearSelector)
        // Ciclo de demostración de 40 s: acelerar, crucero, frenar, alto.
        val phase = elapsedS % 40.0
        return when {
            phase < 12 -> Triple(0.45 + 0.15 * sin(elapsedS), 0.0, GearPosition.DRIVE)
            phase < 24 -> Triple(0.05, 0.0, GearPosition.DRIVE)
            phase < 33 -> Triple(0.0, 0.35, GearPosition.DRIVE)
            else -> Triple(0.0, 1.0, GearPosition.DRIVE)
        }
    }

    private fun gearForSpeed(speed: Double, selector: GearPosition): Int {
        val maxGear = when (selector) {
            GearPosition.FIRST, GearPosition.REVERSE -> 1
            GearPosition.SECOND -> 2
            GearPosition.THIRD -> 3
            else -> 5
        }
        val gear = SHIFT_UP_KMH.indexOfLast { speed >= it } + 1
        return gear.coerceIn(1, maxGear)
    }

    private fun approach(current: Double, target: Double, maxStep: Double): Double = when {
        current < target -> min(target, current + maxStep)
        else -> max(target, current - maxStep)
    }

    private fun noise(amplitude: Double) = (random.nextDouble() * 2 - 1) * amplitude

    companion object {
        const val IDLE_RPM = 750.0
        const val REDLINE_RPM = 6_800.0
        private val DRIVE_GEARS = setOf(
            GearPosition.DRIVE, GearPosition.THIRD, GearPosition.SECOND, GearPosition.FIRST, GearPosition.REVERSE,
        )
        private const val AC_OFF_KPA = 741.0
        private const val AC_ON_KPA = 1_351.0
        private val SHIFT_UP_KMH = doubleArrayOf(0.0, 22.0, 42.0, 64.0, 88.0)
        private val RPM_PER_KMH = doubleArrayOf(95.0, 58.0, 40.0, 30.0, 22.0)
    }
}
