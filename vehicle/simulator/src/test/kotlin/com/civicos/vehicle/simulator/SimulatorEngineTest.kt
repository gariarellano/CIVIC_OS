package com.civicos.vehicle.simulator

import com.civicos.core.model.DataSourceType
import com.civicos.core.model.DiagnosticTroubleCode
import com.civicos.core.model.DtcKind
import com.civicos.core.model.DtcModule
import com.civicos.core.model.GearPosition
import com.civicos.core.model.TirePosition
import com.civicos.core.model.TireStatus
import com.civicos.core.model.VehicleSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatorEngineTest {

    private fun run(engine: SimulatorEngine, controls: SimulatorControls, seconds: Double): VehicleSnapshot {
        var s = VehicleSnapshot.EMPTY
        var t = 0L
        repeat((seconds * 10).toInt()) {
            t += 100
            s = engine.step(controls, 0.1, t)
        }
        return s
    }

    private val manual = SimulatorControls(autoDrive = false, gearSelector = GearPosition.PARK)

    @Test
    fun `engine start settles at idle and is tagged as simulated`() {
        val s = run(SimulatorEngine(), manual, 5.0)
        assertEquals(DataSourceType.SIMULATOR, s.source)
        assertEquals(true, s.engineRunning)
        assertEquals(750.0, s.rpm!!, 60.0)
        assertEquals(0.0, s.speedKmh!!, 0.01)
    }

    @Test
    fun `engine off means zero rpm and resting voltage`() {
        val s = run(SimulatorEngine(), manual.copy(engineOn = false), 10.0)
        assertEquals(0.0, s.rpm!!, 0.01)
        assertEquals(12.6, s.controlModuleVoltage!!, 0.15)
        assertEquals(false, s.engineRunning)
    }

    @Test
    fun `accelerating in drive increases speed and rpm, braking stops the car`() {
        val engine = SimulatorEngine()
        val moving = run(engine, manual.copy(gearSelector = GearPosition.DRIVE, throttle = 0.6), 10.0)
        assertTrue("velocidad ${moving.speedKmh}", moving.speedKmh!! > 40.0)
        assertTrue(moving.rpm!! > 1_200.0)
        val stopped = run(engine, manual.copy(gearSelector = GearPosition.DRIVE, brake = 1.0), 10.0)
        assertEquals(0.0, stopped.speedKmh!!, 0.01)
    }

    @Test
    fun `park prevents movement`() {
        val s = run(SimulatorEngine(), manual.copy(throttle = 1.0), 5.0)
        assertEquals(0.0, s.speedKmh!!, 0.01)
        assertTrue(s.rpm!! > 3_000.0)
    }

    @Test
    fun `forced overheat raises coolant above 110 C`() {
        val s = run(SimulatorEngine(), manual.copy(forceOverheat = true), 180.0)
        assertTrue("refrigerante ${s.coolantTempC}", s.coolantTempC!! > 110.0)
    }

    @Test
    fun `forced low battery drops voltage`() {
        val s = run(SimulatorEngine(), manual.copy(engineOn = false, forceLowBattery = true), 20.0)
        assertTrue(s.controlModuleVoltage!! < 12.0)
    }

    @Test
    fun `fuel decreases and never goes negative`() {
        val engine = SimulatorEngine()
        val start = run(engine, manual, 1.0).fuelLevelPercent!!
        val later = run(engine, manual.copy(gearSelector = GearPosition.DRIVE, throttle = 1.0), 600.0).fuelLevelPercent!!
        assertTrue(later < start)
        val empty = run(engine, manual.copy(fuelLevelOverride = -5.0), 1.0).fuelLevelPercent!!
        assertEquals(0.0, empty, 0.0)
    }

    @Test
    fun `injected dtcs turn on check engine and tire override is reflected`() {
        val engine = SimulatorEngine()
        val controls = manual.copy(
            injectedDtcs = listOf(DiagnosticTroubleCode("P0300", DtcKind.STORED)),
            tirePressureOverridesPsi = mapOf(TirePosition.REAR_LEFT to 22.0),
        )
        val s = run(engine, controls, 1.0)
        assertEquals(true, s.checkEngineOn)
        val tires = engine.tires(controls, 0L)
        assertEquals(TireStatus.CRITICAL, tires.first { it.position == TirePosition.REAR_LEFT }.status())
        assertEquals(TireStatus.OK, tires.first { it.position == TirePosition.FRONT_LEFT }.status())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `data source emits snapshots and resets to N-D on stop`() = runTest {
        val source = SimulatedVehicleDataSource(backgroundScope, tickMs = 100, clock = { 1L })
        source.start()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(DataSourceType.SIMULATOR, source.snapshot.value.source)
        assertEquals(4, source.readings.value.size)
        source.stop()
        assertEquals(VehicleSnapshot.EMPTY, source.snapshot.value)
    }

    @Test
    fun `airbag codes stay out of the engine diagnostics`() {
        val airbag = DiagnosticTroubleCode("B0002", DtcKind.STORED, module = DtcModule.AIRBAG)
        val controls = SimulatorControls(injectedDtcs = listOf(airbag, DiagnosticTroubleCode("P0300", DtcKind.STORED)))
        assertEquals(listOf("P0300"), controls.engineDtcs.map { it.code })
        assertTrue(SimulatorControls(injectedDtcs = listOf(airbag)).engineDtcs.isEmpty())
    }
}
